# Setup guide

Everything in this guide is optional. Without any key or account the debug APK builds and runs: the map and in-app navigation are disabled (destinations open in an external navigation app), Spotify library browsing is off, analytics are off and the Account section is hidden. Set up only the integrations you want to work on.

| Integration | Needs | Without it |
| --- | --- | --- |
| [Android SDK](#1-build-prerequisites) | JDK 17, Android SDK 36 | Nothing builds |
| [Maps, Navigation, Places](#3-google-maps-navigation-and-places) | Google Cloud project with billing, API key | Built-in map and navigation disabled, external navigation app is used |
| [Firebase account](#2-firebase-account-optional) | Firebase project, `google-services.json` | Account section hidden |
| [Spotify](#4-spotify) | Spotify developer app (client id) | Library browsing disabled, media-session controls still work |
| [PostHog](#5-posthog-analytics) | PostHog project key | Analytics disabled |
| [Release signing](#6-release-keystore) | Your own keystore | `assembleRelease` produces an unsigned APK |

## 1. Build prerequisites

- JDK 17 (the Android Studio bundled JBR works).
- Android SDK with `platforms;android-36` and `build-tools;36.0.0`.
- Copy [`local.properties.example`](../local.properties.example) to `local.properties` (git-ignored) and set `sdk.dir`. Android Studio does this for you when it opens the project. The same file holds every optional key described below.

Quick start with no keys:

```bash
cp local.properties.example local.properties   # then edit sdk.dir
./gradlew :app:testDebugUnitTest :app:assembleDebug   # Windows: gradlew.bat ...
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Useful build flags:

- `-PdemoMode=true` (debug builds only) replaces Spotify and OBD with offline mock data, handy for demos, screenshots and working without accounts. Release builds ignore it.
- `-PemulatorAbi` also packages the `x86` and `x86_64` native libraries (the build keeps only `arm64-v8a` and `armeabi-v7a` by default because head units are ARM). Needed to run on an x86 emulator, for example `./gradlew :app:assembleDebug -PemulatorAbi`.

## 2. Firebase account (optional)

The optional Google sign-in (Settings > General > Account) uses Firebase Auth and Cloud Firestore to show a monthly count of billable navigation destinations. The Google services Gradle plugin is applied only when `app/google-services.json` exists, so the build works without it and the Account section stays hidden.

1. Create a project in the [Firebase console](https://console.firebase.google.com/).
2. Get your debug SHA-1:

   ```bash
   ./gradlew signingReport      # Windows: gradlew.bat signingReport
   ```

   Copy the `SHA1` of the `debug` variant (default keystore `~/.android/debug.keystore`). Repeat later for your release keystore.
3. In Project settings > Your apps, add an **Android app** with package name `com.antigravity.nimilauncher` and paste the SHA-1 (add more fingerprints under the same app as needed).
4. Download `google-services.json` and save it as `app/google-services.json`. It is git-ignored; never commit it.
5. In Authentication > Sign-in method, enable the **Google** provider. This creates the web OAuth client whose id the plugin exposes as the `default_web_client_id` string that `AuthRepository` uses. If you enabled the provider after downloading the file, download `google-services.json` again.
6. In Firestore Database, create a database in Production mode. Any region works. The repo's `firebase.json` names `southamerica-east1`: change `firestore.location` to your region, or create the database in the console first so the CLI uses it as is.
7. Install the [Firebase CLI](https://firebase.google.com/docs/cli), then link the repo to your project and deploy the security rules and indexes:

   ```bash
   cp .firebaserc.example .firebaserc     # or: firebase use --add
   firebase login
   firebase use --add                     # pick your project, alias "default"
   firebase deploy --only firestore       # deploys firestore.rules and firestore.indexes.json
   ```

   `.firebaserc` is git-ignored because it holds your project id.
8. Rebuild and install, then sign in from Settings > General > Account.

The rules (`firestore.rules`) let a user read and increment only their own `navUsage/{uid}` document; everything else is denied.

## 3. Google Maps, Navigation and Places

In-app maps, place search and turn-by-turn navigation use the Google Navigation SDK for Android (it bundles the Maps SDK) and the Places SDK (Places API New, initialized in `PlacesRepository`).

1. Create a Google Cloud project and **link a billing account**. Without billing the map renders black or gray and requests fail.
2. In APIs & Services > Library, enable **Maps SDK for Android**, **Places API (New)** and **Navigation SDK for Android**.
3. The Navigation SDK is a separate product with its own terms. Depending on your account it may require accepting its terms or requesting access in the Google Cloud console (or from Google Maps Platform) before it works for your project. Check the current requirements in the [Navigation SDK documentation](https://developers.google.com/maps/documentation/navigation/android-sdk/set-up-project). Until it is enabled, map tiles and search may work but guidance will not start.
4. Create an API key (Credentials > Create credentials > API key) and restrict it:
   - Application restriction: **Android apps**, package `com.antigravity.nimilauncher`, plus the SHA-1 of every keystore you install with (debug and release, from `./gradlew signingReport`).
   - API restriction: the three APIs above only.
5. Set quotas and a budget alert. Places autocomplete and nearby search are billed per request.
6. Put the key in `local.properties` (or the `MAPS_API_KEY` environment variable, used when the property is absent):

   ```properties
   MAPS_API_KEY=your-key
   ```

   The key goes into the manifest (`com.google.android.geo.API_KEY`) and `BuildConfig.MAPS_API_KEY`. Never commit it.
7. Rebuild. The first trip asks you to accept the Google Navigation terms and needs precise location.

Troubleshooting: a black map usually means billing is not linked or the key restrictions do not match the installed build (wrong SHA-1 or package). Without a key the app never crashes: the map page shows "Google Maps API key missing" and destinations open the external navigation app.

## 4. Spotify

Playback controls and now playing work with no setup (enable notification access for the app). Browsing your library needs your own Spotify developer app, whose owner must have Spotify Premium:

1. Open the [Spotify developer dashboard](https://developer.spotify.com/dashboard) and create an app (choose the Web API).
2. Add the redirect URI `nimilauncher://spotify-callback`.
3. Put the app's **Client ID** in `local.properties` as `SPOTIFY_CLIENT_ID=<id>` (or the `SPOTIFY_CLIENT_ID` environment variable) and rebuild.
4. Open Music > Spotify and tap **Connect Spotify**.

Sign-in uses Authorization Code with PKCE (no client secret). Besides you, only the accounts you add under User Management can sign in (up to five). Tapping a tile asks Spotify to play it on the active device; without Premium or an active device the Spotify app opens on that item instead.

## 5. PostHog analytics

The `posthog-android` SDK starts in `App.onCreate` only when `posthog.apiKey` is non-empty. Set `posthog.apiKey` and, if you are not on the US cloud, `posthog.host` in `local.properties`. An empty key disables analytics and the app works the same. Never commit a real key.

## 6. Release keystore

Release builds are signed with the keystore described in `keystore.properties` in the project root (git-ignored, as are `*.jks` and `*.keystore`). Without it `assembleRelease` still works but produces an unsigned APK.

```bash
keytool -genkeypair -v -keystore <path>/release.jks -alias <alias> \
  -keyalg RSA -keysize 4096 -validity 10000
```

```properties
storeFile=C:/path/to/release.jks
storePassword=...
keyAlias=<alias>
keyPassword=...
```

Then run `./gradlew assembleRelease` (APK in `app/build/outputs/apk/release/`) or `./gradlew bundleRelease` (AAB in `app/build/outputs/bundle/release/`).

Keep the keystore outside the project folder and outside synced folders, and back up the `.jks` file and its password. If you lose either one you can no longer publish updates to the same app on Google Play. Add the release SHA-1 to your Maps key restriction and Firebase app if you use those integrations.
