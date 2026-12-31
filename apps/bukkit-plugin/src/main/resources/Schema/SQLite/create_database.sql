CREATE TABLE IF NOT EXISTS "playerinfo" (
    uuid                            TEXT    PRIMARY KEY,
    is_sidebar_enabled              INTEGER NOT NULL,
    is_player_list_enabled          INTEGER NOT NULL,
    is_welcome_title_enabled        INTEGER NOT NULL,
    is_welcome_actionbar_enabled    INTEGER NOT NULL,
    is_background_actionbar_enabled INTEGER NOT NULL DEFAULT 1,
    is_boss_bar_enabled             INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS welcome_history (
    uuid TEXT NOT NULL, context TEXT NOT NULL, strategy TEXT NOT NULL,
    previous_id TEXT, sequence_after_id TEXT, visited TEXT NOT NULL,
    draws INTEGER NOT NULL, PRIMARY KEY (uuid, context)
);
