-- Every query filters by the first columns of a primary key or index, so lookups are O(log n).
-- Times are Unix milliseconds. Ids are 22 characters of base64url(SHA-256(public key)).

CREATE TABLE users (
  id               TEXT PRIMARY KEY,
  public_key       TEXT NOT NULL,
  friend_code      TEXT NOT NULL UNIQUE,
  name             TEXT NOT NULL,
  hide_body_weight INTEGER NOT NULL DEFAULT 1,
  hide_location    INTEGER NOT NULL DEFAULT 1,
  share_photos     INTEGER NOT NULL DEFAULT 0,
  invisible        INTEGER NOT NULL DEFAULT 0,
  created_at       INTEGER NOT NULL
) WITHOUT ROWID;

-- One row per direction. status: 'outgoing' (I asked), 'incoming' (they asked) or 'accepted'.
CREATE TABLE friendships (
  user_id    TEXT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  friend_id  TEXT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  status     TEXT NOT NULL CHECK (status IN ('outgoing', 'incoming', 'accepted')),
  created_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, friend_id)
) WITHOUT ROWID;

-- Deleting an account must find the rows that point to it from the other side.
CREATE INDEX friendships_by_friend ON friendships (friend_id);

-- Tiers, weekly volume and streak, always read together. body_weight_kg is null unless the user shares it.
CREATE TABLE tier_summaries (
  user_id        TEXT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
  global_score   REAL,
  muscle_scores  TEXT NOT NULL,
  weekly_sets    TEXT NOT NULL,
  week_start     TEXT NOT NULL,
  streak_weeks   INTEGER NOT NULL,
  streak_days    INTEGER NOT NULL,
  streak_target  INTEGER NOT NULL,
  body_weight_kg REAL,
  updated_at     INTEGER NOT NULL
) WITHOUT ROWID;

-- Relative strength, never kilos.
CREATE TABLE strength_records (
  user_id     TEXT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  exercise_id TEXT NOT NULL,
  score       REAL NOT NULL,
  achieved_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, exercise_id)
) WITHOUT ROWID;

-- Text feed. id is the start time given by the phone, so a repeated upload replaces itself.
CREATE TABLE sessions (
  user_id          TEXT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  id               INTEGER NOT NULL,
  title            TEXT NOT NULL,
  completed_at     INTEGER NOT NULL,
  duration_seconds INTEGER NOT NULL,
  sets             INTEGER NOT NULL,
  volume_kg        REAL NOT NULL,
  records          INTEGER NOT NULL,
  gym_verified     INTEGER NOT NULL,
  latitude         REAL,
  longitude        REAL,
  photo_expires_at INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, id)
) WITHOUT ROWID;

CREATE INDEX sessions_by_date ON sessions (user_id, completed_at DESC);

-- Set by set detail, apart from the feed so that listing it never reads these payloads.
CREATE TABLE ghosts (
  user_id    TEXT NOT NULL,
  session_id INTEGER NOT NULL,
  exercises  TEXT NOT NULL,
  PRIMARY KEY (user_id, session_id),
  FOREIGN KEY (user_id, session_id) REFERENCES sessions (user_id, id) ON DELETE CASCADE
) WITHOUT ROWID;
