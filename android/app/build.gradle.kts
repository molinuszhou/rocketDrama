import java.util.Properties

val integrationProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) localFile.inputStream().use(::load)
}

fun integrationValue(name: String): String =
    providers.gradleProperty(name).orNull
        ?: integrationProperties.getProperty(name)
        ?: System.getenv(name)
        ?: ""

fun integrationTimeoutMillis(name: String, defaultValue: Long): Long =
    integrationValue(name).trim().toLongOrNull()
        ?.coerceIn(1_000L, 60_000L)
        ?: defaultValue

fun escapeBuildConfig(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")

// TopOn 官方 Android Demo 的公开测试凭据，仅当显式开启 TOPON_DEMO_MODE=true 且未配置 DEBUG_* 时使用。
val topOnDemoMode = integrationValue("TOPON_DEMO_MODE").trim().equals("true", ignoreCase = true)
val topOnDemoAppId = "a5aa1f9deda26d"
val topOnDemoAppKey = "4f7b9ac17decb9babec83aac078742c7"
val topOnDemoRewardedPlacementId = "b5b449fb3d89d7"
val topOnDemoInterstitialPlacementId = "b5baca53984692"
val topOnDemoSplashPlacementId = "b5bea7cc9a4497"
val topOnDemoAdmobAppId = "ca-app-pub-9488501426181082~6354662111"

// Release 正式投放 ID（来自 NovelDrama ID Info.xlsx -> Google ID Info）。
val partnerTopOnAppId = integrationValue("TOPON_APP_ID")
val partnerTopOnAppKey = integrationValue("TOPON_APP_KEY")
val partnerTopOnRewardedPlacementId = integrationValue("TOPON_REWARDED_PLACEMENT_ID")
val partnerTopOnInterstitialPlacementId = integrationValue("TOPON_INTERSTITIAL_PLACEMENT_ID")
val partnerTopOnSplashPlacementId = integrationValue("TOPON_SPLASH_PLACEMENT_ID")
val partnerAdmobAppId = integrationValue("ADMOB_APP_ID")
val partnerAppsFlyerDevKey = integrationValue("APPSFLYER_DEV_KEY")

// Debug 内部测试 ID（来自 NovelDrama ID Info.xlsx -> GP包测试ID）。
// 优先使用 DEBUG_* 配置；若未单独提供，则按 TOPON_DEMO_MODE 或正式配置回退。
val debugTopOnAppId = integrationValue("DEBUG_TOPON_APP_ID")
    .ifBlank { if (topOnDemoMode) topOnDemoAppId else partnerTopOnAppId }
val debugTopOnAppKey = integrationValue("DEBUG_TOPON_APP_KEY")
    .ifBlank { if (topOnDemoMode) topOnDemoAppKey else partnerTopOnAppKey }
val debugTopOnRewardedPlacementId = integrationValue("DEBUG_TOPON_REWARDED_PLACEMENT_ID")
    .ifBlank { if (topOnDemoMode) topOnDemoRewardedPlacementId else partnerTopOnRewardedPlacementId }
val debugTopOnInterstitialPlacementId = integrationValue("DEBUG_TOPON_INTERSTITIAL_PLACEMENT_ID")
    .ifBlank { if (topOnDemoMode) topOnDemoInterstitialPlacementId else partnerTopOnInterstitialPlacementId }
val debugTopOnSplashPlacementId = integrationValue("DEBUG_TOPON_SPLASH_PLACEMENT_ID")
    .ifBlank { if (topOnDemoMode) topOnDemoSplashPlacementId else "" }
val debugAdmobAppId = integrationValue("DEBUG_ADMOB_APP_ID")
    .ifBlank { if (topOnDemoMode) topOnDemoAdmobAppId else partnerAdmobAppId }
val debugAppsFlyerDevKey = integrationValue("DEBUG_APPSFLYER_DEV_KEY")
    .ifBlank { partnerAppsFlyerDevKey }

fun isAdmobAndroidAppId(value: String): Boolean {
    val normalized = value.trim()
    return normalized.startsWith("ca-app-pub-") && normalized.contains('~') && !normalized.contains('/')
}

// Configurable from local.properties, -P or environment: TOPON_REWARDED_LOAD_TIMEOUT_MS.
val topOnRewardedLoadTimeoutMillis = integrationTimeoutMillis("TOPON_REWARDED_LOAD_TIMEOUT_MS", 10_000L)
val shortDramaAppId = integrationValue("SHORT_DRAMA_APP_ID")
val shortDramaVodAppId = integrationValue("SHORT_DRAMA_VOD_APP_ID")
val shortDramaLicenseAsset = integrationValue("SHORT_DRAMA_LICENSE_ASSET")
val shortDramaSecurityKey = integrationValue("SHORT_DRAMA_SECURITY_KEY")
val analyticsDebug = integrationValue("ANALYTICS_DEBUG").trim().equals("true", ignoreCase = true)
// 默认关闭 AppsFlyer 外部上报；由受控构建参数显式开启。
val externalReportingEnabled = integrationValue("EXTERNAL_REPORTING_ENABLED").trim().equals("true", ignoreCase = true)
val releaseAbRoutingEnabled = integrationValue("RELEASE_AB_ROUTING_ENABLED").trim().equals("true", ignoreCase = true)
val rewardsApiBaseUrl = integrationValue("REWARDS_API_BASE_URL").trim().trimEnd('/')

fun isProductionRewardsApiBaseUrl(value: String): Boolean {
    val normalized = value.trim().trimEnd('/')
    return normalized.startsWith("https://") &&
        !normalized.contains("10.0.2.2") &&
        !normalized.contains("localhost") &&
        !normalized.contains("127.0.0.1")
}

val commercialReleaseRequested = gradle.startParameter.taskNames.any { task ->
    val normalized = task.lowercase()
    normalized.contains("release") ||
        normalized.substringAfterLast(':') in setOf("assemble", "bundle", "build")
}
if (commercialReleaseRequested) {
    check(!topOnDemoMode) { "TOPON_DEMO_MODE=true is permitted only for Debug builds, never for a commercial Release build." }
    val missing = listOf(
        "TOPON_APP_ID" to partnerTopOnAppId,
        "TOPON_APP_KEY" to partnerTopOnAppKey,
        "TOPON_REWARDED_PLACEMENT_ID" to partnerTopOnRewardedPlacementId,
        "TOPON_INTERSTITIAL_PLACEMENT_ID" to partnerTopOnInterstitialPlacementId,
        "ADMOB_APP_ID" to partnerAdmobAppId,
        "APPSFLYER_DEV_KEY" to partnerAppsFlyerDevKey,
        "SHORT_DRAMA_APP_ID" to shortDramaAppId,
        "SHORT_DRAMA_VOD_APP_ID" to shortDramaVodAppId,
        "SHORT_DRAMA_LICENSE_ASSET" to shortDramaLicenseAsset,
        "SHORT_DRAMA_SECURITY_KEY" to shortDramaSecurityKey,
        "REWARDS_API_BASE_URL" to rewardsApiBaseUrl,
    ).filter { (_, value) -> value.isBlank() }.map { (name, _) -> name }
    check(missing.isEmpty()) { "Commercial Release requires explicit advertising configuration: ${missing.joinToString()}" }
    check(isProductionRewardsApiBaseUrl(rewardsApiBaseUrl)) {
        "REWARDS_API_BASE_URL must be an explicit non-local HTTPS URL for a commercial Release build."
    }
    check(isAdmobAndroidAppId(partnerAdmobAppId)) {
        "ADMOB_APP_ID must be the one Android AdMob App ID in ca-app-pub-...~... format, not a ca-app-pub-.../... ad unit ID."
    }
    check(externalReportingEnabled) {
        "Commercial Release requires EXTERNAL_REPORTING_ENABLED=true so AppsFlyer standard reporting remains enabled."
    }
}

// Keep the package identifier bound to the PSSDK content license.
val formalApplicationId = "com.rocketfire.novdrama"

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dramaflow.app"
    compileSdk = 36

    defaultConfig {
        applicationId = formalApplicationId
        minSdk = 26
        targetSdk = 36
        versionCode = 100
        versionName = "1.7.5.0"

        ndk {
            // Restrict to full 16 KB-aligned arm64-v8a and armeabi-v7a ABIs required by PSSDK & Google Play.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "TOPON_APP_ID", "\"${escapeBuildConfig(debugTopOnAppId)}\"")
        buildConfigField("String", "TOPON_APP_KEY", "\"${escapeBuildConfig(debugTopOnAppKey)}\"")
        buildConfigField("String", "TOPON_REWARDED_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnRewardedPlacementId)}\"")
        buildConfigField("String", "TOPON_INTERSTITIAL_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnInterstitialPlacementId)}\"")
        buildConfigField("String", "TOPON_SPLASH_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnSplashPlacementId)}\"")
        buildConfigField("long", "TOPON_REWARDED_LOAD_TIMEOUT_MS", "${topOnRewardedLoadTimeoutMillis}L")
        buildConfigField("boolean", "TOPON_DEMO_MODE", topOnDemoMode.toString())
        buildConfigField("String", "APPSFLYER_DEV_KEY", "\"${escapeBuildConfig(debugAppsFlyerDevKey)}\"")
        buildConfigField("boolean", "SHORT_DRAMA_SDK_ENABLED", "true")
        buildConfigField("String", "SHORT_DRAMA_APP_ID", "\"${escapeBuildConfig(shortDramaAppId)}\"")
        buildConfigField("String", "SHORT_DRAMA_VOD_APP_ID", "\"${escapeBuildConfig(shortDramaVodAppId)}\"")
        buildConfigField("String", "SHORT_DRAMA_LICENSE_ASSET", "\"${escapeBuildConfig(shortDramaLicenseAsset)}\"")
        buildConfigField("String", "SHORT_DRAMA_SECURITY_KEY", "\"${escapeBuildConfig(shortDramaSecurityKey)}\"")
        buildConfigField("boolean", "ANALYTICS_DEBUG", analyticsDebug.toString())
        buildConfigField("boolean", "EXTERNAL_REPORTING_ENABLED", externalReportingEnabled.toString())
        buildConfigField("boolean", "RELEASE_AB_ROUTING_ENABLED", releaseAbRoutingEnabled.toString())
        buildConfigField("boolean", "LOCAL_AUDIT_ENABLED", "false")
        resValue("string", "app_name", "NovelDrama")
        buildConfigField("String", "REWARDS_API_BASE_URL", "\"${escapeBuildConfig(rewardsApiBaseUrl)}\"")
        manifestPlaceholders["ADMOB_APP_ID"] = debugAdmobAppId
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "SCREENSHOT_PROTECTION_ENABLED", "false")
            buildConfigField("boolean", "LOCAL_AUDIT_ENABLED", "true")
            buildConfigField("String", "TOPON_APP_ID", "\"${escapeBuildConfig(debugTopOnAppId)}\"")
            buildConfigField("String", "TOPON_APP_KEY", "\"${escapeBuildConfig(debugTopOnAppKey)}\"")
            buildConfigField("String", "TOPON_REWARDED_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnRewardedPlacementId)}\"")
            buildConfigField("String", "TOPON_INTERSTITIAL_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnInterstitialPlacementId)}\"")
            buildConfigField("String", "TOPON_SPLASH_PLACEMENT_ID", "\"${escapeBuildConfig(debugTopOnSplashPlacementId)}\"")
            buildConfigField("String", "APPSFLYER_DEV_KEY", "\"${escapeBuildConfig(debugAppsFlyerDevKey)}\"")
            manifestPlaceholders["ADMOB_APP_ID"] = debugAdmobAppId
        }
        release {
            buildConfigField("boolean", "SCREENSHOT_PROTECTION_ENABLED", "true")
            buildConfigField("boolean", "LOCAL_AUDIT_ENABLED", "false")
            // Commercial release always uses formal Google ID Info credentials, never test/demo IDs.
            buildConfigField("String", "TOPON_APP_ID", "\"${escapeBuildConfig(partnerTopOnAppId)}\"")
            buildConfigField("String", "TOPON_APP_KEY", "\"${escapeBuildConfig(partnerTopOnAppKey)}\"")
            buildConfigField("String", "TOPON_REWARDED_PLACEMENT_ID", "\"${escapeBuildConfig(partnerTopOnRewardedPlacementId)}\"")
            buildConfigField("String", "TOPON_INTERSTITIAL_PLACEMENT_ID", "\"${escapeBuildConfig(partnerTopOnInterstitialPlacementId)}\"")
            buildConfigField("String", "TOPON_SPLASH_PLACEMENT_ID", "\"${escapeBuildConfig(partnerTopOnSplashPlacementId)}\"")
            buildConfigField("String", "APPSFLYER_DEV_KEY", "\"${escapeBuildConfig(partnerAppsFlyerDevKey)}\"")
            buildConfigField("boolean", "TOPON_DEMO_MODE", "false")
            buildConfigField("boolean", "ANALYTICS_DEBUG", "false")
            buildConfigField("boolean", "RELEASE_AB_ROUTING_ENABLED", "true")
            buildConfigField("String", "REWARDS_API_BASE_URL", "\"${escapeBuildConfig(rewardsApiBaseUrl)}\"")
            manifestPlaceholders["ADMOB_APP_ID"] = partnerAdmobAppId
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures { buildConfig = true }
    sourceSets {
        getByName("debug").java.srcDir("src/debug/kotlin")
        getByName("release").java.srcDir("src/release/kotlin")
    }
    packaging {
        jniLibs { useLegacyPackaging = false }
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation("androidx.core:core-splashscreen:1.0.1")

    // TopOn mediation core + exact 6 configured networks:
    // Mintegral, Pangle, UnityAds, Liftoff(Vungle), Kwai Network, AdMob.
    implementation("com.anythink.sdk:core-tpn:6.6.21")

    // 1. AdMob
    implementation("com.anythink.sdk:adapter-tpn-admob:25.4.0.1.1")
    implementation("com.google.android.gms:play-services-ads:25.4.0")

    // 2. Pangle
    implementation("com.anythink.sdk:adapter-tpn-pangle:8.1.0.3.1.0")
    implementation("com.pangle.global:pag-sdk:8.1.0.3")

    // 3. Mintegral
    implementation("com.anythink.sdk:adapter-tpn-mintegral:17.1.71.1.0")
    implementation("com.mbridge.msdk.oversea:mbridge_android_sdk:17.1.71")

    // 4. UnityAds
    implementation("com.anythink.sdk:adapter-tpn-unityads:4.20.0.1.0")
    implementation("com.unity3d.ads:unity-ads:4.20.1")

    // 5. Liftoff (Vungle)
    implementation("com.anythink.sdk:adapter-tpn-vungle:7.7.7.1.0")
    implementation("com.vungle:vungle-ads:7.7.7")

    // 6. Kwai Network
    implementation("com.anythink.sdk:adapter-tpn-kwai:1.2.26.1.0")
    implementation("io.github.kwainetwork:adApi:1.2.26")
    implementation("io.github.kwainetwork:adImpl:1.2.26")

    implementation("com.google.android.material:material:1.2.1")
    implementation("androidx.annotation:annotation:1.2.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.google.android.gms:play-services-ads-identifier:18.0.1")

    // Attribution and standard Ad Revenue reporting (AppsFlyer only; Firebase removed).
    implementation("com.appsflyer:af-android-sdk:6.17.5")

    // Dramaverse short-drama catalog & player SDK (v2.1.0.1 mandatory compliance baseline).
    implementation("com.bytedance.dramaverse:pssdk:2.1.0.1")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("io.coil-kt:coil:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
}
