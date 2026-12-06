-- Steward's tables. Safe to run again (an app may also make them with its own migrations, as Quartermaster does).

-- Each outside API's allowance as last known.
CREATE TABLE IF NOT EXISTS steward_allowance (
    api        TEXT PRIMARY KEY,
    call_limit INTEGER,           -- what a period gives, as the API last said (null: as declared)
    remaining  INTEGER,           -- left, as the API last said less what's been spent since (null: not said)
    resets_at  TEXT,              -- ISO-8601 UTC: when it starts again
    checked_at TEXT,              -- when the API last said
    spent      INTEGER NOT NULL DEFAULT 0   -- spent this period
);

-- What each run of an action really cost, under the app's settings: its likely cost is the average of the last 10.
CREATE TABLE IF NOT EXISTS steward_run (
    api      TEXT NOT NULL,
    action   TEXT NOT NULL,
    settings TEXT NOT NULL,       -- the app's settings it ran under, as the app names them ('' : none)
    cost     INTEGER NOT NULL,    -- what the run spent
    ran_at   TEXT NOT NULL        -- ISO-8601 UTC
);

CREATE INDEX IF NOT EXISTS steward_run_by_action ON steward_run (api, action, settings, ran_at);

-- Each person's spend on a pooled allowance this period (0.5: Steward.as). who: the app's id for them, never personal data.
CREATE TABLE IF NOT EXISTS steward_share (
    api       TEXT NOT NULL,
    who       TEXT NOT NULL,
    spent     INTEGER NOT NULL DEFAULT 0,
    resets_at TEXT,               -- ISO-8601 UTC: when this person's share starts again
    PRIMARY KEY (api, who)
);
