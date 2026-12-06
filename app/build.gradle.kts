import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// ---------------------------------------------------------------------------
// Optional local config (NOT committed):
//   local.properties     -> service endpoints (Supabase / Worker / metadata)
//   keystore.properties  -> release signing (CI creates it from repository secrets)
// ---------------------------------------------------------------------------
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

val releaseStoreFile = keystoreProps.getProperty("storeFile")
val releaseSigningConfigured = !releaseStoreFile.isNullOrBlank() &&
    releaseStoreFile.let { rootProject.file(it).isFile } &&
    keystoreProps.getProperty("storePassword")?.isNotBlank() == true &&
    keystoreProps.getProperty("keyAlias")?.isNotBlank() == true &&
    keystoreProps.getProperty("keyPassword")?.isNotBlank() == true

fun config(key: String, env: String): String =
    (System.getenv(env) ?: localProps.getProperty(key) ?: "").trim()

val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

android {
    namespace = "top.youzix.gal"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "top.youzix.gal"
        minSdk = 28
        targetSdk = 37
        versionCode = ciRunNumber ?: 1
        versionName = "2.0.0"

        // Service endpoints are injected at build time; blank means the related
        // feature stays disabled (see data/SupabaseAuth.kt, data/Vndb.kt, ...).
        buildConfigField("String", "SUPABASE_URL", "\"${config("galnook.supabase.url", "GALNOOK_SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${config("galnook.supabase.key", "GALNOOK_SUPABASE_KEY")}\"")
        buildConfigField("String", "GALNOOK_WORKER_URL", "\"${config("galnook.worker.url", "GALNOOK_WORKER_URL")}\"")
        buildConfigField("String", "VNDB_URL", "\"${config("galnook.vndb.url", "GALNOOK_VNDB_URL")}\"")
        buildConfigField("String", "CNGAL_URL", "\"${config("galnook.cngal.url", "GALNOOK_CNGAL_URL")}\"")
        buildConfigField("String", "YMGAL_URL", "\"${config("galnook.ymgal.url", "GALNOOK_YMGAL_URL")}\"")
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // CI supplies a fixed keystore via secrets; local/PR builds without
            // secrets fall back to the debug key so CI stays green.
            signingConfig = if (releaseSigningConfigured) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/LICENSE*",
            "/META-INF/NOTICE*",
            "/META-INF/DEPENDENCIES",
        )
    }
}

// The original app pinned OkHttp 4.12 to satisfy its older compileSdk; keep the
// same network stack so data-layer code behaves identically.
configurations.all {
    resolutionStrategy {
        force("com.squareup.okhttp3:okhttp:${libs.versions.okhttp.get()}")
    }
}

dependencies {
    // Miuix 0.9.5-rc04 (OS4 glass design language).
    implementation(libs.miuix.ui)
    implementation(libs.miuix.material)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.squircle)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.nav)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Accounts / cloud sync.
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.storage)
    implementation(libs.ktor.client.okhttp) {
        exclude(group = "com.squareup.okhttp3", module = "okhttp-android")
    }

    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.documentfile)
    // Predictive-back event plumbing used by miuix-nav's host wiring.
    implementation(libs.androidx.navigationevent)
    implementation(libs.androidx.navigationevent.compose)

    testImplementation(libs.junit)
}
