# Security Policy

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities or anything that could expose user privacy.

Instead, report security issues privately using **GitHub Security Advisories** (if enabled on the repository) or by contacting the maintainer directly at the contact email listed in `docs/PRIVACY_POLICY.md`.

When submitting a report, please include:
- A clear description of the issue and potential impact.
- Steps to reproduce the behaviour.
- Affected SageDial version / commit, Android version, and device model.
- Relevant logs (please **redact** personal phone numbers, contact names, and private identifiers).

---

## Data Handling & Privacy

- **No network access:** SageDial does **not** declare `android.permission.INTERNET`. Android prevents the app from making network connections.
- **No third-party tracking or ads:** Only standard AndroidX / Jetpack libraries (`core-ktx`, `lifecycle`, `activity-compose`, `compose`, `material3`, `datastore-preferences`) are included.
- **Local storage:** Settings, message templates, favourites, and speed-dial slots are stored strictly on-device in Jetpack DataStore.
- **User-initiated intents only:** Numbers leave SageDial only when you explicitly tap **Call**, **SMS** (`ACTION_SENDTO` / `smsto:`), or **WhatsApp** (`https://wa.me/`).

SageDial has **not** been independently security-audited or security-certified.

---

## Permissions Justification

- `CALL_PHONE` — Direct outgoing calls initiated by the user.
- `READ_PHONE_STATE` — Dual-SIM account detection and call-details SIM identification.
- `READ_CALL_LOG` — On-device Recents history and Call Details screen.
- `READ_CONTACTS` — On-device contact search, T9 matching, caller names, and photos.
- `WRITE_CONTACTS` — Requested at runtime only when saving a contact locally.
- `POST_NOTIFICATIONS` — Requested on Android 13+ to display heads-up incoming-call and ongoing-call notifications.
- `USE_FULL_SCREEN_INTENT` — Enables full-screen incoming-call UI when the device is idle or locked (gated by Android 14+ `canUseFullScreenIntent()`).
- `VIBRATE` — Optional keypad haptic feedback.
- `BIND_INCALL_SERVICE` — Required by Android for selectable default Phone app support (`ROLE_DIALER`).

`SEND_SMS` and `INTERNET` are intentionally **not** requested.

---

## Google Play Protect Status

A debug APK sideloaded during early development previously triggered a **Google Play Protect** harmful-app warning (*"This app is fake. It tries to take over your device or steal your data."*).

After signing the R8-optimised production release build (`v1.0.0`, `com.sagedial.app`) with SageDial's dedicated release key:
- **Tested device:** Nothing Phone 3a Pro (`A059P`, Android 17)
- **Tested APK SHA-256:** `7E2862179BF13084606EC07EA94089DEEBA19ABE2A5B3A752A40D91386739474`
- **Signing certificate SHA-256:** `51:0C:C9:B0:D2:BB:53:7D:92:20:5F:30:AA:2C:79:8B:A2:CE:E8:86:92:C6:41:BB:9C:B1:8B:F7:F3:0F:33:EC`
- **Manual Play Protect scan result:** *No harmful apps found*

*Note: A single clean scan does not guarantee permanent clearance across all devices, OS versions, or future heuristic updates. If you ever encounter a Play Protect warning on a release binary, please report it via GitHub Security Advisories.*
