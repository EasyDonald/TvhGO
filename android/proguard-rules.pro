# R8 full-mode optimization for TvhGO (Jetpack Compose)
-allowaccessmodification
-repackageclasses 'o'

# Keep Media3 FFmpeg audio renderer and GL VideoFrameProcessor loaded via reflection
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.effect.DefaultVideoFrameProcessor$Factory** { *; }
-keep class androidx.media3.effect.PreviewingSingleInputVideoGraph$Factory** { *; }
-keep class androidx.media3.effect.SingleInputVideoGraph$Factory** { *; }

# Keep minimal line numbers for crash stack traces
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

# Strip verbose/debug Android log calls (keep AppLog for in-app log viewer)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Remove Kotlin Intrinsics null-check strings in release builds
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    static void checkNotNullParameter(java.lang.Object, java.lang.String);
    static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
}
