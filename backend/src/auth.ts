import type { Context } from "hono";
import { createMiddleware } from "hono/factory";
import type { z } from "zod";
import { fromBase64url, toBase64url } from "./codes";
import { ApiError, invalid } from "./errors";
import { hybridRegistration, registration } from "./schemas";
import { CLASSIC, HYBRID, type Scheme, schemeOf } from "./signatures";

export interface User {
  id: string;
  /** Empty when the account has a hybrid key instead. */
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
const HEADER = /^IronTier ([A-Za-z0-9_-]{22})\.(\d{13})\.([A-Za-z0-9_-]+)$/;
const encoder = new TextEncoder();

interface Credentials {
  scheme: Scheme;
  userId: string;
  time: string;
  signature: Uint8Array<ArrayBuffer>;
  encoded: string;
}

export const unauthorized = (): ApiError => new ApiError(401, "unauthorized");
/** An app that has not been updated, or that did not hear that its key was accepted. */
export const upgraded = (): ApiError => new ApiError(401, "identity_upgraded");

function credentialsOf(request: Request): Credentials {
  const scheme = schemeOf(request.headers.get("x-auth-alg"));
  if (!scheme) throw new ApiError(400, "unsupported_algorithm");
  const [, userId, time, encoded] = HEADER.exec(request.headers.get("authorization") ?? "") ?? [];
  const signature = fromBase64url(encoded ?? "");
  if (!userId || !time || !signature || encoded?.length !== scheme.signatureLength) throw unauthorized();
  const now = Date.now();
  if (Math.abs(now - Number(time)) > MAX_CLOCK_SKEW_MS) throw new ApiError(401, "clock_skew", { now });
  return { scheme, userId, time, signature, encoded };
}

/** The signature covers everything that identifies the request, so none of it can be swapped. Returns what was signed. */
async function verify(
  request: Request,
  body: Uint8Array<ArrayBuffer>,
  publicKey: string,
  { scheme, time, signature }: Credentials,
): Promise<Uint8Array<ArrayBuffer>> {
  const url = new URL(request.url);
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", body));
  const message = encoder.encode([scheme.label, request.method, url.pathname + url.search, time, digest.toHex()].join("\n"));
  if (!(await scheme.verify(fromBase64url(publicKey)!, signature, message))) throw unauthorized();
  return message;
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
async function useOnce(db: D1Database, { scheme, userId, time, encoded }: Credentials, message: Uint8Array<ArrayBuffer>): Promise<void> {
  // A hybrid signature is long and different every time, so what is remembered is the request it signs.
  const mark = scheme === CLASSIC ? encoded : await digestOf(encoder.encode(userId), message);
  const { meta } = await db.prepare("INSERT OR IGNORE INTO used_signatures VALUES (?, ?)").bind(Number(time), mark).run();
  // The app signs it again: its own network layer may have repeated a request whose answer was lost.
  if (!meta.changes) throw new ApiError(401, "replayed");
}

/** The first part has always the same length, so two different pairs never read the same. */
async function digestOf(prefix: Uint8Array, message: Uint8Array): Promise<string> {
  const bytes = new Uint8Array(prefix.length + message.length);
  bytes.set(prefix);
  bytes.set(message, prefix.length);
  return toBase64url(await crypto.subtle.digest("SHA-256", bytes));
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
  const isHybrid = credentials.scheme === HYBRID;
  const data = parseJson<z.infer<typeof hybridRegistration>>(isHybrid ? hybridRegistration : registration, body);
  if ((await userIdOf(data.publicKey)) !== credentials.userId) throw unauthorized();
  await verify(request, body, data.publicKey, credentials);
  return { keyId: credentials.userId, isHybrid, ...data };
}

export const authenticate = createMiddleware<AppEnv>(async (c, next) => {
  const credentials = credentialsOf(c.req.raw);
  const found = await c.env.DB
    .prepare("SELECT u.*, k.public_key AS hybrid_key FROM users u LEFT JOIN hybrid_keys k ON k.user_id = u.id WHERE u.id = ?")
    .bind(credentials.userId)
    .first<User & { hybrid_key: string | null }>();
  if (!found) throw unauthorized();
  const { hybrid_key: hybridKey, ...user } = found;
  const isHybrid = credentials.scheme === HYBRID;
  if (!isHybrid && hybridKey) throw upgraded();
  const publicKey = isHybrid ? hybridKey : user.public_key;
  if (!publicKey) throw unauthorized();
  const message = await verify(c.req.raw, c.get("body"), publicKey, credentials);
  // After verifying, so nobody can use up the limit of someone else.
  await limit(c.env.LIMIT_USER, user.id);
  if (c.req.method !== "GET" || c.req.header("upgrade")) await useOnce(c.env.DB, credentials, message);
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
