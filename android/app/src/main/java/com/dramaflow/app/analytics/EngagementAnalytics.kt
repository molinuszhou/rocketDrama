package com.dramaflow.app.analytics

import android.content.Context
import android.util.Log
import com.appsflyer.AFAdRevenueData
import com.appsflyer.AdRevenueScheme
import com.appsflyer.AppsFlyerConversionListener
import com.appsflyer.AppsFlyerLib
import com.appsflyer.MediationNetwork
import com.appsflyer.attribution.AppsFlyerRequestListener
import com.dramaflow.app.BuildConfig
import com.dramaflow.app.ads.AdNetworkIdentity
import com.dramaflow.app.ads.AdRevenueAuditValues
import com.dramaflow.app.analytics.ReportingProvider.APPSFLYER
import com.dramaflow.app.rewards.RewardsApiClient
import com.secmtp.sdk.core.api.ATAdInfo
import java.util.Locale

/**
 * 标准归因与广告收入上报通道（AppsFlyer 官方标准上报，无自定义 AF 事件，不含 Firebase）。
 *
 * - AppsFlyer：执行标准 SDK 初始化 / 归因回调，并在 TopOn paid-impression 回调中通过
 *   官方 `AppsFlyerLib.logAdRevenue(AFAdRevenueData, AdRevenueScheme)` 上报展示级广告收入。
 * - Pangle / PSSDK 收入回调保留在 [com.dramaflow.app.content.PssdkRevenueReporter] 中独立上报。
 * - 任何上报失败均不会阻断广告关闭、内容播放或 Rewards 服务端账本结算。
 */
class EngagementAnalytics private constructor(private val appContext: Context) {
    private val appsFlyer = AppsFlyerLib.getInstance()
    private val reportingAudit = ReportingAuditLog.get(appContext)
    private val attributionExperience = AttributionExperienceStore.get(appContext)

    @Volatile
    private var initialized = false

    @Volatile
    private var attributionSyncListener: ((RewardsApiClient.AttributionPayload) -> Unit)? = null

    /** Raw conversion data remains only in process memory until the encrypted Rewards audit request. */
    @Volatile
    private var latestRawConversionPayload: Map<String, Any?>? = null

    fun initialize() = safely("initialize external reporting") { initializeInternal() }

    private fun initializeInternal() {
        if (initialized) return
        initialized = true
        if (!BuildConfig.EXTERNAL_REPORTING_ENABLED) {
            reportingAudit.recordProvider(APPSFLYER, "sdk_initialization", ReportingStatus.SKIPPED_DISABLED)
            Log.i(TAG, "外部数据上报已关闭：AppsFlyer 事件不会发送")
            return
        }
        if (BuildConfig.APPSFLYER_DEV_KEY.isBlank()) {
            reportingAudit.recordProvider(APPSFLYER, "sdk_initialization", ReportingStatus.SKIPPED_NOT_CONFIGURED)
            Log.w(TAG, "AppsFlyer Dev Key is not configured; attribution events are skipped")
            return
        }
        reportingAudit.recordProvider(APPSFLYER, "sdk_initialization", ReportingStatus.STARTED)
        appsFlyer.setDebugLog(BuildConfig.ANALYTICS_DEBUG)
        appsFlyer.init(BuildConfig.APPSFLYER_DEV_KEY, attributionConversionListener(), appContext)
        appsFlyer.start(appContext, BuildConfig.APPSFLYER_DEV_KEY, object : AppsFlyerRequestListener {
            override fun onSuccess() = safely("record AppsFlyer initialization") {
                reportingAudit.recordProvider(
                    APPSFLYER,
                    "sdk_initialization",
                    ReportingStatus.SUCCESS,
                    detail = "launch_http_200; ${attributionExperience.diagnosticSummary()}",
                )
                UserBehaviorEventReporter.get(appContext).record("SDK", "APPSFLYER_INITIALIZED")
            }

            override fun onError(errorCode: Int, errorDescription: String) = safely("record AppsFlyer initialization failure") {
                reportingAudit.recordProvider(
                    APPSFLYER,
                    "sdk_initialization",
                    ReportingStatus.FAILED,
                    errorCode = errorCode.toString(),
                    detail = errorDescription,
                )
                UserBehaviorEventReporter.get(appContext).record(
                    "SDK",
                    "APPSFLYER_INITIALIZATION_FAILED",
                    mapOf("error_code" to errorCode, "reason" to errorDescription),
                )
                Log.w(TAG, "AppsFlyer launch failed: code=$errorCode, message=$errorDescription")
            }
        })
        Log.i(TAG, "AppsFlyer standard initialization requested")
    }

    fun appsFlyerUid(): String? = if (!BuildConfig.EXTERNAL_REPORTING_ENABLED) null else runCatching { appsFlyer.getAppsFlyerUID(appContext) }
        .getOrNull()
        ?.trim()
        ?.takeIf(String::isNotBlank)

    fun currentAttributionForRewards(): RewardsApiClient.AttributionPayload? = runCatching {
        attributionExperience.currentRecord()?.toRewardsPayload()
    }.onFailure { Log.w(TAG, "Attribution snapshot is unavailable", it) }.getOrNull()

    fun setAttributionSyncListener(listener: ((RewardsApiClient.AttributionPayload) -> Unit)?) {
        safely("set attribution listener") {
            attributionSyncListener = listener
            currentAttributionForRewards()?.let { payload ->
                listener?.invoke(payload.copy(rawConversionPayload = latestRawConversionPayload))
            }
        }
    }

    private fun attributionConversionListener(): AppsFlyerConversionListener = object : AppsFlyerConversionListener {
        override fun onConversionDataSuccess(conversionData: MutableMap<String, Any>?) = safely("process AppsFlyer conversion") {
            val experience = attributionExperience.applyConversionData(conversionData)
            latestRawConversionPayload = conversionData?.toMap()
            reportingAudit.recordProvider(
                APPSFLYER,
                "attribution_surface",
                ReportingStatus.SUCCESS,
                detail = "${attributionExperience.diagnosticSummary()}; selected=${experience.wireValue}",
            )
            UserBehaviorEventReporter.get(appContext).record(
                "SDK",
                "APPSFLYER_CONVERSION_RECEIVED",
                mapOf("surface" to experience.wireValue),
            )
            currentAttributionForRewards()?.let { payload ->
                attributionSyncListener?.invoke(payload.copy(rawConversionPayload = latestRawConversionPayload))
            }
            Log.i(TAG, "AppsFlyer attribution selected release surface ${experience.wireValue}")
        }

        override fun onConversionDataFail(errorMessage: String?) = safely("process AppsFlyer conversion failure") {
            reportingAudit.recordProvider(
                APPSFLYER,
                "attribution_surface",
                ReportingStatus.FAILED,
                detail = "conversion_data_unavailable; default_surface=${attributionExperience.current().wireValue}",
            )
            UserBehaviorEventReporter.get(appContext).record(
                "SDK",
                "APPSFLYER_CONVERSION_UNAVAILABLE",
                mapOf("default_surface" to attributionExperience.current().wireValue),
            )
            Log.w(TAG, "AppsFlyer conversion data unavailable; retaining safe default surface", errorMessage?.let(::IllegalStateException))
        }

        override fun onAppOpenAttribution(attributionData: MutableMap<String, String>?) = Unit

        override fun onAttributionFailure(errorMessage: String?) = safely("process AppsFlyer app-open attribution failure") {
            reportingAudit.recordProvider(
                APPSFLYER,
                "app_open_attribution",
                ReportingStatus.FAILED,
                detail = "attribution_failure",
            )
        }
    }

    /**
     * TopOn paid impression / onAdRevenuePaid 回调。
     * 仅调用 AppsFlyer 官方标准 logAdRevenue API 上报单次展示收入，不发送任何自定义事件。
     */
    @Synchronized
    fun reportTopOnRevenue(logicalPlacement: String, adUnitId: String, adInfo: ATAdInfo) =
        safely("report TopOn revenue") { reportTopOnRevenueInternal(logicalPlacement, adUnitId, adInfo) }

    private fun reportTopOnRevenueInternal(logicalPlacement: String, adUnitId: String, adInfo: ATAdInfo) {
        if (!BuildConfig.EXTERNAL_REPORTING_ENABLED) {
            reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.SKIPPED_DISABLED, logicalPlacement, adUnitId)
            debug("外部上报已关闭：跳过收入事件 $logicalPlacement")
            return
        }
        val payload = payloadFor(logicalPlacement, adUnitId, adInfo)
        val revenueAudit = payload.revenueAuditValues()
        val impressionRevenue = payload.publisherRevenue.takeIf { it.isFinite() && it > 0.0 }
        if (impressionRevenue == null || payload.currency.length != 3) {
            reportingAudit.recordProvider(
                APPSFLYER,
                "ad_revenue",
                ReportingStatus.SKIPPED_NOT_CONFIGURED,
                logicalPlacement,
                adUnitId,
                revenue = revenueAudit,
                detail = "invalid_publisher_revenue_or_currency",
            )
            debug("广告收入缺少有效 publisherRevenue 或 ISO 货币，跳过：$payload")
            return
        }
        logAppsFlyerAdRevenue(payload, impressionRevenue, revenueAudit)
    }

    private fun payloadFor(logicalPlacement: String, adUnitId: String, adInfo: ATAdInfo): AdPayload {
        val identity = AdNetworkIdentity.from(adInfo)
        return AdPayload(
            logicalPlacement = logicalPlacement,
            adUnitId = adUnitId,
            adType = adInfo.format.orEmpty().trim().ifBlank { logicalPlacement },
            adNetwork = identity.networkName,
            adSourceId = identity.sourceId,
            country = adInfo.country.orEmpty().trim().uppercase(Locale.ROOT),
            ecpm = adInfo.ecpm,
            publisherRevenue = adInfo.publisherRevenue,
            currency = adInfo.currency.orEmpty().trim().uppercase(Locale.ROOT).ifBlank { USD },
        )
    }

    /** Official AppsFlyer SDK 6.15+ / v7 standard impression-level ad revenue pipeline. */
    private fun logAppsFlyerAdRevenue(payload: AdPayload, revenue: Double, revenueAudit: AdRevenueAuditValues) {
        if (BuildConfig.APPSFLYER_DEV_KEY.isBlank()) {
            reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.SKIPPED_NOT_CONFIGURED, payload.logicalPlacement, payload.adUnitId, revenue = revenueAudit, detail = "dev_key_blank")
            return
        }
        val adRevenueData = AFAdRevenueData(
            payload.adNetwork,
            MediationNetwork.TOPON,
            payload.currency,
            revenue,
        )
        if (!adRevenueData.areAllFieldsValid()) {
            reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.SKIPPED_NOT_CONFIGURED, payload.logicalPlacement, payload.adUnitId, revenue = revenueAudit, detail = "invalid_af_ad_revenue_data")
            Log.w(TAG, "Skip AppsFlyer logAdRevenue: invalid AFAdRevenueData=$adRevenueData")
            return
        }
        val additionalParameters = standardAdRevenueParams(
            adUnitId = payload.adUnitId,
            adType = payload.adType,
            placement = payload.logicalPlacement,
            country = payload.country,
        )
        reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.QUEUED, payload.logicalPlacement, payload.adUnitId, revenue = revenueAudit, detail = "sdk_log_ad_revenue")
        runCatching {
            appsFlyer.logAdRevenue(adRevenueData, additionalParameters)
        }.onSuccess {
            reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.SUCCESS, payload.logicalPlacement, payload.adUnitId, revenue = revenueAudit, detail = "sdk_accepted_log_ad_revenue")
            debug("AppsFlyer standard logAdRevenue: data=$adRevenueData, params=$additionalParameters")
        }.onFailure { error ->
            reportingAudit.recordProvider(APPSFLYER, "ad_revenue", ReportingStatus.FAILED, payload.logicalPlacement, payload.adUnitId, revenue = revenueAudit, detail = error.message.orEmpty())
            Log.w(TAG, "AppsFlyer ad-revenue submission failed", error)
        }
    }

    private fun AdPayload.revenueAuditValues(): AdRevenueAuditValues =
        AdRevenueAuditValues.fromPaidImpression(currency, ecpm, publisherRevenue)

    private fun safely(operation: String, block: () -> Unit) {
        runCatching(block).onFailure { error ->
            Log.w(TAG, "Analytics telemetry skipped: $operation", error)
        }
    }

    private fun debug(message: String) {
        if (BuildConfig.DEBUG || BuildConfig.ANALYTICS_DEBUG) Log.d(TAG, message)
    }

    private fun AttributionExperienceStore.AttributionRecord.toRewardsPayload(): RewardsApiClient.AttributionPayload =
        RewardsApiClient.AttributionPayload(
            appsFlyerUid = appsFlyerUid(),
            afStatus = afStatus,
            mediaSource = mediaSource,
            campaign = campaign,
            channel = channel,
        )

    data class AdPayload(
        val logicalPlacement: String,
        val adUnitId: String,
        val adType: String,
        val adNetwork: String,
        val adSourceId: String,
        val country: String,
        val ecpm: Double,
        val publisherRevenue: Double,
        val currency: String,
    )

    companion object {
        private const val TAG = "NovelDramaAnalytics"
        private const val USD = "USD"
        @Volatile
        private var instance: EngagementAnalytics? = null

        fun get(context: Context): EngagementAnalytics = instance ?: synchronized(this) {
            instance ?: EngagementAnalytics(context.applicationContext).also { instance = it }
        }

        internal fun standardAdRevenueParams(
            adUnitId: String,
            adType: String,
            placement: String,
            country: String,
        ): HashMap<String, Any> = hashMapOf<String, Any>().apply {
            val normalizedCountry = country.trim().uppercase(Locale.ROOT)
            if (normalizedCountry.isNotBlank()) put(AdRevenueScheme.COUNTRY, normalizedCountry)
            if (adUnitId.isNotBlank()) put(AdRevenueScheme.AD_UNIT, adUnitId.trim())
            if (adType.isNotBlank()) put(AdRevenueScheme.AD_TYPE, adType.trim())
            if (placement.isNotBlank()) put(AdRevenueScheme.PLACEMENT, placement.trim())
        }
    }
}
