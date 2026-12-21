# SageDial Architecture

This document describes the **actual implemented architecture** of SageDial based on the current Kotlin source code under `app/src/main/java/com/sagedial/app/`.

---

## High-Level Structure

```text
app/src/main/java/com/sagedial/app/
├── MainActivity.kt               # Main host Activity, tab switching, permissions & overlays
├── InCallActivity.kt             # Isolated in-call Activity (singleTask, excludeFromRecents)
├── call/
│   └── SageInCallService.kt      # InCallService + CallManager singleton state machine
├── data/
│   ├── BlockedNumbersRepository.kt   # Android BlockedNumberContract wrapper
│   ├── CallLogRepository.kt          # CallLog queries + PhoneLookup + fast relative time
│   ├── ContactsRepository.kt         # ContactsContract load, T9 search, saveNewContact
│   ├── CountryCodes.kt               # Built-in dial-code list
│   └── PreferencesRepository.kt      # Jetpack DataStore persistence
├── ui/
│   ├── components/
│   │   ├── BlockedNumbersSheet.kt
│   │   ├── CallDetailsSheet.kt       # Legacy sheet (superseded by CallDetailsScreen)
│   │   ├── CountryPickerSheet.kt
│   │   ├── IncomingCallView.kt       # Redesigned incoming call screen + swipe controls
│   │   ├── SimChooserSheet.kt
│   │   ├── SpeedDialSheet.kt
│   │   └── WhatsAppChooserSheet.kt
│   ├── screens/
│   │   ├── CallDetailsScreen.kt
│   │   ├── ContactsScreen.kt
│   │   ├── CreateContactScreen.kt
│   │   ├── KeypadScreen.kt
│   │   ├── RecentsScreen.kt
│   │   └── SettingsScreen.kt
│   └── theme/
│       ├── Color.kt                  # Earth & Sage light/dark palette
│       ├── Theme.kt                  # Material 3 SageDialTheme
│       └── Type.kt                   # Typography (tabular numerals for dialer)
└── util/
    ├── IntentHelper.kt               # WhatsApp, Call, SMS, Contact, RoleManager intents
    ├── KeypadFeedbackHelper.kt       # Vibrator haptics + ToneGenerator DTMF feedback
    └── PhoneNumberUtils.kt           # Sanitization, extraction, E.164 normalization
```

*(Note: SageDial currently uses lightweight Compose state hoisting inside `MainActivity` / `SageDialApp` rather than separate Jetpack `ViewModel` classes.)*

---

## Activities & Navigation

1. **`MainActivity`** (`launchMode="singleTop"`, `enableEdgeToEdge()`)
   - Hosts a Material 3 `Scaffold` with a 4-tab `NavigationBar`:
     - **Keypad** (`KeypadScreen`)
     - **Recents** (`RecentsScreen`)
     - **Contacts** (`ContactsScreen`)
     - **Settings** (`SettingsScreen`)
   - Renders full-screen overlays outside the `Scaffold` (each with `Modifier.safeDrawingPadding()` and `BackHandler`):
     - `CallDetailsScreen`
     - `CreateContactScreen`
   - Handles incoming `ACTION_DIAL`, `ACTION_VIEW` (`tel:`), and `ACTION_SEND` (`text/plain`) intents.
   - Hoists `recentCalls`, `contacts`, `simAccounts`, `blockedNumbers`, and runtime permission states to avoid redundant queries during tab switches.

2. **`InCallActivity`** (`launchMode="singleTask"`, `taskAffinity=""`, `excludeFromRecents="true"`, `showWhenLocked="true"`, `turnScreenOn="true"`)
   - Isolated from `MainActivity`'s task so closing the call screen never leaves a stale entry in Recents.
   - Collects `CallManager.uiState` and `CallManager.closeUiEvents` inside `lifecycleScope.launch` (active from `CREATED` through `DESTROYED`, including while backgrounded or screen-locked).
   - Displays `IncomingCallView` when `callState == Call.STATE_RINGING`, and `InCallScreen` (ongoing / held / conference controls) otherwise.

---

## Android Telecom Integration (`SageInCallService` & `CallManager`)

- `SageInCallService` extends `android.telecom.InCallService` with `BIND_INCALL_SERVICE` and `IN_CALL_SERVICE_UI=true`.
- `CallManager` tracks all live `Call` objects in a `LinkedHashSet<Call>` and marshals every Telecom callback (`onStateChanged`, `onDetailsChanged`, `onChildrenChanged`, `onParentChanged`, `onConferenceableCallsChanged`) onto `Looper.getMainLooper()`.
- **Disconnect reliability:** Calls reaching `STATE_DISCONNECTED` are immediately unregistered, removed from tracking, and reconciled against `service?.calls`. When zero live calls remain, `hasCall` becomes `false` and `closeUiEvents` triggers `InCallActivity.finishAndRemoveTask()`.
- **Service lifecycle cleanup:** `onUnbind()` and `onDestroy()` call `detachService()` to clear tracked calls and close orphaned UI.
- **Conference & multi-call:** Driven exclusively by Telecom capabilities (`CAPABILITY_HOLD`, `CAPABILITY_SUPPORT_HOLD`, `CAPABILITY_MERGE_CONFERENCE`, `CAPABILITY_DISCONNECT_FROM_CONFERENCE`, `CAPABILITY_SEPARATE_FROM_CONFERENCE`, `PROPERTY_CONFERENCE`, and `conferenceableCalls`).
- **Incoming call actions:** `Call.answer()`, `Call.reject(false, null)`, `Call.reject(true, message)` (when `CAPABILITY_RESPOND_VIA_TEXT` is present), and `TelecomManager.silenceRinger()`.
- **Caller lookup:** Single-thread background executor queries `ContactsContract.PhoneLookup` with an in-memory cache so incoming UI never blocks the main thread.

---

## Data Flow & Persistence

- **Preferences (`PreferencesRepository`):** Jetpack DataStore (`sagedial_prefs`) stores default country ISO, WhatsApp app preference, direct-call toggle, default SIM ID, theme mode, dynamic color toggle, keypad haptics/sound toggles, quick templates, favourite number tails, and speed-dial assignments (`2`–`9`).
- **Contacts (`ContactsRepository`):** Queries `ContactsContract.CommonDataKinds.Phone` on `Dispatchers.IO`, deduplicates by name + last 10 digits, precomputes T9 digit mappings and avatar `initial`, and returns `@Immutable DeviceContact` items. Supports writing new contacts via `ContentProviderOperation` batch inserts (`RawContacts`, `StructuredName`, `Phone`, optional `Email`, optional `Organization`).
- **Call Log (`CallLogRepository`):** Queries `CallLog.Calls.CONTENT_URI` on `Dispatchers.IO`, resolves contact metadata via cached `PhoneLookup`, counts calls per number, classifies `INCOMING`/`OUTGOING`/`MISSED`/`REJECTED`/`BLOCKED`, and precomputes zero-ICU `relativeTimeLabel` strings off the main thread.
- **Blocked Numbers (`BlockedNumbersRepository`):** Wraps `BlockedNumberContract` safely when `canCurrentUserBlockNumbers()` returns `true` (default Phone app).

---

## External App Handoffs (`IntentHelper`)

- **WhatsApp / WhatsApp Business:** `Intent.ACTION_VIEW` with `https://wa.me/<digits>?text=<encoded>` targeting `com.whatsapp` or `com.whatsapp.w4b` (browser fallback if neither is installed).
- **SMS:** `Intent.ACTION_SENDTO` with `smsto:` URI (no `SEND_SMS` permission).
- **Calls:** `Intent.ACTION_CALL` with optional `TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE` (falls back to `ACTION_DIAL` if `CALL_PHONE` is not granted).
- **Edit / Add to existing contact:** `Intent.ACTION_EDIT` and `Intent.ACTION_INSERT_OR_EDIT`.

---

## Performance Characteristics

- `@Immutable` models (`RecentCall`, `DeviceContact`) and `contentType` keys on `LazyColumn` items.
- Memoized filter counts and hoisted `recentCalls` state to avoid recomputation and repeated SQLite queries.
- Precomputed relative timestamps and contact initials on `Dispatchers.IO`.
- Bounded `inSampleSize` bitmap decoding (`<= 256 px`) for caller photos off the main thread.
- Conditional `DropdownMenu` composition (only when long-pressed).
- GPU-only `graphicsLayer` animations on `IncomingCallView`; zero blur effects.
- R8 minification & resource shrinking enabled in `release`.
