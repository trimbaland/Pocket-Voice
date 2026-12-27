CREATE TABLE IF NOT EXISTS notes (user_id TEXT NOT NULL, id TEXT NOT NULL, updated INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(user_id,id));
CREATE INDEX IF NOT EXISTS notes_by_user_updated ON notes(user_id,updated DESC,id DESC);
