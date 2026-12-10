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

fun escapeBuildConfig(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")

val shortDramaAppId = integrationValue("SHORT_DRAMA_APP_ID")
val shortDramaVodAppId = integrationValue("SHORT_DRAMA_VOD_APP_ID")
val shortDramaLicenseAsset = integrationValue("SHORT_DRAMA_LICENSE_ASSET")
val shortDramaSecurityKey = integrationValue("SHORT_DRAMA_SECURITY_KEY")

val releaseRequested = gradle.startParameter.taskNames.any { task ->
    val normalized = task.lowercase()
    normalized.contains("release") ||
        normalized.substringAfterLast(':') in setOf("assemble", "bundle", "build")
}
if (releaseRequested) {
    val missing = listOf(
        "SHORT_DRAMA_APP_ID" to shortDramaAppId,
        "SHORT_DRAMA_VOD_APP_ID" to shortDramaVodAppId,
        "SHORT_DRAMA_LICENSE_ASSET" to shortDramaLicenseAsset,
        "SHORT_DRAMA_SECURITY_KEY" to shortDramaSecurityKey,
    ).filter { (_, value) -> value.isBlank() }.map { (name, _) -> name }
    check(missing.isEmpty()) { "Release build requires short-drama SDK configuration: ${missing.joinToString()}" }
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
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            // PSSDK only ships full native libs for arm64-v8a (16 KB aligned) and armeabi-v7a;
            // exclude incomplete/4 KB transitive x86_64, x86, and armeabi stubs.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("boolean", "SHORT_DRAMA_SDK_ENABLED", "true")
        buildConfigField("String", "SHORT_DRAMA_APP_ID", "\"${escapeBuildConfig(shortDramaAppId)}\"")
        buildConfigField("String", "SHORT_DRAMA_VOD_APP_ID", "\"${escapeBuildConfig(shortDramaVodAppId)}\"")
        buildConfigField("String", "SHORT_DRAMA_LICENSE_ASSET", "\"${escapeBuildConfig(shortDramaLicenseAsset)}\"")
        buildConfigField("String", "SHORT_DRAMA_SECURITY_KEY", "\"${escapeBuildConfig(shortDramaSecurityKey)}\"")
        resValue("string", "app_name", "NovelDrama")
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "SCREENSHOT_PROTECTION_ENABLED", "false")
        }
        release {
            buildConfigField("boolean", "SCREENSHOT_PROTECTION_ENABLED", "true")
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
    packaging {
        jniLibs { useLegacyPackaging = false }
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.2.1")
    implementation("androidx.annotation:annotation:1.2.0")

    // Pure short-drama catalog and player SDK (no ad or reward SDKs).
    implementation("com.bytedance.dramaverse:pssdk:1.8.0.0")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("io.coil-kt:coil:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
}
