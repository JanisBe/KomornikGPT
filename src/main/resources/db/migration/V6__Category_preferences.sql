CREATE TABLE category_settings
(
    user_id   BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    automatic BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE category_preferences
(
    user_id  BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name     VARCHAR(255) NOT NULL,
    category VARCHAR(100),
    forgotten_at TIMESTAMPTZ,
    PRIMARY KEY (user_id, name)
);

CREATE INDEX group_activity_category_source ON group_activity (expense_id, id DESC) WHERE kind IN ('CREATED', 'EDITED', 'UNDONE');
