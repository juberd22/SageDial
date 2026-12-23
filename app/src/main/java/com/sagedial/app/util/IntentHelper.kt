package com.sagedial.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.sagedial.app.data.WhatsAppPreference
import java.net.URLEncoder

enum class WhatsAppApp(val packageName: String, val label: String) {
    REGULAR("com.whatsapp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WhatsApp Business")
}

data class SimAccount(
    val id: String,
    val label: String,
    val carrierName: String,
    val slotNumber: Int,
    val handle: PhoneAccountHandle
)

object IntentHelper {

    fun getInstalledWhatsAppApps(context: Context): List<WhatsAppApp> {
        val pm = context.packageManager
        return WhatsAppApp.entries.filter { app ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(app.packageName, 0)
                }
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    /**
     * Resolves which WhatsApp app to launch, or returns null when we should ask the user
     * (i.e. both are installed and preference is ALWAYS_ASK).
     */
    fun resolveWhatsAppAction(
        context: Context,
        preference: WhatsAppPreference
    ): Pair<WhatsAppApp?, Boolean> {
        val installed = getInstalledWhatsAppApps(context)
        return when {
            installed.isEmpty() -> null to false // browser fallback
            installed.size == 1 -> installed.first() to false
            preference == WhatsAppPreference.REGULAR -> WhatsAppApp.REGULAR to false
            preference == WhatsAppPreference.BUSINESS -> WhatsAppApp.BUSINESS to false
            else -> null to true // show chooser sheet
        }
    }

    fun openWhatsAppChat(
        context: Context,
        waNumberDigits: String,
        message: String?,
        targetApp: WhatsAppApp?
    ) {
        val encodedText = if (!message.isNullOrBlank()) {
            "?text=" + URLEncoder.encode(message.trim(), "UTF-8")
        } else {
            ""
        }
        val uri = Uri.parse("https://wa.me/$waNumberDigits$encodedText")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (targetApp != null) {
                setPackage(targetApp.packageName)
            }
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Could not open WhatsApp or browser",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun hasCallPhonePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasReadPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Queries available SIM / calling accounts using TelecomManager + SubscriptionManager.
     * Requires READ_PHONE_STATE permission on most devices.
     */
    @SuppressLint("MissingPermission")
    fun getAvailableSimAccounts(context: Context): List<SimAccount> {
        if (!hasReadPhoneStatePermission(context)) return emptyList()

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return emptyList()
        val subManager =
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager

        val activeSubs = try {
            subManager?.activeSubscriptionInfoList.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val handles = try {
            telecomManager.callCapablePhoneAccounts.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        return handles.mapIndexed { index, handle ->
            val account = try {
                telecomManager.getPhoneAccount(handle)
            } catch (_: Exception) {
                null
            }
            val matchingSub = activeSubs.find { sub ->
                sub.iccId == handle.id ||
                    sub.subscriptionId.toString() == handle.id ||
                    sub.simSlotIndex == index
            }
            val slot = (matchingSub?.simSlotIndex ?: index) + 1
            val carrier = matchingSub?.carrierName?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: account?.label?.toString()?.takeIf { it.isNotBlank() }
                ?: "Carrier"
            val label = matchingSub?.displayName?.toString()?.takeIf { it.isNotBlank() }
                ?: account?.label?.toString()?.takeIf { it.isNotBlank() }
                ?: "SIM $slot"

            SimAccount(
                id = handle.id,
                label = if (label.contains("SIM", ignoreCase = true)) label else "SIM $slot · $label",
                carrierName = carrier,
                slotNumber = slot,
                handle = handle
            )
        }
    }

    /**
     * Places a call directly via ACTION_CALL (when permitted) with optional SIM handle.
     * Falls back to ACTION_DIAL if permission is missing.
     */
    @SuppressLint("MissingPermission")
    fun placeDirectCall(
        context: Context,
        dialableNumber: String,
        simAccount: SimAccount? = null
    ) {
        val uri = Uri.parse("tel:$dialableNumber")
        if (!hasCallPhonePermission(context)) {
            openSystemDialer(context, dialableNumber)
            return
        }

        val intent = Intent(Intent.ACTION_CALL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (simAccount != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simAccount.handle)
            }
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openSystemDialer(context, dialableNumber)
        }
    }

    fun openSystemDialer(context: Context, dialableNumber: String) {
        val uri = Uri.parse("tel:$dialableNumber")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No phone app found", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens the user's messaging app via ACTION_SENDTO + smsto: without requiring SEND_SMS.
     */
    fun openSms(context: Context, phoneNumber: String) {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) {
            Toast.makeText(context, "No phone number to message", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = Uri.parse("smsto:${Uri.encode(cleaned)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No messaging app found on this device", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyPhoneNumber(context: Context, phoneNumber: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Phone number", phoneNumber))
        Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
    }

    fun openAddToExistingContact(context: Context, phoneNumber: String) {
        val intent = Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
            type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No contacts app available", Toast.LENGTH_SHORT).show()
        }
    }

    fun openEditContact(context: Context, contactLookupUri: String) {
        val intent = Intent(Intent.ACTION_EDIT).apply {
            data = Uri.parse(contactLookupUri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open contact editor", Toast.LENGTH_SHORT).show()
        }
    }

    fun isDefaultDialer(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            telecomManager?.defaultDialerPackage == context.packageName
        }
    }

    fun createDefaultDialerRequestIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun openDefaultAppsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppDefaultLinksSettings(context)
        }
    }

    fun openAppDefaultLinksSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(
                Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open app settings", Toast.LENGTH_SHORT).show()
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppDefaultLinksSettings(context)
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Fall through to app notification settings
            }
        }
        openAppNotificationSettings(context)
    }
}
