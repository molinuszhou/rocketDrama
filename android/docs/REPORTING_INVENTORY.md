# NovelDrama 客户端上报清单

- **适用分支**：`rocketdrama`（商业主线）
- **应用包名**：`com.rocketfire.novdrama`
- **更新日期**：2026-12-18

---

## 一、第三方 SDK 上报

### 1. AppsFlyer（官方标准归因与广告收入上报）

- **SDK 版本**：`com.appsflyer:af-android-sdk:6.17.5`
- **参考规范**：[AppsFlyer Ad Revenue Android SDK API](https://dev.appsflyer.com/hc/docs/ad-revenue-android-7)
- **受控开关**：`BuildConfig.EXTERNAL_REPORTING_ENABLED`、`BuildConfig.APPSFLYER_DEV_KEY`
- **代码位置**：
  - `android/app/src/main/java/com/dramaflow/app/DramaFlowApplication.kt`
  - `android/app/src/main/java/com/dramaflow/app/analytics/EngagementAnalytics.kt`
  - `android/app/src/main/java/com/dramaflow/app/ads/TopOnAdsManager.kt`

| 上报项 | 调用接口 | 触发时机 | 触发条件与校验 | 上报字段 |
|---|---|---|---|---|
| **标准安装与启动归因** | `AppsFlyerLib.init(...)` + `AppsFlyerLib.start(...)` | App 启动（`DramaFlowApplication.onCreate`） | `EXTERNAL_REPORTING_ENABLED == true` 且 `APPSFLYER_DEV_KEY` 非空 | AppsFlyer 官方标准安装/会话归因；`AppsFlyerConversionListener` 接收 `af_status`、`media_source`、`campaign` 用于 A/B 面路由及归因同步 |
| **标准展示级广告收入** | `AppsFlyerLib.logAdRevenue(AFAdRevenueData, additionalParameters)` | TopOn 激励视频、插屏广告 `onAdRevenuePaid` 回调（单次展示去重） | `EXTERNAL_REPORTING_ENABLED == true`、`APPSFLYER_DEV_KEY` 非空、`publisherRevenue > 0`、3 位大写 ISO 币种且 `adRevenueData.areAllFieldsValid() == true` | **`AFAdRevenueData`**：<br>• `monetizationNetwork`：实际填充广告网络名（如 `Admob`、`Pangle`、`Mintegral`、`UnityAds`、`Vungle`、`Kwai`）<br>• `mediationNetwork`：`MediationNetwork.TOPON`<br>• `currencyIso4217Code`：3 位大写 ISO-4217 币种（如 `USD`）<br>• `revenue`：`adInfo.publisherRevenue`（单次真实展示收入）<br><br>**`additionalParameters`（`AdRevenueScheme`）**：<br>• `AdRevenueScheme.COUNTRY`：大写 2 位国家码（有值时携带）<br>• `AdRevenueScheme.AD_UNIT`：TopOn Placement ID<br>• `AdRevenueScheme.AD_TYPE`：广告格式（`adInfo.format`）<br>• `AdRevenueScheme.PLACEMENT`：业务广告位标识（如 `rv_episode_pass`、`int_theater_switch`） |

> 说明：仅使用 AppsFlyer 官方标准归因与 `logAdRevenue` 展示级广告收入接口，不发送自定义 AF 事件。

---

### 2. Pangle / Dramaverse 短剧 SDK（IAA 广告收入回传）

- **SDK 版本**：`com.bytedance.dramaverse:pssdk:2.1.0.1`
- **代码位置**：
  - `android/app/src/main/java/com/dramaflow/app/ads/TopOnAdsManager.kt`
  - `android/app/src/main/java/com/dramaflow/app/content/PssdkRevenueReporter.kt`

| 上报项 | 调用接口 | 触发时机 | 触发条件与校验 | 上报字段 |
|---|---|---|---|---|
| **IAA 广告展示收入回传** | `PSSDK.reportRevenueInfo(PSSDK.RevenueInfo)` | TopOn 激励视频、插屏广告 `onAdRevenuePaid` 回调（单次展示去重） | `SHORT_DRAMA_SDK_ENABLED == true`、`PSSDK.hasInitialized() == true`、`revenue >= 0` 且币种与广告格式有效 | • `RevenueType`：`RevenueType.IAA`<br>• `currency`：支持 `USD`、`VND`、`CNY`、`THP(THB)`、`RM(MYR)`、`IDR`、`SGD`<br>• `revenue`：`adInfo.publisherRevenue.toFloat()`<br>• `adnName`：实际填充广告网络名（为空时回退 `"TopOn"`）<br>• `adFormat`：`REWARD_VIDEO` / `INTERSTITIAL_VIDEO` / `APP_OPEN`<br>• `aboutUnlock`：`logicalPlacement` 为 `rv_episode_pass` 或 `int_rewarded_fallback` 时为 `true`，其余为 `false` |

---

## 二、自有后端上报

- **服务地址**：`BuildConfig.REWARDS_API_BASE_URL`（当前生产地址 `https://www.joyelleasia.com/joyedrama-rewards`）
- **容错机制**：所有上报均异步执行，失败不阻断启动、看剧、广告关闭或奖励结算。

### 1. 广告聚合展示对账

- **接口**：`POST /v2/operations/ad-mediation-events`
- **代码位置**：`android/app/src/main/java/com/dramaflow/app/ads/AdMediationEventReporter.kt`
- **触发时机**：TopOn 广告 `SHOWN` 回调（带本地持久化队列与启动重放）
- **主要字段**：`client_event_id`、`user_id`、`install_id_hash`（SHA-256）、`event_type`（`SHOWN`）、`logical_placement`、`topon_placement_id`、`ad_format`、`ad_network`、`ad_source_id`、`app_version`、`currency`、`ecpm`、`reporting_targets`（`["PSSDK", "AppsFlyer"]`）、`occurred_at_ms`

### 2. 三方上报送达状态镜像（仅 Release）

- **接口**：`POST /v2/operations/reporting-delivery-events`
- **代码位置**：
  - `android/app/src/release/kotlin/com/dramaflow/app/analytics/ReportingAuditLog.kt`
  - `android/app/src/main/java/com/dramaflow/app/analytics/ReportingDeliveryEventReporter.kt`
- **触发时机**：AppsFlyer 产生终态结果（`SUCCESS`、`FAILED`、`FINAL_FAILED`）时异步镜像一次
- **主要字段**：`client_event_id`、`user_uid`、`install_id_hash`（SHA-256）、`provider`（`AppsFlyer`）、`event_name`（如 `sdk_initialization`、`attribution_surface`、`ad_revenue`）、`status`、`logical_placement`、`ad_unit_id`、`error_code`、`currency`、`ecpm`、`value`、`occurred_at_ms`

### 3. 用户漏斗行为埋点

- **接口**：`POST /v2/analytics/behavior-events`
- **代码位置**：
  - `android/app/src/main/java/com/dramaflow/app/analytics/UserBehaviorEventReporter.kt`
  - `android/app/src/main/java/com/dramaflow/app/presentation/UserBehaviorFlow.kt`
- **触发机制**：单线程串行本地持久化队列，支持断网恢复与 401 会话刷新后重试
- **事件分类与明细**：

| 分类 (`eventCategory`) | 事件名 (`eventName`) | 触发时机 |
|---|---|---|
| `APP` | `PROCESS_CREATED` | `Application.onCreate` 进程启动 |
| `NETWORK` | `REWARDS_BOOTSTRAP_SUCCEEDED` / `REWARDS_BOOTSTRAP_FAILED` / `REWARDS_BOOTSTRAP_SKIPPED` / `REWARDS_REQUEST_RETRY_SCHEDULED` | Rewards 初始化引导结果与请求重试 |
| `SDK` | `TOPON_INITIALIZED` / `TOPON_INITIALIZATION_FAILED` | TopOn 初始化成功/失败 |
| `SDK` | `APPSFLYER_INITIALIZED` / `APPSFLYER_INITIALIZATION_FAILED` / `APPSFLYER_CONVERSION_RECEIVED` / `APPSFLYER_CONVERSION_UNAVAILABLE` | AppsFlyer 启动与归因回调结果 |
| `SDK` | `PSSDK_INITIALIZED` / `PSSDK_INITIALIZATION_FAILED` | 短剧 PSSDK 初始化成功/失败 |
| `ONBOARDING` | `ONBOARDING_GESTURE_GUIDE_COMPLETED`、`ONBOARDING_WELCOME_SHOWN`、`ONBOARDING_WELCOME_CLAIM_CLICKED`、`ONBOARDING_CHECKIN_SHOWN`、`ONBOARDING_REWARD_CENTER_GUIDE_SHOWN`、`ONBOARDING_REWARD_CENTER_GUIDE_CLICKED` | 新手引导各关键步骤展示与点击 |
| `VIDEO` | `EARLY_VIDEO_STARTED`、`EARLY_VIDEO_COMPLETED`、`EARLY_VIDEO_PLAYBACK_FAILED` | 用户前 20 部不同剧集的首次起播、首次完播及播放失败 |
| `AD` | `AD_REQUEST_STARTED` 及对应广告结果事件 | 广告请求发起与展示/完成/失败漏斗 |

---

## 三、本地调试留痕（仅 Debug 构建，不联网）

仅存在于 `src/debug/kotlin/`，Release 构建完全不包含，不生成本地文件：

- **TopOn ADN 对账 CSV**：`android/app/src/debug/kotlin/com/dramaflow/app/ads/AdNetworkAuditLog.kt`
- **三方上报对账 CSV**：`android/app/src/debug/kotlin/com/dramaflow/app/analytics/ReportingAuditLog.kt`
