-- The relay's file store: every blob (an outfit's manifest, or one of its meshes or pictures) once, by hash.
CREATE TABLE IF NOT EXISTS blobs (
  hash TEXT PRIMARY KEY,
  data BLOB NOT NULL,
  size INTEGER NOT NULL,
  used INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS blobs_used ON blobs (used);
