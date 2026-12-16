# Add project specific ProGuard rules here.
# Keep Compose metadata
-keepnames class androidx.compose.ui.text.font.FontFamily {
    <fields>;
}

-keepnames class androidx.compose.material3.* {
    <fields>;
}

# Keep OkHttp classes
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**

# App code: keep per sicurezza (ViewModel, Navigation, factory)
-keep class com.mytv.** { *; }

# OkHttp optional TLS providers
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep JSON parsing
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# Keep Coroutines
-keepnames class kotlinx.coroutines.internal.* { <fields>; }
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler { <fields>; }

# Media3 / ExoPlayer: le regole consumer sono incluse nelle librerie
-dontwarn androidx.media3.**
