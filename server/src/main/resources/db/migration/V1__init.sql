CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(64) PRIMARY KEY,
    firebase_uid VARCHAR(128) NOT NULL UNIQUE,
    display_name VARCHAR(32) NOT NULL,
    avatar_id INT NOT NULL DEFAULT 1,
    country CHAR(2) NOT NULL DEFAULT 'US',
    friend_code VARCHAR(32) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    shadow_banned BOOLEAN NOT NULL DEFAULT FALSE,
    banned BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS daily_challenges (
    date_utc DATE PRIMARY KEY,
    seed BIGINT NOT NULL,
    difficulty_tag VARCHAR(32) NOT NULL,
    generator_version INT NOT NULL,
    par_moves INT NOT NULL,
    par_time_ms BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS daily_scores (
    date_utc DATE NOT NULL REFERENCES daily_challenges(date_utc) ON DELETE CASCADE,
    user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    score INT NOT NULL,
    mistakes INT NOT NULL,
    moves INT NOT NULL,
    stars INT NOT NULL,
    time_ms BIGINT NOT NULL,
    replay_hash CHAR(64) NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (date_utc, user_id)
);

CREATE INDEX IF NOT EXISTS idx_daily_scores_rank
    ON daily_scores (date_utc, score DESC, submitted_at ASC);

CREATE TABLE IF NOT EXISTS all_time (
    user_id VARCHAR(64) PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    total_stars INT NOT NULL DEFAULT 0,
    levels_completed INT NOT NULL DEFAULT 0,
    max_level INT NOT NULL DEFAULT 1,
    current_streak INT NOT NULL DEFAULT 0,
    best_streak INT NOT NULL DEFAULT 0,
    last_daily_date DATE NULL,
    coins INT NOT NULL DEFAULT 0,
    hints INT NOT NULL DEFAULT 3,
    undos INT NOT NULL DEFAULT 3,
    lives INT NOT NULL DEFAULT 3,
    streak_freezes INT NOT NULL DEFAULT 0,
    unlocked_themes TEXT NOT NULL DEFAULT 'default',
    remove_ads BOOLEAN NOT NULL DEFAULT FALSE,
    starter_pack_owned BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_all_time_rank
    ON all_time (total_stars DESC, updated_at ASC);

CREATE TABLE IF NOT EXISTS campaign_progress (
    user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    level_index INT NOT NULL CHECK (level_index >= 1),
    best_stars INT NOT NULL CHECK (best_stars BETWEEN 0 AND 3),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, level_index)
);

CREATE TABLE IF NOT EXISTS inventory_deltas (
    user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    delta_id VARCHAR(128) NOT NULL,
    item_type VARCHAR(32) NOT NULL,
    amount INT NOT NULL,
    reason VARCHAR(64) NOT NULL,
    created_at_ms BIGINT NOT NULL,
    applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, delta_id)
);

CREATE TABLE IF NOT EXISTS friends (
    user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    friend_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, friend_id),
    CHECK (user_id <> friend_id)
);

CREATE INDEX IF NOT EXISTS idx_friends_friend_id
    ON friends (friend_id);

CREATE TABLE IF NOT EXISTS purchases (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    product_id VARCHAR(64) NOT NULL,
    purchase_token VARCHAR(256) NOT NULL UNIQUE,
    state VARCHAR(24) NOT NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_purchases_user_product
    ON purchases (user_id, product_id);

CREATE TABLE IF NOT EXISTS abuse_reports (
    id VARCHAR(64) PRIMARY KEY,
    reporter_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reason VARCHAR(256) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (reporter_id, target_user_id)
);

CREATE INDEX IF NOT EXISTS idx_abuse_reports_target
    ON abuse_reports (target_user_id);
