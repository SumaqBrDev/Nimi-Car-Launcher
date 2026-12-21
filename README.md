# Nimi Car Launcher

[![CI](https://github.com/SumaqBrDev/Nimi-Car-Launcher/actions/workflows/ci.yml/badge.svg)](https://github.com/SumaqBrDev/Nimi-Car-Launcher/actions/workflows/ci.yml)

Original Android car-head-unit launcher by Antigravity. Kotlin, Jetpack Compose, Media3. Every feature is free: no ads, billing or license checks. Dual-licensed: [GNU AGPL v3.0](LICENSE) or a [commercial license](COMMERCIAL_LICENSE.md).

Package `com.antigravity.nimilauncher` · minSdk 29 (Android 10 or newer) · targetSdk/compileSdk 36 · landscape-first, portrait supported. One APK covers Android 10 through 16.

## Features

In-app Google map with place search, nearby categories and turn-by-turn navigation (needs a Maps API key), dashboard (GPS speedometer, moving-time trip timer, compass, clock, Open-Meteo weather, as-you-type destination suggestions), phone (dialer + contacts + Bluetooth status), app drawer with a reorderable dock, navigation shortcuts (Maps, Waze, any app, saved Home/Work), open-at-start apps, keep-screen-on, brightness control, settings with a permissions panel. English and Spanish UI.

- **Music hub** with four sources: internet **Radio**, **Spotify**, **Local** files and **Now playing** (any app with a media session). Home and Search rows, a now-playing card and a tile grid. The last source is remembered.
- **Radio** (Radio Browser, free, no key): stations of your country sorted by popularity, votes, name, recently changed or nearby, search by name, browse by country or genre, liked and recent stations, buffering and error states, background playback with the system media notification (MP3, AAC, HLS).
- **Spotify**: playback controls, seek and now playing follow the Spotify app's media session; library browsing (Liked Songs, playlists, albums, search) uses the Spotify Web API. The now-playing card takes the dominant colour of the album art.
- **Themes**: eleven palettes (Light, Dark, Frost, Sunset, Polar, Forest Night, Deep Ocean, Blossom, Espresso, Onyx, Fern) with preview cards, optional accent override, and auto modes (follow system or sunrise/sunset) that switch between your chosen light and dark theme. The navigation map follows the theme (day/night). Optional starfield background.
- **Home layouts**: Classic 1 (the original design), Classic 2, Map first, Minimal, Media, Dock and Rail, plus Standard or Gauge card styles and a Trip computer or Road view trip card. Settings > Appearance > Restore original design brings back the classic home in one tap.
- **Navigation extras**: speed limit sign and a lane guidance strip for the next maneuver (from the Navigation SDK), routing timeouts with clear errors.
- **Vehicle**: manual maintenance records (oil, tires, filters, battery) driven by the measured distance, and an optional OBD-II integration for ELM327 adapters (generic Bluetooth, Vgate iCar Pro BLE, Veepeak BLE, OBDLink MX+/LX) showing RPM, coolant temperature, battery voltage and intake pressure. Off by default.
- **Settings by category** (General, Appearance, Navigation, Apps, Vehicle, Workarounds, About and status) and an in-app language selector (System, English, Español). Workarounds holds diagnostics for head units that hide system pages.
- **Floating button**: a draggable round button over other apps (press and hold to drag, tap to return to the launcher) and an optional floating speedometer. Settings > Floating button: Off, Home button or Speed + home.
- The 36 dp status strip (clock, GPS, Bluetooth, network) is optional and off by default; the same info is in Settings > Status.

- **Account (optional)**: Google sign-in (Settings > General > Account) backed by Firebase Auth. Signed-in users see a monthly count of billable navigation destinations, stored in Cloud Firestore (`navUsage/{uid}`, see `firestore.rules`). It needs `app/google-services.json`, which is git-ignored; without it the build works and the Account section is hidden. Nothing else in the app requires an account.

## Documentation

| Document | Contents |
| --- | --- |
| [Functional specification](docs/FUNCTIONAL_SPEC.md) | Purpose, target device, every feature by screen, permissions, fallbacks and edge cases |
| [Architecture](docs/ARCHITECTURE.md) | Layers, state management, navigation, services, integrations, persistence, build flags, diagrams |
| [Technology stack](docs/TECH_STACK.md) | Languages, SDK levels, versions, libraries and why they are used, external APIs, secrets handling |
| [Screenshots](docs/screenshots/INDEX.md) | Screenshot index of the main screens |

Also see [CHANGELOG.md](CHANGELOG.md) and [CONTRIBUTING.md](CONTRIBUTING.md).

## Screenshots

Captured screens are indexed in [docs/screenshots](docs/screenshots/INDEX.md).

## Build

Requirements: JDK 17 (Android Studio JBR works) and the Android SDK with `platforms;android-36` and `build-tools;36.0.0`.

1. Create `local.properties` in the project root (it is git-ignored):

   ```properties
   sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk
   posthog.apiKey=
   MAPS_API_KEY=
   SPOTIFY_CLIENT_ID=
   posthog.host=https://us.i.posthog.com
   ```

2. Build the debug APK:

   ```bash
   ./gradlew assembleDebug      # Windows: gradlew.bat assembleDebug
   ```

   Output: `app/build/outputs/apk/debug/app-debug.apk`. Run `./gradlew lintDebug` for lint.

### Running tests

```bash
./gradlew :app:testDebugUnitTest
```

Local JVM unit tests (JUnit 4, no emulator needed, no Android stand-ins) cover the pure logic: speed derivation and the phantom-speed guard (`SpeedDeriver`), trip distance accumulation (`TripTracker`), the pure-Kotlin distance helper (`GeoMath`, checked against published city-pair distances), ELM327/OBD-II response parsing including truncated, garbage and error replies (`Elm327Parser`), day/night calculation (`SunCalc`), and the formatting helpers (distance, remaining time, clock and duration, including decimal-comma locales). UI, ViewModels and the Navigation SDK integration are not covered by automated tests.

The same command plus `:app:assembleDebug` runs on every push and pull request to `main` in GitHub Actions (`.github/workflows/ci.yml`); it needs no secrets, and test reports are uploaded as an artifact when it fails.

The project path contains spaces and lives under OneDrive. `org.gradle.vfs.watch=false` is set in `gradle.properties` to avoid file-watcher problems there.

## PostHog analytics

The `posthog-android` SDK is included. It starts in `App.onCreate` only when `BuildConfig.POSTHOG_API_KEY` is non-empty. Both values come from `local.properties`:

| Key | Default |
| --- | --- |
| `posthog.apiKey` | empty (analytics disabled) |
| `posthog.host` | `https://us.i.posthog.com` |

An empty key disables analytics; the app works the same. Never commit a real key.

## Spotify setup

Playback controls and now playing work with no setup (enable notification access for the app). Browsing your library needs a free Spotify developer app:

1. Open <https://developer.spotify.com/dashboard> and create an app (any name; choose the Web API).
2. In the app settings add the redirect URI `nimilauncher://spotify-callback`.
3. Copy the app's **Client ID** into `local.properties` as `SPOTIFY_CLIENT_ID=<id>` and rebuild.
4. Open Music > Spotify and tap **Connect Spotify**. The consent page opens in a Custom Tab and returns to the launcher.

The sign-in uses Authorization Code with PKCE (no client secret) and the scopes `user-library-read`, `playlist-read-private`, `playlist-read-collaborative`, `user-read-playback-state`, `user-modify-playback-state` and `user-read-currently-playing`. Tapping a tile asks Spotify to play it on the active (or phone) device; without Premium or an active device the Spotify app opens on that item instead. In development mode Spotify only lets accounts you add under User Management sign in. With a blank client id the Spotify source explains these steps and still shows the media-session controls.

## Setup on the head unit

1. Install the APK and open it, then Settings > "Set as default launcher".
2. Grant permissions from Settings > Permissions (each feature also shows an inline "grant" button).
3. For the media widget, enable notification access for the app.

## Location fallback order

Position comes from GPS first, then Google fused location, then Wi-Fi or mobile network, and finally the public IP address when nothing else is available. Speed and bearing only ever come from GPS-class sources. The radio's country comes from the IP lookup, then the device locale.

## Permissions

| Permission | Used for |
| --- | --- |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | GPS speed, weather position, sunrise/sunset theme |
| `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (Android 10-12L) | Local music library |
| `READ_CONTACTS`, `CALL_PHONE` | Contacts list and placing calls |
| `BLUETOOTH_CONNECT` (Android 12+) / `BLUETOOTH`, `BLUETOOTH_ADMIN` (Android 10-11) | Connected-device name in the status bar and phone screen |
| `POST_NOTIFICATIONS` (Android 13+ only) | Foreground-service notifications (media, overlay) |
| Notification access (listener) | Reading active media sessions |
| `SYSTEM_ALERT_WINDOW` | Floating button and speedometer, and starting apps from the background |
| `WRITE_SETTINGS` | Optional system brightness slider |
| `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Overlay service (speed readout / floating button) and music playback |
| `RECEIVE_BOOT_COMPLETED` | Open-at-start apps after boot |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Weather, radio, Spotify and status indicators |
| `WAKE_LOCK`, `VIBRATE` | Playback wake mode, haptic feedback |

Denied permissions never crash the app: the affected card shows a grant button instead.

### Permissions per Android version

| Android | Audio library | Bluetooth | Notifications |
| --- | --- | --- | --- |
| 10-11 (API 29-30) | `READ_EXTERNAL_STORAGE` (runtime) | `BLUETOOTH` and `BLUETOOTH_ADMIN` (install time, always shown as granted) | no runtime permission |
| 12-12L (API 31-32) | `READ_EXTERNAL_STORAGE` (runtime) | `BLUETOOTH_CONNECT` (runtime) | no runtime permission |
| 13+ (API 33+) | `READ_MEDIA_AUDIO` (runtime) | `BLUETOOTH_CONNECT` (runtime) | `POST_NOTIFICATIONS` (runtime) |

The Settings > Permissions panel shows the status that applies to the running version. On Android 10 the haptic tick uses the plain `Vibrator` service (`VibratorManager` is Android 12+).

## Google Maps, Navigation and Places

In-app maps, place search and turn-by-turn navigation use the **Google Navigation SDK for Android 7.9.1** (it bundles the Maps SDK, so `play-services-maps` is excluded) and the **Places SDK 6.1.0** (Places API New). Navigation needs Android 7+ (the app targets API 36 as the SDK requires) and core library desugaring, both already configured.

### 1. Google Cloud setup

1. Create a Google Cloud project with billing enabled.
2. Enable these APIs: **Navigation SDK**, **Maps SDK for Android** and **Places API (New)**.
3. Create an API key (Credentials > Create credentials > API key).
4. Restrict the key:
   - Application restriction: **Android apps**, package `com.antigravity.nimilauncher`, plus the SHA-1 of every keystore you install with (debug and release).
   - API restriction: the three APIs above only.
5. Set quotas and a budget alert (Places autocomplete and nearby search are billed per request).

Get the SHA-1 fingerprints from Gradle:

```bash
./gradlew signingReport      # Windows: gradlew.bat signingReport
```

Copy the `SHA1` of the `debug` variant (default `~/.android/debug.keystore`) and of the `release` variant (the keystore in `keystore.properties`).

### 2. Put the key in the build

Add one line to `local.properties` (git-ignored). The `MAPS_API_KEY` environment variable is used when the property is absent:

```properties
MAPS_API_KEY=your-key
```

The key is injected into the manifest (`com.google.android.geo.API_KEY`) and into `BuildConfig.MAPS_API_KEY` (used by Places). Never commit it.

### 3. Behavior without a key

The build succeeds and the app never crashes. The map page and the Navigate screen show "Google Maps API key missing — add MAPS_API_KEY to local.properties", and the destination field, Home/Work and category chips keep opening the external navigation app as before.

### 4. Using it

- Settings > Navigation: engine **Built-in (Google)** or **External app**, avoid tolls, avoid highways, show traffic, Home and Work addresses.
- The first trip asks you to accept the Google Navigation terms of service and needs precise location.
- Search a destination (map search field or the dashboard field), tap a category chip (nearby results with rating, open now and distance, plus map markers) or tap Home/Work. Selecting a result starts guidance.
- Controls: recenter, voice mute, red stop. A pill on Home returns to the map while guidance runs; in landscape the map replaces the left dashboard panel.

### Notes

- The Navigation SDK manifest adds `ACCESS_BACKGROUND_LOCATION`, `READ_GSERVICES` and related permissions; the launcher never requests background location at runtime.
- `defaultConfig` keeps only `arm64-v8a` and `armeabi-v7a` (head units are ARM), which drops the SDK's x86 native libraries. Pass `-PemulatorAbi` to Gradle (for example `./gradlew assembleDebug -PemulatorAbi`) to also package the `x86` and `x86_64` libraries for an emulator.
- Pass `-PdemoMode=true` to a debug build (for example `./gradlew assembleDebug -PdemoMode=true`) to use offline mock Spotify and OBD data for demos and screenshots. Release builds ignore the flag.
- Release builds rely on the SDK's embedded consumer R8 rules. The default `proguard-android-optimize.txt` already satisfies its requirement of not merging classes.

## Structure

```
app/src/main/java/com/antigravity/nimilauncher/
  App.kt, MainActivity.kt
  data/      DataStore settings, apps, location, weather, media sessions, MediaStore, contacts, status
  data/radio/ Radio Browser client and liked/recent store; data/spotify/ PKCE auth and Web API client
  service/   PlaybackService (Media3), OverlayService, MediaNotificationListener, BootReceiver, AutoStart
  ui/        ViewModels (StateFlow), LauncherApp, screens/ (music/ is the hub), components/, theme/
  navigation/ Navigation SDK controller, map host, Places client, turn-by-turn service
```

Data also includes `data/obd/` (ELM327 client and Bluetooth transports). `AuthRepository` and `NavUsageRepository` implement the optional account. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full package map.

## Notes

- Open-at-start launches the selected apps in order (2.5 s apart), then returns to the launcher. It needs the overlay permission so Android allows background activity starts. It runs once per process, shortly after boot.
- The overlay service (floating button / speedometer) starts only while the launcher is in the foreground (Android restricts starting location foreground services from the background), so it is not auto-started at boot. The floating button appears when the launcher stops and hides when it starts again; its position is remembered.
- Radio streams may use plain http, so the manifest allows cleartext traffic.

## Release build

Release builds are signed with a keystore that is read from `keystore.properties` in the project root. The file is git-ignored (as are `*.jks` and `*.keystore`). If it is missing, `assembleRelease` still works but produces an unsigned APK.

Create your own keystore and properties file:

```
keytool -genkeypair -v -keystore <path>/release.jks -alias <alias> \
  -keyalg RSA -keysize 4096 -validity 10000
```

```
storeFile=C:/path/to/release.jks
storePassword=...
keyAlias=<alias>
keyPassword=...
```

Then run `gradlew.bat assembleRelease` (APK, `app/build/outputs/apk/release/`) or `gradlew.bat bundleRelease` (AAB, `app/build/outputs/bundle/release/`).

Keep the release keystore outside the project folder and outside any synced folder (for example `<user-home>/.android-keystores/release.jks`). Its password lives only in the git-ignored `keystore.properties`.

**Back up the `.jks` file and its password somewhere safe (for example a password manager plus an offline copy). If you lose either one, you can no longer publish updates to the same app on Google Play.**

## License & Commercial Use

This project uses a **dual-licensing** model:

1. **Open source (GNU AGPL v3.0):** you may use, study, modify and distribute this software for free under the terms of the [GNU Affero General Public License v3.0](LICENSE), with the [additional permission](LICENSE-EXCEPTION.md) that allows linking with Google's proprietary SDKs (Play services, Navigation, Maps, Places). If you distribute a modified version — including preinstalled on devices — you must publish its complete source code under the same license.
2. **Commercial license (proprietary):** to ship the launcher in a closed product, white-label it for your customers or get dedicated support and customization, request a **Commercial License**:
   * **Contact:** jose.rocah.pe@gmail.com

See [COMMERCIAL_LICENSE.md](COMMERCIAL_LICENSE.md) for details and [CONTRIBUTING.md](CONTRIBUTING.md) for the contributor license agreement.

"Google", "Google Maps" and "Spotify" are trademarks of their respective owners. This project is not affiliated with or endorsed by them.
