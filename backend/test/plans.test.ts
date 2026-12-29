import { env } from "cloudflare:test";
import { describe, expect, it, vi } from "vitest";
import { befriend, Client, handOver, nightly, OCCUPANCY, reportNow, session, settings, summary, webp } from "./client";

/** A full table scan would eat the daily quota of the free plan as the number of users grows. */
describe("queries", () => {
  it("never scan a table", async () => {
    const statements = new Set<string>();
    const prepare = env.DB.prepare.bind(env.DB);
    vi.spyOn(Object.getPrototypeOf(env.DB), "prepare").mockImplementation(((sql: string) => {
      statements.add(sql);
      return prepare(sql);
    }) as never);

    const [ana, luis] = await Promise.all([Client.registered("Ana"), Client.registered("Luis")]);
    await befriend(ana, luis);
    await ana.send("PUT", "/v1/me", settings({ sharePhotos: true }));
    await ana.send("PUT", "/v1/me/summary", summary());
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", `/v1/sessions/${session().id}/photo`, webp());
    await luis.send("GET", "/v1/friends");
    await luis.send("POST", "/v1/rooms");
    await luis.send("GET", "/v1/feed");
    await luis.send("GET", `/v1/users/${ana.id}/sessions/${session().id}/ghost`);
    await luis.send("GET", `/v1/users/${ana.id}/sessions/${session().id}/photo`);
    await ana.send("DELETE", `/v1/sessions/${session().id}`);
    await ana.send("POST", OCCUPANCY, reportNow());
    await ana.send("GET", OCCUPANCY);
    await nightly();
    const root = crypto.getRandomValues(new Uint8Array(32));
    await (await Client.create(root)).joined();
    const current = await Client.hybrid(root);
    await current.joined("Ana", await handOver(root, current));
    await ana.send("DELETE", `/v1/friends/${luis.id}`);
    await ana.send("DELETE", "/v1/me");
    vi.restoreAllMocks();

    expect(statements.size).toBeGreaterThan(20);
    for (const sql of statements) {
      // The reports of one day, once a day and to empty the table.
      if (/ gym_reports/.test(sql) && !/INTO gym_reports/.test(sql)) continue;
      const numbered = [...sql.matchAll(/\?(\d)/g)].map((match) => Number(match[1]));
      const parameters = numbered.length ? Math.max(...numbered) : sql.split("?").length - 1;
      const { results } = await env.DB.prepare(`EXPLAIN QUERY PLAN ${sql}`)
        .bind(...Array(parameters).fill(1))
        .all<{ detail: string }>();
      const scans = results.map((row) => row.detail).filter((detail) => /^SCAN (?!CONSTANT ROW|\(subquery)/.test(detail));
      expect(scans, sql).toEqual([]);
    }
  });
});
