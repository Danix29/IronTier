/**
 * End to end check against a deployed Worker (or `wrangler dev`): node scripts/smoke.mjs <url>
 * Creates two throwaway accounts, uses every storage and deletes them at the end.
 */
import assert from "node:assert/strict";
import { createHash, createPrivateKey, createPublicKey, hkdfSync, randomBytes, sign } from "node:crypto";
import { ml_dsa44 } from "@noble/post-quantum/ml-dsa.js";

const base = (process.argv[2] ?? "http://127.0.0.1:8787").replace(/\/$/, "");
const steps = [];
const step = async (name, run) => {
  const start = performance.now();
  const detail = await run();
  steps.push({ check: name, result: "ok", ms: Math.round(performance.now() - start), detail: detail ?? "" });
};

/** New files and routes take a few seconds to reach every Cloudflare location after a deployment. */
const settled = async (path, options) => {
  for (let attempt = 1; ; attempt++) {
    const response = await fetch(base + path, options);
    if (response.status !== 404 || attempt === 10) return response;
    await new Promise((resolve) => setTimeout(resolve, 3000));
  }
};

const sha256 = (bytes) => createHash("sha256").update(bytes).digest();

function ed25519(seed) {
  const pkcs8 = Buffer.concat([Buffer.from("302e020100300506032b657004220420", "hex"), seed]);
  const key = createPrivateKey({ key: pkcs8, format: "der", type: "pkcs8" });
  return { publicKey: createPublicKey(key).export({ type: "spki", format: "der" }).subarray(-32), sign: (message) => sign(null, message, key) };
}

/** Ed25519 alone, as the apps before 0.4.0. */
const classicSigner = (root) => ({ label: "irontier-v1", headers: {}, ...ed25519(root) });

/** Ed25519 and ML-DSA-44, both derived from the same root. */
function hybridSigner(root) {
  const derive = (algorithm) => Buffer.from(hkdfSync("sha256", root, "irontier-identity-v2", algorithm, 32));
  const classic = ed25519(derive("ed25519"));
  const lattice = ml_dsa44.keygen(derive("ml-dsa-44"));
  const context = Buffer.from("irontier-v2");
  return {
    label: "irontier-v2\ned25519+mldsa44",
    headers: { "x-auth-alg": "ed25519+mldsa44" },
    publicKey: Buffer.concat([classic.publicKey, lattice.publicKey]),
    sign: (message) => Buffer.concat([classic.sign(message), ml_dsa44.sign(message, lattice.secretKey, { context })]),
  };
}

class Client {
  constructor(name, signerOf) {
    this.name = name;
    this.root = randomBytes(32);
    this.use(signerOf(this.root));
  }

  use(signer) {
    this.signer = signer;
    this.publicKey = signer.publicKey.toString("base64url");
    this.id = sha256(signer.publicKey).toString("base64url").slice(0, 22);
  }

  authorization(method, path, body) {
    const time = Date.now();
    const message = [this.signer.label, method, path, time, sha256(body).toString("hex")].join("\n");
    return `IronTier ${this.id}.${time}.${this.signer.sign(Buffer.from(message)).toString("base64url")}`;
  }

  async send(method, path, body, expected = 200, headers = {}) {
    const bytes = body === undefined ? Buffer.alloc(0) : Buffer.isBuffer(body) ? body : Buffer.from(JSON.stringify(body));
    const response = await fetch(base + path, {
      method,
      headers: { authorization: this.authorization(method, path, bytes), ...this.signer.headers, ...headers },
      body: body === undefined ? undefined : bytes,
    });
    if (response.status !== expected) {
      assert.fail(`${method} ${path}: expected ${expected}, got ${response.status} ${(await response.text()).slice(0, 200)}`);
    }
    return response;
  }

  async register() {
    const account = await (await this.send("POST", "/v1/users", { publicKey: this.publicKey, name: this.name }, 201)).json();
    this.friendCode = account.friendCode;
  }

  /** What the app does after updating: another key for the same account. */
  async upgrade() {
    const [old, id] = [this.signer, this.id];
    this.use(hybridSigner(this.root));
    const previous = {
      publicKey: old.publicKey.toString("base64url"),
      signature: old.sign(Buffer.from(`irontier-upgrade\n${this.publicKey}`)).toString("base64url"),
    };
    try {
      const account = await (await this.send("POST", "/v1/users", { publicKey: this.publicKey, previous })).json();
      assert.deepEqual([account.id, account.friendCode], [id, this.friendCode], "the account must be the same");
    } catch (error) {
      this.use(old); // Or the account could not be deleted at the end.
      throw error;
    }
    this.id = id;
    return old;
  }

  join(code) {
    const path = `/v1/rooms/${code}/socket`;
    const socket = new WebSocket(base.replace(/^http/, "ws") + path, {
      headers: { authorization: this.authorization("GET", path, ""), ...this.signer.headers },
    });
    const received = [];
    const waiting = [];
    socket.onmessage = ({ data }) => {
      const message = data === "pong" ? { t: "pong" } : JSON.parse(data);
      const index = waiting.findIndex(({ type }) => type === message.t);
      if (index >= 0) waiting.splice(index, 1)[0].resolve(message);
      else received.push(message);
    };
    const next = (type) => {
      const index = received.findIndex((message) => message.t === type);
      if (index >= 0) return Promise.resolve(received.splice(index, 1)[0]);
      return new Promise((resolve, reject) => {
        waiting.push({ type, resolve });
        setTimeout(() => reject(new Error(`no "${type}" message in 10 s`)), 10_000).unref();
      });
    };
    const closed = new Promise((resolve) => (socket.onclose = ({ code }) => resolve(code)));
    return { next, closed, send: (message) => socket.send(typeof message === "string" ? message : JSON.stringify(message)), close: () => socket.close(1000) };
  }
}

/** Valid container padded to the size under test. */
function webp(size) {
  const bytes = Buffer.alloc(size);
  bytes.write("RIFF", 0);
  bytes.writeUInt32LE(size - 8, 4);
  bytes.write("WEBPVP8 ", 8);
  bytes.writeUInt32LE(size - 20, 16);
  bytes.set([0x10, 0, 0, 0x9d, 0x01, 0x2a], 20); // Key frame and start code.
  return bytes;
}

const [ana, luis] = [new Client("Smoke A", classicSigner), new Client("Smoke B", hybridSigner)];
const now = Date.now();
const privacy = { hideBodyWeight: true, hideLocation: true, sharePhotos: true, invisible: false };
const summary = {
  globalScore: 0.4, muscleScores: { CHEST: 0.62 }, weeklySets: { CHEST: 6 }, weekStart: "2026-12-28",
  streak: { weeks: 1, days: 1, target: 4 }, bodyWeightKg: 80, records: [{ exerciseId: "bench_press", score: 0.62, achievedAt: now }],
};
const exercises = [{ exerciseId: "bench_press", name: "Press de banca", sets: [{ weightKg: 80, reps: 8, seconds: 0, rir: 2, oneRepMaxKg: 106.7 }] }];
const session = {
  id: now, title: "Torso", completedAt: now, durationSeconds: 3600, sets: 1, volumeKg: 640, records: 0, gymVerified: true,
  location: { latitude: 0, longitude: 0 }, exercises,
};

try {
  await step("rejects unsigned requests", async () => {
    assert.equal((await fetch(`${base}/v1/friends`)).status, 401);
  });
  await step("landing page, web app and download link", async () => {
    const page = await fetch(`${base}/`);
    assert.match(await page.text(), /Descargar para Android/);
    assert.match(page.headers.get("content-security-policy"), /script-src 'self'/);
    for (const path of ["/app/", "/app/irontier.js", "/app/sw.js", "/app/app.webmanifest", "/icon-180.png"]) {
      assert.equal((await settled(path)).status, 200, path);
    }
    const link = await fetch(`${base}/android`, { redirect: "manual" });
    assert.equal(link.status, 302);
    const version = await settled("/android/version", { redirect: "manual" });
    assert.match(version.headers.get("location"), /irontier\.json$/);
    const signature = await settled("/android/signature", { redirect: "manual" });
    assert.match(signature.headers.get("location"), /irontier\.json\.sig$/);
    return link.headers.get("location").startsWith("https://github.com/") ? "APK published" : "APK not published yet";
  });
  await step("registers with each kind of key (D1 write)", async () => {
    await ana.register();
    await luis.register();
  });
  await step("friend request and acceptance", async () => {
    await ana.send("POST", "/v1/friends", { code: luis.friendCode }, 201);
    await luis.send("POST", `/v1/friends/${ana.id}/accept`, undefined, 204);
  });
  await step("an old account changes to a hybrid key for good", async () => {
    const old = await ana.upgrade();
    const current = ana.signer;
    ana.signer = old;
    try {
      const refusal = await ana.send("GET", "/v1/friends", undefined, 401);
      assert.equal((await refusal.json()).error, "identity_upgraded");
    } finally {
      ana.signer = current;
    }
  });
  await step("sync and authenticated read (D1)", async () => {
    await ana.send("PUT", "/v1/me", { name: ana.name, privacy }, 204);
    await ana.send("PUT", "/v1/me/summary", summary, 204);
    const { friends } = await (await luis.send("GET", "/v1/friends")).json();
    assert.equal(friends[0].summary.muscleScores.CHEST, 0.62);
    assert.equal(friends[0].summary.bodyWeightKg, null, "hidden body weight must not be stored");
  });
  await step("304 Not Modified with ETag", async () => {
    const first = await luis.send("GET", "/v1/friends");
    const etag = first.headers.get("etag");
    const bytes = (await first.arrayBuffer()).byteLength;
    const second = await luis.send("GET", "/v1/friends", undefined, 304, { "if-none-match": etag });
    assert.equal((await second.arrayBuffer()).byteLength, 0);
    return `${bytes} B, then 0 B`;
  });
  await step("compressed responses", async () => {
    const response = await luis.send("GET", "/v1/friends", undefined, 200, { "accept-encoding": "gzip" });
    return response.headers.get("content-encoding") ?? "identity (small or local)";
  });
  await step("session, feed and ghost", async () => {
    await ana.send("POST", "/v1/sessions", session, 204);
    const { sessions } = await (await luis.send("GET", "/v1/feed")).json();
    assert.equal(sessions[0].title, "Torso");
    assert.equal(sessions[0].location, null, "hidden location must not be stored");
    const ghost = await (await luis.send("GET", `/v1/users/${ana.id}/sessions/${now}/ghost`)).json();
    assert.deepEqual(ghost.exercises, exercises);
  });
  await step("photo in KV: upload, download, limits", async () => {
    const photo = webp(60 * 1024);
    await ana.send("PUT", `/v1/sessions/${now}/photo`, photo, 204);
    const response = await luis.send("GET", `/v1/users/${ana.id}/sessions/${now}/photo`);
    assert.deepEqual(Buffer.from(await response.arrayBuffer()), photo);
    await ana.send("PUT", `/v1/sessions/${now}/photo`, webp(81 * 1024), 413);
    return `key ${ana.id}:${now}`;
  });
  await step("gym occupancy (read only)", async () => {
    const { hours } = await (await ana.send("GET", "/v1/gyms/basic_fit_hilados/occupancy")).json();
    return `${hours.length} hours known`;
  });
  if (process.argv.includes("--pause")) {
    console.log(`PHOTO_KEY=${ana.id}:${now}`);
    await new Promise((resolve) => setTimeout(resolve, 20_000));
  }
  await step("full WebSocket cycle (Durable Object)", async () => {
    const { code } = await (await ana.send("POST", "/v1/rooms", undefined, 201)).json();
    const a = ana.join(code);
    await a.next("here");
    const b = luis.join(code);
    assert.equal((await b.next("here")).m.length, 2);
    assert.equal((await a.next("join")).n, "Smoke B");
    const start = performance.now();
    a.send({ t: "set", ex: "bench_press", w: 82.5, r: 8, rir: 2, pr: true });
    assert.deepEqual(await b.next("set"), { t: "set", u: ana.id, ex: "bench_press", w: 82.5, r: 8, rir: 2, pr: true });
    const latency = Math.round(performance.now() - start);
    b.send({ t: "rest", s: 90 });
    assert.equal((await a.next("rest")).s, 90);
    a.send("ping");
    await a.next("pong");
    // Longer than the 10 s of inactivity after which Cloudflare hibernates the room.
    await new Promise((resolve) => setTimeout(resolve, 15_000));
    a.send({ t: "rest", s: 60 });
    assert.equal((await b.next("rest")).u, ana.id);
    b.close();
    assert.equal((await a.next("left")).u, luis.id);
    a.close();
    await a.closed;
    return `set delivered in ${latency} ms, alive after 15 s idle`;
  });
} finally {
  const accounts = [ana, luis].filter((client) => client.friendCode);
  const deletions = await Promise.allSettled(accounts.map((client) => client.send("DELETE", "/v1/me", undefined, 204)));
  // Reported instead of thrown, so it never hides the failure that brought us here.
  for (const { reason } of deletions) if (reason) console.error(`Account not deleted: ${reason.message}`), (process.exitCode = 1);
  console.table(steps);
}
await assert.rejects(ana.send("GET", "/v1/friends"), /401/);
console.log("Smoke test passed; both accounts deleted.");
