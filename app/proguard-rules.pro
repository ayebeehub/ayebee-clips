# OpenCV Java wrappers & native JNI callbacks
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Keep enum values() / valueOf() used for persisted ScanMode, ThemeMode, and PhotoFilter names
-keepclassmembers enum me.ayebee.sop.model.* {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve line numbers for clean crash traces (no network reporting)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# CameraX / AndroidX optional transitive warnings
-dontwarn androidx.camera.**
-dontwarn androidx.media3.**
-dontwarn com.google.common.**
