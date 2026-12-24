import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Firebase config is git-ignored; without it the app still builds and account features stay inactive.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val posthogApiKey: String = localProps.getProperty("posthog.apiKey", "").trim()
val posthogHost: String = localProps.getProperty("posthog.host", "https://us.i.posthog.com").trim()

// Google Maps / Navigation / Places key: local.properties first, then the environment. May be blank.
val mapsApiKey: String =
    (localProps.getProperty("MAPS_API_KEY") ?: System.getenv("MAPS_API_KEY") ?: "").trim()

// Spotify Web API client id (PKCE, no secret). local.properties first, then the environment. May be blank.
val spotifyClientId: String =
    (localProps.getProperty("SPOTIFY_CLIENT_ID") ?: System.getenv("SPOTIFY_CLIENT_ID") ?: "").trim()

// Demo builds (-PdemoMode=true) swap network-only sources (Spotify, OBD) for offline fakes. Debug builds only.
val demoMode: Boolean = findProperty("demoMode") == "true"

val hasReleaseKeystore: Boolean = rootProject.file("keystore.properties").exists()
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.antigravity.nimilauncher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.antigravity.nimilauncher"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey

        // Head units are ARM; this drops the Navigation SDK's x86 native libraries.
        // Pass -PemulatorAbi to also package x86 libraries for emulator testing.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            if (project.hasProperty("emulatorAbi")) abiFilters += listOf("x86", "x86_64")
        }

        buildConfigField("String", "MAPS_API_KEY", "\"$mapsApiKey\"")
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyClientId\"")
        buildConfigField("String", "POSTHOG_API_KEY", "\"$posthogApiKey\"")
        buildConfigField("String", "POSTHOG_HOST", "\"$posthogHost\"")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "DEMO_MODE", demoMode.toString())
        }
        release {
            // Never ship demo data, even when -PdemoMode=true is passed.
            buildConfigField("boolean", "DEMO_MODE", "false")
            if (hasReleaseKeystore) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // Places 6.x ships .kotlin_module files written by Kotlin 2.4; only its Java API is used here.
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

// The Navigation SDK bundles the Maps SDK; a second copy (pulled by Places) breaks the build.
configurations.all {
    exclude(group = "com.google.android.gms", module = "play-services-maps")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.palette)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.posthog.android)
    implementation(libs.play.services.location)
    implementation(libs.androidx.webkit)
    implementation(libs.google.navigation)
    implementation(libs.google.places)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.googleid)
    implementation(libs.kotlinx.coroutines.play.services)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
    constraints {
        // Firestore, Places and Media3 still request older releases affected by CVE-2026-102554.
        implementation(libs.guava)
    }
    testImplementation(libs.junit)
}
