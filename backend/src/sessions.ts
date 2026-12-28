import { Hono } from "hono";
import { type AppEnv, limit, limitByIp, parse, parseJson } from "./auth";
import { ApiError, notFound } from "./errors";
import { isCleanWebp, PHOTO_TTL_SECONDS, photoKey } from "./photos";
import { session, sessionId, userId } from "./schemas";

const FEED_PAGE = 30;
const MAX_SESSIONS = 60;
const MAX_ACTIVE_PHOTOS = 10;

interface SessionRow {
  user_id: string;
  id: number;
  name: string;
  title: string;
  completed_at: number;
  duration_seconds: number;
  sets: number;
  volume_kg: number;
  records: number;
  gym_verified: number;
  latitude: number | null;
  longitude: number | null;
  photo_expires_at: number;
  share_photos: number;
}

const feedItemOf = (row: SessionRow, now: number) => ({
  userId: row.user_id,
  name: row.name,
  id: row.id,
  title: row.title,
  completedAt: row.completed_at,
  durationSeconds: row.duration_seconds,
  sets: row.sets,
  volumeKg: row.volume_kg,
  records: row.records,
  gymVerified: row.gym_verified === 1,
  location: row.latitude === null || row.longitude === null ? null : { latitude: row.latitude, longitude: row.longitude },
  hasPhoto: row.share_photos === 1 && row.photo_expires_at > now,
});

/** Reading someone's session takes being them or their friend, and that they are not invisible. */
const CAN_READ = `(u.id = ?2 OR (u.invisible = 0 AND EXISTS (
  SELECT 1 FROM friendships f WHERE f.user_id = ?2 AND f.friend_id = u.id AND f.status = 'accepted')))`;

export const sessions = new Hono<AppEnv>()
  .post("/sessions", async (c) => {
    const user = c.get("user");
    if (user.invisible) throw new ApiError(403, "invisible");
    const data = parseJson(session, c.get("body"));
    // A phone with its clock ahead must not lose the session, nor keep it first in the feed.
    const completedAt = Math.min(data.completedAt, Date.now());
    const location = user.hide_location ? null : data.location;
    const db = c.env.DB;
    await db.batch([
      // Upsert instead of replace, so uploading the text again keeps the photo.
      db
        .prepare(
          `INSERT INTO sessions (user_id, id, title, completed_at, duration_seconds, sets, volume_kg, records, gym_verified, latitude, longitude)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
           ON CONFLICT DO UPDATE SET title = excluded.title, completed_at = excluded.completed_at,
             duration_seconds = excluded.duration_seconds, sets = excluded.sets, volume_kg = excluded.volume_kg,
             records = excluded.records, gym_verified = excluded.gym_verified,
             latitude = excluded.latitude, longitude = excluded.longitude`,
        )
        .bind(
          user.id,
          data.id,
          data.title,
          completedAt,
          data.durationSeconds,
          data.sets,
          data.volumeKg,
          data.records,
          +data.gymVerified,
          location?.latitude ?? null,
          location?.longitude ?? null,
        ),
      db.prepare("INSERT OR REPLACE INTO ghosts VALUES (?, ?, ?)").bind(user.id, data.id, JSON.stringify(data.exercises)),
      db
        .prepare(
          `DELETE FROM sessions WHERE user_id = ?1 AND id IN (
             SELECT id FROM sessions WHERE user_id = ?1 ORDER BY completed_at DESC LIMIT -1 OFFSET ${MAX_SESSIONS})`,
        )
        .bind(user.id),
    ]);
    return c.body(null, 204);
  })

  .delete("/sessions/:id", async (c) => {
    const owner = c.get("user").id;
    const id = parse(sessionId, c.req.param("id"));
    await Promise.all([
      c.env.DB.prepare("DELETE FROM sessions WHERE user_id = ? AND id = ?").bind(owner, id).run(),
      c.env.EPHEMERAL_PHOTOS.delete(photoKey(owner, id)),
    ]);
    return c.body(null, 204);
  })

  .get("/feed", async (c) => {
    const before = parse(sessionId.optional(), c.req.query("before")) ?? Number.MAX_SAFE_INTEGER;
    const { results } = await c.env.DB.prepare(
      `SELECT s.*, u.name, u.share_photos FROM sessions s JOIN users u ON u.id = s.user_id
       WHERE s.user_id IN (SELECT ?1 UNION ALL SELECT friend_id FROM friendships WHERE user_id = ?1 AND status = 'accepted')
         AND s.completed_at < ?2 AND (u.invisible = 0 OR u.id = ?1)
       ORDER BY s.completed_at DESC LIMIT ${FEED_PAGE}`,
    )
      .bind(c.get("user").id, before)
      .all<SessionRow>();
    const now = Date.now();
    return c.json({ sessions: results.map((row) => feedItemOf(row, now)) });
  })

  .get("/users/:owner/sessions/:id/ghost", async (c) => {
    const row = await c.env.DB.prepare(
      `SELECT s.title, s.completed_at, g.exercises
       FROM users u JOIN sessions s ON s.user_id = u.id JOIN ghosts g ON g.user_id = s.user_id AND g.session_id = s.id
       WHERE u.id = ?1 AND s.id = ?3 AND ${CAN_READ}`,
    )
      .bind(parse(userId, c.req.param("owner")), c.get("user").id, parse(sessionId, c.req.param("id")))
      .first<{ title: string; completed_at: number; exercises: string }>();
    if (!row) throw notFound();
    return c.json({ title: row.title, completedAt: row.completed_at, exercises: JSON.parse(row.exercises) });
  })

  .put("/sessions/:id/photo", async (c) => {
    const user = c.get("user");
    await limit(c.env.LIMIT_SENSITIVE, `photo:${user.id}`);
    // The free plan writes a thousand files a day among everyone.
    await limitByIp(c, c.env.LIMIT_SENSITIVE, "photo");
    if (user.invisible) throw new ApiError(403, "invisible");
    if (!user.share_photos) throw new ApiError(403, "photos_disabled");
    const id = parse(sessionId, c.req.param("id"));
    const bytes = c.get("body");
    if (!isCleanWebp(bytes)) throw new ApiError(400, "invalid_photo");

    const db = c.env.DB;
    const now = Date.now();
    // Takes its place before storing it and in one statement, so photos that arrive at once cannot go over the limit.
    const reserved = await db
      .prepare(
        `UPDATE sessions SET photo_expires_at = ?3 WHERE user_id = ?1 AND id = ?2 AND photo_expires_at <= ?4
         AND EXISTS (SELECT 1 FROM users WHERE id = ?1 AND share_photos = 1)
         AND (SELECT count(*) FROM sessions WHERE user_id = ?1 AND photo_expires_at > ?4) < ${MAX_ACTIVE_PHOTOS}`,
      )
      .bind(user.id, id, now + PHOTO_TTL_SECONDS * 1_000, now)
      .run();
    if (!reserved.meta.changes) {
      const expiresAt = await db
        .prepare("SELECT photo_expires_at FROM sessions WHERE user_id = ? AND id = ?")
        .bind(user.id, id)
        .first<number>("photo_expires_at");
      if (expiresAt === null) throw notFound();
      // A session has one photo: this is the same one again, because its answer was lost.
      if (expiresAt > now) return c.body(null, 204);
      throw new ApiError(409, "too_many_photos");
    }
    try {
      await c.env.EPHEMERAL_PHOTOS.put(photoKey(user.id, id), bytes, { expirationTtl: PHOTO_TTL_SECONDS });
    } catch (error) {
      await db.prepare("UPDATE sessions SET photo_expires_at = 0 WHERE user_id = ? AND id = ?").bind(user.id, id).run();
      throw error;
    }
    return c.body(null, 204);
  })

  .get("/users/:owner/sessions/:id/photo", async (c) => {
    const owner = parse(userId, c.req.param("owner"));
    const id = parse(sessionId, c.req.param("id"));
    const row = await c.env.DB.prepare(
      `SELECT s.id FROM users u JOIN sessions s ON s.user_id = u.id
       WHERE u.id = ?1 AND s.id = ?3 AND s.photo_expires_at > ?4 AND u.share_photos = 1 AND ${CAN_READ}`,
    )
      .bind(owner, c.get("user").id, id, Date.now())
      .first();
    const photo = row && (await c.env.EPHEMERAL_PHOTOS.get(photoKey(owner, id), "arrayBuffer"));
    if (!photo) throw notFound();
    return c.body(photo, 200, { "content-type": "image/webp" });
  });
