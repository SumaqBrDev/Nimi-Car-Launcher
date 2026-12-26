# Changelog

All notable changes to Nimi Car Launcher are documented in this file.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Versions before 1.0.0 are development pre-releases, grouped by the day they were built.

## [Unreleased]

### Added
- Travel plans that work without internet, opened from the Navigation screen: days and stops typed by hand or imported from GPX, KML and KMZ files, visited marks, a next-stop card, and navigation to the exact coordinates in Organic Maps (offline) or Google Maps. Plans are stored only on the device.
- Stops can be added by searching for a place in OpenStreetMap (through the public Photon server; data © OpenStreetMap contributors, ODbL), and a trip running on the built-in map can be saved to a travel plan. Of the Google data only the place ID is stored.
- "Show route on map" requests a guided route through the unvisited stops of a plan or a day (up to 25) on the built-in map, after a confirmation. It opens with the whole route in view, and a new map button shows it again during any trip. Reached stops are marked as visited, and each requested destination counts as billable.
- Optional Google sign-in (Firebase Auth) with a monthly count of billable navigation destinations in Cloud Firestore; hidden when the build has no Firebase configuration.
- `AGENTS.md`, a playbook that lets a user's AI agent build, sign, install and configure a personal copy, plus a user guide for doing it by hand.
- Trip card selector between the current trip and a running total, each with its own reset; resetting the total asks for confirmation.
- Debug-only demo mode (`-PdemoMode=true`) with offline mock Spotify and OBD data.

### Changed
- Classic 2 home layout always shows the gauge cards, road view and engine card.

### Fixed
- Average speed looked frozen because a trip never ended and accumulated every drive. A new trip now starts when the car moves after 2 hours or more parked. Data accumulated by earlier versions is kept as the new total.
- GPS glitches no longer add impossible jumps to the trip distance, average speed or odometer.
- During guidance the bottom trip card no longer covers the vehicle arrow or the Google logo.
- Artwork on short home media cards is no longer drawn under the title and controls.

### Security
- Untrusted servers, pages and adapters can no longer crash or stall the launcher: artwork redirects are limited to http(s), OBD replies and HTTP responses are size-capped, and only http(s) radio streams are played.
- Web pages can open other apps only after a tap in the visible browser, and analytics no longer captures deep links such as the Spotify sign-in callback.
- Guava is updated to 33.7.2, which fixes a denial of service (CVE-2026-102554) in the version requested by other libraries.

## [1.0.0] - 2026-11-30

First public release, published as open source under a dual license.

### Added
- Public repository with an AGPL-3.0 license, a Google SDK exception and a commercial license option.
- Four new palettes (Blossom, Espresso, Onyx, Fern), bringing the total to eleven, plus an optional Starfield background.
- Navigation map day/night mode that follows the selected theme.
- Standard and Gauge card styles for the dashboard, and a maximum-speed readout in the trip card.
- Two more home layouts, Dock and Rail, for a total of seven.
- Road view trip card, an animated canvas that only renders while the vehicle is moving.
- Speed limit sign and a lane guidance strip for the next maneuver, fed by the Navigation SDK.
- Maintenance records (oil, tires, filters, battery) driven by the measured odometer, which a trip reset does not clear.
- Optional OBD-II integration for ELM327 adapters, off by default: generic Bluetooth, Vgate iCar Pro BLE, Veepeak BLE and OBDLink MX+/LX presets showing RPM, coolant temperature, battery voltage and intake pressure. OBD speed is preferred when connected, with GPS as fallback.
- Settings split into categories (General, Appearance, Navigation, Apps, Vehicle, Workarounds, About and status).
- Workarounds category with navigation diagnostics for head units that hide system pages.
- In-app language selector (System, English, Español).
- "Restore original design" action in Appearance.

### Changed
- The original home design is back as the default layout under the name Classic 1; the previous Classic layout is now Classic 2.
- Navigation initialization (20 s) and route requests (30 s) now time out with specific errors (route timeout, Google Play services missing or outdated).

### Fixed
- Route request could wait forever with no feedback: it had no timeout. It now ends with a specific error and diagnostics (the Navigation SDK offers no way to inject a location, so it depends on Google Play services having a fix).
- Picking a destination suggestion on Home did not start the route: only a text search was sent and the place id was lost.
- The original home screen could not be selected again after trying the new layouts: it had no entry in the layout picker (now Classic 1).

### Security
- API keys and signing configuration stay out of the repository (`local.properties`, `keystore.properties` and keystores are git-ignored); analytics stays disabled when no key is set.

### Licensing
- Dual license: GNU AGPL-3.0 with a Section 7 exception for Google SDKs (see `LICENSE` and `LICENSE-EXCEPTION.md`), or a commercial license (see `COMMERCIAL_LICENSE.md`).
- A Contributor License Agreement (CLA) was added to `CONTRIBUTING.md`.

## [0.3.0] - 2026-11-29

### Added
- Selectable home layouts (Classic, Map first, Minimal, Media), chosen in Settings > Appearance and remembered between sessions.
- The pinned-apps dock now renders as a card on the home page.

### Fixed
- Map tiles stayed black: the Google Cloud project had no billing account linked (configuration, not code). Verified on the emulator once billing was linked.
- Phantom speed readings (about 122 km/h) after GPS position jumps: SpeedDeriver now rejects derived speeds that would need more than 8 m/s² of acceleration until a second fix confirms them.

## [0.2.0] - 2026-11-28

### Added
- Built-in navigation with the Google Navigation SDK, Maps and Places: place search, nearby categories, as-you-type destination suggestions and turn-by-turn guidance. The build works with an empty key.
- Location fallback chain: GPS, then Google fused location, then Wi-Fi or mobile network, then public IP. Speed and bearing come only from GPS-class sources.
- Spotify integration: playback controls and now playing from the media session, plus library browsing through the Web API with PKCE sign-in.
- Star toggle and long-press for launcher-side favorite contacts, merged with the system-starred ones.
- Now-playing card with an equalizer under the controls in the theme color, and album art for Spotify with a default image when none exists.
- Home UI redesigned: new clock, centered and larger date and weather numbers, and a resized dock card.
- Emulator workflow for testing on an Android 10 head unit profile (x86 libraries are packaged only with `-PemulatorAbi`).

### Changed
- Home layout reworked so date and weather sit under the pinned-apps dock at the bottom left.
- Spotify search page size reduced to 10 to match Spotify's new limit.
- Soft keyboard now uses `adjustNothing` and the root insets exclude the IME.

### Fixed
- Map stayed black and destination search failed silently: errors from Maps and Places (authorization, load timeout) are now surfaced in the UI and logged under the `NimiNav` tag.
- Speedometer and trip distance never registered: speed is now derived from consecutive GPS or fused fixes (SpeedDeriver), ignoring fixes with accuracy worse than 50 m and impossible speeds.
- Speedometer and music card shifted out of place when searching on Home: the keyboard insets were resizing the whole layout.
- Favorite contacts did not show in the Favorites tab.
- Navigation SDK terms dialog was never shown, which blocked guidance.

## [0.1.0] - 2026-11-27

Initial pre-release: a from-scratch, original Kotlin and Jetpack Compose launcher for Android car head units.

### Added
- Dashboard with GPS speedometer, moving-time trip timer, compass, clock and Open-Meteo weather.
- Phone screen with dialer, contacts and Bluetooth status.
- App drawer with a reorderable dock, navigation shortcuts (Maps, Waze, any app, saved Home and Work), open-at-start apps, keep-screen-on and brightness control.
- Music hub with internet Radio (Radio Browser), local files and Now playing for any media session, with background playback and a media notification.
- Themes with preview cards, optional accent override and automatic light/dark modes (follow system or sunrise/sunset).
- Floating draggable button over other apps and an optional floating speedometer.
- Settings screen with a permissions panel.
- PostHog analytics, enabled only when an API key is provided.
- English and Spanish UI strings.

### Changed
- Build targets Android 10 (minSdk 29), so a single APK covers Android 10 through 16.
- Product renamed to Nimi Launcher (package `com.antigravity.nimilauncher`).
