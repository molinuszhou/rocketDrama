-keep class androidx.startup.** { *; }
-keep class androidx.datastore.preferences.core.PreferenceDataStoreFactory { *; }

# Dramaverse PSSDK 2.1.0.1 & BytePlus VOD 1.52.200.1 official keep rules.
-dontwarn android.os.SystemProperties
-keep class com.bytedance.** { *; }
-dontwarn com.bytedance.**
-keep class com.ss.ttm.** { *; }
-dontwarn com.ss.ttm.**
-keep class com.ss.ttvideoengine.** { *; }
-dontwarn com.ss.ttvideoengine.**
-keep class com.ss.mediakit.** { *; }
-dontwarn com.ss.mediakit.**
-keep class com.ss.texturerender.** { *; }
-dontwarn com.ss.texturerender.**
-keep class com.ss.vcbkit.** { *; }
-dontwarn com.ss.vcbkit.**
-keep class com.pandora.ttlicense2.** { *; }
-dontwarn com.pandora.ttlicense2.**
-keep class com.pandora.common.applog.** { *; }
-dontwarn com.pandora.common.applog.**
-keep class com.pandora.vod.VodSDK { *; }
-dontwarn com.pandora.vod.**
-keep class com.bytertc.volcbaselog.VolcBaseLogConfig { *; }
-keep class com.bytertc.volcbaselog.VolcBaseLogNative { *; }
-dontwarn com.bytertc.volcbaselog.**

# Optional ByteDance modules not invoked by the pure short-drama player.
-dontwarn com.bytedance.bmf_mods_api.**
-dontwarn com.bytedance.bmf_mods_lite_api.**
-dontwarn com.bytedance.bpea.basics.**
-dontwarn com.bytedance.crash.**
-dontwarn com.google.android.exoplayer2.**
-dontwarn com.ss.ugc.clientai.core.api.**

-keep class com.dramaflow.app.local.** { *; }
