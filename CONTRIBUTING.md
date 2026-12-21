# Contributing to SageDial

Thanks for your interest in improving SageDial! Contributions that keep the app lightweight, privacy-conscious, ad-free, and smooth on mid-range Android hardware are welcome.

---

## Development Setup

1. Install **Android Studio** (or JDK 17+ with Android SDK `android-36` and `build-tools;36.0.0`).
2. Clone the repo and open it in Android Studio (or create `local.properties` with `sdk.dir=...`).
3. Build from the command line:
   ```bash
   ./gradlew assembleDebug
   ```
4. Never commit `local.properties`, `signing.properties`, keystores (`*.jks` / `*.keystore`), or built APKs/AABs.

---

## Branch Naming

- `feat/<short-description>` — new features
- `fix/<short-description>` — bug fixes
- `perf/<short-description>` — performance improvements
- `docs/<short-description>` — documentation updates

---

## Commit Conventions

Use short, imperative, descriptive messages:
- `fix: close InCallActivity immediately on STATE_DISCONNECTED`
- `perf: precompute relative timestamps on Dispatchers.IO`
- `docs: document Telecom multi-call architecture`

---

## Pull Request Checklist

- Keep changes focused and modular — avoid unrelated refactors.
- **Do not** add `INTERNET`, `SEND_SMS`, analytics, or advertising SDKs without strong justification and prior discussion.
- Keep I/O (`ContactsContract`, `CallLog`, DataStore, bitmap decoding) off the main thread.
- Preserve existing Compose optimisations (`@Immutable` models, `contentType`, memoized counts, `safeDrawingPadding()`).
- Verify `./gradlew assembleDebug` succeeds with zero new errors.
- Include brief test notes (device model, Android version, and scenarios checked). Never post real phone numbers or contact names in PRs or issues.

---

## Coding Style

- Follow standard Kotlin official style (`kotlin.code.style=official` in `gradle.properties`).
- Reuse existing theme colors and components under `ui/theme/` and `ui/components/`.
- Prefer simple, readable Jetpack Compose code over heavy abstractions or unnecessary dependencies.

---

## Reporting Bugs & Security Issues

- Use the GitHub issue templates under `.github/ISSUE_TEMPLATE/` for bugs, feature requests, and performance issues.
- For security vulnerabilities, follow [`SECURITY.md`](SECURITY.md) — do **not** report sensitive security details publicly.
