# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Whisper.cpp JNI bridge: native method names must stay stable so the loaded
# .so can resolve them, and the bridge class must survive full-mode R8.
-keep class com.pranshulgg.recordmaster.core.stt.WhisperEngine { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# jaudiotagger discovers tag readers/writers reflectively; keep the whole API.
-keep class org.jaudiotagger.** { *; }
-keep interface org.jaudiotagger.** { *; }

# jaudiotagger and the bundled FLAC encoder also contain desktop-only
# AWT/ImageIO/Sound/Swing references that do not exist on Android. These paths
# are never used at runtime, so suppress their missing-JDK-class warnings while
# keeping the Android-relevant library code above.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.sound.sampled.**
-dontwarn javax.swing.**