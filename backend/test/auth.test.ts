import { env, SELF } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { Client, errorOf, nightly, settings } from "./client";

describe("registration", () => {
  it("returns a friend code without ambiguous characters", async () => {
    const response = await (await Client.create()).register("Ana");

    expect(response.status).toBe(201);
    expect(await response.json()).toMatchObject({ name: "Ana", friendCode: expect.stringMatching(/^IRON-[2-9A-HJ-NP-Z]{4}$/) });
  });

  it("gives the same account back to the same key, so a recovery key restores it", async () => {
    const client = await Client.registered("Ana");

    const privacy = { hideBodyWeight: false, hideLocation: false, sharePhotos: true, invisible: true };
    await client.send("PUT", "/v1/me", settings(privacy));

    const again = await client.register("Other name");

    expect(again.status).toBe(200);
    // With its privacy, so a new phone does not replace it with the default one.
    expect(await again.json()).toEqual({ id: client.id, friendCode: client.friendCode, name: "Ana", privacy });
  });

  it("rejects a key that did not sign the request", async () => {
    const [client, other] = await Promise.all([Client.create(), Client.create()]);

    const response = await client.send("POST", "/v1/users", { publicKey: other.publicKey, name: "Ana" });

    expect(response.status).toBe(401);
  });

  it.each(["", "   ", "x".repeat(25), "a\nb", "a\u202eb"])("rejects the name %j", async (name) => {
    expect((await (await Client.create()).register(name)).status).toBe(400);
  });

  it("rejects malformed keys", async () => {
    const client = await Client.create();
    // 43 characters have two bits to spare: this spells the same key in another way.
    const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    const other = client.publicKey.slice(0, -1) + alphabet[alphabet.indexOf(client.publicKey.at(-1)!) + 1];
    expect((await client.send("POST", "/v1/users", { publicKey: other, name: "Ana" })).status).toBe(400);
    expect((await client.send("POST", "/v1/users", { publicKey: "abc", name: "Ana" })).status).toBe(400);
  });
});

describe("signature", () => {
  it("accepts a signed request", async () => {
    const client = await Client.registered();
    expect((await client.send("GET", "/v1/friends")).status).toBe(200);
  });

  it.each([undefined, "Bearer abc", "IronTier abc", "IronTier a.b.c.d"])("rejects the header %j", async (authorization) => {
    const response = await SELF.fetch("https://api.test/v1/friends", { headers: authorization ? { authorization } : {} });

    expect(response.status).toBe(401);
    expect(await errorOf(response)).toBe("unauthorized");
  });

  it("rejects users that do not exist", async () => {
    expect((await (await Client.create()).send("GET", "/v1/friends")).status).toBe(401);
  });

  it("covers the path, the query and the body", async () => {
    const client = await Client.registered();

    const path = await client.send("GET", "/v1/feed", undefined, { signedPath: "/v1/friends" });
    const query = await client.send("GET", "/v1/feed?before=5", undefined, { signedPath: "/v1/feed" });
    const body = await client.send("POST", "/v1/friends", { code: "IRON-2222" }, { signedBody: "{}" });

    expect([path.status, query.status, body.status]).toEqual([401, 401, 401]);
  });

  it.each([-3, 3])("rejects a clock %i minutes off and tells the real time", async (minutes) => {
    const client = await Client.registered();

    const response = await client.send("GET", "/v1/friends", undefined, { time: Date.now() + minutes * 60_000 });

    expect(response.status).toBe(401);
    const { error, now } = (await response.json()) as { error: string; now: number };
    expect(error).toBe("clock_skew");
    expect(Math.abs(now - Date.now())).toBeLessThan(5_000);
  });

  it("does not accept another user's id with one's own key", async () => {
    const [ana, luis] = await Promise.all([Client.registered(), Client.registered("Luis")]);
    const authorization = (await ana.authorization("GET", "/v1/friends", "")).replace(ana.id, luis.id);

    expect((await SELF.fetch("https://api.test/v1/friends", { headers: { authorization } })).status).toBe(401);
  });
});

describe("repeated requests", () => {
  it.each([
    ["opens another room", "POST", "/v1/rooms", undefined, 201],
    ["brings back an old privacy", "PUT", "/v1/me", settings(), 204],
    ["deletes something again", "DELETE", "/v1/sessions/5", undefined, 204],
  ] as const)("never %s", async (_, method, path, body, status) => {
    const client = await Client.registered();
    const authorization = await client.authorization(method, path, body ? JSON.stringify(body) : "");

    expect((await client.send(method, path, body, { authorization })).status).toBe(status);
    const copy = await client.send(method, path, body, { authorization });

    // Not "unauthorized", which would tell the app that its identity is lost.
    expect([copy.status, await errorOf(copy)]).toEqual([401, "replayed"]);
    expect((await client.send(method, path, body)).status).toBe(status);
  });

  it("cannot be disguised with another spelling of the same signature", async () => {
    const client = await Client.registered();
    const authorization = await client.authorization("POST", "/v1/rooms", "");
    expect((await client.send("POST", "/v1/rooms", undefined, { authorization })).status).toBe(201);

    // The last of its 86 characters has four bits to spare: sixteen texts decode to the same signature.
    const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    const start = alphabet.indexOf(authorization.at(-1)!);
    for (let spare = 1; spare < 16; spare += 7) {
      const copy = await client.send("POST", "/v1/rooms", undefined, { authorization: authorization.slice(0, -1) + alphabet[start + spare] });
      expect([copy.status, await errorOf(copy)]).toEqual([401, "unauthorized"]);
    }
  });

  it("cannot take the place of who is in a room", async () => {
    const client = await Client.registered();
    const { code } = (await (await client.send("POST", "/v1/rooms")).json()) as { code: string };
    const path = `/v1/rooms/${code}/socket`;
    const headers = { authorization: await client.authorization("GET", path, ""), upgrade: "websocket" };

    const first = await SELF.fetch(`https://api.test${path}`, { headers });
    first.webSocket!.accept();

    expect([first.status, (await SELF.fetch(`https://api.test${path}`, { headers })).status]).toEqual([101, 401]);
  });

  it("leave no trace the next day, not even of who never came back", async () => {
    const insert = env.DB.prepare("INSERT INTO used_signatures VALUES (?, ?)");
    await env.DB.batch([insert.bind(Date.now() - 600_000, "old"), insert.bind(Date.now() - 125_000, "at the limit"), insert.bind(Date.now(), "new")]);

    await nightly();

    const { results } = await env.DB.prepare("SELECT signature FROM used_signatures").all<{ signature: string }>();
    const left = results.map((row) => row.signature);
    expect(left).not.toContain("old");
    // Another server, with its clock a little behind, would still accept it.
    expect(left).toEqual(expect.arrayContaining(["at the limit", "new"]));
  });
});

describe("limits", () => {
  it("rejects bodies that are too large before reading them as JSON", async () => {
    const client = await Client.registered();
    const response = await client.send("POST", "/v1/friends", { code: "x".repeat(40_000) });

    expect(response.status).toBe(413);
  });

  it("slows down who guesses friend codes", async () => {
    const client = await Client.registered();
    const statuses: number[] = [];
    for (let i = 0; i < 12; i++) statuses.push((await client.send("POST", "/v1/friends", { code: "IRON-2222" })).status);

    expect(statuses[0]).toBe(404);
    expect(statuses.at(-1)).toBe(429);
  });

  it.each([
    ["codes", "/v1/friends", { code: "IRON-2222" }],
    ["rooms", "/v1/rooms", undefined],
  ])("does not give more %s to who changes account", async (_, path, body) => {
    const accounts = await Promise.all([Client.registered(), Client.registered()]);
    for (const account of accounts) account.ip = accounts[0]!.ip;
    const statuses: number[] = [];
    for (let i = 0; i < 14; i++) statuses.push((await accounts[i % 2]!.send("POST", path, body)).status);

    expect(statuses[0]).not.toBe(429);
    expect(statuses.at(-1)).toBe(429);
  });

  it("answers unknown routes and invalid JSON without details", async () => {
    const client = await Client.registered();

    expect((await client.send("GET", "/v1/nothing")).status).toBe(404);
    const response = await client.send("PUT", "/v1/me", new TextEncoder().encode("{") as Uint8Array<ArrayBuffer>);
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_request" });
  });

  it("has a health check without authentication", async () => {
    const response = await SELF.fetch("https://api.test/health");
    expect(response.headers.get("x-content-type-options")).toBe("nosniff");
    expect(response.headers.get("referrer-policy")).toBe("no-referrer");
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(await response.json()).toEqual({ status: "ok" });
  });
});
