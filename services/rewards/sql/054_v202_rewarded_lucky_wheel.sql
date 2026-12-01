BEGIN;
-- v2.0.2: earned tickets are retained, but every NEW spin needs a completed rewarded ad.
-- This readiness marker keeps new code disabled on databases with only migration 053.
ALTER TABLE reward_policy
    ADD COLUMN IF NOT EXISTS lucky_wheel_rewarded_ad_required BOOLEAN NOT NULL DEFAULT TRUE;

-- Nullable only for immutable receipts issued before this migration; no fake ad backfill.
ALTER TABLE lucky_wheel_spins ADD COLUMN IF NOT EXISTS ad_event_id TEXT;
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'lucky_wheel_spins'::regclass
          AND conname = 'lucky_wheel_spins_ad_event_id_key'
    ) THEN
        ALTER TABLE lucky_wheel_spins ADD CONSTRAINT lucky_wheel_spins_ad_event_id_key
            UNIQUE (ad_event_id);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'lucky_wheel_spins'::regclass
          AND conname = 'lucky_wheel_spins_ad_event_id_fkey'
    ) THEN
        ALTER TABLE lucky_wheel_spins ADD CONSTRAINT lucky_wheel_spins_ad_event_id_fkey
            FOREIGN KEY (ad_event_id) REFERENCES rewarded_ad_events(ad_event_id);
    END IF;
END $$;

-- Preserve every historical rewarded placement while adding the wheel authorization.
ALTER TABLE rewarded_ad_events DROP CONSTRAINT IF EXISTS rewarded_ad_events_placement_id_check;
ALTER TABLE rewarded_ad_events
    ADD CONSTRAINT rewarded_ad_events_placement_id_check
    CHECK (placement_id IN (
        'rv_episode_pass', 'rv_claim_reward', 'rv_double_reward', 'rv_episode_reward_double',
        'rv_chest_task', 'rv_signin_double', 'rv_release_boost',
        'rv_random_chest_open', 'rv_episode_reward_boost',
        'rv_welcome_bonus', 'rv_checkin_complete', 'rv_episode_rewards_claim',
        'rv_crown_upgrade', 'rv_episode_task_claim', 'rv_lucky_wheel_spin'
    ));

INSERT INTO schema_migrations (version) VALUES ('054_v202_rewarded_lucky_wheel')
ON CONFLICT (version) DO NOTHING;
COMMIT;
