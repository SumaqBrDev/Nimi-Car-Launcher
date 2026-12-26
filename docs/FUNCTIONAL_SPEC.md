# Functional Specification

Nimi Car Launcher (`com.antigravity.nimilauncher`) is a home-screen replacement for Android car head units. This document describes what the application does, grouped by screen and module, and which inputs, permissions and fallbacks each feature relies on. Every statement is derived from the source code at the time of writing.

Related documents: [ARCHITECTURE.md](ARCHITECTURE.md), [TECH_STACK.md](TECH_STACK.md), [screenshots index](screenshots/INDEX.md).

## 1. Purpose and target device

| Item | Value |
| --- | --- |
| Product | Launcher (MAIN / HOME / DEFAULT activity) for Android in-car head units, also usable on phones and tablets |
| Minimum Android | 10 (API 29); target and compile SDK 36 |
| Orientation | Landscape first, portrait supported; configurable (Auto, Landscape, Portrait) |
| Input | Touch is not required (`android.hardware.touchscreen` is optional) |
| Optional hardware | GPS, telephony, Bluetooth, Bluetooth LE, Wi-Fi: all declared `required="false"` so the app installs on units that lack them |
| CPU ABIs | `arm64-v8a` and `armeabi-v7a` by default; x86 only with the `-PemulatorAbi` build flag |
| Languages | English and Spanish; the user can select System, English or Espanol in Settings |
| Cost model | No ads, billing or license checks in the app |

Design principles visible in the code:

- Denied permissions never crash the app. The affected card shows a "grant" button instead.
- Every external dependency (Maps key, Spotify client id, Firebase config, PostHog key, network) is optional. The build succeeds without them and the matching feature degrades gracefully.
- The launcher is the root of the task: the Back button never leaves it, it only returns to Home.

## 2. Application shell

### 2.1 Main navigation

The activity hosts one Compose UI with seven top-level screens (`Screen` enum): Home, Phone, Apps, Music, Navigation, Web and Settings. The main bar (`MainBar`) can sit at the bottom, left or right (Settings > Appearance > Main panel position). Screen changes use a 120 ms cross-fade.

| Behaviour | Detail |
| --- | --- |
| Back button | On any screen other than Home it navigates to Home; on Home it does nothing |
| HOME key / launcher intent | A new `MAIN`+`HOME` intent returns to the Home screen |
| Status strip | Optional 36 dp strip with clock, GPS, Bluetooth and network. Off by default; the same data is under Settings > About and status |
| System bars | Hidden (immersive); transient bars on swipe |
| Keep screen on | On by default; toggle in Settings > General |
| Orientation | Applied live from settings |
| Theme | See section 12 |

### 2.2 Cross-cutting UX rules

- Settings are stored locally and applied immediately.
- Packages added or removed on the device update the app list automatically (package broadcast receiver).
- The activity re-checks permissions on every resume, so granting a permission in system settings is picked up on return.

## 3. Home dashboard

Home is a horizontal pager. Page 0 is the dashboard, page 1 is the map page (see section 5). A pill reading "Navigating to <destination>" appears at the bottom while guidance runs and the map page is not visible; tapping it scrolls to the map.

When the built-in engine is active and the device is in landscape, the map replaces the left dashboard panel while guidance runs (and permanently in the Map first and Rail layouts), and the pager collapses to a single page so only one map view exists.

### 3.1 Layouts

Seven landscape layouts (Settings > Appearance > Home layout): **Classic 1** (default, the original design), **Classic 2**, **Map first**, **Minimal**, **Media**, **Dock** and **Rail**. Portrait uses a single scrolling column.

| Layout | Notes |
| --- | --- |
| Classic 1 | Standard cards, trip computer; no engine or maintenance card |
| Classic 2 | Fixed look with gauge cards, road view and the engine card regardless of other card settings |
| Map first | Needs the built-in map; falls back to Classic when the Maps key is missing |
| Minimal | Clock and trip card beside the pinned-apps grid |
| Media | Large media card beside clock, pinned apps and weather |
| Dock | Clock, trip, weather and maintenance cards above a dock bar with transport controls and favorite apps |
| Rail | Vertical app rail, clock, media and (with the built-in map) the map |

Additional appearance options: card style **Standard** or **Gauge**; trip card **Trip computer** or **Road view**; optional **Starfield** background; "Restore original design" resets layout, card style, trip card, starfield, palettes and accent in one tap.

### 3.2 Cards

| Card | Behaviour | Data source | Permissions / fallbacks |
| --- | --- | --- | --- |
| Destination panel | Text field with as-you-type suggestions (3+ characters, at most 4 shown) plus chips: Home, Work, Restaurants, Gas stations, ATMs, Hotels, Parking, Hospitals. Selecting one raises a navigation request handled by the Navigation screen | Places API (New) autocomplete, biased to the current position | Without a Maps key no suggestions are requested and submitting a query opens the external navigation app |
| Pinned apps | Up to 12 pinned apps, drag-and-drop reordering, add and remove | Settings store | A toast reports when the limit of 12 is reached; uninstalled packages are skipped |
| Clock | Time and date, 12 h / 24 h / follow system | System clock | None |
| Calendar | Date card | System clock | None |
| Weather | Current temperature and condition (Clear sky, Partly cloudy, Overcast, Fog, Drizzle, Rain, Snow, Rain showers, Thunderstorm), city name, C or F | Open-Meteo `current` endpoint (keyless); city through the platform `Geocoder` | Shows "Waiting for location" without a position, "Weather unavailable offline" after a failed fetch (the last good reading stays visible). Refresh every 15 minutes, retry every 30 s after a failure. City is looked up again only after moving about 0.05 degrees |
| Trip | Trip computer: distance, moving time, average speed, maximum speed, for the current trip or the running total, each with its own reset; GPS speedometer with source and accuracy | Location layer (section 4) and, when connected, OBD speed | Shows a "grant location" action without permission |
| Road view | Animated canvas showing speed, rendered only while the vehicle moves | Same as Trip | Same as Trip |
| Engine | RPM, coolant, battery voltage, intake pressure | OBD-II link (section 9) | Shown in Classic 2, or when OBD is enabled in the other layouts except Classic 1; displays "OBD-II not connected" when idle |
| Maintenance | Closest service due (oil, tires, filters, battery); opens the maintenance dialog | Settings store | Shows a prompt to set the odometer or record a service when data is missing |
| Media | Now playing from any app with a media session: art, title, artist, seek bar, previous / play-pause / next; falls back to "Nothing is playing" and an "open last music app" action | Active media sessions | Needs notification access; otherwise shows an explanation and a grant button |
| Compass | Heading in degrees | GPS bearing when speed >= 2.5 m/s, otherwise the rotation-vector sensor | Shows "No heading" when neither is available |

## 4. Location, speed and trip tracking

### 4.1 Position sources and fallback order

Position is produced by a single flow that ranks four sources, strongest first:

1. **GPS** provider (1 s interval; requires precise location).
2. **Google fused location** (Play services, high accuracy; counted as GPS-class only when accuracy is 50 m or better, otherwise treated as network).
3. **Network provider** (Wi-Fi / cell, 5 s interval).
4. **IP geolocation** over HTTPS (`ipapi.co`, then `ipwho.is`), accuracy assumed 5 km.

Rules actually implemented:

- Each sample is fresh for 10 s (GPS / fused), 90 s (network) or 15 minutes (IP). The best fresh sample by source priority wins; when nothing is fresh, the newest sample younger than 30 minutes is used with speed and bearing removed.
- Platform and fused providers are registered only when a location permission is held. The IP lookup runs regardless, so weather, maps and radio still work without permission.
- The IP lookup is triggered after every default-network change (once the network settles for 2 s) and periodically while online, but only when no fresh non-IP fix exists. It is throttled (60 s between attempts, 5 min between successes).
- Speed and bearing exist only for GPS-class sources. When a provider reports no speed (common on head units), `SpeedDeriver` derives it from a baseline fix at least a minimum age old, drops poor-accuracy fixes, discards values above about 300 km/h, and holds back values that imply more than 8 m/s2 of acceleration until a second derivation confirms them.
- The last known position is persisted and used for weather, the sunrise/sunset theme and radio "Nearby" when no live fix exists.
- The UI labels the active source: GPS, GPS (assisted), Wi-Fi / mobile network, Internet (approximate), with accuracy in metres.

### 4.2 Trip computer

`TripTracker` accumulates distance and moving time from GPS-class fixes only:

- Fixes with accuracy worse than 50 m, or without speed, are ignored.
- Nothing is counted below about 2 km/h (0.55 m/s) or across gaps longer than 10 s.
- A point becomes the new anchor only when it is farther than its reported accuracy (jitter filter).
- Maximum speed ignores readings that imply an implausible acceleration.
- State (start time, distance, moving time, max speed, last movement) is saved every 10 s and when the view model is cleared, so it survives process death.
- Moving again after 2 hours or more without movement starts a new trip; shorter stops continue the current one. "Reset trip" starts a new trip at any time.
- A second counter, **Total**, adds up every trip and never restarts on its own. The card has a Trip / Total selector; the reset button acts on the selected counter, and resetting the total asks for confirmation. Neither reset affects the other counter or the odometer.
- Data saved by versions without a total becomes the total on first start.
- Displayed speed comes from OBD while the adapter is connected and answering, otherwise from GPS. Trip distance always uses GPS.

### 4.3 Units

Speed (km/h, mph), distance (km, mi), temperature (C, F) and time format are set in Settings > General.

## 5. Navigation

### 5.1 Engines

Settings > Navigation selects the engine:

- **Built-in (Google)**: in-app map and turn-by-turn guidance through the Google Navigation SDK. Requires a Maps API key at build time.
- **External app**: hands the destination to another app.

If the engine is Built-in but the build has no Maps key, the Navigation screen shows "Google Maps API key missing" and behaves as External. The build never fails and the app never crashes without a key.

### 5.2 External navigation panel

Tiles for Google Maps, Waze and a user-chosen app (long-press to change), a destination field, and saved Home and Work address cards. Destinations are sent as `google.navigation:q=...` (Google Maps), `waze://?q=...&navigate=yes` (Waze) or a `geo:` URI (any other app). If the direct intent fails, any app handling `geo:` is tried; a toast reports "No navigation app found" or "Enter an address first".

### 5.3 Built-in map and guidance

| Capability | Behaviour |
| --- | --- |
| Map | Google map hosted in a single reusable `NavigationView`; day/night follows the active theme; optional traffic layer; my-location layer when precise location is granted |
| No precise location | The map centres on the best available fix with an approximate halo (3 km for IP fixes); zoom is 16 for GPS, 14 for network, 10 for IP |
| Search | Debounced (300 ms) autocomplete with a session token, biased within 50 km of the current position; submitting from the dashboard searches immediately |
| Categories | Nearby search within 8 km, up to 15 results, ranked by distance, with rating and open-now when known; results are also shown as map markers |
| Saved places | Home and Work addresses are geocoded through a text search; a hint asks the user to set them when empty |
| Route options | Avoid tolls, avoid highways (applied when the trip starts), show traffic, show speed limit |
| Guidance | Next manoeuvre icon, distance, road name, instruction text, lane guidance strip, speed-limit sign, remaining distance and time, progress, recenter, mute / unmute voice, stop |
| Arrival | An "Arrived" state is shown for 8 s and then cleared |
| Background | Guidance is owned by an app-scoped controller, so it keeps running while the user switches launcher tabs |

Start-of-trip sequence and error handling:

1. Precise location is required. If missing, the permission is requested and the trip starts once it is granted.
2. Google Play services must be available; otherwise the trip fails with a specific error.
3. The Google Navigation terms of service dialog is shown on first use. A 20 s watchdog covers terms plus Navigator initialisation.
4. The route request has a 30 s timeout.

Errors surfaced to the user: terms declined, not authorised (key rejected), no network, missing location permission, no route found, route timeout, Play services missing or outdated, generic failure. A map that has not loaded after 20 s shows a hint about the key, billing and restrictions.

Workarounds > Diagnostics (for head units that hide system pages) shows Play services status, location permission, system location state, providers, last fix, Navigator initialisation result and Google terms state, with shortcuts to the location settings and to show the terms again.

### 5.4 Navigation account and usage counter

When the build includes a Firebase configuration, Settings > General > Account offers **Sign in with Google** (Credential Manager). Signed-in users see their email and the count of billable navigation destinations for the current UTC month. Each destination of a request (every stop of a plan route) is counted when Google processed the route request (route found or no route found). Counting is informational only and never blocks navigation. Without Firebase configuration the Account section is hidden. Signing in is not required for any other feature.

### 5.5 Travel plans

Plans (days and stops with visited marks) are stored on the device and opened from the Navigation screen. They work offline and hand stops to Organic Maps or Google Maps.

| Capability | Behaviour |
| --- | --- |
| Add stop | OpenStreetMap search (Photon), run only on submit, biased to the previous stop or the device position; or coordinates and full Google Maps links |
| Save from the built-in map | While a map search is being guided: pick the matching OpenStreetMap point, then a new plan (with the current position as a visited first stop) or a day of an existing one. A warning appears beyond 2 km from the map destination; only then is the Google place ID left out. Refused while plans are read-only |
| Show route on map | Whole plan or one day, unvisited stops only, after a confirmation, at most 25 destinations; only with the built-in engine and a Maps key. Reached stops are marked visited |

## 6. Music

The Music screen is a hub with four sources; the last selected source is remembered.

### 6.1 Radio

| Item | Behaviour |
| --- | --- |
| Directory | Radio Browser API (free, no key). Mirrors are discovered at `all.api.radio-browser.info`, with `de1.api.radio-browser.info` as fallback; requests use the `NimiLauncher/1.0` user agent |
| Home list | Stations of the user's country (80 max), sort by Popularity, Votes, Name, Recently changed or Nearby (150 km radius, needs a known position) |
| Country detection | Device locale first, then refined by the IP lookup country code; default `US` if the locale has none |
| Search | By name, browse by country, browse by genre (top 80 tags) |
| Library | Liked radios (star) and recently played, stored locally |
| Playback | Queue of the list that was playing; next / previous wrap around; stream title shown when the station provides one; buffering and error states; click is reported back to the directory |
| Stream handling | A directory-resolved plain-http URL is replaced by the original URL when that is a direct https stream; MP3, AAC and HLS are played; cross-protocol redirects are allowed |
| Failure | "Could not load stations" with a retry action; a station that cannot be played shows an error |

### 6.2 Spotify

- **Without setup**: playback controls, seek and now playing follow the Spotify app's own media session (needs notification access). The now-playing card takes the dominant colour of the album art. If Spotify is not installed, a banner says so.
- **Library browsing** (needs `SPOTIFY_CLIENT_ID` at build time): Liked Songs, playlists, saved albums and search through the Spotify Web API. Sign-in uses Authorization Code with PKCE (no client secret) in a Custom Tab with the redirect `nimilauncher://spotify-callback`; the requested scopes are `user-library-read`, `playlist-read-private`, `playlist-read-collaborative`, `user-read-playback-state`, `user-modify-playback-state` and `user-read-currently-playing`.
- **Playing a tile**: asks Spotify to play it on the active device, or on a phone / first device if none is active. Without Premium, an active device or on other refusals, the Spotify app opens on that item. An expired session asks the user to connect again; offline keeps the stored session.
- **Without a client id**: the source explains the setup steps and still shows the media-session controls.

### 6.3 Local

Lists audio files from the device library (title, artist, album, artwork), with search, and plays them through the in-app player. Needs `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 10-12L). Without the grant the pane shows an explanation and a button.

### 6.4 Now playing

Shows whichever app currently owns the active media session (playing session preferred, otherwise the most recent): title, artist, art (embedded bitmap or artwork URI), seek bar with a live-extrapolated position, transport controls and an "open app" action. Requires notification access. An animated equalizer is drawn in the theme colour.

### 6.5 Background playback

Local and radio playback run in a foreground media service with a system media notification, so music continues when the launcher is not visible. Only this app and system-trusted controllers (notification, system UI) can connect to the session. The service stops when the task is removed unless playback is active.

## 7. Phone

| Feature | Behaviour | Permission |
| --- | --- | --- |
| Keypad | Number entry with delete, call button | `CALL_PHONE` is requested on first call; calls use `ACTION_CALL` |
| Contacts | Searchable list of contacts that have a phone number, starred contacts, launcher-side favorites (star button or long-press) merged with system-starred ones | `READ_CONTACTS` |
| Favorites | Contacts starred inside the launcher, keyed by phone digits | Settings store |
| Recents | Recent call log | `READ_CALL_LOG` |
| Bluetooth chip | Name of the connected Bluetooth audio / headset device, or "No Bluetooth", "Bluetooth off", "No device connected", "Allow Bluetooth" | `BLUETOOTH_CONNECT` (Android 12+) or install-time Bluetooth (Android 10-11) |

The contact list reloads when the system contacts change (debounced 1 s). If no dialer exists, a toast reports it.

## 8. Apps

- Searchable grid of every launchable app.
- Long-press opens actions: Open, Pin to Home / Remove from Home, Open at start / Do not open at start, Use for navigation, App info.
- Pinned apps (max 12, ordered) are managed here, on Home and in Settings > Apps.
- The app list updates when packages are installed, removed or changed.

## 9. Vehicle

### 9.1 OBD-II (optional, off by default)

Enable under Settings > Vehicle. Bluetooth is not touched while the feature is off or while no UI is attached.

| Item | Behaviour |
| --- | --- |
| Adapters | Generic ELM327 (Bluetooth Classic serial), Vgate iCar Pro (BLE), Veepeak (BLE), OBDLink MX+/LX (Bluetooth Classic). Presets differ in transport and timing |
| Device selection | Classic adapters: pick from bonded (paired) devices. BLE adapters: a 10 s BLE scan lists devices |
| Session | Reset (`ATZ`), echo / linefeed / spaces / headers off, automatic protocol (`ATSP0`), then a round-robin poll |
| Readings | RPM, speed, coolant temperature, intake manifold pressure, engine load, battery voltage (PID `0142`, falling back to the adapter's `ATRV` measurement after three misses). The Engine card shows RPM, coolant, battery and intake |
| Status | Off, Bluetooth permission needed, Bluetooth is off, Choose an adapter, Connecting, Connected, Error with a message |
| Resilience | Automatic reconnect with exponential backoff (5 s doubling to 60 s), manual "Test connection", tolerance for up to three consecutive timeouts, bus-silent replies (`UNABLE TO CONNECT`, `CAN ERROR`, ...) treated as timeouts |
| Speed | OBD speed is preferred for display while connected; GPS is the fallback |

Permissions: `BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN` (Android 12+), `BLUETOOTH` / `BLUETOOTH_ADMIN` (Android 10-11).

### 9.2 Maintenance

- Items: Oil change (default 10,000 km), Tires (40,000 km), Filters (15,000 km), Battery (no interval; last service date only).
- The launcher has no real odometer. The user enters the reading once; the app then adds the distance measured by the trip tracker. Resetting the trip does not reset the odometer.
- Each item stores an interval, the last service odometer reading and date; "Mark as done now" records the current estimate.
- Status levels: OK, Soon (less than 25% of the interval left), Due (less than 10% left or overdue). The Home card shows the most urgent item.

## 10. Web

An in-app browser (WebView) with back, forward, reload, home and an address bar. Input is resolved as follows: a value with `://` is loaded as typed, a bare host (contains a dot, no spaces) gets `https://`, anything else becomes a Google search. The home page is `https://www.google.com/`. The browser instance survives switching screens (history and scroll position are kept). Page darkening follows the launcher theme when WebView supports it.

Safety settings: file and content access disabled, mixed content blocked. Non-web schemes are not loaded in the view; only `tel`, `mailto`, `geo`, `market` and `intent` links are forwarded to the system, and `intent:` links are sanitised (component and selector removed, BROWSABLE required).

## 11. Floating button and overlay service

Settings > Apps > Floating button: **Off**, **Home button** or **Speed + home**.

- While another app is in the foreground (the launcher is stopped), a round 60 dp button floats on screen. Tap returns to the launcher; press and hold (350 ms) then drag to move it. The position is saved.
- **Speed + home** also shows a draggable speed badge fed by the location layer, in the chosen speed unit ("--" without a speed).
- The service starts only while the launcher is in the foreground (Android restricts starting location foreground services from the background), so it is not started at boot.
- It requires the overlay permission, plus precise location for the speed badge. Without them the service stops itself and Settings shows what to grant.
- The service runs as a foreground service with a low-importance notification; on Android 14+ without location permission it uses the special-use type instead.

## 12. Appearance and theming

- **Eleven palettes**: Light, Dark, Frost, Sunset, Polar, Forest Night, Deep Ocean, Blossom, Espresso, Onyx, Fern. Each is either a light or a dark palette; the user picks one for the light slot and one for the dark slot.
- **Theme mode**: Auto (system), Auto (sunrise and sunset), Light, Dark. Sun mode uses the last known position and a local solar-elevation calculation; without a position it follows the system.
- **Accent**: palette accent or an override (Blue, Cyan, Amber, Lime, Violet, Coral).
- Picking a palette that contradicts a fixed Light / Dark mode switches the mode so the choice is visible immediately.
- The built-in map follows the theme (day/night).

## 13. Settings

Seven categories (`SettingsCategory`):

| Category | Contents |
| --- | --- |
| General | Set as default launcher (system home chooser), Account (Google sign-in, section 5.4), language, speed / distance / temperature units, time format, screen orientation, keep screen on, brightness slider (needs `WRITE_SETTINGS`) |
| Appearance | Home layout, themes (light and dark slots), accent, card style, trip card, main panel position, starfield, status strip, Restore original design |
| Navigation | Engine, Home and Work addresses, avoid tolls, avoid highways, show traffic, show speed limit, key-missing notice |
| Apps | Floating button mode, pinned apps, open-at-start apps |
| Vehicle | Maintenance records and odometer, OBD-II adapter |
| Workarounds | Navigation diagnostics, open location settings, show the Google terms again |
| About and status | Connection status (Bluetooth, network type), current location source and hint, permissions panel, link to the app's system permission page, version |

The permissions panel shows the status that applies to the running Android version and a **Grant** button for each: precise location, notifications, notification access (media), display over other apps, modify system settings, contacts, phone calls, call history, Bluetooth, music and audio files.

## 14. Autostart and boot

- **Open at start**: the user selects apps in Settings > Apps. After boot the launcher opens them in order (2.5 s apart), then returns to the front.
- Requires the display-over-other-apps permission so Android allows background activity starts. Without it, nothing is launched.
- A `BOOT_COMPLETED` receiver only wakes the launcher (a short, 5 s time-bounded check) when there are apps to start and the sequence has not run this boot; the long sequence runs once the activity is in front.
- Runs at most once per boot: the boot time is persisted (with a 2 minute drift tolerance), so a process restart does not repeat it. A launcher start counts as "after boot" only within 10 minutes of device boot.
- Apps that were uninstalled or refuse the launch are skipped.

## 15. Analytics

PostHog is initialised only when a key is configured at build time; with an empty key the SDK is never started. when a user signs in, only the opaque Firebase uid is sent as identity (never the email). The only custom event in the code is `nav_destination_requested` (status, whether it is billable and the number of destinations).

## 16. Permissions

Declared in `AndroidManifest.xml`. Runtime grants are requested on demand, next to the feature that needs them.

| Permission | Type | Used for |
| --- | --- | --- |
| `INTERNET` | Normal | Weather, radio, Spotify, maps, IP geolocation, web |
| `ACCESS_NETWORK_STATE` | Normal | Online detection, network status, IP fallback trigger |
| `ACCESS_WIFI_STATE` | Normal | Network status indicator |
| `ACCESS_FINE_LOCATION` | Runtime | GPS speed, trip tracking, navigation, maps, floating speed badge |
| `ACCESS_COARSE_LOCATION` | Runtime | Approximate position, weather |
| `READ_MEDIA_AUDIO` | Runtime (Android 13+) | Local music |
| `READ_EXTERNAL_STORAGE` (max SDK 32) | Runtime (Android 10-12L) | Local music |
| `READ_CONTACTS` | Runtime | Contacts list and favorites |
| `READ_CALL_LOG` | Runtime | Recent calls |
| `CALL_PHONE` | Runtime | Placing calls from the keypad and contacts |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (max SDK 30) | Install time | Bluetooth status and OBD on Android 10-11 |
| `BLUETOOTH_CONNECT` | Runtime (Android 12+) | Connected device name, bonded OBD devices, OBD connection |
| `BLUETOOTH_SCAN` (`neverForLocation`) | Runtime (Android 12+) | BLE scan for OBD adapters |
| `POST_NOTIFICATIONS` | Runtime (Android 13+) | Foreground-service notifications |
| `SYSTEM_ALERT_WINDOW` | Special | Floating button and speed badge, background launch of open-at-start apps |
| `WRITE_SETTINGS` | Special | Optional system brightness slider |
| `WAKE_LOCK` | Normal | Network wake mode during playback |
| `VIBRATE` | Normal | Haptic feedback |
| `RECEIVE_BOOT_COMPLETED` | Normal | Open-at-start after boot |
| `FOREGROUND_SERVICE` | Normal | Overlay and playback services |
| `FOREGROUND_SERVICE_LOCATION` | Normal | Overlay service with speed badge |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Normal | Playback service |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Normal | Overlay service (floating button) |
| Notification access (listener) | Special, user-enabled | Reading other apps' media sessions |

Notes:

- The Navigation SDK's own manifest adds further permissions (for example background location and `READ_GSERVICES`); the launcher never requests background location at runtime.
- The manifest `<queries>` block lets the app resolve launchable apps and the packages for Google Maps, Waze, Google Play services and Spotify.
- Cleartext HTTP traffic is permitted in the network security config because radio streams and station icons come from arbitrary third-party hosts and many only offer plain http. The launcher's own API calls (Spotify, Google, weather, IP geolocation) use HTTPS.

## 17. Known limits

- Built-in navigation depends on Google Play services and the Navigation SDK; the SDK provides no way to inject a location, so a route request without a GPS fix ends with a timeout error and diagnostics.
- Spotify browsing in development mode only signs in accounts added under User Management in the Spotify dashboard; playback through the Web API needs Premium and an active device, otherwise the Spotify app opens.
- The maintenance odometer is an estimate built from GPS distance, not the vehicle's real odometer.
- Without notification access the media card, Now playing and the Spotify controls cannot see other apps' sessions.
