import { Hono } from "hono";
import type { z } from "zod";
import { type AppEnv, limit, limitByIp, parse, parseJson } from "./auth";
import { toBase64url } from "./codes";
import { ApiError, invalid } from "./errors";
import { gymId, occupancy } from "./schemas";

/** Beyond this, old reports lose half their weight, so the curve follows the gym as it changes. */
const MAX_REPORTS = 40;
/** With fewer, a friend could guess who was there. */
const MIN_REPORTS = 3;

const TIME_ZONES = { basic_fit_hilados: "Europe/Madrid" } satisfies Record<z.infer<typeof gymId>, string>;
const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

export const gyms = new Hono<AppEnv>()
  .get("/gyms/:id/occupancy", async (c) => {
    const id = parse(gymId, c.req.param("id"));
    const { results } = await c.env.DB.prepare(
      `SELECT day, hour, reports, total / reports AS percent FROM gym_occupancy
       WHERE gym_id = ? AND reports >= ${MIN_REPORTS} ORDER BY day, hour`,
    )
      .bind(id)
      .all();
    return c.json({ gymId: id, hours: results });
  })

  // The signature proves that a real account sends it, but which one is not stored.
  .post("/gyms/:id/occupancy", async (c) => {
    const user = c.get("user");
    await limit(c.env.LIMIT_SENSITIVE, `gym:${user.id}`);
    await limitByIp(c, c.env.LIMIT_SENSITIVE, "gym");
    if (user.invisible) throw new ApiError(403, "invisible");
    const id = parse(gymId, c.req.param("id"));
    const { day, hour, percent } = parseJson(occupancy, c.get("body"));
    if (!isAroundNow(TIME_ZONES[id], day, hour)) throw invalid();
    const salt = await c.env.DB.prepare("SELECT value FROM daily_salt WHERE id = 1").first<string>("value");
    const token = toBase64url(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${salt}|${user.id}|${id}`)));
    // One a day from each person. Another one is not an error: it just does not count.
    await c.env.DB.prepare("INSERT OR IGNORE INTO gym_reports VALUES (?, ?, ?, ?, ?)").bind(token, id, day, hour, percent).run();
    return c.body(null, 204);
  });

/** With an hour to spare on each side, for who reports when leaving. */
function isAroundNow(timeZone: string, day: number, hour: number): boolean {
  const format = new Intl.DateTimeFormat("en-GB", { timeZone, weekday: "short", hour: "2-digit", hourCycle: "h23" });
  return [-1, 0, 1].some((offset) => {
    const parts = format.formatToParts(Date.now() + offset * 3_600_000);
    const of = (type: string) => parts.find((part) => part.type === type)?.value;
    return of("weekday") === DAYS[day - 1] && Number(of("hour")) === hour;
  });
}

/** Adds the reports of the day to the curve and forgets who they told apart. */
export const addUpReports = (db: D1Database): D1PreparedStatement[] => [
  db.prepare(
    `INSERT INTO gym_occupancy (gym_id, day, hour, reports, total)
     SELECT gym_id, day, hour, count(*), sum(percent) FROM gym_reports WHERE true GROUP BY gym_id, day, hour
     ON CONFLICT DO UPDATE SET
       reports = CASE WHEN reports >= ${MAX_REPORTS} THEN reports / 2 ELSE reports END + excluded.reports,
       total = CASE WHEN reports >= ${MAX_REPORTS} THEN total / 2 ELSE total END + excluded.total`,
  ),
  db.prepare("DELETE FROM gym_reports"),
  db.prepare("UPDATE daily_salt SET value = lower(hex(randomblob(16))) WHERE id = 1"),
];
