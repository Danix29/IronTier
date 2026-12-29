import { createScheduledController, env, SELF } from "cloudflare:test";
import { ml_dsa44 } from "@noble/post-quantum/ml-dsa.js";
import worker from "../src/index";

const encoder = new TextEncoder();

export const base64url = (bytes: ArrayBuffer): string =>
  btoa(String.fromCharCode(...new Uint8Array(bytes))).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");

const hex = (bytes: ArrayBuffer): string =>
  [...new Uint8Array(bytes)].map((byte) => byte.toString(16).padStart(2, "0")).join("");

export interface Overrides {
  time?: number;
  signedPath?: string;
  signedBody?: string;
  authorization?: string;
  id?: string;
  headers?: Record<string, string>;
}

const sha256 = (bytes: Uint8Array<ArrayBuffer>): Promise<ArrayBuffer> => crypto.subtle.digest("SHA-256", bytes);
const idOf = async (publicKey: Uint8Array<ArrayBuffer>): Promise<string> => base64url(await sha256(publicKey)).slice(0, 22);

export const HYBRID = "ed25519+mldsa44";
const HYBRID_LABEL = encoder.encode("irontier-v2");
/** What WebCrypto wants in front of a seed: the PKCS #8 header of RFC 8410. */
const PKCS8 = Uint8Array.fromHex("302e020100300506032b657004220420");

export function join(...parts: Uint8Array[]): Uint8Array<ArrayBuffer> {
  const bytes = new Uint8Array(parts.reduce((total, part) => total + part.length, 0));
  let offset = 0;
  for (const part of parts) {
    bytes.set(part, offset);
    offset += part.length;
  }
  return bytes;
}

async function ed25519(seed: Uint8Array) {
  const privateKey = await crypto.subtle.importKey("pkcs8", join(PKCS8, seed), "Ed25519", true, ["sign"]);
  const { x } = (await crypto.subtle.exportKey("jwk", privateKey)) as JsonWebKey;
  const publicKey = Uint8Array.fromBase64(x!, { alphabet: "base64url" }) as Uint8Array<ArrayBuffer>;
  return { publicKey, sign: async (message: Uint8Array<ArrayBuffer>) => new Uint8Array(await crypto.subtle.sign("Ed25519", privateKey, message)) };
}

/** One of the two ways of signing. The algorithm travels in a header; without it, it is the first version. */
export interface Signer {
  id: string;
  publicKey: string;
  algorithm?: string;
  label: string;
  sign(message: Uint8Array<ArrayBuffer>): Promise<Uint8Array<ArrayBuffer>>;
}

export async function classicSigner(root: Uint8Array): Promise<Signer> {
  const { publicKey, sign } = await ed25519(root);
  return { id: await idOf(publicKey), publicKey: base64url(publicKey.buffer), label: "irontier-v1", sign };
}

export async function hybridSigner(root: Uint8Array<ArrayBuffer>): Promise<Signer> {
  const material = await crypto.subtle.importKey("raw", root, "HKDF", false, ["deriveBits"]);
  const derive = async (info: string) =>
    new Uint8Array(
      await crypto.subtle.deriveBits(
        { name: "HKDF", hash: "SHA-256", salt: encoder.encode("irontier-identity-v2"), info: encoder.encode(info) },
        material,
        256,
      ),
    );
  const classic = await ed25519(await derive("ed25519"));
  const lattice = ml_dsa44.keygen(await derive("ml-dsa-44"));
  const publicKey = join(classic.publicKey, lattice.publicKey);
  return {
    id: await idOf(publicKey),
    publicKey: base64url(publicKey.buffer),
    algorithm: HYBRID,
    label: `irontier-v2\n${HYBRID}`,
    sign: async (message) => join(await classic.sign(message), ml_dsa44.sign(message, lattice.secretKey, { context: HYBRID_LABEL })),
  };
}

/** What an old key signs to hand its account over to a new one. */
export async function handOver(root: Uint8Array<ArrayBuffer>, to: { publicKey: string }) {
  const { publicKey, sign } = await classicSigner(root);
  return { publicKey, signature: base64url((await sign(encoder.encode(`irontier-upgrade\n${to.publicKey}`))).buffer) };
}

/** Signs requests exactly like the app does, but with WebCrypto, so both ends are tested independently. */
export class Client {
  friendCode = "";
  /** A different address each, so clients do not share the limit by IP unless a test says so. */
  ip: string = crypto.randomUUID();
  /** Of the account: the one of the first key it had. */
  id: string;
  private lastTime = 0;

  constructor(readonly signer: Signer) {
    this.id = signer.id;
  }

  get publicKey(): string {
    return this.signer.publicKey;
  }

  static async create(root = crypto.getRandomValues(new Uint8Array(32))): Promise<Client> {
    return new Client(await classicSigner(root));
  }

  static async hybrid(root = crypto.getRandomValues(new Uint8Array(32))): Promise<Client> {
    return new Client(await hybridSigner(root));
  }

  static async registered(name = "Ana"): Promise<Client> {
    return (await Client.create()).joined(name);
  }

  /** Registers it and keeps what the server answers. */
  async joined(name?: string, previous?: object): Promise<Client> {
    const response = await this.register(name ?? (previous ? undefined : "Ana"), previous);
    if (!response.ok) throw new Error(`registration: ${response.status} ${await response.text()}`);
    Object.assign(this, (({ id, friendCode }) => ({ id, friendCode }))((await response.json()) as { id: string; friendCode: string }));
    return this;
  }

  /** The id of the account is not known yet: the one of the key identifies the request. */
  register(name: string | undefined, previous?: object): Promise<Response> {
    return this.send("POST", "/v1/users", { publicKey: this.publicKey, name, previous }, { id: this.signer.id });
  }

  async authorization(
    method: string,
    path: string,
    body: string | Uint8Array<ArrayBuffer>,
    time = this.nextTime(),
    id = this.id,
  ): Promise<string> {
    const bytes = typeof body === "string" ? encoder.encode(body) : body;
    const message = encoder.encode([this.signer.label, method, path, time, hex(await sha256(bytes))].join("\n"));
    return `IronTier ${id}.${time}.${base64url((await this.signer.sign(message)).buffer)}`;
  }

  /** Two equal requests in the same millisecond would have the same signature, which counts as a repetition. */
  private nextTime(): number {
    this.lastTime = Math.max(Date.now(), this.lastTime + 1);
    return this.lastTime;
  }

  async send(method: string, path: string, body?: unknown, overrides: Overrides = {}): Promise<Response> {
    const payload = body === undefined ? "" : body instanceof Uint8Array ? (body as Uint8Array<ArrayBuffer>) : JSON.stringify(body);
    const authorization = overrides.authorization ?? await this.authorization(
      method,
      overrides.signedPath ?? path,
      overrides.signedBody ?? payload,
      overrides.time,
      overrides.id,
    );
    return SELF.fetch(`https://api.test${path}`, {
      method,
      headers: {
        authorization,
        "cf-connecting-ip": this.ip,
        ...(this.signer.algorithm && { "x-auth-alg": this.signer.algorithm }),
        ...overrides.headers,
      },
      body: body === undefined ? undefined : payload,
    });
  }

  async get<T>(path: string): Promise<T> {
    const response = await this.send("GET", path);
    if (!response.ok) throw new Error(`GET ${path}: ${response.status} ${await response.text()}`);
    return response.json();
  }
}

/** What runs every night by itself. */
export async function nightly(): Promise<void> {
  await worker.scheduled(createScheduledController(), env);
}

export async function befriend(a: Client, b: Client): Promise<void> {
  await a.send("POST", "/v1/friends", { code: b.friendCode });
  await b.send("POST", `/v1/friends/${a.id}/accept`);
}

export const errorOf = async (response: Response): Promise<string> => ((await response.json()) as { error: string }).error;

export const summary = (overrides: object = {}) => ({
  globalScore: 0.42,
  muscleScores: { CHEST: 0.62, QUADS: 0.5 },
  weeklySets: { CHEST: 6, TRICEPS: 3 },
  weekStart: "2026-12-28",
  streak: { weeks: 3, days: 1, target: 4 },
  bodyWeightKg: null,
  records: [{ exerciseId: "bench_press", score: 0.62, achievedAt: 1_798_000_000_000 }],
  ...overrides,
});

export const settings = (privacy: object = {}, name = "Ana") => ({
  name,
  privacy: { hideBodyWeight: true, hideLocation: true, sharePhotos: false, invisible: false, ...privacy },
});

export const session = (overrides: object = {}) => ({
  id: 1_798_000_000_000,
  title: "Torso",
  completedAt: Date.now() - 60_000,
  durationSeconds: 3_600,
  sets: 2,
  volumeKg: 1_280,
  records: 1,
  gymVerified: true,
  location: null,
  exercises: [
    {
      exerciseId: "bench_press",
      name: "Press de banca",
      sets: [
        { weightKg: 80, reps: 8, seconds: 0, rir: 2, oneRepMaxKg: 106.7 },
        { weightKg: 80, reps: 8, seconds: 0, rir: 1, oneRepMaxKg: 104 },
      ],
    },
  ],
  ...overrides,
});

/** First bytes of each kind of chunk: a key frame, the lossless signature and an extended header without flags. */
const STARTS: Record<string, number[]> = { "VP8 ": [0x10, 0, 0, 0x9d, 0x01, 0x2a], VP8L: [0x2f], VP8X: [0] };

/** RIFF header plus the given chunks, padded with zeros. Every chunk starts as it should unless told otherwise. */
export function webp(chunks: [name: string, length: number, start?: number[]][] = [["VP8 ", 32]]): Uint8Array<ArrayBuffer> {
  const size = 12 + chunks.reduce((total, [, length]) => total + 8 + length + (length % 2), 0);
  const bytes = new Uint8Array(size);
  const view = new DataView(bytes.buffer);
  const text = (offset: number, value: string) => encoder.encodeInto(value, bytes.subarray(offset));
  text(0, "RIFF");
  view.setUint32(4, size - 8, true);
  text(8, "WEBP");
  let offset = 12;
  for (const [name, length, start = STARTS[name] ?? []] of chunks) {
    text(offset, name);
    view.setUint32(offset + 4, length, true);
    bytes.set(start.slice(0, length), offset + 8);
    offset += 8 + length + (length % 2);
  }
  return bytes;
}

export const OCCUPANCY = "/v1/gyms/basic_fit_hilados/occupancy";

/** A report for the hour it is in the gym, or for some hours later or earlier. */
export function reportNow(percent = 50, hoursLater = 0): { day: number; hour: number; percent: number } {
  const parts = new Intl.DateTimeFormat("en-GB", { timeZone: "Europe/Madrid", weekday: "short", hour: "2-digit", hourCycle: "h23" })
    .formatToParts(Date.now() + hoursLater * 3_600_000);
  const of = (type: string) => parts.find((part) => part.type === type)!.value;
  return { day: ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].indexOf(of("weekday")) + 1, hour: Number(of("hour")), percent };
}
