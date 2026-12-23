# SageDial

A modern, lightweight, privacy-conscious Android dialer built with **Kotlin**, **Jetpack Compose**, and **Material 3**. SageDial combines everyday phone calling, contact management, and **direct WhatsApp messaging without requiring you to save every number first**.

- **Completely free** — no ads, no subscriptions, no tracking.
- **Offline by design** — does **not** request `android.permission.INTERNET`.
- **Muted Earth & Sage design** — warm linen light mode and deep forest dark mode (optional dynamic wallpaper colors in Settings).

---

## Features

### Implemented
- **Keypad & Direct WhatsApp Messaging**
  - Send a WhatsApp or WhatsApp Business message directly to any unsaved number via `https://wa.me/` Android intents (with a chooser sheet when both are installed, or browser fallback if neither is installed).
  - Automatic phone-number normalization with a searchable country code picker (`+91` default).
  - Quick message template chips (customizable in Settings).
  - Clipboard phone-number detection chip on resume + manual paste + share-sheet (`ACTION_SEND`, `text/plain`) support.
  - Lowered, one-handed keypad with crisp haptic feedback and subtle DTMF sound (each independently toggleable in Settings).
  - **T9 contact search** directly above the keypad while typing (word-start, full name, partial T9, and digit matching).
  - **Speed dial** on digits `2`–`9` (long-press to call).
  - Quick **SMS** (`ACTION_SENDTO` + `smsto:`) and **Save contact** chips for typed numbers.
- **Calling, Dual SIM & Multi-Call**
  - Direct calling (`ACTION_CALL`) with fallback to `ACTION_DIAL` when permission is not granted.
  - Selectable **Default Phone app** (`RoleManager.ROLE_DIALER` + `InCallService`).
  - Dual-SIM support: **Ask every time** (bottom-sheet picker) or pin a default SIM.
  - Redesigned **Incoming Call screen** with swipe-up or tap **Answer / Decline**, **Reply with message** (`Call.reject(true, message)` — predefined + custom replies), **Silence** ringtone, SIM badge, and contact photo/avatar.
  - Ongoing call controls: Mute, Speaker, Hold/Resume, Add Call, Swap, and real Android Telecom **Conference Merge** + participant controls (enabled only when reported as supported by Telecom/carrier).
- **Recents & Call Details**
  - Searchable call history with **All**, **Unsaved**, **Missed**, **Incoming**, and **Outgoing** filters.
  - Long-press context menu (*Call details*, *Send SMS*, *Save as new contact*, *Copy number*).
  - Dedicated **Call Details** screen showing contact photo/avatar, name (or *Unsaved*), number, call type (`Incoming`, `Outgoing`, `Missed`, `Rejected`, `Blocked`), date & time, duration, call count for that number, and SIM used (when available), plus **Call**, **SMS**, **WhatsApp**, **Copy**, **Save as new contact**, **Add to existing contact**, **Edit contact**, and **Block**.
- **Contacts & Favourites**
  - Local contact search by name or number.
  - **Favourites** star toggle + filter chip with one-tap Call, SMS, and WhatsApp buttons.
  - Dedicated **Create / Save Contact** screen saving directly via Android's `ContactsContract` (`Device (local only)` or available device accounts) with duplicate detection and validation.
- **Blocked Numbers**
  - Uses Android's native `BlockedNumberContract` (available when SageDial is set as the default Phone app; explains the Android role limitation otherwise).

### Planned / Not Yet Implemented
- In-app contact photo picker during contact creation (currently displays existing photos in Call Details & Incoming Call, and supports editing via the system Contacts app).
- Automated unit & instrumentation tests (JUnit / Macrobenchmark).
- Production Google Play release signing & listing.

---

## Screenshots

Captured directly from a **Nothing Phone 3a Pro** running the signed `v1.0.0` release build (dark theme, dummy number only, zero personal data):

| Main Dialer Keypad | Direct WhatsApp, SMS & Save | Settings |
| :---: | :---: | :---: |
| ![SageDial main dialer keypad](docs/screenshots/dialer.png) | ![SageDial active dialer with dummy number](docs/screenshots/whatsapp.png) | ![SageDial settings screen](docs/screenshots/settings.png) |

*Additional screens (`recents.png`, `contacts.png`, `call-details.png`, `create-contact.png`, `incoming-call.png`) were intentionally omitted to avoid exposing real personal contacts, call history, or account email addresses. See [`docs/screenshots/README.md`](docs/screenshots/README.md).*

---

## Tech Stack

- **Language:** Kotlin `2.1.20`
- **UI:** Jetpack Compose (BOM `2025.04.00`), Material 3, Material Icons Extended
- **Persistence:** Jetpack DataStore Preferences `1.1.4`
- **Platform APIs:** Android Telecom (`InCallService`, `Call`, `TelecomManager`), `RoleManager`, `ContactsContract`, `CallLog`, `BlockedNumberContract`, `SubscriptionManager`
- **Build:** AGP `8.13.0`, Gradle `8.14.3`, JDK 17+, `compileSdk 36`, `targetSdk 36`, `minSdk 26`
- **Release Optimization:** R8 minification & resource shrinking enabled

---

## Development Setup & Build Instructions

### Prerequisites
- Android Studio (latest stable) or JDK 17+ and Android SDK (`platforms;android-36`, `build-tools;36.0.0`).

### Clone & Build
1. Clone the repository:
   ```bash
   git clone <repository-url>
   cd SageDial
   ```
2. Create `local.properties` (automatically generated by Android Studio, git-ignored):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`
4. *(Optional)* Build an unsigned release APK (R8 + resource shrinking enabled):
   ```bash
   ./gradlew assembleRelease
   ```
5. *(Optional)* Local release signing: copy `signing.properties.example` to `signing.properties` (git-ignored) and fill in your keystore details, or set `SAGEDIAL_KEYSTORE_PATH`, `SAGEDIAL_KEYSTORE_PASSWORD`, `SAGEDIAL_KEY_ALIAS`, and `SAGEDIAL_KEY_PASSWORD` in your environment.

---

## Permissions

| Permission | Why It Is Needed |
| :--- | :--- |
| `CALL_PHONE` | Places calls directly from SageDial (`ACTION_CALL`). Falls back to `ACTION_DIAL` if denied. |
| `READ_PHONE_STATE` | Detects active SIM cards on dual-SIM devices for SIM selection and call details. |
| `READ_CALL_LOG` | Loads recent calls on-device for the Recents tab and Call Details screen. |
| `READ_CONTACTS` | Enables contact search, T9 dialing, saved-name resolution, and caller photos/names on-device. |
| `WRITE_CONTACTS` | Requested **only** when the user explicitly saves a contact via the Create/Save Contact screen. |
| `POST_NOTIFICATIONS` | Displays heads-up incoming-call banners and ongoing-call notifications on Android 13+. |
| `USE_FULL_SCREEN_INTENT` | Shows the full-screen incoming-call UI when the phone is idle/locked (respects Android 14+ restrictions). |
| `VIBRATE` | Provides optional keypad haptic feedback. |
| `BIND_INCALL_SERVICE` *(service permission)* | Required by Android so SageDial can act as a selectable default Phone app (`ROLE_DIALER`). |

**Not requested:** `INTERNET`, `SEND_SMS`, `RECORD_AUDIO`, location, or advertising IDs. SMS composition strictly uses `Intent.ACTION_SENDTO` with `smsto:`.

---

## Privacy Principles

- **Offline-first:** No `INTERNET` permission; zero servers, zero telemetry, zero ads.
- **Local storage only:** Preferences, templates, favourites, and speed-dial slots live in Jetpack DataStore on the device.
- **User-initiated handoffs:** Phone numbers only leave SageDial when you tap **Call**, **SMS**, or **WhatsApp**.

See [`docs/PRIVACY_POLICY.md`](docs/PRIVACY_POLICY.md) and [`docs/architecture.md`](docs/architecture.md) for more details.

---

## Known Limitations & Unresolved Issues

- **Google Play Protect warning (unresolved):** A debug APK sideloaded during development may trigger a Google Play Protect warning due to unverified signing and sensitive dialer permissions (`READ_CALL_LOG`, `CALL_PHONE`, `BIND_INCALL_SERVICE`). This has **not** yet been verified or cleared against Play Protect with a production-signed release build — see [`SECURITY.md`](SECURITY.md).
- **Conference calling depends on carrier/SIM:** Real conference merging requires IMS/VoLTE carrier support; SageDial only displays **Merge** when Android Telecom reports merging is supported.
- **Blocked numbers require default Phone role:** Android's `BlockedNumberContract` only permits the default dialer to read or edit system blocked numbers.
- **Adaptive refresh rate:** On devices like Nothing Phone 3a Pro in Dynamic refresh-rate mode, the OS may cap third-party apps at 90 Hz while allowing system apps to run at 120 Hz. SageDial does not override or lock the display refresh rate.

---

## Contributing

Contributions are welcome! Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request.

## License

This project is licensed under the **MIT License** — see the [`LICENSE`](LICENSE) file for details.
