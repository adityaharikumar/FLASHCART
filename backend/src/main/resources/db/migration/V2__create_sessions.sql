CREATE TABLE auth_sessions (
    id UUID PRIMARY KEY,

    user_id BIGINT NOT NULL
        REFERENCES users(id) ON DELETE CASCADE,

    refresh_hash VARCHAR(64) NOT NULL UNIQUE,

    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX sessions_user_id_idx
ON auth_sessions(user_id);

CREATE INDEX sessions_expires_at_idx
ON auth_sessions(expires_at);