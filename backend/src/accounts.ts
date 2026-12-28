import { Hono } from "hono";
import { type AppEnv, authenticate, limit, parse, parseJson, type User, verifiedRegistration } from "./auth";
import { randomCode } from "./codes";
import { ApiError, notFound } from "./errors";
import { deletePhotos } from "./photos";
import { friendRequest, settings, summary, userId } from "./schemas";

const MAX_FRIENDS = 50;
const CODE_ATTEMPTS = 5;

interface FriendRow {
  id: string;
  name: string;
  friend_code: string;
  status: "accepted" | "incoming" | "outgoing";
  invisible: number;
  global_score: number | null;
  muscle_scores: string | null;
  weekly_sets: string;
  week_start: string;
  streak_weeks: number;
  streak_days: number;
  streak_target: number;
  body_weight_kg: number | null;
  updated_at: number;
}

interface RecordRow {
  user_id: string;
  exercise_id: string;
  score: number;
  achieved_at: number;
}

const accountOf = (user: Pick<User, "id" | "friend_code" | "name">) => ({
  id: user.id,
  friendCode: user.friend_code,
  name: user.name,
});

function friendOf(row: FriendRow, records: RecordRow[]) {
  const isVisible = row.muscle_scores !== null && !row.invisible;
  return {
    id: row.id,
    name: row.name,
    friendCode: row.friend_code,
    summary: isVisible
      ? {
          globalScore: row.global_score,
          muscleScores: JSON.parse(row.muscle_scores!),
          weeklySets: JSON.parse(row.weekly_sets),
          weekStart: row.week_start,
          streak: { weeks: row.streak_weeks, days: row.streak_days, target: row.streak_target },
          bodyWeightKg: row.body_weight_kg,
          records: records
            .filter((record) => record.user_id === row.id)
            .map((record) => ({ exerciseId: record.exercise_id, score: record.score, achievedAt: record.achieved_at })),
          updatedAt: row.updated_at,
        }
      : null,
  };
}

export const accounts = new Hono<AppEnv>()
  .post("/users", async (c) => {
    await limit(c.env.LIMIT_SENSITIVE, `register:${c.req.header("cf-connecting-ip") ?? "unknown"}`);
    const { id, publicKey, name } = await verifiedRegistration(c.req.raw, c.get("body"));
    const find = c.env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(id);
    const existing = await find.first<User>();
    if (existing) return c.json(accountOf(existing));

    // Two people may draw the same code; the unique index decides and the other tries again.
    for (let attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
      await c.env.DB.prepare("INSERT OR IGNORE INTO users (id, public_key, friend_code, name, created_at) VALUES (?, ?, ?, ?, ?)")
        .bind(id, publicKey, `IRON-${randomCode(4)}`, name, Date.now())
        .run();
      const created = await find.first<User>();
      if (created) return c.json(accountOf(created), 201);
    }
    throw new ApiError(503, "unavailable");
  })

  .use(authenticate)

  .put("/me", async (c) => {
    const user = c.get("user");
    const { name, privacy } = parseJson(settings, c.get("body"));
    const db = c.env.DB;
    await db.batch([
      db
        .prepare("UPDATE users SET name = ?, hide_body_weight = ?, hide_location = ?, share_photos = ?, invisible = ? WHERE id = ?")
        .bind(name, +privacy.hideBodyWeight, +privacy.hideLocation, +privacy.sharePhotos, +privacy.invisible, user.id),
      // Hiding something also erases what was already there.
      ...(privacy.hideBodyWeight
        ? [db.prepare("UPDATE tier_summaries SET body_weight_kg = NULL WHERE user_id = ? AND body_weight_kg IS NOT NULL").bind(user.id)]
        : []),
      ...(privacy.hideLocation
        ? [db.prepare("UPDATE sessions SET latitude = NULL, longitude = NULL WHERE user_id = ? AND latitude IS NOT NULL").bind(user.id)]
        : []),
    ]);
    if (user.share_photos && !privacy.sharePhotos) await deletePhotos(c.env, user.id);
    return c.body(null, 204);
  })

  .put("/me/summary", async (c) => {
    const user = c.get("user");
    if (user.invisible) throw new ApiError(403, "invisible");
    const data = parseJson(summary, c.get("body"));
    const { streak } = data;
    const db = c.env.DB;
    await db.batch([
      db
        .prepare("INSERT OR REPLACE INTO tier_summaries VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
        .bind(
          user.id,
          data.globalScore,
          JSON.stringify(data.muscleScores),
          JSON.stringify(data.weeklySets),
          data.weekStart,
          streak.weeks,
          streak.days,
          streak.target,
          user.hide_body_weight ? null : data.bodyWeightKg,
          Date.now(),
        ),
      db.prepare("DELETE FROM strength_records WHERE user_id = ?").bind(user.id),
      ...data.records.map((record) =>
        db.prepare("INSERT INTO strength_records VALUES (?, ?, ?, ?)").bind(user.id, record.exerciseId, record.score, record.achievedAt),
      ),
    ]);
    return c.body(null, 204);
  })

  .delete("/me", async (c) => {
    const { id } = c.get("user");
    await deletePhotos(c.env, id);
    await c.env.DB.prepare("DELETE FROM users WHERE id = ?").bind(id).run();
    return c.body(null, 204);
  })

  .get("/friends", async (c) => {
    const { id } = c.get("user");
    const db = c.env.DB;
    const [people, records] = await db.batch([
      db
        .prepare(
          `SELECT u.id, u.name, u.friend_code, u.invisible, f.status, t.*
           FROM friendships f JOIN users u ON u.id = f.friend_id LEFT JOIN tier_summaries t ON t.user_id = f.friend_id
           WHERE f.user_id = ? ORDER BY u.name, u.id`,
        )
        .bind(id),
      db
        .prepare(
          `SELECT r.* FROM friendships f JOIN strength_records r ON r.user_id = f.friend_id
           WHERE f.user_id = ? AND f.status = 'accepted'`,
        )
        .bind(id),
    ]);
    const rows = people!.results as unknown as FriendRow[];
    const requests = (status: FriendRow["status"]) => rows.filter((row) => row.status === status);
    return c.json({
      friends: requests("accepted").map((row) => friendOf(row, records!.results as unknown as RecordRow[])),
      incoming: requests("incoming").map((row) => ({ id: row.id, name: row.name, friendCode: row.friend_code })),
      // Whoever receives a request has not agreed to show their name yet.
      outgoing: requests("outgoing").map((row) => ({ id: row.id, name: null, friendCode: row.friend_code })),
    });
  })

  .post("/friends", async (c) => {
    const { id, friend_code: ownCode } = c.get("user");
    await limit(c.env.LIMIT_SENSITIVE, `friend:${id}`);
    const { code } = parseJson(friendRequest, c.get("body"));
    if (code === ownCode) throw new ApiError(400, "own_code");
    const db = c.env.DB;
    const friend = await db.prepare("SELECT id FROM users WHERE friend_code = ?").bind(code).first<{ id: string }>();
    if (!friend) throw new ApiError(404, "unknown_code");

    const status = await db
      .prepare("SELECT status FROM friendships WHERE user_id = ? AND friend_id = ?")
      .bind(id, friend.id)
      .first<string>("status");
    if (status === "accepted" || status === "outgoing") return c.json({ status });
    if (status === "incoming") {
      await accept(db, id, friend.id);
      return c.json({ status: "accepted" });
    }

    const count = await db.prepare("SELECT count(*) AS count FROM friendships WHERE user_id = ?").bind(id).first<number>("count");
    if (count! >= MAX_FRIENDS) throw new ApiError(409, "too_many_friends");
    const insert = db.prepare("INSERT OR IGNORE INTO friendships VALUES (?, ?, ?, ?)");
    const now = Date.now();
    await db.batch([insert.bind(id, friend.id, "outgoing", now), insert.bind(friend.id, id, "incoming", now)]);
    return c.json({ status: "outgoing" }, 201);
  })

  .post("/friends/:id/accept", async (c) => {
    if (!(await accept(c.env.DB, c.get("user").id, parse(userId, c.req.param("id"))))) throw notFound();
    return c.body(null, 204);
  })

  .delete("/friends/:id", async (c) => {
    const [me, friend] = [c.get("user").id, parse(userId, c.req.param("id"))];
    const remove = c.env.DB.prepare("DELETE FROM friendships WHERE user_id = ? AND friend_id = ?");
    await c.env.DB.batch([remove.bind(me, friend), remove.bind(friend, me)]);
    return c.body(null, 204);
  });

/** Only who received the request can accept it. Returns whether there was one. */
async function accept(db: D1Database, me: string, friend: string): Promise<boolean> {
  const [own] = await db.batch([
    db.prepare("UPDATE friendships SET status = 'accepted' WHERE user_id = ? AND friend_id = ? AND status = 'incoming'").bind(me, friend),
    db
      .prepare(
        `UPDATE friendships SET status = 'accepted' WHERE user_id = ? AND friend_id = ?
         AND EXISTS (SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ? AND status = 'accepted')`,
      )
      .bind(friend, me, me, friend),
  ]);
  return own!.meta.changes > 0;
}
