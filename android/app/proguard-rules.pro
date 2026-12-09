-keep class androidx.startup.** { *; }
-keep class androidx.datastore.preferences.core.PreferenceDataStoreFactory { *; }

# Short-drama content SDK public API and player reflection entry points.
-keep class com.bytedance.sdk.shortplay.** { *; }
-dontwarn com.bytedance.sdk.shortplay.**
-keep class com.ss.ttvideoengine.** { *; }
-dontwarn com.ss.ttvideoengine.**

# Optional PSSDK modules not invoked by the pure short-drama player.
-dontwarn android.os.SystemProperties
-dontwarn com.bytedance.bmf_mods_api.**
-dontwarn com.bytedance.bmf_mods_lite_api.**
-dontwarn com.bytedance.bpea.basics.**
-dontwarn com.bytedance.crash.**
-dontwarn com.google.android.exoplayer2.**
-dontwarn com.ss.ttm.utils.**
-dontwarn com.ss.ugc.clientai.core.api.**

-keep class com.dramaflow.app.local.** { *; }
