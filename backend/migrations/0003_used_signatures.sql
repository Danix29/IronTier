-- Signatures of requests that change something, for as long as they would still be accepted, so a copy does nothing.
-- The old ones of each user go with their next request: the primary key finds them without a scan.
CREATE TABLE used_signatures (
  user_id   TEXT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  time      INTEGER NOT NULL,
  signature TEXT NOT NULL,
  PRIMARY KEY (user_id, time, signature)
) WITHOUT ROWID;
