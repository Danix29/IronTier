import { Hono } from "hono";
import { type AppEnv, limit, parse, parseJson } from "./auth";
import { ApiError } from "./errors";
import { gymId, occupancy } from "./schemas";

/** Beyond this, old reports lose half their weight, so the curve follows the gym as it changes. */
const MAX_REPORTS = 40;
/** With fewer, a friend could guess who was there. */
const MIN_REPORTS = 3;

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
    if (user.invisible) throw new ApiError(403, "invisible");
    const id = parse(gymId, c.req.param("id"));
    const { day, hour, percent } = parseJson(occupancy, c.get("body"));
    await limit(c.env.LIMIT_SENSITIVE, `gym:${user.id}`);
    await c.env.DB.prepare(
      `INSERT INTO gym_occupancy (gym_id, day, hour, reports, total) VALUES (?, ?, ?, 1, ?)
       ON CONFLICT DO UPDATE SET
         reports = CASE WHEN reports >= ${MAX_REPORTS} THEN reports / 2 ELSE reports END + 1,
         total = CASE WHEN reports >= ${MAX_REPORTS} THEN total / 2 ELSE total END + excluded.total`,
    )
      .bind(id, day, hour, percent)
      .run();
    return c.body(null, 204);
  });
