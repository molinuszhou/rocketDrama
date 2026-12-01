BEGIN;
-- v2.0.1: free wheel. No stake, debit, paid ticket or ad authorization.
-- Existing users need no backfill: tickets derive from today's checkins/watch counters.
ALTER TABLE reward_policy
    ADD COLUMN IF NOT EXISTS lucky_wheel_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS lucky_wheel_spins (
    user_id TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    reference_id UUID NOT NULL,
    business_date DATE NOT NULL,
    spin_number SMALLINT NOT NULL CHECK (spin_number BETWEEN 1 AND 5),
    prize_index SMALLINT NOT NULL CHECK (prize_index BETWEEN 0 AND 5),
    base_reward_gems BIGINT NOT NULL CHECK (base_reward_gems BETWEEN 0 AND 1000),
    gems_added BIGINT NOT NULL CHECK (gems_added >= 0 AND gems_added <= base_reward_gems),
    cash_added_micros BIGINT NOT NULL CHECK (cash_added_micros >= 0),
    currency_code TEXT NOT NULL,
    result_payload JSONB NOT NULL CHECK (jsonb_typeof(result_payload) = 'object'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- A UUID belongs to this user for all days, so retries after midnight stay duplicates.
    PRIMARY KEY (user_id, reference_id),
    -- Secondary defense against exceeding the per-user daily cap, in addition to FOR UPDATE.
    UNIQUE (user_id, business_date, spin_number)
);
-- The user/day prefix of the UNIQUE index also serves the daily COUNT query.

INSERT INTO schema_migrations (version) VALUES ('053_v201_lucky_wheel')
ON CONFLICT (version) DO NOTHING;
COMMIT;
