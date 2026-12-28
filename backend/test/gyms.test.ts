import { env } from "cloudflare:test";
import { beforeEach, describe, expect, it } from "vitest";
import { Client, errorOf, nightly, OCCUPANCY, reportNow, settings } from "./client";

interface Occupancy {
  gymId: string;
  hours: { day: number; hour: number; reports: number; percent: number }[];
}

beforeEach(async () => {
  await env.DB.batch([env.DB.prepare("DELETE FROM gym_occupancy"), env.DB.prepare("DELETE FROM gym_reports")]);
});

describe("gym occupancy", () => {
  it("adds up the reports of the day at night, and shows them only when they are enough to hide who sent them", async () => {
    const people = await Promise.all(["Ana", "Luis", "Eva"].map((name) => Client.registered(name)));
    const { day, hour } = reportNow();
    for (const [index, percent] of [95, 95].entries()) await people[index]!.send("POST", OCCUPANCY, { day, hour, percent });
    await nightly();
    expect((await people[0]!.get<Occupancy>(OCCUPANCY)).hours).toEqual([]);

    expect((await people[2]!.send("POST", OCCUPANCY, { day, hour, percent: 50 })).status).toBe(204);
    // Not at once: whoever kept asking would see someone enter the gym.
    expect((await people[0]!.get<Occupancy>(OCCUPANCY)).hours).toEqual([]);
    await nightly();

    expect(await people[0]!.get<Occupancy>(OCCUPANCY)).toEqual({
      gymId: "basic_fit_hilados",
      hours: [{ day, hour, reports: 3, percent: 80 }],
    });
  });

  it("counts one report a day from each person", async () => {
    const ana = await Client.registered();
    for (const later of [0, 0, 1, -1]) expect((await ana.send("POST", OCCUPANCY, reportNow(95, later))).status).toBe(204);

    const pending = "SELECT count(*) AS reports FROM gym_reports";
    expect(await env.DB.prepare(pending).first("reports")).toBe(1);
    await nightly();
    expect(await env.DB.prepare(pending).first("reports")).toBe(0);
    expect(await env.DB.prepare("SELECT sum(reports) AS reports FROM gym_occupancy").first("reports")).toBe(1);
    await ana.send("POST", OCCUPANCY, reportNow());
    expect(await env.DB.prepare(pending).first("reports")).toBe(1);
  });

  it("stores nothing about who reports, and forgets each night how it told them apart", async () => {
    const columns = async (table: string) =>
      (await env.DB.prepare(`SELECT name FROM pragma_table_info('${table}')`).all<{ name: string }>()).results.map((column) => column.name);
    expect(await columns("gym_occupancy")).toEqual(["gym_id", "day", "hour", "reports", "total"]);
    expect(await columns("gym_reports")).toEqual(["token", "gym_id", "day", "hour", "percent"]);

    const salt = () => env.DB.prepare("SELECT value FROM daily_salt").first<string>("value");
    const before = await salt();
    await nightly();
    expect(before).toMatch(/^[0-9a-f]{32}$/);
    expect(await salt()).not.toBe(before);
  });

  it("forgets the past little by little", async () => {
    const { day, hour } = reportNow();
    await env.DB.prepare("INSERT INTO gym_occupancy VALUES ('basic_fit_hilados', ?, ?, 40, 600)").bind(day, hour).run();
    const ana = await Client.registered();
    await ana.send("POST", OCCUPANCY, { day, hour, percent: 95 });
    await nightly();
    expect((await ana.get<Occupancy>(OCCUPANCY)).hours).toEqual([{ day, hour, reports: 21, percent: 18 }]);
  });

  it("rejects unknown gyms, impossible values, other hours and invisible users", async () => {
    const ana = await Client.registered();
    const now = reportNow();
    expect(await errorOf(await ana.send("POST", "/v1/gyms/my_garage/occupancy", now))).toBe("invalid_request");
    for (const body of [{ ...now, day: 0 }, { ...now, hour: 24 }, { ...now, percent: 51 }, reportNow(50, 3), reportNow(50, -3), { ...now, day: (now.day % 7) + 1 }]) {
      expect((await ana.send("POST", OCCUPANCY, body)).status).toBe(400);
    }
    await ana.send("PUT", "/v1/me", settings({ invisible: true }));
    expect(await errorOf(await ana.send("POST", OCCUPANCY, now))).toBe("invisible");
  });

  it("does not take more reports from who changes account", async () => {
    const accounts = await Promise.all([Client.registered(), Client.registered()]);
    const statuses: number[] = [];
    for (let i = 0; i < 14; i++) {
      accounts[i % 2]!.ip = accounts[0]!.ip;
      statuses.push((await accounts[i % 2]!.send("POST", OCCUPANCY, reportNow())).status);
    }
    expect([statuses[0], statuses.at(-1)]).toEqual([204, 429]);
  });

  it("answers 304 when nothing has changed", async () => {
    const ana = await Client.registered();
    const etag = (await ana.send("GET", OCCUPANCY)).headers.get("etag")!;
    expect((await ana.send("GET", OCCUPANCY, undefined, { headers: { "if-none-match": etag } })).status).toBe(304);
  });
});
