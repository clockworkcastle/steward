-- Steward's table: each outside API's allowance as last known. Safe to run again (an app may also make it with its
-- own migrations, as Quartermaster does).
CREATE TABLE IF NOT EXISTS steward_allowance (
    api        TEXT PRIMARY KEY,
    call_limit INTEGER,           -- what a period gives, as the API last said (null: as declared)
    remaining  INTEGER,           -- left, as the API last said less what's been spent since (null: not said)
    resets_at  TEXT,              -- ISO-8601 UTC: when it starts again
    checked_at TEXT,              -- when the API last said
    spent      INTEGER NOT NULL DEFAULT 0   -- spent this period
);
