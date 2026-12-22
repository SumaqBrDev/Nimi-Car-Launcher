# Contributing to Nimi Car Launcher

Thanks for your interest in contributing to **Nimi Car Launcher**! To keep the project healthy and to protect its dual-licensing model, please follow these guidelines. By participating you agree to the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately as described in [SECURITY.md](SECURITY.md).

## Prerequisites

- JDK 17 (the Android Studio bundled JBR works).
- Android SDK with `platforms;android-36` and `build-tools;36.0.0` (Android Studio installs them).
- Copy [`local.properties.example`](local.properties.example) to `local.properties` and set `sdk.dir`.

You do not need any API key or account to build, test or contribute to most of the app. The [setup guide](docs/SETUP.md) explains the optional integrations (Google Maps and Navigation, Firebase sign-in, Spotify, PostHog, release signing). Without them the app still builds and runs; navigation falls back to external apps.

## Build and test

CI runs exactly this on every push and pull request to `main`:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug     # Windows: gradlew.bat ...
```

Run it before opening a PR. `./gradlew lintDebug` is also useful.

### Emulator and demo tips

- Create an AVD with API 29 or newer in **landscape** (for example 1280x720, the target is a car head unit). The primary design target is landscape; portrait must keep working.
- The build packages only ARM native libraries by default. For an x86 or x86_64 emulator add `-PemulatorAbi`: `./gradlew :app:installDebug -PemulatorAbi`.
- `-PdemoMode=true` (debug builds only) swaps Spotify and OBD for offline mock data, so you can work on those screens without accounts or hardware.

## Project structure

Source lives in `app/src/main/java/com/antigravity/nimilauncher/` (`data/`, `service/`, `ui/`, `navigation/`). See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for layers, state management and the full package map, and [docs/FUNCTIONAL_SPEC.md](docs/FUNCTIONAL_SPEC.md) for behavior by screen.

## Code style

- Kotlin [official coding conventions](https://kotlinlang.org/docs/coding-conventions.html), 4-space indent, lines up to about 140 characters. [`.editorconfig`](.editorconfig) encodes this; most editors pick it up automatically.
- UI is Jetpack Compose with Material 3. State lives in ViewModels exposed as `StateFlow`.
- No hardcoded user-facing strings: put them in `app/src/main/res/values/strings.xml` (English) and add the Spanish translation in `app/src/main/res/values-es/strings.xml`.
- Code, identifiers, comments and default UI strings are in English.
- Keep pure logic free of Android classes so it can be unit-tested on the JVM (see `app/src/test/`). New logic should come with a test.
- Never commit `local.properties`, `keystore.properties`, `google-services.json`, `.firebaserc`, keystores or API keys.

## Branch and pull request flow

1. **Fork** this repository and clone your fork.
2. Create a branch from `main`:
   ```bash
   git checkout -b feat/short-description
   ```
3. Commit with [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`).
4. Run `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
5. Open a **Pull Request** against `main` and fill in the template: what changed, how you tested it (device or emulator, Android version). On your first PR, sign the CLA when the CLA Assistant bot asks.
6. CI must pass. Keep PRs focused; large changes are easier to review when discussed in an issue first.

Looking for something to work on? Check the issues labelled [good first issue](https://github.com/SumaqBrDev/Nimi-Car-Launcher/labels/good%20first%20issue) and [help wanted](https://github.com/SumaqBrDev/Nimi-Car-Launcher/labels/help%20wanted).

## Contributor License Agreement (CLA)

By submitting any contribution (code, documentation, fixes or suggestions) to this repository through Pull Requests, Issues or any other means, you agree to the following terms:

1. **Grant of rights:** You grant the project maintainer (**SumaqBrDev / StratAi Consulting**) a perpetual, worldwide, non-exclusive, irrevocable, royalty-free license to use, reproduce, modify, distribute and **sublicense** your contributions under both the **GNU AGPL v3.0** (with the additional permission in [LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md)) and **proprietary Commercial Licenses**.
2. **Original work:** You state that the contribution is your original work and that you have the legal right to grant this license.
3. **No obligation to merge:** The maintainer may accept, modify or reject any contribution.

*This agreement keeps the project free for the community while it is funded through commercial licensing.*

### How acceptance is recorded

Signatures are collected by [CLA Assistant](https://cla-assistant.io/SumaqBrDev/Nimi-Car-Launcher). On your first pull request the bot posts a comment with a link; sign in with GitHub and accept the agreement once. The signature covers all your future contributions to this repository, and the PR status check stays pending until every commit author has signed. The text you sign is published at <https://gist.github.com/SumaqBrDev/581892e260d204cdcfe6a654744a67c1> and matches this section.

If you contribute on behalf of an employer, make sure you are authorized to grant these rights. The maintainer will not merge a PR whose CLA check is not green.
