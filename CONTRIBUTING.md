# Contributing to Nimi Car Launcher

Thanks for your interest in contributing to **Nimi Car Launcher**! To keep the project healthy and to protect its dual-licensing model, please follow these guidelines.

## 1. Workflow (Pull Requests)

1. **Fork** this repository.
2. Create a branch for your feature or fix:
   ```bash
   git checkout -b feat/feature-name
   ```
3. Follow **Conventional Commits** (`feat:`, `fix:`, `docs:`, `refactor:`, `chore:`).
4. Make sure the release build compiles without Kotlin errors:
   ```bash
   ./gradlew assembleRelease
   ```
5. Keep code, comments and default UI strings in English, and add the Spanish translation in `app/src/main/res/values-es/strings.xml`.
6. Never commit `local.properties`, `keystore.properties`, keystores or API keys.
7. Open a **Pull Request** describing what changed and how you tested it (device or emulator, Android version).

## 2. Contributor License Agreement (CLA)

By submitting any contribution (code, documentation, fixes or suggestions) to this repository through Pull Requests, Issues or any other means, you agree to the following terms:

1. **Grant of rights:** You grant the project maintainer (**SumaqBrDev / StratAi Consulting**) a perpetual, worldwide, non-exclusive, irrevocable, royalty-free license to use, reproduce, modify, distribute and **sublicense** your contributions under both the **GNU AGPL v3.0** (with the additional permission in [LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md)) and **proprietary Commercial Licenses**.
2. **Original work:** You state that the contribution is your original work and that you have the legal right to grant this license.
3. **No obligation to merge:** The maintainer may accept, modify or reject any contribution.

*This agreement keeps the project free for the community while it is funded through commercial licensing.*
