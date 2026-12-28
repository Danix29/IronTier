import type { Context } from "hono";
import { createMiddleware } from "hono/factory";
import { fromBase64url, toBase64url } from "./codes";
import { ApiError, invalid } from "./errors";
import { registration } from "./schemas";

export interface User {
  id: string;
  public_key: string;
  friend_code: string;
  name: string;
  hide_body_weight: number;
  hide_location: number;
  share_photos: number;
  invisible: number;
}

export type AppEnv = { Bindings: Env; Variables: { user: User; body: Uint8Array<ArrayBuffer> } };

/** A phone further off corrects itself with the time of the refusal. */
const MAX_CLOCK_SKEW_MS = 2 * 60_000;
/** Longer than a signature is accepted: the clocks of two servers may not agree. */
const SIGNATURE_MEMORY_MS = MAX_CLOCK_SKEW_MS + 30_000;
const HEADER = /^IronTier ([A-Za-z0-9_-]{22})\.(\d{13})\.([A-Za-z0-9_-]{86})$/;
const encoder = new TextEncoder();

interface Credentials {
  userId: string;
  time: string;
  signature: Uint8Array<ArrayBuffer>;
  encoded: string;
}

const unauthorized = (): ApiError => new ApiError(401, "unauthorized");

function credentialsOf(request: Request): Credentials {
  const [, userId, time, encoded] = HEADER.exec(request.headers.get("authorization") ?? "") ?? [];
  const signature = fromBase64url(encoded ?? "");
  if (!userId || !time || !encoded || !signature) throw unauthorized();
  const now = Date.now();
  if (Math.abs(now - Number(time)) > MAX_CLOCK_SKEW_MS) throw new ApiError(401, "clock_skew", { now });
  return { userId, time, signature, encoded };
}

/** The signature covers everything that identifies the request, so none of it can be swapped. */
async function verify(request: Request, body: Uint8Array<ArrayBuffer>, publicKey: string, credentials: Credentials): Promise<void> {
  const url = new URL(request.url);
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", body));
  const message = ["irontier-v1", request.method, url.pathname + url.search, credentials.time, digest.toHex()].join("\n");
  let isValid = false;
  try {
    const key = await crypto.subtle.importKey("raw", fromBase64url(publicKey)!, "Ed25519", false, ["verify"]);
    isValid = await crypto.subtle.verify("Ed25519", key, credentials.signature, encoder.encode(message));
  } catch {
    // Not a valid point of the curve.
  }
  if (!isValid) throw unauthorized();
}

/** Ids derive from the key, so nobody can register somebody else's. */
export async function userIdOf(publicKey: string): Promise<string> {
  return toBase64url(await crypto.subtle.digest("SHA-256", fromBase64url(publicKey)!)).slice(0, 22);
}

export async function limit(limiter: RateLimit, key: string): Promise<void> {
  const { success } = await limiter.limit({ key });
  if (!success) throw new ApiError(429, "too_many_requests");
}

/** For what an address could multiply by creating accounts. */
export const limitByIp = (c: Context<AppEnv>, limiter: RateLimit, action: string): Promise<void> =>
  limit(limiter, `${action}-ip:${c.req.header("cf-connecting-ip") ?? "unknown"}`);

/** Whoever copies a request that changes something cannot send it again. */
async function useOnce(db: D1Database, { time, encoded }: Credentials): Promise<void> {
  const { meta } = await db.prepare("INSERT OR IGNORE INTO used_signatures VALUES (?, ?)").bind(Number(time), encoded).run();
  // The app signs it again: its own network layer may have repeated a request whose answer was lost.
  if (!meta.changes) throw new ApiError(401, "replayed");
}

export const forgetOldSignatures = (db: D1Database): D1PreparedStatement =>
  db.prepare("DELETE FROM used_signatures WHERE time < ?").bind(Date.now() - SIGNATURE_MEMORY_MS);

/** Reads the body once, bounded, because the signature needs its exact bytes. */
export const readBody = (maxBytes: number) =>
  createMiddleware<AppEnv>(async (c, next) => {
    const tooLarge = () => new ApiError(413, "too_large");
    if (Number(c.req.header("content-length") ?? 0) > maxBytes) throw tooLarge();
    const chunks: Uint8Array[] = [];
    let size = 0;
    for await (const chunk of c.req.raw.body ?? []) {
      size += chunk.byteLength;
      if (size > maxBytes) throw tooLarge();
      chunks.push(chunk);
    }
    const body = new Uint8Array(size);
    let offset = 0;
    for (const chunk of chunks) {
      body.set(chunk, offset);
      offset += chunk.byteLength;
    }
    c.set("body", body);
    await next();
  });

/** For the registration: proves that whoever sends the public key owns the private one. */
export async function verifiedRegistration(request: Request, body: Uint8Array<ArrayBuffer>) {
  const credentials = credentialsOf(request);
  const data = parseJson(registration, body);
  if ((await userIdOf(data.publicKey)) !== credentials.userId) throw unauthorized();
  await verify(request, body, data.publicKey, credentials);
  return { id: credentials.userId, ...data };
}

export const authenticate = createMiddleware<AppEnv>(async (c, next) => {
  const credentials = credentialsOf(c.req.raw);
  const user = await c.env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(credentials.userId).first<User>();
  if (!user) throw unauthorized();
  await verify(c.req.raw, c.get("body"), user.public_key, credentials);
  // After verifying, so nobody can use up the limit of someone else.
  await limit(c.env.LIMIT_USER, user.id);
  if (c.req.method !== "GET" || c.req.header("upgrade")) await useOnce(c.env.DB, credentials);
  c.set("user", user);
  await next();
});

export function parseJson<T>(schema: { safeParse(value: unknown): { success: true; data: T } | { success: false } }, body: Uint8Array): T {
  let value: unknown;
  try {
    value = JSON.parse(new TextDecoder().decode(body));
  } catch {
    throw invalid();
  }
  return parse(schema, value);
}

export function parse<T>(schema: { safeParse(value: unknown): { success: true; data: T } | { success: false } }, value: unknown): T {
  const result = schema.safeParse(value);
  if (!result.success) throw invalid();
  return result.data;
}
