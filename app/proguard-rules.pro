# ---------------------------------------------------------------------------
# GalNook-Miuix R8 rules
# ---------------------------------------------------------------------------

# org.json accesses fields through reflection.
-keep class org.json.** { *; }

# Coil 3 network layer.
-keep class coil3.** { *; }
-dontwarn coil3.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep line numbers for crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Supabase / EncryptedSharedPreferences (Tink) reference compile-time-only
# errorprone annotations.
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi

# kotlinx.serialization used by Supabase session models.
-keepclassmembers class io.github.jan.supabase.** { *; }
-keepclassmembers class top.youzix.gal.data.EncryptedSessionManager { *; }

# Miuix + Compose runtime: keep the public design-system surface intact so
# reflection-based tooling (and @Stable/@Immutable metadata) survives R8.
-keep class top.yukonga.miuix.** { *; }
-dontwarn top.yukonga.miuix.**
