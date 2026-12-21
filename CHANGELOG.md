# Changelog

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
