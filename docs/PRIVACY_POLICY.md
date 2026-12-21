# Privacy Policy for SageDial

**Effective Date:** December 19, 2026

SageDial ("the app") is designed with privacy as a core principle. **SageDial does not connect to the internet and does not collect, store on external servers, sell, or share any personal data.**

---

## 1. No Internet Access
SageDial does **not** request the `android.permission.INTERNET` permission. Android prevents the app from transmitting any data over the network. There are no analytics SDKs, advertising networks, crash reporters, or cloud backends in this app.

## 2. Permissions We Request and Why
SageDial only requests permissions needed to provide core dialer and WhatsApp quick-messaging features. All data accessed through these permissions stays strictly on your device:

- **Phone (`CALL_PHONE` & `READ_PHONE_STATE`):** Used solely when you tap the Call button to place calls directly and to detect available SIM cards on dual-SIM devices so you can choose which SIM to use.
- **Call Log (`READ_CALL_LOG`):** Used strictly on-device in the **Recents** tab so you can view recent calls and message unsaved numbers directly on WhatsApp. Call logs are never copied, stored externally, or transmitted.
- **Contacts (`READ_CONTACTS`):** Optional permission used strictly on-device to show whether a recent caller is already saved in your contacts and to display their name instead of only a number.
- **Default Phone App Role (`ROLE_DIALER` / `InCallService`):** Optional. If you choose to set SageDial as your default dialer, Android uses SageDial's in-call screen to manage incoming and outgoing calls locally on your device.

## 3. Data Stored Locally on Your Device
The following preferences are saved locally on your device using Android's Jetpack DataStore and remain solely on your phone:
- Default country code
- Preferred WhatsApp app (Ask / WhatsApp / WhatsApp Business)
- Default SIM preference and direct-call toggle
- Theme and keypad haptics settings
- Custom quick-message templates

You can clear all locally stored data at any time by clearing the app's storage in Android Settings or uninstalling SageDial.

## 4. Third-Party Apps & User-Initiated Handoffs
SageDial only shares a phone number (and any quick-message template you select) when **you explicitly tap a button**:
- **WhatsApp / WhatsApp Business:** Opens a chat directly via Android's `https://wa.me/` intent. Once WhatsApp opens, WhatsApp's own Privacy Policy governs your messages.
- **Android Telecom / Phone System:** Hands off the number to Android's calling system when you tap Call.

## 5. Children's Privacy
SageDial does not collect any personal information from anyone, including children under 13.

## 6. Changes to This Policy
If a future update changes how SageDial handles data or permissions, this Privacy Policy will be updated with a new effective date before the update is published.

## 7. Contact
If you have any questions about this Privacy Policy, please contact: **[your-email@example.com]**
