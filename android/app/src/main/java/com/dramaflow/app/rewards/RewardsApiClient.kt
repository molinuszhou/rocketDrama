package com.dramaflow.app.rewards

import android.os.Handler
import android.os.Looper
import com.dramaflow.app.BuildConfig
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 独立 PostgreSQL 积分服务客户端。
 *
 * Android 仅展示快照与上报完成的广告/观看行为；宝石、现金钱包、释放、欢迎奖励与皇冠权益
 * 均以服务端账本为唯一事实来源。为支持离线错误提示，所有未识别的新增字段都会采用保守默认值。
 */
class RewardsApiClient(
    private val baseUrlProvider: () -> String,
    private val sessionTokenProvider: () -> String? = { null },
    private val onSessionTokenReceived: (String) -> Unit = {},
    private val onNetworkRetryScheduled: (path: String, statusCode: Int?) -> Unit = { _, _ -> },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    /** Normalized attribution plus an in-memory raw conversion payload for encrypted server audit. */
    data class AttributionPayload(
        val appsFlyerUid: String?,
        val afStatus: String,
        val mediaSource: String?,
        val campaign: String?,
        val channel: String?,
        val rawConversionPayload: Map<String, Any?>? = null,
    )

    /**
     * AppsFlyer can resolve conversion data before the first Rewards bootstrap returns its
     * server-signed session. Keep the latest normalized record in memory until that token
     * exists; AttributionExperienceStore still persists the record for a later cold start.
     */
    private data class PendingAttributionSync(
        val userId: String,
        val attribution: AttributionPayload,
        val onFailure: (String) -> Unit,
    )

    private val attributionSyncLock = Any()
    private val retryHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var inMemorySessionToken: String? = null

    private val pendingAttributionSyncs = mutableMapOf<RewardsSessionCoordinator.Key, PendingAttributionSync>()
    private val pendingAttributionListeners = mutableMapOf<RewardsSessionCoordinator.Key, (String) -> Unit>()

    data class EpisodeReward(
        val episodeId: String,
        val rewardCoins: Int,
        val rewardCash: String = "0.00",
        val status: String,
        val boosted: Boolean = false,
    )

    data class RewardTask(
        val id: String,
        val title: String,
        val description: String,
        val progress: Int,
        val target: Int,
        val rewardCoins: Int,
        val rewardCash: String = "0.00",
        val rewardCashMin: String = "0.00",
        val rewardCashMax: String = "0.00",
        val randomRedpacket: Boolean = false,
        val adDoubleEnabled: Boolean = false,
        val status: String,
        val cycleNumber: Int = 0,
    )

    data class WalletRelease(
        val releasedToday: Boolean,
        val dailyRelease: String,
        val boostUsed: Int,
        val boostCap: Int,
        val boostAmount: String,
        val estimatedDaysRemaining: Int,
        val pendingDays: Int,
        val expectedTomorrowTransfer: String = "0.00",
        val expectedBoostTransfer: String = "0.00",
        val expectedTomorrowTransferUsdReference: String = "0.00",
        val expectedBoostTransferUsdReference: String = "0.00",
        val boostAvailable: Boolean = false,
        val boostPercent: Float = 0.2f,
        val chargeCooldownSeconds: Int = 30,
        val chargeCooldownRemainingSeconds: Int = 0,
    )

    data class Currency(
        val marketCode: String = "DEFAULT",
        val code: String = "USD",
        val symbol: String = "$",
        val fractionDigits: Int = 2,
    )

    data class Wallet(
        val coins: Long,
        val cashWallet: String,
        val lockedBalance: String,
        val availableBalance: String,
        val cashWalletUsdReference: String = "0.00",
        val availableBalanceUsdReference: String = "0.00",
        val currency: Currency = Currency(),
        val totalGemsEarned: Long,
        val rewardProgressUnits: Long = 0L,
        val cashMode: Boolean = false,
        val exchangeRateGems: Long,
        /** Current server-issued conversion value for the exchange rate, used in reward explanations. */
        val exchangeValuePer10000Gems: String = "0.00",
        val exchangeValuePer10000GemsUsdReference: String = "0.00",
        val minimumExchangeGems: Long = 10_000L,
        val watchedEpisodes: Int,
        val signedInToday: Boolean,
        val checkinStreak: Int,
        val release: WalletRelease,
    )

    data class Ring(
        val enabled: Boolean = false,
        val progress: Int = 0,
        val target: Int = 1,
        val claimable: Boolean = false,
        val rewardCoins: Int = 0,
        val claimPromptThresholdCoins: Int = 50_000,
        val rewardCash: String = "0.00",
        val rewardCashUsdReference: String = "0.00",
        val label: String = "攒币",
    )

    data class WelcomeReward(
        val available: Boolean,
        val claimed: Boolean,
        val gems: Long,
        val cash: String = "0.00",
        val cashUsdReference: String = "0.00",
    )

    data class ReviewReward(
        val available: Boolean = false,
        val claimed: Boolean = false,
        val gems: Long = 0L,
        val cash: String = "0.00",
    )

    data class CrownMetric(val current: Int, val target: Int)

    data class CrownProgress(
        val code: String,
        val title: String,
        val levelRank: Int,
        val earned: Boolean,
        val gems: Long,
        val entitlement: String,
        val windowHours: Int,
        val rounds: CrownMetric,
        val signins: CrownMetric,
        val rewardedAds: CrownMetric,
        val progress: Float,
        val episodeRewardMultiplier: Float = 1f,
        val episodeRewardGems: Long = 0L,
        val episodeRewardCash: String = "0.00",
        val cash: String = "0.00",
        val watchedRounds: CrownMetric = CrownMetric(0, 0),
        val adEquivalentRounds: Int = 0,
        val adsPerEpisode: Int = 2,
        val rewardedAdsToday: Int = 0,
        val rewardedAdsDailyLimit: Int = 0,
        val episodeProgressPoints: Int = 2,
        val rewardedAdProgressPoints: Int = 1,
        val chargeCooldownSeconds: Int = 30,
        val chargeCooldownRemainingSeconds: Int = 0,
    )

    data class UnlockRule(
        val freeEpisodesDefault: Int,
        val dailyRewardedUnlockLimit: Int,
        val title: String,
        val description: String,
        val episodesPerRewardedUnlock: Int = 1,
        val episodeRewardBoostEnabled: Boolean = true,
        val nextEpisodeInterstitialEnabled: Boolean = false,
        val nextEpisodeRewardedEnabled: Boolean = true,
        val extraEpisodeUnlockEnabled: Boolean = false,
        val validWatchSeconds: Int,
    )

    data class Chest(
        val claimable: Boolean,
        val claimed: Boolean,
        val requiresCheckin: Boolean,
        val rewardCoins: Int,
        val availableCount: Int = 0,
        val dailyAvailableCount: Int = 0,
        val watchAvailableCount: Int = 0,
        val minCoins: Int = 0,
        val maxCoins: Int = 0,
        val minCash: String = "0.00",
        val maxCash: String = "0.00",
        val episodesPerChest: Int = 3,
        val episodesToNextChest: Int = 0,
    )

    data class InterstitialPolicy(
        val cooldownSeconds: Int,
        val hourlyLimit: Int,
        val globalHourlyLimit: Int = 0,
        val nextEpisodeEnabled: Boolean = false,
        val nextEpisodeHourlyLimit: Int = 0,
        val pauseAdEnabled: Boolean = false,
        val pauseAdMinPlaySeconds: Int = 90,
        val pauseAdCooldownSeconds: Int = 300,
        val pauseAdHourlyLimit: Int = 0,
        val rewardClaimEnabled: Boolean = false,
        val midEpisodeEnabled: Boolean = false,
        val midEpisodeTriggerSeconds: Int = 45,
        val midEpisodeRepeatSeconds: Int = 360,
        val midEpisodeHourlyLimit: Int = 0,
        val seekEnabled: Boolean = false,
        val seekHourlyLimit: Int = 0,
        val speedEnabled: Boolean = false,
        val speedHourlyLimit: Int = 0,
        val actionRewardThresholdGems: Int = 3000,
        val episodeInterstitialLimit: Int = 1,
        val dramaSwitchEnabled: Boolean = true,
        val dramaSwitchEveryCount: Int = 3,
        val dramaSwitchHourlyLimit: Int = 6,
        val rewardedFallbackEnabled: Boolean = true,
        val rewardedSkipThreshold: Int = 0,
        val rewardedSkipCount: Int = 0,
        val lastRvAt: String?,
        val lastInterstitialAt: String?,
    )

    data class GemDamping(
        val totalGemsEarned: Long = 0L,
        val cap: Long = 0L,
        val tier1Threshold: Long = 0L,
        val tier2Threshold: Long = 0L,
        val tier3Threshold: Long = 0L,
        val tier4Threshold: Long = 0L,
        val tier5Threshold: Long = 0L,
        val tier1Multiplier: Float = 1f,
        val tier2Multiplier: Float = 1f,
        val tier3Multiplier: Float = 1f,
        val tier4Multiplier: Float = 1f,
        val tier5Multiplier: Float = 1f,
        val tier6Multiplier: Float = 1f,
    )

    data class Withdrawal(
        val enabled: Boolean,
        val eligible: Boolean,
        val reason: String,
        val threshold: String,
        val thresholdUsdReference: String = "0.00",
        val accountLinked: Boolean = false,
        val accountProvider: String = "",
        val tiers: List<WithdrawalTier> = emptyList(),
        val qualification: List<WithdrawalQualificationItem> = emptyList(),
        val activeRequest: WithdrawalRequestState? = null,
        val history: List<WithdrawalRequestState> = emptyList(),
    )

    /** One server-issued cash-out tier; the client never derives amounts from a multiplier. */
    data class WithdrawalTier(
        val tierId: String,
        val amount: String,
        val amountUsdReference: String = "0.00",
        val sortOrder: Int = 0,
        val eligible: Boolean = false,
        val status: String = "LOCKED",
        val reachedBalance: Boolean = false,
        val qualificationMet: Boolean = false,
        val missing: List<WithdrawalQualificationItem> = emptyList(),
        val qualification: List<WithdrawalQualificationItem> = emptyList(),
    )

    data class WithdrawalQualificationItem(
        val key: String,
        val label: String,
        val current: Int = 0,
        val target: Int = 0,
        val unit: String = "",
        val met: Boolean = false,
        val remaining: Int = 0,
        val remainingMoney: String = "",
    )

    data class WithdrawalTimelineStep(
        val key: String,
        val label: String,
        val state: String = "PENDING",
    )

    data class WithdrawalRequestState(
        val requestId: String,
        val tierId: String = "",
        val amount: String = "0.00",
        val status: String = "",
        val failureReason: String = "",
        val createdAt: String = "",
        val timeline: List<WithdrawalTimelineStep> = emptyList(),
    )

    data class StarterQuest(
        val available: Boolean = false,
        val state: String = "MISSING",
        val requiredEpisodes: Int = 3,
        val progressEpisodes: Int = 0,
        val rewardGems: Long = 0L,
        val rewardCash: String = "0.00",
        val claimable: Boolean = false,
    )

    data class LuckyWheelPrize(
        val index: Int,
        val rewardGems: Long,
        val rewardCash: String,
        val probabilityBps: Int,
    )

    /** Missing/invalid server configuration fails closed; the client never invents rewards. */
    data class LuckyWheel(
        val enabled: Boolean = false,
        val spinsAvailable: Int = 0,
        val spinsUsed: Int = 0,
        val dailyLimit: Int = 0,
        val episodesPerSpin: Int = 3,
        val episodesToNextSpin: Int = 0,
        val requiresCheckin: Boolean = false,
        val requiresRewardedAd: Boolean = true,
        val prizes: List<LuckyWheelPrize> = emptyList(),
    )

    data class LuckyWheelResult(
        val prizeIndex: Int,
        val cashAdded: String,
        val gemsAdded: Long,
        val duplicate: Boolean,
        val snapshot: Snapshot,
    )

    data class WithdrawalAccount(val provider: String, val accountIdentifier: String, val linked: Boolean)

    data class Achievement(val code: String, val gems: Long, val entitlement: String, val cash: String = "0.00")
    data class LedgerEntry(val type: String, val gemsDelta: Long, val cashWalletDelta: String, val availableBalanceDelta: String, val createdAt: String)

    data class Snapshot(
        val businessDate: String,
        val wallet: Wallet,
        val tasks: List<RewardTask>,
        val pendingEpisodeRewards: List<EpisodeReward>,
        val preboostedEpisodeIds: Set<String> = emptySet(),
        val tenRoundSize: Int,
        val episodesToNextTenRound: Int,
        val nextTenRoundPreviewCoins: Int,
        val episodesPerRandomChest: Int = 3,
        val episodesToNextRandomChest: Int = 0,
        val ring: Ring,
        val welcome: WelcomeReward,
        val review: ReviewReward = ReviewReward(),
        val unlock: UnlockRule,
        val unlockedEpisodeTargets: Set<String> = emptySet(),
        val checkinSignedToday: Boolean,
        val checkinStreak: Int,
        val checkinTodayIndex: Int,
        val checkinNextRewardCoins: Int,
        val checkinRewardTiers: List<Int>,
        val checkinAdDoubleEnabled: Boolean,
        val walletEligibilityCopy: String,
        val chest: Chest,
        val interstitial: InterstitialPolicy,
        val gemDamping: GemDamping = GemDamping(),
        val withdrawal: Withdrawal,
        val achievements: List<Achievement>,
        val crownProgress: List<CrownProgress>,
        val rvCountToday: Int,
        val rvDailyLimit: Int,
        val lifecycleDay: Int,
        val geoTier: String,
        val ledger: List<LedgerEntry> = emptyList(),
        val starterQuest: StarterQuest = StarterQuest(),
        val luckyWheel: LuckyWheel = LuckyWheel(),
    ) {
        val rewardsEnabled: Boolean get() = true
        val ruleVersion: String get() = "postgresql-v8"
    }

    data class WatchReward(
        val snapshot: Snapshot,
        val episodeRewardCoins: Int,
        val tenRoundRewardCoins: Int,
        val randomChestsCreated: Int = 0,
    )

    data class RewardAction(
        val idempotent: Boolean,
        val action: String,
        val gemsAdded: Long,
        val snapshot: Snapshot,
        val cashAdded: String = "0.00",
        val cashAddedUsdReference: String = "0.00",
        val adEventId: String? = null,
        val releasedMicros: Long = 0L,
        val unlockEpisodeCount: Int = 1,
    )

    val isConfigured: Boolean
        get() = normalisedBaseUrl()?.let { it.startsWith("http://") || it.startsWith("https://") } == true

    fun bootstrap(
        userId: String,
        region: String,
        attribution: AttributionPayload? = null,
        onSuccess: (Snapshot) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val key = sessionKey(userId)
        key?.let { RewardsSessionCoordinator.cacheRegion(it, region) }
        requestBootstrap(userId, region, attribution, { data ->
            data.optString("session_token").takeIf { it.isNotBlank() }?.let { sessionToken ->
                acceptSessionToken(key, sessionToken)
            }
            onSuccess(parseSnapshot(data))
        }, onFailure)
    }

    /** Best-effort out-of-band sync immediately after AppsFlyer resolves install attribution. */
    fun syncAttribution(userId: String, attribution: AttributionPayload, onFailure: (String) -> Unit = {}) {
        val pending = PendingAttributionSync(userId, attribution, onFailure)
        queuePendingAttribution(pending, useCurrentSession = true)
    }

    /**
     * Gets a current signed session without blocking the caller. Queue owners such as telemetry
     * and ad-operations delivery can use this before a protected retry when they have no response
     * yet; a cached process-wide token is returned without issuing another bootstrap.
     */
    fun ensureSession(
        userId: String,
        region: String? = null,
        onReady: (String) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val key = sessionKey(userId)
        if (key == null) {
            onFailure("独立积分服务尚未配置")
            return
        }
        RewardsSessionCoordinator.cacheRegion(key, region)
        currentSessionToken(key)?.let(onReady) ?: recoverSessionForKey(key, currentSessionToken(), onReady, onFailure)
    }

    /**
     * Recovers after a protected request reports an expired/invalid session. The failed token is
     * compared with the shared latest token so a delayed old 401 cannot replace a newer session.
     */
    fun recoverSession(
        userId: String,
        region: String? = null,
        failedToken: String? = currentSessionToken(),
        onReady: (String) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val key = sessionKey(userId)
        if (key == null) {
            onFailure("独立积分服务尚未配置")
            return
        }
        RewardsSessionCoordinator.cacheRegion(key, region)
        recoverSessionForKey(key, failedToken, onReady, onFailure)
    }

    fun saveWithdrawalAccount(userId: String, provider: String, accountIdentifier: String, onSuccess: (WithdrawalAccount) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/withdrawals/account",
        JSONObject().put("user_id", userId).put("provider", provider).put("account_identifier", accountIdentifier),
        { data -> onSuccess(WithdrawalAccount(data.optString("provider"), data.optString("account_identifier"), data.optBoolean("linked"))) },
        onFailure,
    )

    fun requestWithdrawal(userId: String, threshold: String, tierId: String? = null, onSuccess: (JSONObject) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/withdrawals/request",
        JSONObject().put("user_id", userId).put("threshold", threshold)
            .put("client_request_id", "withdrawal-${UUID.randomUUID()}")
            .apply { if (!tierId.isNullOrBlank()) put("tier_id", tierId) }, onSuccess, onFailure,
    )

    fun claimStarterQuest(userId: String, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/starter-quest/claim",
        JSONObject().put("user_id", userId),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(
                data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"),
                parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"),
                result.optString("cash_added_usd_reference", "0.00"),
            ))
        }, onFailure,
    )

    fun spinLuckyWheel(
        userId: String,
        referenceId: String,
        adEventId: String,
        onSuccess: (LuckyWheelResult) -> Unit,
        onFailure: (String) -> Unit,
    ) = post(
        "/v2/lucky-wheel/spin",
        JSONObject().put("user_id", userId).put("reference_id", referenceId).put("ad_event_id", adEventId),
        { data ->
            val result = data.getJSONObject("result")
            onSuccess(LuckyWheelResult(
                prizeIndex = result.getInt("prize_index"),
                cashAdded = result.optString("cash_added", "0.00"),
                gemsAdded = result.optLong("gems_added"),
                duplicate = result.optBoolean("duplicate", data.optBoolean("idempotent")),
                snapshot = parseSnapshot(data.getJSONObject("snapshot")),
            ))
        }, onFailure,
    )

    fun recordWatchEvent(
        userId: String,
        dramaId: String,
        episodeId: String,
        validWatchSeconds: Int,
        onSuccess: (WatchReward) -> Unit,
        onFailure: (String) -> Unit,
    ) = post(
        "/v2/watch-events",
        JSONObject().put("user_id", userId).put("event_id", "watch-${UUID.randomUUID()}")
            .put("drama_id", dramaId).put("episode_id", episodeId).put("watched_seconds", validWatchSeconds),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            val episodeReward = result.optJSONObject("episode_reward")
            val tenRound = result.optJSONObject("ten_round_claim")
            onSuccess(WatchReward(
                snapshot = parseSnapshot(data.getJSONObject("snapshot")),
                episodeRewardCoins = episodeReward?.optLong("gems")?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
                tenRoundRewardCoins = tenRound?.optLong("gems")?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
                randomChestsCreated = result.optJSONArray("random_chests_created")?.optJSONObject(0)?.optInt("created_count", 0) ?: 0,
            ))
        }, onFailure,
    )

    fun claimEpisodeTask(userId: String, milestoneEpisodeCount: Int, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/episode-tasks/claim",
        JSONObject().put("user_id", userId).put("milestone_episode_count", milestoneEpisodeCount).put("reference_id", "episode-task-${UUID.randomUUID()}"),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(
                data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"),
                parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"), result.optString("cash_added_usd_reference", "0.00"),
            ))
        }, onFailure,
    )

    fun recordRewardedSkipped(userId: String, context: String, onSuccess: (Snapshot) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/ads/rewarded/skipped", JSONObject().put("user_id", userId).put("context", context),
        { data -> onSuccess(parseSnapshot(data.getJSONObject("snapshot"))) }, onFailure,
        retryable = false,
    )

    fun claimEpisodeReward(userId: String, episodeId: String, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/episode-rewards/claim",
        JSONObject().put("user_id", userId).put("episode_id", episodeId).put("reference_id", "episode-claim-${UUID.randomUUID()}"),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"), parseSnapshot(data.getJSONObject("snapshot"))))
        }, onFailure,
    )

    fun claimAllEpisodeRewards(userId: String, adEventId: String, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/episode-rewards/claim-all",
        JSONObject().put("user_id", userId).put("reference_id", "episode-claim-all-${UUID.randomUUID()}").put("ad_event_id", adEventId),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"), parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"), result.optString("cash_added_usd_reference", "0.00"), adEventId))
        }, onFailure,
    )

    fun claimTenRoundReward(userId: String, cycleNumber: Int, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/ten-round-rewards/claim",
        JSONObject().put("user_id", userId).put("cycle_number", cycleNumber).put("reference_id", "ten-round-claim-${UUID.randomUUID()}"),
        { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"), parseSnapshot(data.getJSONObject("snapshot"))))
        }, onFailure,
    )

    fun completeRewarded(
        userId: String,
        placementId: String,
        targetId: String? = null,
        episodeIndex: Int? = null,
        proof: String,
        adEventId: String = "topon-${UUID.randomUUID()}",
        onSuccess: (RewardAction) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val payload = JSONObject().put("user_id", userId).put("ad_event_id", adEventId)
            .put("placement_id", placementId).put("proof", proof).put("timestamp_ms", System.currentTimeMillis())
        if (!targetId.isNullOrBlank()) payload.put("target_id", targetId)
        if (episodeIndex != null) payload.put("episode_index", episodeIndex)
        post("/v2/ads/rewarded/complete", payload, { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(
                data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"),
                parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"),
                result.optString("cash_added_usd_reference", "0.00"), adEventId, result.optLong("released_micros"),
                result.optInt("unlock_episode_count", 1).coerceAtLeast(1),
            ))
        }, onFailure)
    }

    fun settleRewardedFallback(
        userId: String,
        interstitialEventId: String,
        originalPlacementId: String,
        targetId: String? = null,
        episodeIndex: Int? = null,
        onSuccess: (RewardAction) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val payload = JSONObject()
            .put("user_id", userId)
            .put("interstitial_event_id", interstitialEventId)
            .put("original_placement_id", originalPlacementId)
        if (!targetId.isNullOrBlank()) payload.put("target_id", targetId)
        if (episodeIndex != null) payload.put("episode_index", episodeIndex)
        post("/v2/ads/rewarded/fallback-settlement", payload, { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            val rewardedAuthorizationId = result.optString("ad_event_id").ifBlank { interstitialEventId }
            onSuccess(RewardAction(
                data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"),
                parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"),
                result.optString("cash_added_usd_reference", "0.00"), rewardedAuthorizationId,
                result.optLong("released_micros"), result.optInt("unlock_episode_count", 1).coerceAtLeast(1),
            ))
        }, onFailure)
    }

    /** Organic A surface: settle only after the configured incentive interstitial was shown. */
    fun settleInterstitialIncentive(
        userId: String,
        interstitialEventId: String,
        originalPlacementId: String,
        targetId: String? = null,
        episodeIndex: Int? = null,
        onSuccess: (RewardAction) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val payload = JSONObject()
            .put("user_id", userId)
            .put("interstitial_event_id", interstitialEventId)
            .put("original_placement_id", originalPlacementId)
        if (!targetId.isNullOrBlank()) payload.put("target_id", targetId)
        if (episodeIndex != null) payload.put("episode_index", episodeIndex)
        post("/v2/ads/interstitial/incentive-settlement", payload, { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            val authorizationId = result.optString("ad_event_id").ifBlank { interstitialEventId }
            onSuccess(RewardAction(
                data.optBoolean("idempotent"), result.optString("action"), result.optLong("gems_added"),
                parseSnapshot(data.getJSONObject("snapshot")), result.optString("cash_added", "0.00"),
                result.optString("cash_added_usd_reference", "0.00"), authorizationId,
                result.optLong("released_micros"), result.optInt("unlock_episode_count", 1).coerceAtLeast(1),
            ))
        }, onFailure)
    }

    /** Non-financial, server-capped entitlement after rewarded and fallback inventory are unavailable. */
    fun allowEpisodeUnlockAfterAdUnavailable(
        userId: String,
        episodeId: String,
        episodeIndex: Int,
        onSuccess: (Snapshot) -> Unit,
        onFailure: (String) -> Unit,
    ) = post(
        "/v2/episodes/ad-unavailable-unlock",
        JSONObject().put("user_id", userId).put("episode_id", episodeId).put("episode_index", episodeIndex),
        { data -> onSuccess(parseSnapshot(data.getJSONObject("snapshot"))) },
        onFailure,
    )

    fun checkin(userId: String, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/checkins", JSONObject().put("user_id", userId), { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(data.optBoolean("idempotent"), "SIGN_IN", result.optLong("gems_added"), parseSnapshot(data.getJSONObject("snapshot"))))
        }, onFailure,
    )

    fun claimWelcomeBonus(userId: String, onSuccess: (RewardAction) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/welcome/claim", JSONObject().put("user_id", userId), { data ->
            val result = data.optJSONObject("result") ?: JSONObject()
            onSuccess(RewardAction(data.optBoolean("idempotent"), result.optString("action", "WELCOME_BONUS"), result.optLong("gems_added"), parseSnapshot(data.getJSONObject("snapshot"))))
        }, onFailure,
    )

    fun exchangeGems(userId: String, gems: Long, onSuccess: (Snapshot) -> Unit, onFailure: (String) -> Unit) = post(
        "/v2/wallet/exchange",
        JSONObject().put("user_id", userId).put("gems", gems).put("reference_id", "exchange-${UUID.randomUUID()}"),
        { data -> onSuccess(parseSnapshot(data.getJSONObject("snapshot"))) }, onFailure,
    )

    fun recordInterstitial(userId: String, placementId: String, episodeId: String? = null, onSuccess: (Snapshot) -> Unit, onFailure: (String) -> Unit, eventId: String = "int-${UUID.randomUUID()}") = post(
        "/v2/interstitials/shown",
        JSONObject().put("user_id", userId).put("event_id", eventId).put("placement_id", placementId).also { payload ->
            if (!episodeId.isNullOrBlank()) payload.put("episode_id", episodeId)
        },
        { data -> onSuccess(parseSnapshot(data.getJSONObject("snapshot"))) }, onFailure,
    )

    private fun sessionKey(userId: String): RewardsSessionCoordinator.Key? {
        val baseUrl = normalisedBaseUrl() ?: return null
        val normalizedUserId = userId.trim().takeIf { it.isNotBlank() } ?: return null
        return RewardsSessionCoordinator.Key(baseUrl, normalizedUserId)
    }

    private fun currentSessionToken(key: RewardsSessionCoordinator.Key? = null): String? {
        key?.let { RewardsSessionCoordinator.tokenFor(it) }?.let { return it }
        return inMemorySessionToken
            ?.takeIf { it.isNotBlank() }
            ?: sessionTokenProvider()?.takeIf { it.isNotBlank() }
    }

    private fun acceptSessionToken(key: RewardsSessionCoordinator.Key?, sessionToken: String) {
        // Persist before publishing so other clients and queues never observe an unpersisted token.
        inMemorySessionToken = sessionToken
        onSessionTokenReceived(sessionToken)
        key?.let { RewardsSessionCoordinator.publishToken(it, sessionToken) }
    }

    private fun requestBootstrap(
        userId: String,
        region: String?,
        attribution: AttributionPayload?,
        onSuccess: (JSONObject) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val body = JSONObject().put("user_id", userId).also { payload ->
            region?.trim()?.takeIf { it.isNotBlank() }?.let { payload.put("region", it) }
            attribution?.let { payload.put("attribution", it.toJson()) }
        }
        // Bootstrap is intentionally bare: it must renew an expired or rotated token.
        post(
            path = "/v2/bootstrap",
            body = body,
            onSuccess = onSuccess,
            onFailure = onFailure,
            includeSession = false,
            allowSessionRecovery = false,
        )
    }

    private fun recoverSessionForKey(
        key: RewardsSessionCoordinator.Key,
        failedToken: String?,
        onReady: (String) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        RewardsSessionCoordinator.recover(
            key = key,
            failedToken = failedToken,
            startBootstrap = {
                requestBootstrap(
                    userId = key.userId,
                    region = RewardsSessionCoordinator.cachedRegion(key),
                    attribution = null,
                    onSuccess = { data ->
                        val sessionToken = data.optString("session_token").takeIf { it.isNotBlank() }
                        if (sessionToken == null) {
                            RewardsSessionCoordinator.failRecovery(key, "会话续签未返回令牌")
                        } else {
                            acceptSessionToken(key, sessionToken)
                        }
                    },
                    onFailure = { message -> RewardsSessionCoordinator.failRecovery(key, message) },
                )
            },
            onReady = onReady,
            onFailure = onFailure,
        )
    }

    private fun queuePendingAttribution(pending: PendingAttributionSync, useCurrentSession: Boolean) {
        val key = sessionKey(pending.userId)
        if (key == null) {
            pending.onFailure("独立积分服务尚未配置")
            return
        }
        synchronized(attributionSyncLock) {
            pendingAttributionSyncs[key] = pending
            if (!pendingAttributionListeners.containsKey(key)) {
                val created: (String) -> Unit = { sessionToken ->
                    flushPendingAttributionSync(key, sessionToken)
                }
                pendingAttributionListeners[key] = created
                RewardsSessionCoordinator.addTokenListener(key, created)
            }
        }
        if (useCurrentSession) currentSessionToken(key)?.let { flushPendingAttributionSync(key, it) }
    }

    private fun flushPendingAttributionSync(key: RewardsSessionCoordinator.Key, sessionToken: String) {
        val pending: PendingAttributionSync?
        val listener: ((String) -> Unit)?
        synchronized(attributionSyncLock) {
            pending = pendingAttributionSyncs.remove(key)
            listener = pendingAttributionListeners.remove(key)
        }
        listener?.let { RewardsSessionCoordinator.removeTokenListener(key, it) }
        pending?.let { sendAttributionSync(key, it, sessionToken) }
    }

    private fun sendAttributionSync(
        key: RewardsSessionCoordinator.Key,
        pending: PendingAttributionSync,
        sessionToken: String,
    ) = post(
        "/v2/attribution",
        pending.attribution.toJson().put("user_id", pending.userId),
        onSuccess = {},
        onFailure = { message ->
            // After a failed attempt, wait for a future signed token rather than spinning on the
            // same one. A 401 has already consumed this request's single authentication replay.
            queuePendingAttribution(pending, useCurrentSession = false)
            pending.onFailure(message)
        },
        sessionTokenOverride = sessionToken,
    )

    private fun post(
        path: String,
        body: JSONObject,
        onSuccess: (JSONObject) -> Unit,
        onFailure: (String) -> Unit,
        sessionTokenOverride: String? = null,
        retryable: Boolean = true,
        includeSession: Boolean = true,
        allowSessionRecovery: Boolean = true,
        authReplayRemaining: Int = 1,
    ) {
        val baseUrl = normalisedBaseUrl()
        if (baseUrl == null) { onFailure("独立积分服务尚未配置"); return }
        val sessionKey = body.optString("user_id").trim().takeIf { it.isNotBlank() }
            ?.let { RewardsSessionCoordinator.Key(baseUrl, it) }
        val providerToken = sessionTokenOverride ?: currentSessionToken()
        sessionKey?.let { RewardsSessionCoordinator.adoptTokenIfAbsent(it, providerToken) }
        val sessionToken = if (includeSession) {
            sessionKey?.let(::currentSessionToken) ?: providerToken
        } else {
            null
        }
        val builder = Request.Builder().url(baseUrl + path)
            .post(body.toString().toRequestBody(JSON)).header("Content-Type", "application/json")
        if (includeSession) builder.header("X-Rewards-Session", "v1")
        sessionToken?.let { builder.header("Authorization", "Bearer $it") }
        val request = builder.build()
        val onSessionInvalid: ((String) -> Unit)? = if (
            includeSession &&
            allowSessionRecovery &&
            sessionKey != null &&
            RewardsSessionRecoveryPolicy.canReplayAfterSessionRecovery(authReplayRemaining)
        ) {
            { _ ->
                recoverSessionForKey(
                    key = sessionKey,
                    failedToken = sessionToken,
                    onReady = { renewedToken ->
                        // The body (including stable event_id/reference_id) is reused unchanged.
                        post(
                            path = path,
                            body = body,
                            onSuccess = onSuccess,
                            onFailure = onFailure,
                            sessionTokenOverride = renewedToken,
                            retryable = retryable,
                            includeSession = true,
                            allowSessionRecovery = true,
                            authReplayRemaining = authReplayRemaining - 1,
                        )
                    },
                    onFailure = onFailure,
                )
            }
        } else {
            null
        }
        postRequest(request, onSuccess, onFailure, retryable, attempt = 0, onSessionInvalid = onSessionInvalid)
    }

    private fun postRequest(
        request: Request,
        onSuccess: (JSONObject) -> Unit,
        onFailure: (String) -> Unit,
        retryable: Boolean,
        attempt: Int,
        onSessionInvalid: ((String) -> Unit)? = null,
    ) {
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (retryable && attempt < RETRY_DELAYS_MS.size) {
                    runCatching { onNetworkRetryScheduled(request.url.encodedPath, null) }
                    retryHandler.postDelayed(
                        { postRequest(request, onSuccess, onFailure, retryable, attempt + 1, onSessionInvalid) },
                        RETRY_DELAYS_MS[attempt],
                    )
                } else {
                    onFailure("积分服务网络错误：${error.message ?: "无法连接"}")
                }
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use {
                    val json = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                    if (!it.isSuccessful) {
                        val message = json?.optString("msg")?.takeIf(String::isNotBlank)
                            ?: "积分服务请求失败（HTTP ${it.code}）"
                        if (onSessionInvalid != null && isSessionInvalid(it.code, json)) {
                            onSessionInvalid(message)
                        } else if (retryable && it.code in RETRYABLE_HTTP_CODES && attempt < RETRY_DELAYS_MS.size) {
                            runCatching { onNetworkRetryScheduled(request.url.encodedPath, it.code) }
                            retryHandler.postDelayed(
                                { postRequest(request, onSuccess, onFailure, retryable, attempt + 1, onSessionInvalid) },
                                RETRY_DELAYS_MS[attempt],
                            )
                        } else {
                            onFailure(message)
                        }
                        return
                    }
                    val data = json?.optJSONObject("data")
                    if (json?.optInt("code", -1) != 0 || data == null) {
                        val message = json?.optString("msg")?.takeIf(String::isNotBlank) ?: "积分服务响应无效"
                        if (onSessionInvalid != null && isSessionInvalid(it.code, json)) onSessionInvalid(message)
                        else onFailure(message)
                        return
                    }
                    runCatching { onSuccess(data) }.onFailure { onFailure("积分服务响应解析失败：${it.message}") }
                }
            }
        })
    }

    private fun isSessionInvalid(statusCode: Int, json: JSONObject?): Boolean = RewardsSessionRecoveryPolicy.isSessionInvalid(
        statusCode = statusCode,
        apiCode = json?.optInt("code", Int.MIN_VALUE),
        apiCodeText = json?.opt("code")?.toString(),
        message = json?.optString("msg"),
    )

    private fun normalisedBaseUrl(): String? = baseUrlProvider().trim().trimEnd('/').takeIf { it.startsWith("http://") || it.startsWith("https://") }

    private fun AttributionPayload.toJson(): JSONObject = JSONObject()
        .put("appsflyer_uid", appsFlyerUid)
        .put("af_status", afStatus)
        .put("media_source", mediaSource)
        .put("campaign", campaign)
        .put("channel", channel)
        .also { payload ->
            rawConversionPayload?.takeIf { it.isNotEmpty() }
                ?.let { payload.put("raw_conversion_payload", JSONObject(it)) }
        }

    private fun parseSnapshot(json: JSONObject): Snapshot {
        val walletJson = json.getJSONObject("wallet")
        val today = json.getJSONObject("today")
        val checkin = json.getJSONObject("checkin")
        val unlock = json.getJSONObject("episode_unlock")
        val review = json.optJSONObject("review") ?: JSONObject()
        val chest = json.getJSONObject("chest")
        val interstitial = json.getJSONObject("interstitial")
        val withdrawal = json.getJSONObject("withdrawal")
        val damping = json.optJSONObject("gem_damping") ?: JSONObject()
        val user = json.optJSONObject("user") ?: JSONObject()
        val release = walletJson.optJSONObject("release") ?: JSONObject()
        val currencyJson = walletJson.optJSONObject("currency") ?: JSONObject()
        val currency = Currency(
            marketCode = currencyJson.optString("market_code", user.optString("market_code", "DEFAULT")),
            code = currencyJson.optString("code", "USD"),
            symbol = currencyJson.optString("symbol", "$") ,
            fractionDigits = currencyJson.optInt("fraction_digits", 2).coerceIn(0, 6),
        )
        // 服务端账本和提现资格始终保留真实金额；这仅是客户端展示兜底。当累计奖励已经
        // 达到本市场的提现上限时，余额停在“上限减最小显示单位”，避免前端显示超出目标。
        val serverCashWallet = walletJson.optString("cash_wallet", "0.00")
        val displayCashWallet = clientDisplayWalletBalance(
            serverBalance = serverCashWallet,
            cumulativeRewardCap = withdrawal.optString("threshold", "0.00"),
            fractionDigits = currency.fractionDigits,
        )
        val tiers = parseTiers(checkin.optJSONArray("tiers"))
        val signedToday = checkin.optBoolean("signed_today")
        val todayIndex = checkin.optInt("today_streak", if (signedToday) checkin.optInt("completed_streak", 1) else 1)
        val taskList = parseTasks(json.optJSONArray("pending_claims"))
        val pendingEpisodeRewards = parseEpisodeRewards(json.optJSONArray("episode_reward_claims"))
        val achievements = parseAchievements(json.optJSONArray("achievements"))
        val crowns = parseCrowns(json.optJSONArray("crown_progress"))
        val ledger = parseLedger(json.optJSONArray("ledger"))
        return Snapshot(
            businessDate = json.optString("business_date"),
            wallet = Wallet(
                coins = walletJson.optLong("gems_balance"), cashWallet = displayCashWallet,
                lockedBalance = walletJson.optString("wallet_locked", serverCashWallet),
                availableBalance = walletJson.optString("available_balance", "0.00"),
                cashWalletUsdReference = walletJson.optString("cash_wallet_usd_reference", walletJson.optString("cash_wallet", "0.00")),
                availableBalanceUsdReference = walletJson.optString("available_balance_usd_reference", walletJson.optString("available_balance", "0.00")),
                currency = currency,
                totalGemsEarned = walletJson.optLong("total_gems_earned"),
                rewardProgressUnits = walletJson.optLong("reward_progress_units", walletJson.optLong("total_gems_earned")),
                cashMode = walletJson.optBoolean("cash_mode", false),
                exchangeRateGems = walletJson.optLong("exchange_rate_gems", 10_000L),
                exchangeValuePer10000Gems = walletJson.optString("exchange_value_per_10000_gems", "0.00"),
                exchangeValuePer10000GemsUsdReference = walletJson.optString("exchange_value_per_10000_gems_usd_reference", "0.00"),
                minimumExchangeGems = walletJson.optLong("minimum_exchange_gems", 10_000L), watchedEpisodes = today.optInt("episode_count"),
                signedInToday = signedToday, checkinStreak = checkin.optInt("completed_streak"),
                release = WalletRelease(release.optBoolean("released_today"), release.optString("daily_release", "0.00"),
                    release.optInt("boost_used"), release.optInt("boost_cap", 3), release.optString("boost_amount", "0.00"),
                    release.optInt("estimated_days_remaining"), release.optInt("pending_days"),
                    release.optString("expected_tomorrow_transfer", "0.00"), release.optString("expected_boost_transfer", "0.00"),
                    release.optString("expected_tomorrow_transfer_usd_reference", release.optString("expected_tomorrow_transfer", "0.00")),
                    release.optString("expected_boost_transfer_usd_reference", release.optString("expected_boost_transfer", "0.00")),
                    release.optBoolean("boost_available"), release.optDouble("boost_percent", 0.2).toFloat(),
                    release.optInt("charge_cooldown_seconds", 30).coerceAtLeast(0),
                    release.optInt("charge_cooldown_remaining_seconds", 0).coerceAtLeast(0)),
            ),
            tasks = taskList,
            pendingEpisodeRewards = pendingEpisodeRewards,
            preboostedEpisodeIds = parseStringSet(json.optJSONArray("episode_reward_preboosted_ids")),
            unlockedEpisodeTargets = parseStringSet(json.optJSONArray("unlocked_episode_targets")),
            tenRoundSize = today.optInt("ten_round_size", 10).coerceAtLeast(1),
            episodesToNextTenRound = today.optInt("episodes_to_next_ten_round", 10).coerceAtLeast(0),
            nextTenRoundPreviewCoins = today.optLong("next_ten_round_preview_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            episodesPerRandomChest = today.optInt("episodes_per_random_chest", 3).coerceAtLeast(1),
            episodesToNextRandomChest = today.optInt("episodes_to_next_random_chest", 0).coerceAtLeast(0),
            ring = (json.optJSONObject("ring") ?: JSONObject()).let { Ring(it.optBoolean("enabled", true), it.optInt("progress"), it.optInt("target", 1).coerceAtLeast(1), it.optBoolean("claimable"), it.optLong("reward_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), it.optInt("claim_prompt_threshold_gems", 50_000).coerceAtLeast(0), it.optString("reward_cash", "0.00"), it.optString("reward_cash_usd_reference", "0.00"), it.optString("label", "攒币")) },
            welcome = (json.optJSONObject("welcome") ?: JSONObject()).let { WelcomeReward(it.optBoolean("available"), it.optBoolean("claimed"), it.optLong("gems"), it.optString("cash", "0.00"), it.optString("cash_usd_reference", "0.00")) },
            review = ReviewReward(review.optBoolean("available"), review.optBoolean("claimed"), review.optLong("gems"), review.optString("cash", "0.00")),
            unlock = UnlockRule(
                unlock.optInt("free_episodes_count", 3),
                today.optInt("rv_daily_limit", 20),
                "广告解锁",
                "免费集数用完后，由你确认观看广告解锁下一集",
                unlock.optInt("episodes_per_rewarded_unlock", 1).coerceAtLeast(1),
                unlock.optBoolean("episode_reward_boost_enabled", true),
                unlock.optBoolean("next_episode_interstitial_enabled", false),
                unlock.optBoolean("next_episode_rewarded_enabled", true),
                unlock.optBoolean("extra_episode_unlock_enabled", false),
                unlock.optInt("valid_watch_seconds", 60),
            ),
            checkinSignedToday = signedToday, checkinStreak = checkin.optInt("completed_streak"), checkinTodayIndex = todayIndex,
            checkinNextRewardCoins = checkin.optLong("today_base_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), checkinRewardTiers = tiers,
            checkinAdDoubleEnabled = signedToday && checkin.optLong("today_double_gems") == 0L,
            walletEligibilityCopy = withdrawal.optString("reason"), chest = Chest(
                chest.optBoolean("claimable"), chest.optBoolean("claimed"), chest.optBoolean("requires_checkin", false), chest.optLong("reward_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                chest.optInt("available_count"), chest.optInt("daily_available_count"), chest.optInt("watch_available_count"),
                chest.optLong("min_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), chest.optLong("max_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                chest.optString("min_cash", "0.00"), chest.optString("max_cash", "0.00"),
                chest.optInt("episodes_per_chest", 3).coerceAtLeast(1), chest.optInt("episodes_to_next_chest", 0).coerceAtLeast(0),
            ),
            interstitial = InterstitialPolicy(
                interstitial.optInt("cooldown_seconds", 90),
                interstitial.optInt("hourly_limit", 3),
                interstitial.optInt("global_hourly_limit", 0),
                interstitial.optBoolean("next_episode_enabled", false),
                interstitial.optInt("next_episode_hourly_limit", 0),
                interstitial.optBoolean("pause_ad_enabled", false),
                interstitial.optInt("pause_ad_min_play_seconds", 90),
                interstitial.optInt("pause_ad_cooldown_seconds", 300),
                interstitial.optInt("pause_ad_hourly_limit", 0),
                interstitial.optBoolean("reward_claim_enabled", false),
                interstitial.optBoolean("mid_episode_enabled", false),
                interstitial.optInt("mid_episode_trigger_seconds", 45),
                interstitial.optInt("mid_episode_repeat_seconds", 360),
                interstitial.optInt("mid_episode_hourly_limit", 0),
                interstitial.optBoolean("seek_enabled", false),
                interstitial.optInt("seek_hourly_limit", 0),
                interstitial.optBoolean("speed_enabled", false),
                interstitial.optInt("speed_hourly_limit", 0),
                interstitial.optInt("action_reward_threshold_gems", 3000),
                interstitial.optInt("episode_limit", 1),
                interstitial.optBoolean("drama_switch_enabled", true),
                interstitial.optInt("drama_switch_every_count", 3).coerceAtLeast(1),
                interstitial.optInt("drama_switch_hourly_limit", 6),
                interstitial.optBoolean("rewarded_fallback_enabled", true),
                interstitial.optInt("rewarded_skip_threshold", 0),
                interstitial.optInt("rewarded_skip_count", 0),
                nullableString(interstitial, "last_rv_at"),
                nullableString(interstitial, "last_interstitial_at"),
            ),
            gemDamping = GemDamping(
                damping.optLong("total_gems_earned", walletJson.optLong("total_gems_earned")),
                damping.optLong("cap"), damping.optLong("tier1_threshold"), damping.optLong("tier2_threshold"), damping.optLong("tier3_threshold"), damping.optLong("tier4_threshold"), damping.optLong("tier5_threshold"),
                damping.optDouble("tier1_multiplier", 1.0).toFloat(), damping.optDouble("tier2_multiplier", 1.0).toFloat(), damping.optDouble("tier3_multiplier", 1.0).toFloat(), damping.optDouble("tier4_multiplier", 1.0).toFloat(), damping.optDouble("tier5_multiplier", 1.0).toFloat(), damping.optDouble("tier6_multiplier", 1.0).toFloat(),
            ),
            withdrawal = Withdrawal(
                withdrawal.optBoolean("enabled"),
                withdrawal.optBoolean("eligible"),
                withdrawal.optString("reason"),
                withdrawal.optString("threshold", "0.00"),
                withdrawal.optString("threshold_usd_reference", withdrawal.optString("threshold", "0.00")),
                withdrawal.optBoolean("account_linked", false),
                withdrawal.optString("account_provider", ""),
                tiers = parseWithdrawalTiers(withdrawal.optJSONArray("tiers")),
                qualification = parseQualification(withdrawal.optJSONObject("qualification")?.optJSONArray("items")),
                activeRequest = withdrawal.optJSONObject("active_request")?.let(::parseWithdrawalRequest),
                history = parseWithdrawalRequests(withdrawal.optJSONArray("history")),
            ),
            achievements = achievements, crownProgress = crowns, rvCountToday = today.optInt("rv_count"), rvDailyLimit = today.optInt("rv_daily_limit", 20), lifecycleDay = user.optInt("lifecycle_day"), geoTier = user.optString("geo_tier", "t3"), ledger = ledger,
            starterQuest = parseStarterQuest(json.optJSONObject("starter_quest")),
            luckyWheel = parseLuckyWheel(json.optJSONObject("lucky_wheel")),
        )
    }

    private fun parseLuckyWheel(json: JSONObject?): LuckyWheel {
        if (json == null || !json.optBoolean("enabled") || !json.optBoolean("requires_rewarded_ad")) return LuckyWheel()
        val array = json.optJSONArray("prizes") ?: return LuckyWheel()
        val prizes = buildList {
            for (index in 0 until array.length()) {
                val prize = array.optJSONObject(index) ?: return LuckyWheel()
                add(LuckyWheelPrize(prize.optInt("index", -1), prize.optLong("reward_gems", -1),
                    prize.optString("reward_cash", ""), prize.optInt("probability_bps", -1)))
            }
        }.sortedBy { it.index }
        if (prizes.size !in 2..6 || prizes.map { it.index } != prizes.indices.toList() ||
            prizes.any { it.rewardGems < 0 || it.probabilityBps !in 1..10000 ||
                (it.rewardCash.toBigDecimalOrNull()?.signum() ?: -1) < 0 } ||
            prizes.sumOf { it.probabilityBps } != 10000) return LuckyWheel()
        return LuckyWheel(
            enabled = true,
            spinsAvailable = json.optInt("spins_available").coerceAtLeast(0),
            spinsUsed = json.optInt("spins_used").coerceAtLeast(0),
            dailyLimit = json.optInt("daily_limit").coerceAtLeast(0),
            episodesPerSpin = json.optInt("episodes_per_spin", 3).coerceAtLeast(1),
            episodesToNextSpin = json.optInt("episodes_to_next_spin").coerceAtLeast(0),
            requiresCheckin = json.optBoolean("requires_checkin"),
            requiresRewardedAd = true,
            prizes = prizes,
        )
    }

    private fun parseQualification(array: JSONArray?): List<WithdrawalQualificationItem> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array?.optJSONObject(index) ?: continue
            add(WithdrawalQualificationItem(
                key = item.optString("key"),
                label = item.optString("label"),
                current = item.optInt("current"),
                target = item.optInt("target"),
                unit = item.optString("unit"),
                met = item.optBoolean("met"),
                remaining = item.optInt("remaining"),
                remainingMoney = item.optString("remaining_money", ""),
            ))
        }
    }

    private fun parseWithdrawalTiers(array: JSONArray?): List<WithdrawalTier> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array?.optJSONObject(index) ?: continue
            add(WithdrawalTier(
                tierId = item.optString("tier_id"),
                amount = item.optString("amount", "0.00"),
                amountUsdReference = item.optString("amount_usd_reference", "0.00"),
                sortOrder = item.optInt("sort_order"),
                eligible = item.optBoolean("eligible"),
                status = item.optString("status", "LOCKED"),
                reachedBalance = item.optBoolean("reached_balance"),
                qualificationMet = item.optBoolean("qualification_met"),
                missing = parseQualification(item.optJSONArray("missing")),
                qualification = parseQualification(item.optJSONArray("qualification")),
            ))
        }
    }

    private fun parseWithdrawalRequests(array: JSONArray?): List<WithdrawalRequestState> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array?.optJSONObject(index) ?: continue
            add(parseWithdrawalRequest(item))
        }
    }

    private fun parseWithdrawalRequest(item: JSONObject): WithdrawalRequestState = WithdrawalRequestState(
        requestId = item.optString("request_id"),
        tierId = item.optString("tier_id", ""),
        amount = item.optString("amount", "0.00"),
        status = item.optString("status", ""),
        failureReason = item.optString("failure_reason", ""),
        createdAt = item.optString("created_at", ""),
        timeline = buildList {
            val steps = item.optJSONArray("timeline")
            for (index in 0 until (steps?.length() ?: 0)) {
                val step = steps?.optJSONObject(index) ?: continue
                add(WithdrawalTimelineStep(
                    key = step.optString("key"),
                    label = step.optString("label"),
                    state = step.optString("state", "PENDING"),
                ))
            }
        },
    )

    private fun parseStarterQuest(quest: JSONObject?): StarterQuest = StarterQuest(
        available = quest?.optBoolean("available") ?: false,
        state = quest?.optString("state", "MISSING") ?: "MISSING",
        requiredEpisodes = quest?.optInt("required_episodes", 3) ?: 3,
        progressEpisodes = quest?.optInt("progress_episodes", 0) ?: 0,
        rewardGems = quest?.optLong("reward_gems", 0L) ?: 0L,
        rewardCash = quest?.optString("reward_cash", "0.00") ?: "0.00",
        claimable = quest?.optBoolean("claimable") ?: false,
    )

    private fun parseStringSet(array: JSONArray?): Set<String> = buildSet {
        for (index in 0 until (array?.length() ?: 0)) {
            array?.optString(index)?.takeIf { it.isNotBlank() }?.let(::add)
        }
    }

    private fun parseTiers(array: JSONArray?): List<Int> = buildList {
        for (index in 0 until (array?.length() ?: 0)) add(array!!.getJSONObject(index).optLong("gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    private fun parseEpisodeRewards(array: JSONArray?): List<EpisodeReward> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array!!.getJSONObject(index)
            if (item.optString("state", "PENDING") == "PENDING") {
                add(EpisodeReward(item.optString("episode_id"), item.optLong("base_reward_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), item.optString("cash", "0.00"), "PENDING", item.optBoolean("boosted")))
            }
        }
    }

    private fun parseTasks(array: JSONArray?): List<RewardTask> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array!!.getJSONObject(index)
            val state = item.optString("state", "LOCKED")
            val target = item.optInt("target", item.optInt("milestone_episode_count", 1)).coerceAtLeast(1)
            val progress = item.optInt("progress", 0).coerceIn(0, target)
            val status = when (state) { "PENDING" -> "CLAIMABLE"; "CLAIMED" -> "CLAIMED"; else -> "LOCKED" }
            add(RewardTask(
                "episode-task-$target", "追剧任务 · $target 集", "完成 $target 集后观看广告领取随机追剧奖励",
                progress, target, item.optLong("reward_gems").coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                item.optString("reward_cash", "0.00"), item.optString("reward_min_cash", "0.00"), item.optString("reward_max_cash", "0.00"),
                item.optBoolean("random_redpacket", false), false, status, target,
            ))
        }
    }

    private fun parseLedger(array: JSONArray?): List<LedgerEntry> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array!!.getJSONObject(index)
            add(LedgerEntry(item.optString("type"), item.optLong("gems_delta"), item.optString("cash_wallet_delta", "0.00"), item.optString("available_balance_delta", "0.00"), item.optString("created_at")))
        }
    }

    private fun parseAchievements(array: JSONArray?): List<Achievement> = buildList {
        for (index in 0 until (array?.length() ?: 0)) { val item = array!!.getJSONObject(index); add(Achievement(item.optString("code"), item.optLong("gems"), item.optString("virtual_entitlement"), item.optString("cash", "0.00"))) }
    }

    private fun parseCrowns(array: JSONArray?): List<CrownProgress> = buildList {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array!!.getJSONObject(index)
            fun metric(key: String): CrownMetric { val value = item.optJSONObject(key) ?: JSONObject(); return CrownMetric(value.optInt("current"), value.optInt("target")) }
            add(CrownProgress(
                item.optString("code"), item.optString("title"), item.optInt("level_rank", index + 1), item.optBoolean("earned"),
                item.optLong("gems"), item.optString("entitlement"), item.optInt("window_hours"), metric("rounds"),
                metric("signins"), metric("rewarded_ads"), item.optDouble("progress").toFloat(), item.optDouble("episode_reward_multiplier", 1.0).toFloat(), item.optLong("episode_reward_gems"),
                item.optString("episode_reward_cash", "0.00"), item.optString("cash", "0.00"),
                metric("watched_rounds"), item.optInt("ad_equivalent_rounds"), item.optInt("ads_per_episode", 2).coerceAtLeast(1),
                item.optInt("crown_rewarded_ads_today", 0).coerceAtLeast(0), item.optInt("crown_rewarded_daily_limit", 0).coerceAtLeast(0),
                item.optInt("episode_progress_points", 2).coerceAtLeast(1), item.optInt("rewarded_ad_progress_points", 1).coerceAtLeast(1),
                item.optInt("charge_cooldown_seconds", 30).coerceAtLeast(0), item.optInt("charge_cooldown_remaining_seconds", 0).coerceAtLeast(0),
            ))
        }
    }

    private fun nullableString(json: JSONObject, key: String): String? = json.optString(key).takeIf { it.isNotBlank() && it != "null" }

    /**
     * Presentation-only wallet ceiling. The Rewards service remains the sole ledger authority:
     * this function never alters requests, withdrawals, settlement, server snapshots or
     * `withdrawal.eligible`. For a 300 USD cap it displays 299.99; currencies without decimal
     * places display one whole unit below the market-specific threshold.
     */
    private fun clientDisplayWalletBalance(
        serverBalance: String,
        cumulativeRewardCap: String,
        fractionDigits: Int,
    ): String {
        val balance = serverBalance.toBigDecimalOrNull() ?: return serverBalance
        val cap = cumulativeRewardCap.toBigDecimalOrNull() ?: return serverBalance
        if (cap.signum() <= 0 || balance < cap) return serverBalance
        val displayUnit = BigDecimal.ONE.movePointLeft(fractionDigits.coerceIn(0, 6))
        val displayMaximum = cap.subtract(displayUnit).max(BigDecimal.ZERO)
        return displayMaximum
            .setScale(fractionDigits.coerceIn(0, 6), RoundingMode.DOWN)
            .toPlainString()
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val RETRY_DELAYS_MS = longArrayOf(1_000L, 3_000L)
        val RETRYABLE_HTTP_CODES = (500..599).toSet() + setOf(408, 429)
    }
}
