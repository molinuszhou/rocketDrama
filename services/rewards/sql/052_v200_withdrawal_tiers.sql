BEGIN;
-- v2.0.0 P0：提现档位从客户端倍数改为服务端显式配置。
-- 金额按市场钱包策略换算：US$50 / US$150 / US$300 的本地货币等值。
-- 迁移可重复执行；已存在的档位只更新金额与门槛，不删除历史申请。

CREATE TABLE IF NOT EXISTS withdrawal_tiers (
    id BIGSERIAL PRIMARY KEY,
    app_id TEXT NOT NULL DEFAULT 'rocketdrama',
    market_code TEXT NOT NULL REFERENCES market_wallet_policy(market_code) ON DELETE CASCADE,
    tier_id TEXT NOT NULL,
    amount_micros BIGINT NOT NULL CHECK (amount_micros > 0),
    sort_order INTEGER NOT NULL DEFAULT 0,
    min_account_age_hours INTEGER NOT NULL DEFAULT 72 CHECK (min_account_age_hours >= 0),
    min_watched_episodes INTEGER NOT NULL DEFAULT 30 CHECK (min_watched_episodes >= 0),
    min_rewarded_ads INTEGER NOT NULL DEFAULT 30 CHECK (min_rewarded_ads >= 0),
    min_checkin_days INTEGER NOT NULL DEFAULT 3 CHECK (min_checkin_days >= 0),
    require_payment_account BOOLEAN NOT NULL DEFAULT TRUE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (app_id, market_code, tier_id)
);
CREATE INDEX IF NOT EXISTS idx_withdrawal_tiers_market
    ON withdrawal_tiers (app_id, market_code, sort_order);

WITH tier_seed(tier_id, usd_micros, sort_order, min_age_hours, min_episodes, min_ads, min_checkins) AS (
    VALUES
        ('first',  50000000::BIGINT, 0,  72,  30,  30,  3),
        ('second', 150000000::BIGINT, 1, 168, 120,  90,  7),
        ('third',  300000000::BIGINT, 2, 336, 300, 200, 14)
)
INSERT INTO withdrawal_tiers (
    app_id, market_code, tier_id, amount_micros, sort_order,
    min_account_age_hours, min_watched_episodes, min_rewarded_ads, min_checkin_days,
    require_payment_account, enabled
)
SELECT
    'rocketdrama',
    m.market_code,
    s.tier_id,
    (s.usd_micros * m.currency_micros_per_10000_gems) / 1000000,
    s.sort_order,
    s.min_age_hours,
    s.min_episodes,
    s.min_ads,
    s.min_checkins,
    TRUE,
    TRUE
FROM tier_seed s
CROSS JOIN market_wallet_policy m
ON CONFLICT (app_id, market_code, tier_id) DO UPDATE SET
    amount_micros = EXCLUDED.amount_micros,
    sort_order = EXCLUDED.sort_order,
    min_account_age_hours = EXCLUDED.min_account_age_hours,
    min_watched_episodes = EXCLUDED.min_watched_episodes,
    min_rewarded_ads = EXCLUDED.min_rewarded_ads,
    min_checkin_days = EXCLUDED.min_checkin_days,
    require_payment_account = EXCLUDED.require_payment_account,
    enabled = EXCLUDED.enabled,
    updated_at = NOW();

ALTER TABLE withdrawal_requests
    ADD COLUMN IF NOT EXISTS tier_id TEXT,
    ADD COLUMN IF NOT EXISTS qualification_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS failure_reason TEXT,
    ADD COLUMN IF NOT EXISTS status_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
CREATE INDEX IF NOT EXISTS idx_withdrawal_requests_tier
    ON withdrawal_requests (user_id, tier_id, created_at DESC);

-- 欢迎奖励从 US$60 调整为 US$10；Starter Quest 另行发放 US$5。
UPDATE market_wallet_policy
SET welcome_bonus_gems = 100000,
    withdrawal_threshold_micros = COALESCE((
        SELECT t.amount_micros FROM withdrawal_tiers t
        WHERE t.app_id = 'rocketdrama' AND t.market_code = market_wallet_policy.market_code
          AND t.tier_id = 'first'
    ), withdrawal_threshold_micros),
    updated_at = NOW();

-- 尚未领取的旧欢迎奖励按新金额发放；已领取的历史记录不回写。
UPDATE welcome_rewards
SET gems = 100000
WHERE state = 'PENDING' AND gems <> 100000;

-- Starter Quest：注册后一次性任务，完成 3 集有效观看即可领取 US$5。
CREATE TABLE IF NOT EXISTS starter_quests (
    user_id TEXT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    required_episodes INTEGER NOT NULL DEFAULT 3 CHECK (required_episodes > 0),
    reward_gems BIGINT NOT NULL DEFAULT 50000 CHECK (reward_gems >= 0),
    state TEXT NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING', 'CLAIMED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    claimed_at TIMESTAMPTZ
);

INSERT INTO schema_migrations (version) VALUES ('052_v200_withdrawal_tiers')
ON CONFLICT (version) DO NOTHING;
COMMIT;
