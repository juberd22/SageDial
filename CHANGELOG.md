# Changelog

## [1.2.1] - 2026-12-23

### Fixed
- **CNAP caller-name priority:** Reversed the incoming caller-name resolution order in `CallManager` so a **saved local contact name** (`ContactsContract.PhoneLookup`) always takes priority over carrier-supplied **CNAP** (`Call.Details.callerDisplayName`). CNAP (including international-call labels) is now used as fallback when no saved contact matches, followed by the phone number.
- Applied consistent contact-first resolution across the full-screen incoming call UI, heads-up/ongoing call notifications, secondary call banner, and conference participant rows.
- Added exact `PhoneLookup` candidate matching for Indian `+91`, `91`, trunk `0`, and formatted numbers (spaces/hyphens), graceful `READ_CONTACTS` denial handling, and cache clearing when all calls end so temporary caller-name data is not retained.

## [1.2.0] - 2026-12-23

### Added
- **Incoming & ongoing call notification system (`CallNotificationManager` & `CallActionReceiver`):**
  - Dedicated `sagedial_incoming_calls` (`IMPORTANCE_HIGH`, silent so Android Telecom plays the system ringtone) and `sagedial_ongoing_calls` (`IMPORTANCE_LOW`) notification channels.
  - Native `NotificationCompat.CallStyle` heads-up banners and lock-screen alerts with muted sage green branding, circular contact avatar (cached off main thread, `<= 128 px`), and **Accept / Decline / Hang up** actions using `FLAG_IMMUTABLE` `PendingIntent`s.
  - **Context-aware presentation:** Uses `PowerManager.isInteractive` and `KeyguardManager.isKeyguardLocked` to show the full-screen incoming call screen when the device is idle/locked (and `canUseFullScreenIntent()` is allowed on Android 14+), and shows a compact heads-up banner when actively using another app.
  - **Survives Recents swipe-away:** Driven directly by Android Telecom's `InCallService` binding — no permanently running foreground service.
  - Added non-exported `CallActionReceiver` (`android:exported="false"`) delegating directly to `CallManager`.
  - Added **Incoming call notifications** status/permission row in **Settings** for `POST_NOTIFICATIONS` (Android 13+) and full-screen intent settings (Android 14+).

### Permissions Added
- `POST_NOTIFICATIONS` (runtime permission on Android 13+ for incoming/ongoing call notifications).
- `USE_FULL_SCREEN_INTENT` (allows full-screen incoming call UI on idle/locked screens when permitted by Android 14+).

## [1.1.0] - 2026-12-21

### Changed
- **Minimal Incoming Call redesign:** Rebuilt `IncomingCallView` to use SageDial's exact **Earth & Sage Material 3** theme tokens (`background`, `onBackground`, `surface`, `surfaceContainerLow`, `primary`, `error`, `tertiaryContainer`, `outlineVariant`) — zero hardcoded hex colors, zero gradients, and zero pulsing animations.
- Works seamlessly in both Dark (*Deep Forest*) and Light (*Warm Linen*) themes with restrained `96 dp` avatar, balanced `68 dp` circular swipe-up/tap **Decline** & **Answer** controls, compact **Reply with message** & **Silence** pills, and a matching theme-native bottom sheet.

## [1.0.1] - 2026-12-21

### Fixed
- **Create / Save Contact top bar contrast:** Wrapped `CreateContactScreen` in a Material 3 `Surface` with explicit `background` / `onBackground` colors and tinted the Close (`×`) icon and title so they are clearly readable in both dark and light themes.
- **Contacts & Recents action button overlap:** Replaced cramped `IconButton` circles (whose 48 dp Material minimum touch target caused visual overlap) with evenly spaced `36 dp` circular `Surface` buttons (`8 dp` gap) for **Call**, **SMS**, and **WhatsApp**.

## [1.0.0] - 2026-12-21

### Added
- Initial public signed release of SageDial with direct WhatsApp / WhatsApp Business messaging, Earth & Sage Material 3 theme, T9 dialing, dual-SIM calling, incoming-call swipe screen, Telecom multi-call / conference support, Recents with filters & Call Details, local Create / Save Contact, Favourites, Speed Dial, Blocked Numbers, SMS intents, keypad haptics & DTMF sound, and R8 release optimisations.
