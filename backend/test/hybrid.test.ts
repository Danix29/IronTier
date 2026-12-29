import { env, SELF } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { base64url, befriend, Client, classicSigner, errorOf, handOver, HYBRID, hybridSigner, settings } from "./client";

const randomRoot = () => crypto.getRandomValues(new Uint8Array(32));

/** An account of the first version and the client of the same person after updating the app. */
async function upgraded(name = "Ana") {
  const root = randomRoot();
  const old = await (await Client.create(root)).joined(name);
  const current = await Client.hybrid(root);
  await current.joined(undefined, await handOver(root, current));
  return { root, old, current };
}

describe("hybrid signature", () => {
  it("has the documented sizes", async () => {
    const client = await Client.hybrid();
    const authorization = await client.authorization("GET", "/v1/friends", "");

    expect(client.publicKey).toHaveLength(1_792);
    expect(authorization.split(".")[2]).toHaveLength(3_312);
    expect(authorization).toHaveLength(3_358);
  });

  it("registers and signs every kind of request", async () => {
    const [ana, luis] = [await (await Client.hybrid()).joined("Ana"), await Client.registered("Luis")];
    await befriend(ana, luis);

    const { friends } = await ana.get<{ friends: { name: string }[] }>("/v1/friends");
    expect(friends.map((friend) => friend.name)).toEqual(["Luis"]);
    expect((await ana.send("PUT", "/v1/me", settings())).status).toBe(204);

    const { code } = (await (await ana.send("POST", "/v1/rooms")).json()) as { code: string };
    const socket = await ana.send("GET", `/v1/rooms/${code}/socket`, undefined, { headers: { upgrade: "websocket" } });
    expect(socket.status).toBe(101);
    socket.webSocket!.accept();
  });

  it("gives the same account back to the same key", async () => {
    const client = await (await Client.hybrid()).joined("Ana");

    const again = await client.register("Other name");

    expect(again.status).toBe(200);
    expect(await again.json()).toMatchObject({ id: client.id, friendCode: client.friendCode, name: "Ana" });
  });

  // Each half is valid by itself: both must be.
  it.each([
    ["the ML-DSA half is of another key", 64, 2_484],
    ["the Ed25519 half is of another key", 0, 64],
  ])("is refused when %s", async (_, from, to) => {
    const client = await (await Client.hybrid()).joined();
    const stranger = await Client.hybrid();
    const time = Date.now();
    const [own, foreign] = await Promise.all(
      [client, stranger].map((it) => it.authorization("GET", "/v1/friends", "", time, client.id)),
    );
    const bytesOf = (authorization: string) => Uint8Array.fromBase64(authorization.split(".")[2]!, { alphabet: "base64url" });
    const mixed = bytesOf(own!);
    mixed.set(bytesOf(foreign!).subarray(from, to), from);
    const authorization = `IronTier ${client.id}.${time}.${base64url(mixed.buffer)}`;

    expect((await client.send("GET", "/v1/friends", undefined, { authorization: own })).status).toBe(200);
    const response = await client.send("GET", "/v1/friends", undefined, { authorization });
    expect([response.status, await errorOf(response)]).toEqual([401, "unauthorized"]);
  });

  it.each([0, 63, 64, 100, 2_483])("is refused with byte %i changed", async (index) => {
    const client = await (await Client.hybrid()).joined();
    const [id, time, signature] = (await client.authorization("GET", "/v1/friends", "")).split(".");
    const bytes = Uint8Array.fromBase64(signature!, { alphabet: "base64url" });
    bytes[index]! ^= 1;

    const response = await client.send("GET", "/v1/friends", undefined, { authorization: `${id}.${time}.${base64url(bytes.buffer)}` });

    expect(response.status).toBe(401);
  });

  it("covers the path, the query and the body", async () => {
    const client = await (await Client.hybrid()).joined();

    const path = await client.send("GET", "/v1/feed", undefined, { signedPath: "/v1/friends" });
    const query = await client.send("GET", "/v1/feed?before=5", undefined, { signedPath: "/v1/feed" });
    const body = await client.send("POST", "/v1/friends", { code: "IRON-2222" }, { signedBody: "{}" });

    expect([path.status, query.status, body.status]).toEqual([401, 401, 401]);
  });

  it("works once for whatever changes something, and takes little room to remember", async () => {
    const client = await (await Client.hybrid()).joined();
    const time = Date.now();
    const authorization = await client.authorization("POST", "/v1/rooms", "", time);

    expect((await client.send("POST", "/v1/rooms", undefined, { authorization })).status).toBe(201);
    const copy = await client.send("POST", "/v1/rooms", undefined, { authorization });
    expect([copy.status, await errorOf(copy)]).toEqual([401, "replayed"]);
    // ML-DSA signs differently every time: the same request signed again is still the same request.
    const again = await client.send("POST", "/v1/rooms", undefined, { time });
    expect([again.status, await errorOf(again)]).toEqual([401, "replayed"]);

    const { results } = await env.DB.prepare("SELECT signature FROM used_signatures WHERE time = ?").bind(time).all<{ signature: string }>();
    expect(results.map((row) => row.signature.length)).toEqual([43]);
  });

  it("is not confused with an algorithm the server does not know", async () => {
    const client = await (await Client.hybrid()).joined();

    const response = await client.send("GET", "/v1/friends", undefined, { headers: { "x-auth-alg": "ed25519+mldsa87" } });

    expect([response.status, await errorOf(response)]).toEqual([400, "unsupported_algorithm"]);
  });

  it("rejects malformed keys", async () => {
    const [client, classic] = [await Client.hybrid(), await Client.create()];
    for (const publicKey of [client.publicKey.slice(4), classic.publicKey, "abc"]) {
      expect((await client.send("POST", "/v1/users", { publicKey, name: "Ana" })).status).toBe(400);
    }
    expect((await classic.send("POST", "/v1/users", { publicKey: client.publicKey, name: "Ana" })).status).toBe(400);
  });

  it("rejects a key that did not sign the request", async () => {
    const [client, other] = [await Client.hybrid(), await Client.hybrid()];
    expect((await client.send("POST", "/v1/users", { publicKey: other.publicKey, name: "Ana" })).status).toBe(401);
  });
});

describe("upgrade", () => {
  it("keeps the id, the code, the name, the privacy and the friends", async () => {
    const root = randomRoot();
    const [old, luis] = [await (await Client.create(root)).joined("Ana"), await Client.registered("Luis")];
    await befriend(old, luis);
    const privacy = { hideBodyWeight: false, hideLocation: false, sharePhotos: true, invisible: false };
    await old.send("PUT", "/v1/me", settings(privacy));

    const current = await Client.hybrid(root);
    const response = await current.register("Ignored", await handOver(root, current));

    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ id: old.id, friendCode: old.friendCode, name: "Ana", privacy });
    current.id = old.id;
    const { friends } = await current.get<{ friends: { name: string }[] }>("/v1/friends");
    expect(friends.map((friend) => friend.name)).toEqual(["Luis"]);
  });

  it("can be repeated when the answer was lost, or from a new phone", async () => {
    const { root, old, current } = await upgraded();

    const repeated = await current.register("Ana", await handOver(root, current));
    const without = await current.register("Ana");

    expect([repeated.status, without.status]).toEqual([200, 200]);
    expect(await without.json()).toMatchObject({ id: old.id });
    expect(await repeated.json()).toMatchObject({ id: old.id });
  });

  it("leaves the old key without any use", async () => {
    const { old, current } = await upgraded();

    const read = await old.send("GET", "/v1/friends");
    const registration = await old.register("Ana");

    expect([read.status, await errorOf(read)]).toEqual([401, "identity_upgraded"]);
    expect([registration.status, await errorOf(registration)]).toEqual([401, "identity_upgraded"]);
    // Nothing is left to verify it with, not even for another version of the server.
    const row = await env.DB.prepare("SELECT public_key FROM users WHERE id = ?").bind(old.id).first();
    expect(row).toEqual({ public_key: "" });
    expect((await current.send("GET", "/v1/friends")).status).toBe(200);
  });

  it("cannot be undone by taking the header or half of the signature away", async () => {
    const { old, current } = await upgraded();
    const authorization = await current.authorization("GET", "/v1/friends", "");
    const [id, time, signature] = authorization.split(".");
    const half = base64url(Uint8Array.fromBase64(signature!, { alphabet: "base64url" }).slice(0, 64).buffer);
    const send = (headers: Record<string, string>) => SELF.fetch("https://api.test/v1/friends", { headers });

    const answers = [
      await send({ authorization }),
      await send({ authorization: `${id}.${time}.${half}` }),
      await send({ authorization: `${id}.${time}.${half}`, "x-auth-alg": HYBRID }),
      await send({ authorization: await old.authorization("GET", "/v1/friends", ""), "x-auth-alg": HYBRID }),
    ];

    expect(answers.map((answer) => answer.status)).toEqual([401, 401, 401, 401]);
  });

  it("is refused also for who never had an old key", async () => {
    const root = randomRoot();
    const born = await (await Client.hybrid(root)).joined();
    const classic = await Client.create(root);
    classic.id = born.id;

    const response = await classic.send("GET", "/v1/friends");

    expect([response.status, await errorOf(response)]).toEqual([401, "identity_upgraded"]);
  });

  it("needs the signature of the old key over the new one", async () => {
    const root = randomRoot();
    const old = await (await Client.create(root)).joined("Ana");
    const [thief, other] = [await Client.hybrid(), await Client.hybrid()];
    const stolen = { publicKey: old.publicKey, signature: (await handOver(randomRoot(), thief)).signature };

    // Signed by somebody else, or for another key.
    for (const previous of [stolen, await handOver(root, other)]) {
      const response = await thief.register("Thief", previous);
      expect([response.status, await errorOf(response)]).toEqual([401, "unauthorized"]);
    }
    expect((await old.send("GET", "/v1/friends")).status).toBe(200);
  });

  it("creates the account when the old key never had one", async () => {
    const root = randomRoot();
    const client = await Client.hybrid(root);

    const response = await client.register("Ana", await handOver(root, client));

    expect(response.status).toBe(201);
    expect(await response.json()).toMatchObject({ id: client.id, name: "Ana" });
  });

  it("never brings back an account that was deleted from another phone", async () => {
    const root = randomRoot();
    const old = await (await Client.create(root)).joined("Ana");
    await old.send("DELETE", "/v1/me");
    const current = await Client.hybrid(root);

    // Without a name it can only find an account, not create it.
    const response = await current.register(undefined, await handOver(root, current));

    expect([response.status, await errorOf(response)]).toEqual([401, "unauthorized"]);
    expect(await env.DB.prepare("SELECT count(*) AS count FROM users WHERE id = ?").bind(current.id).first("count")).toBe(0);
  });

  it("disappears with the account", async () => {
    const { current } = await upgraded();

    expect((await current.send("DELETE", "/v1/me")).status).toBe(204);

    expect(await env.DB.prepare("SELECT count(*) AS count FROM hybrid_keys WHERE key_id = ?").bind(current.signer.id).first("count")).toBe(0);
    expect((await current.send("GET", "/v1/friends")).status).toBe(401);
  });
});

it("derives different keys for each algorithm and version from the same root", async () => {
  const root = randomRoot();
  const [classic, hybrid] = [await classicSigner(root), await hybridSigner(root)];
  expect(hybrid.publicKey.startsWith(classic.publicKey.slice(0, 40))).toBe(false);
});
