import { SELF } from "cloudflare:test";

const encoder = new TextEncoder();

export const base64url = (bytes: ArrayBuffer): string =>
  btoa(String.fromCharCode(...new Uint8Array(bytes))).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");

const hex = (bytes: ArrayBuffer): string =>
  [...new Uint8Array(bytes)].map((byte) => byte.toString(16).padStart(2, "0")).join("");

export interface Overrides {
  time?: number;
  signedPath?: string;
  signedBody?: string;
  headers?: Record<string, string>;
}

/** Signs requests exactly like the app does, but with WebCrypto, so both ends are tested independently. */
export class Client {
  friendCode = "";
  /** A different address each, so clients do not share the limit by IP. */
  readonly ip = crypto.randomUUID();

  private constructor(
    readonly id: string,
    readonly publicKey: string,
    private readonly keys: CryptoKeyPair,
  ) {}

  static async create(): Promise<Client> {
    const keys = (await crypto.subtle.generateKey("Ed25519", true, ["sign", "verify"])) as CryptoKeyPair;
    const raw = (await crypto.subtle.exportKey("raw", keys.publicKey)) as ArrayBuffer;
    const id = base64url(await crypto.subtle.digest("SHA-256", raw)).slice(0, 22);
    return new Client(id, base64url(raw), keys);
  }

  static async registered(name = "Ana"): Promise<Client> {
    const client = await Client.create();
    const response = await client.register(name);
    client.friendCode = ((await response.json()) as { friendCode: string }).friendCode;
    return client;
  }

  register(name: string): Promise<Response> {
    return this.send("POST", "/v1/users", { publicKey: this.publicKey, name });
  }

  async authorization(method: string, path: string, body: string | Uint8Array<ArrayBuffer>, time = Date.now()): Promise<string> {
    const bytes = typeof body === "string" ? encoder.encode(body) : body;
    const digest = hex(await crypto.subtle.digest("SHA-256", bytes));
    const message = encoder.encode(["irontier-v1", method, path, time, digest].join("\n"));
    const signature = base64url(await crypto.subtle.sign("Ed25519", this.keys.privateKey, message));
    return `IronTier ${this.id}.${time}.${signature}`;
  }

  async send(method: string, path: string, body?: unknown, overrides: Overrides = {}): Promise<Response> {
    const payload = body === undefined ? "" : body instanceof Uint8Array ? (body as Uint8Array<ArrayBuffer>) : JSON.stringify(body);
    const authorization = await this.authorization(
      method,
      overrides.signedPath ?? path,
      overrides.signedBody ?? payload,
      overrides.time,
    );
    return SELF.fetch(`https://api.test${path}`, {
      method,
      headers: { authorization, "cf-connecting-ip": this.ip, ...overrides.headers },
      body: body === undefined ? undefined : payload,
    });
  }

  async get<T>(path: string): Promise<T> {
    const response = await this.send("GET", path);
    if (!response.ok) throw new Error(`GET ${path}: ${response.status} ${await response.text()}`);
    return response.json();
  }
}

export async function befriend(a: Client, b: Client): Promise<void> {
  await a.send("POST", "/v1/friends", { code: b.friendCode });
  await b.send("POST", `/v1/friends/${a.id}/accept`);
}

export const errorOf = async (response: Response): Promise<string> => ((await response.json()) as { error: string }).error;

export const summary = (overrides: object = {}) => ({
  name: "Ana",
  privacy: { hideBodyWeight: true, hideLocation: true, sharePhotos: false, invisible: false },
  globalScore: 0.42,
  muscleScores: { CHEST: 0.62, QUADS: 0.5 },
  weeklySets: { CHEST: 6, TRICEPS: 3 },
  weekStart: "2026-12-28",
  streak: { weeks: 3, days: 1, target: 4 },
  bodyWeightKg: null,
  records: [{ exerciseId: "bench_press", score: 0.62, achievedAt: 1_798_000_000_000 }],
  ...overrides,
});

export const sharing = (privacy: object) => summary({ privacy: { ...summary().privacy, ...privacy } });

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

/** Smallest container the server accepts: RIFF header plus the given chunks. */
export function webp(chunks: [string, number][] = [["VP8 ", 32]]): Uint8Array<ArrayBuffer> {
  const size = 12 + chunks.reduce((total, [, length]) => total + 8 + length + (length % 2), 0);
  const bytes = new Uint8Array(size);
  const view = new DataView(bytes.buffer);
  const text = (offset: number, value: string) => encoder.encodeInto(value, bytes.subarray(offset));
  text(0, "RIFF");
  view.setUint32(4, size - 8, true);
  text(8, "WEBP");
  let offset = 12;
  for (const [name, length] of chunks) {
    text(offset, name);
    view.setUint32(offset + 4, length, true);
    offset += 8 + length + (length % 2);
  }
  return bytes;
}
