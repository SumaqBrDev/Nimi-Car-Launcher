# Technology Stack

> **In development:** the optional account feature (Google sign-in through Firebase Auth, the Cloud Firestore monthly navigation counter, and PostHog user identification and the `nav_destination_requested` event) is being built and its code is not yet in this repository. Everything marked *(in development)* below describes that planned design.

Versions below are taken from `gradle/libs.versions.toml`, `app/build.gradle.kts`, `build.gradle.kts` and the Gradle wrapper.

Related documents: [FUNCTIONAL_SPEC.md](FUNCTIONAL_SPEC.md), [ARCHITECTURE.md](ARCHITECTURE.md).

## 1. Languages, SDK levels and build tooling

| Item | Value | Notes |
| --- | --- | --- |
| Language | Kotlin 2.2.20 | Compose compiler through the `org.jetbrains.kotlin.plugin.compose` plugin (same version) |
| UI toolkit | Jetpack Compose (BOM 2025.09.00) with Material 3 | `buildFeatures.compose = true` |
| JVM target | Java 17 | `sourceCompatibility`, `targetCompatibility` and Kotlin `jvmTarget` are all 17 |
| Core library desugaring | Enabled (`desugar_jdk_libs_nio` 2.1.5) | Required by the Navigation SDK; also provides `java.time` on older Android versions |
| Android Gradle Plugin | 8.13.2 | |
| Gradle | 8.13 | From `gradle-wrapper.properties` |
| Google Services plugin *(in development)* | 4.4.4 | Applied only when `app/google-services.json` exists |
| `compileSdk` / `targetSdk` | 36 / 36 | |
| `minSdk` | 29 (Android 10) | One APK covers Android 10 through 16 |
| `applicationId` / `namespace` | `com.antigravity.nimilauncher` | |
| Version | `versionName` 1.0.0, `versionCode` 1 | |
| Native ABIs | `arm64-v8a`, `armeabi-v7a`; `x86`, `x86_64` only with `-PemulatorAbi` | Head units are ARM |
| Build features | `compose`, `buildConfig` | `BuildConfig` carries the injected keys |
| Repositories | Google and Maven Central only | `FAIL_ON_PROJECT_REPOS` |
| Project layout | Single module `:app` (root project `antigravity-car-launcher`) | No product flavors |
| Release shrinking | R8 minification and resource shrinking on | `proguard-android-optimize.txt` plus `proguard-rules.pro` |
| Lint | `abortOnError = false`, `checkReleaseBuilds = false` | Run with `gradlew lintDebug` |
| Required to build | JDK 17 (the Android Studio JBR works), Android SDK with `platforms;android-36` and `build-tools;36.0.0` | |
| Compiler flag | `-Xskip-metadata-version-check` | Places 6.x ships `.kotlin_module` files from a newer Kotlin; only its Java API is used |
| Gradle properties | `org.gradle.jvmargs=-Xmx3g`, `org.gradle.vfs.watch=false`, `org.gradle.caching=false`, `android.useAndroidX=true`, `android.nonTransitiveRClass=true` | The VFS watcher is disabled because the path lives under OneDrive |

## 2. Libraries

All libraries are declared in the version catalog `gradle/libs.versions.toml` and consumed from `app/build.gradle.kts`.

### 2.1 AndroidX and Compose

| Library | Version | Why it is used |
| --- | --- | --- |
| `androidx.core:core-ktx` | 1.17.0 | Kotlin extensions, `ContextCompat`, `NotificationCompat`, `ServiceCompat`, window insets controller |
| `androidx.activity:activity-compose` | 1.11.0 | `ComponentActivity.setContent`, `BackHandler`, permission and result launchers in composables |
| `androidx.lifecycle:lifecycle-runtime-compose` | 2.9.4 | `collectAsStateWithLifecycle()` for every `StateFlow` in the UI |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | 2.9.4 | `viewModel()` in composables; `AndroidViewModel` with `viewModelScope` |
| `androidx.datastore:datastore-preferences` | 1.1.7 | Settings, Spotify tokens and radio library (three Preferences DataStores) |
| `androidx.compose:compose-bom` | 2025.09.00 | Aligns the Compose artifact versions |
| `androidx.compose.ui:ui`, `ui-graphics` | via BOM | Core Compose UI and drawing (canvas cards, gauges, road view, starfield) |
| `androidx.compose.foundation:foundation` | via BOM | Layouts, `HorizontalPager`, gestures, lazy lists |
| `androidx.compose.material3:material3` | via BOM | Icon and text primitives; the visual style itself is a custom palette system |
| `androidx.compose.material:material-icons-extended` | via BOM | Icon set used in the main bar, cards and settings |
| `androidx.browser:browser` | 1.9.0 | Custom Tabs for the Spotify consent page |
| `androidx.palette:palette` | 1.0.0 | Dominant colour of album art for the now-playing card |
| `androidx.webkit:webkit` | 1.14.0 | WebView dark-mode controls (`ALGORITHMIC_DARKENING`, force dark) in the Web screen |

### 2.2 Media

| Library | Version | Why it is used |
| --- | --- | --- |
| `androidx.media3:media3-exoplayer` | 1.8.0 | Player for local files and radio streams |
| `androidx.media3:media3-exoplayer-hls` | 1.8.0 | HLS radio streams |
| `androidx.media3:media3-session` | 1.8.0 | `MediaSessionService` / `MediaSession` / `MediaController`: background playback and the system media notification |

### 2.3 Kotlin coroutines

| Library | Version | Why it is used |
| --- | --- | --- |
| `kotlinx-coroutines-android` | 1.10.2 | Coroutines, `Flow` and `StateFlow` across every layer; `Dispatchers.Main` |
| `kotlinx-coroutines-play-services` *(in development)* | 1.10.2 | `Task.await()` for Firebase calls |

### 2.4 Google Play services, Maps and Firebase (Firebase and Credential Manager rows: in development)

| Library | Version | Why it is used |
| --- | --- | --- |
| `com.google.android.gms:play-services-location` | 21.3.0 | Fused location provider, one source of the location ranking |
| `com.google.android.libraries.navigation:navigation` | 7.9.1 | Built-in map and turn-by-turn guidance (bundles the Maps SDK, so `play-services-maps` is excluded) |
| `com.google.android.libraries.places:places` | 6.1.0 | Places API (New): autocomplete, details, nearby and text search |
| `com.google.firebase:firebase-bom` *(in development)* | 35.2.0 | Aligns Firebase artifact versions |
| `firebase-auth` *(in development)* | via BOM | Firebase session for the signed-in Google account |
| `firebase-firestore` *(in development)* | via BOM | Per-user monthly navigation destination counter |
| `androidx.credentials:credentials` *(in development)* | 1.6.0 | Credential Manager API |
| `androidx.credentials:credentials-play-services-auth` *(in development)* | 1.6.0 | Credential Manager provider backed by Play services |
| `com.google.android.libraries.identity.googleid:googleid` *(in development)* | 1.2.1 | "Sign in with Google" option and ID token parsing |

### 2.5 Analytics and build-time support

| Library | Version | Why it is used |
| --- | --- | --- |
| `com.posthog:posthog-android` | 4.1.0 | Optional product analytics; started only when a key is configured |
| `com.android.tools:desugar_jdk_libs_nio` | 2.1.5 | Core library desugaring (`coreLibraryDesugaring`) |
| `junit:junit` (`testImplementation`) | 4.13.2 | Local JVM unit tests in `app/src/test` |

Not used (verified in `app/build.gradle.kts`): no dependency injection framework, no Room, no Retrofit/OkHttp, no image-loading library, no JSON library beyond `org.json`, no mocking framework or Robolectric. HTTP is done with `HttpURLConnection`, artwork is loaded by a small in-app component (`ArtImage`) using `HttpURLConnection` and `BitmapFactory`.

## 3. External services and APIs

| Service | Used for | Authentication | Endpoint / SDK |
| --- | --- | --- | --- |
| Google Navigation SDK for Android | In-app map and guidance | Maps Platform API key; user accepts Google terms in-app | SDK |
| Maps SDK for Android | Map rendering (bundled in the Navigation SDK) | Same API key | SDK |
| Places API (New) | Autocomplete, details, nearby search, text search | Same API key | Places SDK 6.1.0 |
| Spotify Accounts and Web API | Library, search and playback requests | OAuth 2.0 Authorization Code with PKCE (client id only, no secret) | `accounts.spotify.com`, `api.spotify.com/v1` |
| Radio Browser | Internet radio directory | None; identifies with the `NimiLauncher/1.0` user agent | `all.api.radio-browser.info` (mirror discovery), `de1.api.radio-browser.info` fallback |
| Open-Meteo | Current weather | None | `api.open-meteo.com/v1/forecast` |
| ipapi.co, ipwho.is | IP geolocation fallback and radio country | None | `ipapi.co/json/`, then `ipwho.is/` |
| Firebase Authentication *(in development)* | Google sign-in session | Firebase project configuration (`google-services.json`) | Firebase SDK |
| Cloud Firestore *(in development)* | `navUsage/{uid}` monthly counter | Firebase Auth user; access enforced by `firestore.rules` | Firebase SDK; `firebase.json` targets the default database |
| PostHog | Product analytics | Project API key from `local.properties` | `posthog.host` (default `https://us.i.posthog.com`) |
| Google (web) | Default page and search in the in-app browser | None | `https://www.google.com/` |

## 4. Secrets and configuration handling

Nothing secret is stored in the repository, in `BuildConfig` defaults or in this documentation.

| Secret or config | Where it lives | How it reaches the app | If absent |
| --- | --- | --- | --- |
| Maps / Navigation / Places API key | `MAPS_API_KEY` in `local.properties`, else the `MAPS_API_KEY` environment variable | Manifest placeholder (`com.google.android.geo.API_KEY`) and `BuildConfig.MAPS_API_KEY` | Build succeeds; the app shows a "key missing" notice and uses external navigation apps |
| Spotify client id | `SPOTIFY_CLIENT_ID` in `local.properties`, else the environment variable | `BuildConfig.SPOTIFY_CLIENT_ID` | Spotify browsing is disabled; media-session controls still work |
| PostHog key and host | `posthog.apiKey`, `posthog.host` in `local.properties` | `BuildConfig.POSTHOG_API_KEY`, `POSTHOG_HOST` | Analytics SDK is never started |
| Firebase configuration *(in development)* | `app/google-services.json` (git-ignored) | Google Services plugin, applied only if the file exists | Account and usage features are inactive; sign-in reports "not available in this build" |
| Release signing | `keystore.properties` in the project root plus a keystore file outside the repository | `signingConfigs.release` reads `storeFile`, `storePassword`, `keyAlias`, `keyPassword` | `assembleRelease` produces an unsigned APK |
| Firebase CLI project binding *(in development)* | `.firebaserc` in the project root | Used only by the Firebase CLI to deploy `firestore.rules`; contents are not reproduced here | Not needed to build the app |

Rules followed:

- `.gitignore` covers `local.properties`, `keystore.properties`, `*.jks`, `*.keystore`, `app/google-services.json` and Firebase debug logs.
- A Maps key that is embedded in an APK can be extracted, so it must be restricted in Google Cloud to the package name, the SHA-1 of every signing keystore and the three required APIs. Get the SHA-1 values with `gradlew signingReport`.
- The Spotify flow ships no client secret by design (PKCE).
- Analytics identifies users only by the opaque Firebase uid, never by email.

## 5. Development tooling

| Tool | Use |
| --- | --- |
| Gradle wrapper (`gradlew`, `gradlew.bat`) | `assembleDebug`, `assembleRelease`, `bundleRelease`, `lintDebug`, `signingReport` |
| Android Studio (JBR 17) | IDE and JDK |
| Android SDK | `platforms;android-36`, `build-tools;36.0.0`, platform tools (`adb`) |
| Android emulator | Testing with `-PemulatorAbi` so x86 native libraries are packaged |
| `keytool` | Creating the release keystore |
| Firebase CLI *(in development)* | Deploying `firestore.rules` and indexes (`firebase.json`, `firestore.indexes.json`) |
| Git | Source control; `CHANGELOG.md` follows Keep a Changelog and Semantic Versioning |

## 6. Licensing

Dual licensed: GNU AGPL v3.0 with an additional permission that allows linking with Google's proprietary SDKs (see `LICENSE` and `LICENSE-EXCEPTION.md`), or a commercial license (see `COMMERCIAL_LICENSE.md`). Contributions are covered by the contributor license agreement in `CONTRIBUTING.md`.
