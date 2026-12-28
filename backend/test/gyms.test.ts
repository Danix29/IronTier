import { env } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { Client, errorOf, settings } from "./client";

const PATH = "/v1/gyms/basic_fit_hilados/occupancy";

interface Occupancy {
  gymId: string;
  hours: { day: number; hour: number; reports: number; percent: number }[];
}

describe("gym occupancy", () => {
  it("adds up reports and shows them only when they are enough to hide who sent them", async () => {
    const people = await Promise.all(["Ana", "Luis", "Eva"].map((name) => Client.registered(name)));
    await people[0]!.send("POST", PATH, { day: 1, hour: 19, percent: 95 });
    await people[1]!.send("POST", PATH, { day: 1, hour: 19, percent: 95 });
    expect((await people[0]!.get<Occupancy>(PATH)).hours).toEqual([]);

    expect((await people[2]!.send("POST", PATH, { day: 1, hour: 19, percent: 50 })).status).toBe(204);

    expect(await people[0]!.get<Occupancy>(PATH)).toEqual({
      gymId: "basic_fit_hilados",
      hours: [{ day: 1, hour: 19, reports: 3, percent: 80 }],
    });
  });

  it("stores nothing about who reports", async () => {
    const { results } = await env.DB.prepare("SELECT name FROM pragma_table_info('gym_occupancy')").all<{ name: string }>();
    expect(results.map((column) => column.name)).toEqual(["gym_id", "day", "hour", "reports", "total"]);
  });

  it("forgets the past little by little", async () => {
    await env.DB.prepare("INSERT INTO gym_occupancy VALUES ('basic_fit_hilados', 3, 8, 40, 600)").run();
    const ana = await Client.registered();
    await ana.send("POST", PATH, { day: 3, hour: 8, percent: 95 });
    const hour = (await ana.get<Occupancy>(PATH)).hours.find((item) => item.day === 3);
    expect(hour).toEqual({ day: 3, hour: 8, reports: 21, percent: 18 });
  });

  it("rejects unknown gyms, impossible values and invisible users", async () => {
    const ana = await Client.registered();
    expect(await errorOf(await ana.send("POST", "/v1/gyms/my_garage/occupancy", { day: 1, hour: 8, percent: 50 }))).toBe("invalid_request");
    for (const body of [{ day: 0, hour: 8, percent: 50 }, { day: 1, hour: 24, percent: 50 }, { day: 1, hour: 8, percent: 51 }]) {
      expect((await ana.send("POST", PATH, body)).status).toBe(400);
    }
    await ana.send("PUT", "/v1/me", settings({ invisible: true }));
    expect(await errorOf(await ana.send("POST", PATH, { day: 1, hour: 8, percent: 50 }))).toBe("invisible");
  });

  it("answers 304 when nothing has changed", async () => {
    const ana = await Client.registered();
    const etag = (await ana.send("GET", PATH)).headers.get("etag")!;
    expect((await ana.send("GET", PATH, undefined, { headers: { "if-none-match": etag } })).status).toBe(304);
  });
});
