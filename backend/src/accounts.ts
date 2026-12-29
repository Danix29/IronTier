import { Hono } from "hono";
import { type AppEnv, authenticate, limit, limitByIp, parse, parseJson, unauthorized, upgraded, type User, userIdOf, verifiedRegistration } from "./auth";
import { randomCode } from "./codes";
import { ApiError, notFound } from "./errors";
import { deletePhotos, hidePhotos } from "./photos";
import { friendRequest, settings, summary, userId } from "./schemas";
import { isHandOver } from "./signatures";

const MAX_FRIENDS = 50;
/** Apart from the friends, so requests nobody asked for do not take their place. */
const MAX_INCOMING = 50;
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

/** With the privacy, so a phone that restores the account keeps it instead of imposing its own. */
const accountOf = (user: User) => ({
  id: user.id,
  friendCode: user.friend_code,
  name: user.name,
  privacy: {
    hideBodyWeight: user.hide_body_weight === 1,
    hideLocation: user.hide_location === 1,
    sharePhotos: user.share_photos === 1,
    invisible: user.invisible === 1,
  },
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
    const { keyId, isHybrid, publicKey, name, previous } = await verifiedRegistration(c.req.raw, c.get("body"));
    const db = c.env.DB;
    const find = isHybrid
      ? db.prepare("SELECT u.* FROM hybrid_keys k JOIN users u ON u.id = k.user_id WHERE k.key_id = ?").bind(keyId)
      : db.prepare("SELECT * FROM users WHERE id = ?").bind(keyId);
    let existing = await find.first<User>();
    if (existing && !isHybrid && !existing.public_key) throw upgraded();
    if (!existing && previous) {
      if (!(await isHandOver(previous, publicKey))) throw unauthorized();
      await upgrade(db, { from: previous.publicKey, keyId, publicKey });
      existing = await find.first<User>();
    }
    if (existing) return c.json(accountOf(existing));
    if (name === undefined) throw unauthorized();

    // Two people may draw the same code; the unique index decides and the other tries again.
    for (let attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
      await db.batch([
        db
          .prepare("INSERT OR IGNORE INTO users (id, public_key, friend_code, name, created_at) VALUES (?, ?, ?, ?, ?)")
          .bind(keyId, isHybrid ? "" : publicKey, `IRON-${randomCode(4)}`, name, Date.now()),
        ...(isHybrid ? [addHybridKey(db, keyId, "", keyId, publicKey)] : []),
      ]);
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
    const results = await db.batch([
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
      ...(privacy.sharePhotos ? [] : [hidePhotos(db, user.id)]),
    ]);
    if (!privacy.sharePhotos) await deletePhotos(c.env, user.id, results.at(-1)!);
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
    const [hidden] = await c.env.DB.batch([hidePhotos(c.env.DB, id), c.env.DB.prepare("DELETE FROM users WHERE id = ?").bind(id)]);
    await deletePhotos(c.env, id, hidden!);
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
           -- The order of the requests sent must not hint at names that are still hidden.
           WHERE f.user_id = ? ORDER BY CASE f.status WHEN 'outgoing' THEN '' ELSE u.name END, u.id`,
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
    await limitByIp(c, c.env.LIMIT_SENSITIVE, "friend");
    const { code } = parseJson(friendRequest, c.get("body"));
    if (code === ownCode) throw new ApiError(400, "own_code");
    const db = c.env.DB;
    const friend = await db.prepare("SELECT id FROM users WHERE friend_code = ?").bind(code).first<{ id: string }>();
    if (!friend) throw new ApiError(404, "unknown_code");

    const known = async () => {
      const status = await statusOf(db, id, friend.id);
      if (status === "incoming" && (await accept(db, id, friend.id))) return "accepted";
      return status;
    };
    const status = await known();
    if (status) return c.json({ status });
    if (await request(db, id, friend.id)) return c.json({ status: "outgoing" }, 201);

    // Either they asked at the same time or one of the two has no room.
    const now = await known();
    if (now) return c.json({ status: now });
    const mine = await db
      .prepare("SELECT count(*) AS count FROM friendships WHERE user_id = ? AND status <> 'incoming'")
      .bind(id)
      .first<number>("count");
    throw new ApiError(409, mine! >= MAX_FRIENDS ? "too_many_friends" : "too_many_requests_pending");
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

/** Only if the account exists and still has the key it is expected to have. */
const addHybridKey = (db: D1Database, id: string, currentKey: string, keyId: string, publicKey: string): D1PreparedStatement =>
  db
    .prepare("INSERT OR IGNORE INTO hybrid_keys SELECT id, ?3, ?4, ?5 FROM users WHERE id = ?1 AND public_key = ?2")
    .bind(id, currentKey, keyId, publicKey, Date.now());

/** The account changes key at once and for good: the old one is erased, so it cannot be used again. */
async function upgrade(db: D1Database, { from, keyId, publicKey }: { from: string; keyId: string; publicKey: string }): Promise<void> {
  const id = await userIdOf(from);
  await db.batch([
    addHybridKey(db, id, from, keyId, publicKey),
    db.prepare("UPDATE users SET public_key = '' WHERE id = ?1 AND EXISTS (SELECT 1 FROM hybrid_keys WHERE user_id = ?1)").bind(id),
  ]);
}

const statusOf = (db: D1Database, me: string, friend: string): Promise<FriendRow["status"] | null> =>
  db.prepare("SELECT status FROM friendships WHERE user_id = ? AND friend_id = ?").bind(me, friend).first("status");

/** Checks the room and takes it in one statement, so requests that arrive at once cannot go over it. */
async function request(db: D1Database, me: string, friend: string): Promise<boolean> {
  const now = Date.now();
  const [own] = await db.batch([
    db
      .prepare(
        `INSERT OR IGNORE INTO friendships SELECT ?1, ?2, 'outgoing', ?3
         WHERE (SELECT count(*) FROM friendships WHERE user_id = ?1 AND status <> 'incoming') < ${MAX_FRIENDS}
           AND (SELECT count(*) FROM friendships WHERE user_id = ?2 AND status = 'incoming') < ${MAX_INCOMING}`,
      )
      .bind(me, friend, now),
    db
      .prepare(
        `INSERT OR IGNORE INTO friendships SELECT ?1, ?2, 'incoming', ?3
         WHERE EXISTS (SELECT 1 FROM friendships WHERE user_id = ?2 AND friend_id = ?1 AND status = 'outgoing')`,
      )
      .bind(friend, me, now),
  ]);
  return own!.meta.changes > 0;
}

/** Only who received the request can accept it. Returns whether there was one. */
async function accept(db: D1Database, me: string, friend: string): Promise<boolean> {
  const [own] = await db.batch([
    db
      .prepare(
        `UPDATE friendships SET status = 'accepted' WHERE user_id = ?1 AND friend_id = ?2 AND status = 'incoming'
         AND (SELECT count(*) FROM friendships WHERE user_id = ?1 AND status = 'accepted') < ${MAX_FRIENDS}
         AND (SELECT count(*) FROM friendships WHERE user_id = ?2 AND status = 'accepted') < ${MAX_FRIENDS}`,
      )
      .bind(me, friend),
    db
      .prepare(
        `UPDATE friendships SET status = 'accepted' WHERE user_id = ? AND friend_id = ?
         AND EXISTS (SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ? AND status = 'accepted')`,
      )
      .bind(friend, me, me, friend),
  ]);
  if (own!.meta.changes > 0) return true;
  if ((await statusOf(db, me, friend)) === "incoming") throw new ApiError(409, "too_many_friends");
  return false;
}
