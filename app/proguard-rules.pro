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

# Keep native method names so JNI symbols still resolve.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# MusicBoxEngine is referenced by JNI symbol names.
-keep class com.yuan.musicbox.audio.MusicBoxEngine { *; }

# VuLevel is constructed and populated through JNI reflection.
-keep class com.yuan.musicbox.model.VuLevel { *; }
-keepclassmembers class com.yuan.musicbox.model.VuLevel {
    float rmsDb;
    float peakDb;
    float peakHoldDb;
}

# Keep line numbers for crash reports.
-keepattributes SourceFile,LineNumberTable