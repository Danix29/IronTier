-- Second key of an account: Ed25519 and ML-DSA-44 (FIPS 204) together, 32 + 1,312 bytes in base64url.
-- Whoever has a row here has '' in users.public_key: the key of the first version is gone, so nothing can go back to it.
-- A table of its own, because the previous Worker still runs for some seconds after a migration.
CREATE TABLE hybrid_keys (
  user_id    TEXT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
  key_id     TEXT NOT NULL UNIQUE, -- 22 characters of base64url(SHA-256(public key)), to find it when registering again.
  public_key TEXT NOT NULL CHECK (length(public_key) = 1792),
  created_at INTEGER NOT NULL
);
