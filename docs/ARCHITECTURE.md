# Architecture

Nimi Car Launcher is a single-module Android application (`:app`) written in Kotlin with Jetpack Compose. It is a single-activity launcher: one `MainActivity`, one Compose tree, a set of `ViewModel`s exposing `StateFlow`, and a small number of app-scoped singletons owned by the `Application` class.

Related documents: [FUNCTIONAL_SPEC.md](FUNCTIONAL_SPEC.md), [TECH_STACK.md](TECH_STACK.md).

## 1. Layers and package map

Root package: `com.antigravity.nimilauncher` (`app/src/main/java/...`).

| Package | Responsibility |
| --- | --- |
| `App`, `MainActivity` | Process entry point and the single activity (MAIN / HOME / DEFAULT, `singleTask`) |
| `ui` | View models (`LauncherViewModel`, `DashboardViewModel`, `MusicViewModel`, `RadioViewModel`, `SpotifyViewModel`, `PhoneViewModel`, `WebViewModel`, `MapNavViewModel`), the root composable `LauncherApp`, `MainBar`, `StatusBar`, helper actions |
| `ui/screens` | One composable per top-level screen (`HomeScreen`, `PhoneScreen`, `AppsScreen`, `NavigationScreen`, `WebScreen`, `SettingsScreen`) and sub-packages `home/` (dashboard cards), `music/` (hub and panes), `nav/` (map overlays, lane guidance, place list, diagnostics), `settings/` (one page per category, account section) |
| `ui/components`, `ui/theme` | Shared widgets (cards, buttons, gauges, artwork loading, starfield, audio visualiser) and the palette system (`AntigravityTheme`, `Auto.colors`) |
| `data` | Repositories and models: settings (DataStore), location, speed derivation, trip tracking, weather, IP geolocation, reverse geocoding, media sessions, MediaStore (music, contacts, call log), installed apps, status (network / Bluetooth), maintenance, sun position, authentication, navigation usage |
| `data/radio` | Radio Browser client and the liked / recent store |
| `data/plans` | Offline travel plans: models, JSON codec and atomic file store, GPX / KML / KMZ importer, coordinate parser, map app deep links, OpenStreetMap place search, saving trips from the map and route building. UI in `ui/screens/plans` with `TravelPlansViewModel` and `PlaceSearchViewModel` |
| `data/spotify` | PKCE authorisation and the Web API client |
| `data/obd` | ELM327 transports (Classic SPP and BLE UART), the ELM327 client / parser and the OBD repository |
| `navigation` | `NavController` (Navigation SDK owner), `MapHost` (single `NavigationView`), `PlacesRepository`, `NavInfoService` (turn-by-turn receiver), `MapsConfig` |
| `service` | `PlaybackService` (Media3), `OverlayService`, `MediaNotificationListener`, `BootReceiver`, `AutoStart` |

The code follows a pragmatic three-layer split. There is no DI framework and no domain layer: view models read repositories directly.

```mermaid
flowchart TB
    subgraph UI["UI layer (Jetpack Compose)"]
        LA["LauncherApp<br/>theme, panel, screen switch"]
        SC["Screens: Home, Phone, Apps,<br/>Music, Navigation, Web, Settings"]
        VM["ViewModels<br/>Launcher, Dashboard, Music, Radio,<br/>Spotify, Phone, Web, MapNav"]
        LA --> SC --> VM
    end

    subgraph APP["App-scoped singletons (App.kt)"]
        SET["SettingsRepository"]
        NAV["NavController"]
        OBD["ObdRepository"]
        AUTH["AuthRepository"]
        USAGE["NavUsageRepository"]
        PLC["PlacesRepository"]
        SPA["SpotifyAuth / SpotifyApi"]
        SCOPE["appScope"]
    end

    subgraph DATA["Data layer (repositories)"]
        LOC["LocationRepository<br/>+ SpeedDeriver, TripTracker"]
        MED["MediaSessionRepository<br/>MediaStore repositories"]
        WEA["WeatherRepository<br/>CityRepository, IpGeolocator"]
        RAD["RadioBrowserApi / RadioStore"]
        STA["StatusRepository, AppsRepository"]
    end

    subgraph SVC["Services and receivers"]
        PB["PlaybackService (Media3)"]
        OV["OverlayService"]
        NL["MediaNotificationListener"]
        NI["NavInfoService"]
        BR["BootReceiver / AutoStart"]
    end

    subgraph EXT["External systems"]
        GNAV["Google Navigation SDK / Maps"]
        GPL["Places API (New)"]
        SPO["Spotify accounts + Web API"]
        RB["Radio Browser"]
        PHO["Photon (OpenStreetMap search)"]
        OM["Open-Meteo"]
        IPG["ipapi.co / ipwho.is"]
        FB["Firebase Auth + Firestore"]
        PH["PostHog"]
        OS["Android: LocationManager, MediaSession,<br/>Bluetooth, MediaStore, Contacts"]
    end

    VM --> SET
    VM --> NAV
    VM --> OBD
    VM --> LOC
    VM --> MED
    VM --> WEA
    VM --> RAD
    VM --> PHO
    VM --> STA
    VM --> SPA
    VM --> PLC
    NAV --> GNAV
    NAV --> USAGE
    USAGE --> AUTH
    USAGE --> FB
    AUTH --> FB
    PLC --> GPL
    SPA --> SPO
    RAD --> RB
    WEA --> OM
    WEA --> IPG
    LOC --> OS
    LOC --> IPG
    MED --> OS
    OBD --> OS
    NI --> NAV
    GNAV --> NI
    VM -. MediaController .-> PB
    OV --> SET
    OV --> LOC
    BR --> SET
    AUTH --> PH
    NAV --> PH
    SCOPE -.-> NAV
    SCOPE -.-> OBD
    SCOPE -.-> USAGE
```

## 2. Application bootstrap

`App` (the `Application` subclass) owns everything that must outlive a single screen:

- `appScope`: `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler)`. Uncaught exceptions in its children are logged instead of crashing the process.
- Lazily created singletons: `settings`, `obd`, `navigation`, `auth`, `navUsage`, `places`, `spotifyAuth`, `spotifyApi`, `travelPlans`. Lazy initialisation keeps cold start cheap and ensures that Bluetooth, Places and Firebase are untouched until used.
- `attachBaseContext` wraps the context with the user's chosen language (`AppLocale`), read synchronously from a `SharedPreferences` mirror because DataStore is asynchronous.
- `onCreate` starts PostHog (only if a key was configured at build time) and `auth.start()`, which mirrors the Firebase session into a `StateFlow`.

`MainActivity` is the only activity. It creates `LauncherViewModel` and `DashboardViewModel`, calls `setContent { LauncherApp(...) }`, handles the Spotify redirect (`nimilauncher://spotify-callback`), reacts to language and orientation changes, and on `onResume` refreshes permission-dependent state, syncs the overlay service and runs `AutoStart` when the device booted recently.

## 3. State management

State flows one way: repositories and singletons expose `Flow` / `StateFlow`; view models combine them into `StateFlow`; composables collect with `collectAsStateWithLifecycle()`; user actions call view-model methods, which write to repositories.

| Holder | Scope | State exposed |
| --- | --- | --- |
| `LauncherViewModel` | Activity | `settings`, `screen`, `apps`, `favorites`, `autoStartApps`, `maintenance`, `navState`, `obd`, `obdScan`, `navigationRequest`, `tick`, `languageChanges`; owns a package-change `BroadcastReceiver` |
| `DashboardViewModel` | Activity | `location`, `heading`, `speedMps`, `media`, `network`, `bluetooth`, `weather`, `city`, `trip`, `obd`; runs the trip tracker and the weather loop |
| `MusicViewModel` | Activity (`viewModel()`) | Local `tracks`, in-app `player` snapshot (through a Media3 `MediaController`), Spotify media-session state |
| `RadioViewModel` | Activity (`viewModel()`) | `RadioState`, `favorites`, `recents`, `queue` |
| `SpotifyViewModel` | Activity (`viewModel()`) | Spotify sign-in and library state |
| `TravelPlansViewModel` | Activity (`viewModel()`) | Travel plans state and import result; changes go to the process-wide `PlanRepository` |
| `PhoneViewModel` | Activity (`viewModel()`) | `contacts`, `recents`, `favoriteKeys` |
| `WebViewModel` | Activity (`viewModel()`) | Owns the single `WebView`, address input, progress, history flags |
| `PlaceSearchViewModel` | Activity (`viewModel()`) | State of the OpenStreetMap search in the stop dialogs |
| `MapNavViewModel` | Activity | Search query, result panel, transient messages for the map |
| `NavController` | Process | `NavUiState` (status, destination, manoeuvre, remaining distance / time, mute, error) |
| `ObdRepository` | Process | `ObdState`, `ObdScanState` |
| `AuthRepository` | Process | `user: StateFlow<AccountUser?>` |
| `NavUsageRepository` | Process | `monthCount: StateFlow<Int>` |

Patterns used:

- **Hot state with sensible lifetimes**: `stateIn(viewModelScope, SharingStarted.Eagerly, ...)` for settings and app lists; `WhileSubscribed(5_000)` for sensors, media, network and Bluetooth so listeners are removed shortly after the UI stops collecting.
- **`refreshTick` re-subscription**: `DashboardViewModel` restarts permission-dependent upstreams (media, Bluetooth, compass) with `flatMapLatest` on a tick bumped from `onResume`. The location upstream is restarted only when the location permission set changes.
- **One-shot requests as state**: a navigation request raised on the dashboard (`NavigationRequest`) is stored in `LauncherViewModel`, consumed exactly once by the visible map or external panel (`handleRequests`), then cleared. The same pattern is used for "jump to Workarounds".
- **Persisted UI state**: trip state, odometer, settings and Spotify tokens survive process death (see section 8).
- **Process-level work**: anything that must finish even if the UI goes away (saving the trip on `onCleared`, the Spotify callback exchange, auto-start) runs in `appScope`.

### Location pipeline

`LocationRepository.locationUpdates()` is a `channelFlow` that registers the GPS and network providers and the Play-services fused provider (when a permission is held), runs an IP-geolocation coroutine, keeps the newest sample per source in a `MutableStateFlow<Map<LocationSource, DeviceLocation>>`, and combines it with a 2 s ticker to emit the best sample (`pickBest`). Freshness windows are 10 s (GPS, fused), 90 s (network) and 15 minutes (IP). `SpeedDeriver` fills missing speeds for GPS-class fixes. Listeners are removed in `awaitClose`.

## 4. Navigation between screens

There is no Jetpack Navigation component. Navigation is a state machine:

- `LauncherViewModel.screen: StateFlow<Screen>` with `Screen { HOME, PHONE, APPS, MUSIC, NAVIGATION, WEB, SETTINGS }`.
- `LauncherApp` renders `Crossfade(targetState = screen)` and picks the matching screen composable.
- `BackHandler(enabled = true)` makes Back return to Home from any other screen and never leaves the launcher task.
- Cross-screen intents are explicit methods: `navigate(Screen)`, `requestNavigation(request)` (switches to NAVIGATION), `showWorkarounds()` (switches to SETTINGS and sets a flag the settings screen consumes), and `setMusicSource(...)` after a Spotify sign-in.
- Inside Home, a `HorizontalPager` switches between the dashboard and the map page. Inside Settings, a `SettingsCategory` enum selects the page.
- The main bar can be placed at the bottom, left or right; the layout in `LauncherApp` is a `Column` or `Row` accordingly.

Only one Google `NavigationView` may exist. `MapHost` (obtained per activity) creates it once and re-parents it into whichever composable currently shows the map (home panel, map page or Navigation screen). `HomeScreen` collapses the pager to one page when the map is embedded in the dashboard so that two map views are never composed.

## 5. Services and receivers

| Component | Type | Role |
| --- | --- | --- |
| `PlaybackService` | `MediaSessionService`, foreground type `mediaPlayback`, not exported | Owns the `ExoPlayer` and its `MediaSession` for local files and radio streams (incl. HLS). Uses the `NimiLauncher/1.0` user agent, allows cross-protocol redirects, handles audio-becoming-noisy, network wake mode. `onGetSession` accepts only this package and trusted system controllers. `MusicViewModel` connects with a `MediaController` |
| `OverlayService` | `Service`, foreground type `location|specialUse`, not exported | Window-manager overlays: the return-to-launcher bubble and the optional speed badge. Observes settings and `OverlayService.launcherVisible` (set by `MainActivity.onStart/onStop`). Stops itself when the mode is Off or the permission is lost. Started through `OverlayService.sync(context, mode)` |
| `MediaNotificationListener` | `NotificationListenerService`, exported, bound with `BIND_NOTIFICATION_LISTENER_SERVICE` | Intentionally empty. The user-enabled notification access is what lets `MediaSessionManager.getActiveSessions` return other apps' players |
| `NavInfoService` | Bound `Service` (not exported) | Receives turn-by-turn `NavInfo` messages from the Navigation SDK through a `Messenger` and forwards them to `NavController.onNavInfo` |
| `BootReceiver` | `BroadcastReceiver` for `BOOT_COMPLETED` | Uses `goAsync()` and a 5 s time-bounded call to `AutoStart.wakeLauncher` |
| `AutoStart` | Object | Launches the user's open-at-start apps once per boot, then reorders the launcher to the front. Needs the overlay permission |
| Package receiver | Registered in `LauncherViewModel` | Refreshes the installed-app list on package added, removed or changed |
| Contacts `ContentObserver` | Registered in `PhoneViewModel` | Reloads contacts (debounced) when the system contacts change |

## 6. External integrations

| Integration | Where | Notes |
| --- | --- | --- |
| Google Navigation SDK and Maps | `NavController`, `MapHost`, `NavInfoService` | The SDK bundles the Maps SDK; `play-services-maps` is excluded in Gradle to avoid a duplicate. The API key is injected through a manifest placeholder |
| Places API (New) | `PlacesRepository` | Autocomplete with session tokens, place details, nearby search, text search for saved addresses, open-now. Created lazily and only when `MapsConfig.hasKey`; failures map to `PlacesUnavailableException` |
| Spotify | `SpotifyAuth`, `SpotifyApi`, `MediaSessionRepository` | OAuth Authorization Code with PKCE; Web API for library, search and playback; the Spotify app's own media session drives transport controls. Details in section 7.2 |
| Radio Browser | `RadioBrowserApi` | Free directory. Mirror discovery at `all.api.radio-browser.info`, fallback `de1.api.radio-browser.info`; tries other mirrors on failure |
| Open-Meteo | `WeatherRepository` | `https://api.open-meteo.com/v1/forecast` with `temperature_2m`, `weather_code`, `is_day`; keyless; 8 s timeouts |
| Photon | `PlaceSearch` | `https://photon.komoot.io/api/`, OpenStreetMap data (ODbL); keyless, fair use, so it is queried only when the user submits. Receives the search text, the app language, and a position rounded to one decimal (about 11 km). 10 s timeouts, 1 MB cap |
| IP geolocation | `IpGeolocator` | `https://ipapi.co/json/`, then `https://ipwho.is/`; returns latitude, longitude and country code; used as the last location source and to seed the radio country |
| Reverse geocoding | `CityRepository` | Platform `Geocoder`; returns null when no backend exists or offline |
| Google sign-in and Firebase | `AuthRepository`, `NavUsageRepository` | See section 7.3 |
| PostHog | `App.initAnalytics`, `AuthRepository`, `NavController` | Started only with a non-empty key. identity as the opaque Firebase uid and one custom event, `nav_destination_requested` |
| OBD-II | `ObdRepository`, `Elm327Client`, transports | Bluetooth Classic SPP or BLE UART; see section 7.4 |
| Android system services | `LocationManager`, `SensorManager`, `MediaSessionManager`, `MediaStore`, `ContactsContract`, `CallLog`, `BluetoothManager`, `ConnectivityManager`, `WindowManager`, `PackageManager` | Accessed from the data layer and services |

All hand-written HTTP calls use `HttpURLConnection` (through the small `HttpJson` helper or inline) on `Dispatchers.IO`, with JSON parsed by `org.json`. Network and parse failures are caught and returned as `null` or a typed outcome; they do not propagate.

## 7. Key flows

### 7.1 Starting built-in navigation

```mermaid
sequenceDiagram
    actor User
    participant DP as DestinationPanel (Home)
    participant LVM as LauncherViewModel
    participant MNC as MapNavigationContent
    participant MVM as MapNavViewModel
    participant PR as PlacesRepository
    participant NC as NavController
    participant SDK as Navigation SDK
    participant NIS as NavInfoService
    participant NU as NavUsageRepository

    User->>DP: Types 3+ characters
    DP->>PR: autocomplete(query, sessionToken, near)
    PR-->>DP: up to 4 suggestions
    User->>DP: Picks a suggestion
    DP->>LVM: requestNavigation(Place)
    LVM-->>MNC: navigationRequest (screen = NAVIGATION)
    MNC->>MVM: pick(place)
    MVM->>PR: resolve(place, token) -> coordinates
    PR-->>MVM: lat / lon
    alt precise location not granted
        MNC->>User: request ACCESS_FINE_LOCATION
    end
    MNC->>NC: start(activity, Destination, RouteOptions)
    NC->>NC: check Play services, state = ROUTING
    alt terms not accepted
        NC->>SDK: showTermsAndConditionsDialog
    end
    NC->>SDK: NavigationApi.getNavigator (20 s watchdog)
    SDK-->>NC: Navigator ready
    NC->>SDK: setDestinations(waypoints, routing options) (30 s timeout)
    SDK-->>NC: RouteStatus
    NC->>NU: recordBillableDestinations(waypoint count)
    alt RouteStatus.OK
        NC->>SDK: setAudioGuidance, startGuidance
        NC->>SDK: registerServiceForNavUpdates(NavInfoService)
        loop during guidance
            SDK-->>NIS: NavInfo (step, lanes, distances)
            NIS->>NC: onNavInfo
            NC-->>MNC: NavUiState (StateFlow)
        end
        opt intermediate stop of a plan route
            SDK-->>NC: arrival event
            NC->>NC: mark the stop visited
            NC->>SDK: continueToNextDestination, startGuidance
        end
        SDK-->>NC: arrival event, final destination
        NC->>NC: release navigator, state = ARRIVED (cleared after 8 s)
    else failure or timeout
        NC->>NC: release navigator, state.error = NavError
    end
```

Design notes:

- `NavController` is created in `App`, not in a composable, so guidance survives tab changes and activity recreation. A `generation` counter invalidates callbacks from an older `start()` or `stop()`.
- A route from Travel plans (`NavigationRequest.Route`) sends up to 25 waypoints, by stored place ID when there is one. If that fails with no route or a waypoint error it is retried once with coordinates. Reached stops are marked visited through a callback to `PlanRepository`, so a reload after power-off continues with the rest.
- Google Maps Platform terms: only the place ID of a Google result is persisted. Saving a trip from the map stores the OpenStreetMap point the user picked; the Google coordinates are only compared in memory, and the ID is dropped when they are more than 2 km apart.
- Billing is counted per requested destination on the Google response, not on user intent, and is wrapped so a Firestore failure never affects navigation.
- Without a Maps key, `NavigationScreen` and `HomeScreen` use the external panel and `Context.navigateTo(...)` (intent to Google Maps, Waze or a `geo:` handler) instead of this flow.

### 7.2 Spotify authorisation (PKCE)

```mermaid
sequenceDiagram
    actor User
    participant SP as SpotifyPane / SpotifyViewModel
    participant SA as SpotifyAuth
    participant CT as Custom Tab
    participant SAC as accounts.spotify.com
    participant MA as MainActivity
    participant API as api.spotify.com

    User->>SP: Connect Spotify
    SP->>SA: beginAuthorization()
    SA->>SA: random verifier and state saved in DataStore
    SA-->>SP: authorize URL (S256 challenge, scopes, redirect)
    SP->>CT: open URL
    CT->>SAC: user consents
    SAC-->>MA: nimilauncher://spotify-callback?code=...&state=...
    MA->>SA: handleCallback(uri) in appScope
    SA->>SA: validate state, read verifier
    SA->>SAC: POST /api/token (authorization_code + code_verifier)
    SAC-->>SA: access and refresh tokens
    SA->>SA: store tokens (dedicated DataStore)
    MA->>MA: open Music tab on the Spotify source
    Note over SP,API: Later requests
    SP->>API: GET/PUT with Bearer token
    API-->>SP: 401 expired
    SP->>SA: accessToken(forceRefresh)
    SA->>SAC: POST refresh_token grant
```

Only an `invalid_grant` answer signs the user out; network failures keep the stored session.

### 7.3 Sign-in and usage counting

`AuthRepository` is inert when the build has no Firebase configuration (`FirebaseApp.getApps(context)` is empty). When active:

1. `signIn(activity)` asks `CredentialManager` for a Google ID token (`GetSignInWithGoogleOption`) using the generated `default_web_client_id`, then exchanges it with `FirebaseAuth.signInWithCredential`.
2. An auth-state listener updates `user` and identifies (or resets) the PostHog identity with the opaque uid.
3. `NavUsageRepository` observes `navUsage/{uid}` through a snapshot listener (`callbackFlow` + `flatMapLatest` on the user) to expose `monthCount`, and increments it in a Firestore transaction, resetting to 1 on a new UTC month.
4. `firestore.rules` enforces the same contract server-side: a user can read only their own document; a create must set `count == 1`; an update must be `+1` within the current month or reset to `1` in a new month; the shape is limited to `month`, `count`, `updatedAt` (server time); deletes and every other path are denied.

### 7.4 OBD-II session

`ObdRepository` combines the saved config (enabled, adapter, address), an "attached" flag (set by `DashboardViewModel.init/onCleared`) and a retry tick with `collectLatest`. While enabled and attached it loops: check blockers (permission, Bluetooth off, no device), open the transport (`ClassicSppTransport` or `BleUartTransport`), run `Elm327Client.initialize()` and `poll()`, publish readings into `ObdState`, and on failure back off 5 s doubling to 60 s. When disabled or detached it publishes the idle state and does not touch Bluetooth.

## 8. Data persistence

All persistence is local; there is no Room database.

| Store | Technology | Contents |
| --- | --- | --- |
| `launcher_settings` | Preferences DataStore (with `ReplaceFileCorruptionHandler`) | All user preferences, favorites, auto-start list and last boot id, last position, trip state, odometer offset and accumulator, maintenance items as JSON, OBD configuration |
| `spotify_auth` | Preferences DataStore | Access token, refresh token, expiry, pending PKCE verifier and state |
| `radio_library` | Preferences DataStore | Liked and recent stations as JSON |
| App language mirror | `SharedPreferences` | The language, readable synchronously in `attachBaseContext` |
| Firestore `navUsage/{uid}` | Cloud Firestore (optional) | Monthly count of billable navigation destinations |
| Firebase Auth session | Firebase SDK (optional) | Google account session |

Settings are exposed as one immutable `LauncherSettings` data class mapped from `Preferences`. Enum values are stored by name and decoded with a fallback default, so removed or renamed values never crash. `allowBackup` is `false` in the manifest.

## 9. Build variants and flags

Single module, two build types (`debug` default, `release`). There are no product flavors.

| Mechanism | Effect |
| --- | --- |
| `local.properties` (git-ignored) | `MAPS_API_KEY`, `SPOTIFY_CLIENT_ID`, `posthog.apiKey`, `posthog.host`, `sdk.dir`. `MAPS_API_KEY` and `SPOTIFY_CLIENT_ID` fall back to environment variables of the same name; all may be blank |
| `BuildConfig` fields | `MAPS_API_KEY`, `SPOTIFY_CLIENT_ID`, `POSTHOG_API_KEY`, `POSTHOG_HOST`, read at runtime by `MapsConfig`, `SpotifyAuth` and `App` |
| Manifest placeholder | `${MAPS_API_KEY}` is injected into `com.google.android.geo.API_KEY` |
| Blank Maps key | Build succeeds; `MapsConfig.hasKey` is false, so Places is never initialised and navigation falls back to external apps |
| `google-services.json` (git-ignored) | The Google Services plugin is applied only if `app/google-services.json` exists. Without it the app builds and the account features stay inactive |
| `-PdemoMode=true` | Debug builds only. Sets `BuildConfig.DEMO_MODE`, which swaps Spotify and OBD for offline fakes in `data/demo/`. The value must be exactly `true`; release builds always have it `false` |
| `-PemulatorAbi` | By default only `arm64-v8a` and `armeabi-v7a` native libraries are packaged (head units are ARM, and this drops the Navigation SDK's x86 libraries). With `-PemulatorAbi` the `x86` and `x86_64` ABIs are added for emulator testing |
| `keystore.properties` (git-ignored) | When present at the project root, the `release` signing config reads `storeFile`, `storePassword`, `keyAlias`, `keyPassword` from it. When missing, `assembleRelease` still works and yields an unsigned APK |
| Release type | `isMinifyEnabled = true`, `isShrinkResources = true`, default optimized ProGuard file plus `proguard-rules.pro` (keeps the `service` package). The Navigation SDK ships consumer R8 rules |
| Duplicate Maps SDK | `configurations.all { exclude(group = "com.google.android.gms", module = "play-services-maps") }` because the Navigation SDK bundles Maps |
| Kotlin flag | `-Xskip-metadata-version-check`, because Places 6.x ships `.kotlin_module` files written by a newer Kotlin; only its Java API is used |
| Java / desugaring | Java 17 source and target; core library desugaring enabled (required by the Navigation SDK) |
| Lint | `abortOnError = false`, `checkReleaseBuilds = false` |
| `gradle.properties` | `org.gradle.vfs.watch=false` (the project lives under OneDrive), 3 GB heap, caching off, AndroidX on, non-transitive R class |

Secrets policy: keys come from `local.properties` or the environment, are never committed and never appear in documentation. Keystores (`*.jks`, `*.keystore`), `keystore.properties`, `local.properties` and `google-services.json` are listed in `.gitignore`.

## 10. Security and robustness notes

- Exported components: `MainActivity` (launcher and the Spotify redirect scheme) and `MediaNotificationListener` (protected by the system bind permission). Services `PlaybackService`, `OverlayService` and `NavInfoService` and the `BootReceiver` are not exported.
- `PlaybackService.onGetSession` rejects controllers that are neither this package nor system-trusted.
- Spotify uses PKCE with a random verifier and a `state` check; no client secret exists in the app.
- The in-app browser disables file and content access, blocks mixed content and sanitises `intent:` links.
- Cleartext HTTP is allowed only because radio streams require it; first-party API calls use HTTPS.
- Defensive patterns repeated across the code: catching specific exceptions around platform calls, `withTimeoutOrNull` around boot work, backoff on reconnects, generation counters and watchdog timers around the Navigation SDK, and typed result enums (`SignInResult`, `PlayOutcome`, `NavError`, `ObdStatus`) instead of exceptions crossing layers.
- Tests: local JVM unit tests (JUnit 4) live in `app/src/test` and cover the pure logic (`SpeedDeriver`, `TripTracker`, `GeoMath`, `Elm327Parser`, `SunCalc`, formatting helpers). Distance math uses the pure-Kotlin `GeoMath` (haversine) injected into `SpeedDeriver` and `TripTracker`, so no Android class is needed on the JVM. There is no `src/androidTest` source set, so UI, ViewModels and the Navigation SDK integration are not covered by automated tests. GitHub Actions (`.github/workflows/ci.yml`) runs `:app:testDebugUnitTest :app:assembleDebug` on every push and pull request to `main`.
