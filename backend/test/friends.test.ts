import { env } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { befriend, Client, errorOf, settings, summary } from "./client";

interface Friends {
  friends: { id: string; name: string; friendCode: string; summary: Record<string, unknown> | null }[];
  incoming: { id: string; name: string }[];
  outgoing: { id: string; name: string }[];
}

const pair = () => Promise.all([Client.registered("Ana"), Client.registered("Luis")]);

describe("friend requests", () => {
  it("need the other person to accept", async () => {
    const [ana, luis] = await pair();

    expect((await ana.send("POST", "/v1/friends", { code: luis.friendCode })).status).toBe(201);

    const before = await luis.get<Friends>("/v1/friends");
    expect(before.friends).toEqual([]);
    expect(before.incoming).toEqual([{ id: ana.id, name: "Ana", friendCode: ana.friendCode }]);
    // The name of who receives it stays private until they accept.
    expect((await ana.get<Friends>("/v1/friends")).outgoing).toEqual([{ id: luis.id, name: null, friendCode: luis.friendCode }]);

    expect((await luis.send("POST", `/v1/friends/${ana.id}/accept`)).status).toBe(204);
    expect((await ana.get<Friends>("/v1/friends")).friends.map((friend) => friend.name)).toEqual(["Luis"]);
    expect((await luis.get<Friends>("/v1/friends")).friends.map((friend) => friend.name)).toEqual(["Ana"]);
  });

  it("are accepted when both ask", async () => {
    const [ana, luis] = await pair();
    await ana.send("POST", "/v1/friends", { code: luis.friendCode });

    const response = await luis.send("POST", "/v1/friends", { code: ana.friendCode });

    expect(await response.json()).toEqual({ status: "accepted" });
    expect((await ana.get<Friends>("/v1/friends")).friends).toHaveLength(1);
  });

  it("cannot be accepted by who sent them", async () => {
    const [ana, luis] = await pair();
    await ana.send("POST", "/v1/friends", { code: luis.friendCode });

    expect((await ana.send("POST", `/v1/friends/${luis.id}/accept`)).status).toBe(404);
    expect((await ana.get<Friends>("/v1/friends")).friends).toEqual([]);
  });

  it("change nothing when repeated", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);

    const response = await ana.send("POST", "/v1/friends", { code: luis.friendCode });

    expect(await response.json()).toEqual({ status: "accepted" });
    expect((await ana.get<Friends>("/v1/friends")).friends).toHaveLength(1);
  });

  it("reject one's own code, unknown codes and malformed ones", async () => {
    const ana = await Client.registered();
    const send = async (code: string) => {
      const response = await ana.send("POST", "/v1/friends", { code });
      return [response.status, await errorOf(response)];
    };

    expect(await send(ana.friendCode)).toEqual([400, "own_code"]);
    expect(await send("IRON-2222")).toEqual([404, "unknown_code"]);
    expect(await send("IRON-0000")).toEqual([400, "invalid_request"]);
  });

  it("disappear for both when either removes the other", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);

    expect((await luis.send("DELETE", `/v1/friends/${ana.id}`)).status).toBe(204);

    expect((await ana.get<Friends>("/v1/friends")).friends).toEqual([]);
    expect((await luis.get<Friends>("/v1/friends")).friends).toEqual([]);
  });
});

describe("limits of friends", () => {
  /** Straight to the database: registering fifty people would take a while. */
  async function strangers(count: number, statusOf: { mine: string; theirs: string }, me: Client): Promise<string[]> {
    const ids = Array.from({ length: count }, () => crypto.randomUUID().replaceAll("-", "").slice(0, 22));
    const db = env.DB;
    await db.batch(ids.flatMap((id, i) => [
      db.prepare("INSERT INTO users (id, public_key, friend_code, name, created_at) VALUES (?, '', ?, ?, 0)").bind(id, id, `S${i}`),
      db.prepare("INSERT INTO friendships VALUES (?, ?, ?, 0)").bind(me.id, id, statusOf.mine),
      db.prepare("INSERT INTO friendships VALUES (?, ?, ?, 0)").bind(id, me.id, statusOf.theirs),
    ]));
    return ids;
  }
  const RECEIVED = { mine: "incoming", theirs: "outgoing" };
  const ACCEPTED = { mine: "accepted", theirs: "accepted" };

  it("unwanted requests do not stop who receives them from making friends", async () => {
    const [ana, luis] = await pair();
    await strangers(50, RECEIVED, ana);

    expect((await ana.send("POST", "/v1/friends", { code: luis.friendCode })).status).toBe(201);
  });

  it("nobody receives more than fifty requests", async () => {
    const [ana, luis] = await pair();
    await strangers(50, RECEIVED, ana);

    const response = await luis.send("POST", "/v1/friends", { code: ana.friendCode });

    expect([response.status, await errorOf(response)]).toEqual([409, "too_many_requests_pending"]);
    expect(await luis.get<Friends>("/v1/friends")).toEqual({ friends: [], incoming: [], outgoing: [] });
  });

  it("nobody has more than fifty friends, whoever accepts", async () => {
    const [ana, luis] = await pair();
    const [last] = await strangers(1, RECEIVED, ana);
    await luis.send("POST", "/v1/friends", { code: ana.friendCode });
    await strangers(49, ACCEPTED, ana);

    expect((await ana.send("POST", `/v1/friends/${last}/accept`)).status).toBe(204);
    const accepting = await ana.send("POST", `/v1/friends/${luis.id}/accept`);
    const asking = await ana.send("POST", "/v1/friends", { code: luis.friendCode });

    expect([accepting.status, await errorOf(accepting)]).toEqual([409, "too_many_friends"]);
    expect([asking.status, await errorOf(asking)]).toEqual([409, "too_many_friends"]);
    expect((await ana.get<Friends>("/v1/friends")).friends).toHaveLength(50);
    expect((await luis.get<Friends>("/v1/friends")).friends).toEqual([]);
  });

  it("a request cannot be accepted when the sender has no room left", async () => {
    const [ana, luis] = await pair();
    await luis.send("POST", "/v1/friends", { code: ana.friendCode });
    await strangers(50, ACCEPTED, luis);

    expect((await ana.send("POST", `/v1/friends/${luis.id}/accept`)).status).toBe(409);
  });

  it("holds when many requests arrive at once", async () => {
    const [ana, ...others] = await Promise.all(["Ana", "B", "C", "D", "E"].map((name) => Client.registered(name)));
    await strangers(48, ACCEPTED, ana!);

    const responses = await Promise.all(others.map((other) => ana!.send("POST", "/v1/friends", { code: other.friendCode })));

    expect(responses.map((response) => response.status).sort()).toEqual([201, 201, 409, 409]);
  });

  it("the order of sent requests says nothing about the hidden names", async () => {
    const [ana, ...others] = await Promise.all(["Ana", "Zoe", "Bea", "Mar", "Carla", "Teo"].map((name) => Client.registered(name)));
    for (const other of others) await ana!.send("POST", "/v1/friends", { code: other.friendCode });

    const { outgoing } = await ana!.get<Friends>("/v1/friends");

    expect(outgoing.map((request) => request.id)).toEqual(others.map((other) => other.id).sort());
  });
});

describe("summary", () => {
  it("reaches friends", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);

    expect((await ana.send("PUT", "/v1/me", settings({}, "Ana María"))).status).toBe(204);
    expect((await ana.send("PUT", "/v1/me/summary", summary())).status).toBe(204);

    const [friend] = (await luis.get<Friends>("/v1/friends")).friends;
    expect(friend).toMatchObject({ id: ana.id, name: "Ana María", friendCode: ana.friendCode });
    expect(friend!.summary).toEqual({
      globalScore: 0.42,
      muscleScores: { CHEST: 0.62, QUADS: 0.5 },
      weeklySets: { CHEST: 6, TRICEPS: 3 },
      weekStart: "2026-12-28",
      streak: { weeks: 3, days: 1, target: 4 },
      bodyWeightKg: null,
      records: [{ exerciseId: "bench_press", score: 0.62, achievedAt: 1_798_000_000_000 }],
      updatedAt: expect.any(Number),
    });
  });

  it("is null until the first sync", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);

    expect((await luis.get<Friends>("/v1/friends")).friends[0]!.summary).toBeNull();
  });

  it("drops the marks that are no longer there", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);
    await ana.send("PUT", "/v1/me/summary", summary());
    await ana.send("PUT", "/v1/me/summary", summary({ records: [{ exerciseId: "deadlift", score: 0.7, achievedAt: 1 }] }));

    const [friend] = (await luis.get<Friends>("/v1/friends")).friends;
    expect(friend!.summary!.records).toEqual([{ exerciseId: "deadlift", score: 0.7, achievedAt: 1 }]);
  });

  it("never stores a hidden body weight, even if the app sends it", async () => {
    const ana = await Client.registered();
    await ana.send("PUT", "/v1/me/summary", summary({ bodyWeightKg: 78.5 }));

    const row = await env.DB.prepare("SELECT body_weight_kg FROM tier_summaries WHERE user_id = ?").bind(ana.id).first();
    expect(row).toEqual({ body_weight_kg: null });
  });

  it("shares the body weight when the user allows it", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);
    await ana.send("PUT", "/v1/me", settings({ hideBodyWeight: false }));
    await ana.send("PUT", "/v1/me/summary", summary({ bodyWeightKg: 78.5 }));
    expect((await luis.get<Friends>("/v1/friends")).friends[0]!.summary!.bodyWeightKg).toBe(78.5);

    // Hiding it again also erases it, without waiting for the next summary.
    await ana.send("PUT", "/v1/me", settings());
    expect((await luis.get<Friends>("/v1/friends")).friends[0]!.summary!.bodyWeightKg).toBeNull();
  });

  it("is hidden while invisible, without losing the friendship", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);
    await ana.send("PUT", "/v1/me/summary", summary());
    await ana.send("PUT", "/v1/me", settings({ invisible: true }));

    const response = await ana.send("PUT", "/v1/me/summary", summary());
    expect([response.status, await errorOf(response)]).toEqual([403, "invisible"]);
    const { friends } = await luis.get<Friends>("/v1/friends");
    expect(friends.map((friend) => friend.summary)).toEqual([null]);
  });

  it.each([
    ["an unknown muscle", { muscleScores: { WINGS: 0.5 } }],
    ["a negative score", { muscleScores: { CHEST: -1 } }],
    ["an impossible score", { globalScore: 9 }],
    ["an exercise without a crown", { records: [{ exerciseId: "cable_fly", score: 0.5, achievedAt: 1 }] }],
    ["a repeated exercise", { records: Array(2).fill({ exerciseId: "deadlift", score: 0.5, achievedAt: 1 }) }],
    ["an unexpected field", { admin: true }],
    ["an invalid date", { weekStart: "2026-13-45" }],
  ])("rejects %s", async (_, overrides) => {
    const ana = await Client.registered();
    expect((await ana.send("PUT", "/v1/me/summary", summary(overrides))).status).toBe(400);
  });

  it("answers 304 while nothing changes, also after the edge weakens the tag", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);
    const first = await luis.send("GET", "/v1/friends");
    const etag = first.headers.get("etag")!;
    await first.text();

    const same = await luis.send("GET", "/v1/friends", undefined, { headers: { "if-none-match": etag } });
    const strong = await luis.send("GET", "/v1/friends", undefined, { headers: { "if-none-match": etag.replace("W/", "") } });
    await ana.send("PUT", "/v1/me/summary", summary());
    const changed = await luis.send("GET", "/v1/friends", undefined, { headers: { "if-none-match": etag } });

    expect([same.status, strong.status, changed.status]).toEqual([304, 304, 200]);
    expect(await same.text()).toBe("");
    expect(first.headers.get("cache-control")).toBe("private, no-cache");
  });
});

describe("account", () => {
  it("can be deleted with everything it shared", async () => {
    const [ana, luis] = await pair();
    await befriend(ana, luis);
    await ana.send("PUT", "/v1/me/summary", summary());

    expect((await ana.send("DELETE", "/v1/me")).status).toBe(204);

    expect(await luis.get<Friends>("/v1/friends")).toEqual({ friends: [], incoming: [], outgoing: [] });
    expect((await ana.send("GET", "/v1/friends")).status).toBe(401);
    const { count } = (await env.DB.prepare("SELECT count(*) AS count FROM strength_records WHERE user_id = ?").bind(ana.id).first<{ count: number }>())!;
    expect(count).toBe(0);
  });
});
