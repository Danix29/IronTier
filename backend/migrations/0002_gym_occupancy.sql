-- How full a gym usually is, added up by whoever reports it. There is no trace of who: only counts per hour.
CREATE TABLE gym_occupancy (
  gym_id  TEXT NOT NULL,
  day     INTEGER NOT NULL, -- 1 is Monday
  hour    INTEGER NOT NULL,
  reports INTEGER NOT NULL,
  total   INTEGER NOT NULL, -- sum of the percentages reported
  PRIMARY KEY (gym_id, day, hour)
) WITHOUT ROWID;
