-- By time, so the nightly cleaning finds the old ones without a scan, also those of who never comes back. It does not
-- say who signed. What it held would be refused for being old within two minutes.
DROP TABLE used_signatures;
CREATE TABLE used_signatures (
  time      INTEGER NOT NULL,
  signature TEXT NOT NULL,
  PRIMARY KEY (time, signature)
) WITHOUT ROWID;

-- Reports wait here until the night, so nobody can watch the count change when someone enters the gym.
-- The token only tells apart who has already reported: it stops meaning anything when the salt changes, every night.
CREATE TABLE gym_reports (
  token   TEXT PRIMARY KEY,
  gym_id  TEXT NOT NULL,
  day     INTEGER NOT NULL,
  hour    INTEGER NOT NULL,
  percent INTEGER NOT NULL
) WITHOUT ROWID;

CREATE TABLE daily_salt (
  id    INTEGER PRIMARY KEY CHECK (id = 1),
  value TEXT NOT NULL
);
INSERT INTO daily_salt VALUES (1, lower(hex(randomblob(16))));
