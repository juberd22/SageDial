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
- `VIBRATE` — Optional keypad haptic feedback.
- `BIND_INCALL_SERVICE` — Required by Android for selectable default Phone app support (`ROLE_DIALER`).

`SEND_SMS` and `INTERNET` are intentionally **not** requested.

---

## Known Unresolved Issue: Google Play Protect Warning

A debug APK sideloaded during development previously triggered a **Google Play Protect** harmful-app warning.

- This warning has **not** been dismissed as a false positive and remains **unresolved**.
- Likely factors requiring formal investigation include:
  - Signing with an unverified debug key outside the Google Play Store.
  - Declaring sensitive dialer permissions (`READ_CALL_LOG`, `CALL_PHONE`, `WRITE_CONTACTS`, `BIND_INCALL_SERVICE`), which Play Protect scrutinises heavily for unknown APKs.
- Before claiming security clearance or publishing widely, test a properly signed **release** build (with a dedicated production keystore) through Google Play Protect verification / Play Console review and document the outcome.
