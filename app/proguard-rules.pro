-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**

-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**
-keep class com.grack.nanojson.** { *; }
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**

-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

-keep class androidx.media3.session.** { *; }

-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

-keep class com.zann.music.playback.cast.CastOptionsProvider { *; }

-keepattributes JavascriptInterface
-keepclassmembers class com.zann.music.ui.screens.zanntube.** {
    @android.webkit.JavascriptInterface <methods>;
}

# Audio Lab: kode native (JNI) memanggil dan dipanggil berdasarkan nama kelas
-keep class com.zann.zlys.eq.mixer.MixerNative { *; }
-keep class com.zann.zlys.eq.stage.StageNative { *; }

# Voice chat Live Room (LiveKit + WebRTC)
-keep class livekit.** { *; }
-keep class io.livekit.** { *; }
-dontwarn livekit.org.jni_zero.**
-dontwarn javax.sip.**
-dontwarn gov.nist.**
-dontwarn javax.naming.**
