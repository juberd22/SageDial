package com.sagedial.app.call

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.sagedial.app.InCallActivity
import com.sagedial.app.R

object CallNotificationManager {

    const val CHANNEL_INCOMING_CALLS = "sagedial_incoming_calls"
    const val CHANNEL_ONGOING_CALLS = "sagedial_ongoing_calls"

    private const val NOTIFICATION_ID_INCOMING = 4101
    private const val NOTIFICATION_ID_ONGOING = 4102

    private const val REQ_CONTENT = 100
    private const val REQ_FULL_SCREEN = 101
    private const val REQ_ANSWER = 102
    private const val REQ_DECLINE = 103
    private const val REQ_HANG_UP = 104

    // SageDial muted sage green brand accent for notifications
    private const val SAGE_NOTIFICATION_COLOR = 0xFF5B7A62.toInt()

    private val avatarCache = HashMap<String, Bitmap>()

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        // High importance for heads-up banner & lock-screen presentation.
        // Sound and vibration are intentionally disabled because Android Telecom
        // plays the system ringtone — avoiding double ringing.
        val incomingChannel = NotificationChannel(
            CHANNEL_INCOMING_CALLS,
            "Incoming calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Heads-up and lock-screen alerts for incoming calls"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_CALLS,
            "Ongoing calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows your active or held call so you can return to it"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        nm.createNotificationChannel(incomingChannel)
        nm.createNotificationChannel(ongoingChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }
    }

    /**
     * Determines whether the device is idle (screen off or locked) and therefore
     * eligible for the full-screen incoming call UI instead of a heads-up banner.
     * Does NOT rely solely on SageDial's Activity visibility.
     */
    fun isDeviceIdleOrLocked(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isScreenOff = powerManager?.isInteractive == false
        val isLocked = keyguardManager?.isKeyguardLocked == true
        return isScreenOff || isLocked
    }

    fun showOrUpdateNotification(context: Context, uiState: ActiveCallUiState) {
        if (!uiState.hasCall) {
            cancelAll(context)
            return
        }
        if (!hasNotificationPermission(context)) {
            return
        }

        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val avatar = loadCachedCircularAvatar(context, uiState.callerPhotoUri)

        when (uiState.callState) {
            Call.STATE_RINGING -> {
                nm.cancel(NOTIFICATION_ID_ONGOING)
                val notification = buildIncomingCallNotification(context, uiState, avatar)
                nm.notify(NOTIFICATION_ID_INCOMING, notification)
            }
            Call.STATE_DISCONNECTED -> {
                cancelAll(context)
            }
            else -> {
                nm.cancel(NOTIFICATION_ID_INCOMING)
                val notification = buildOngoingCallNotification(context, uiState, avatar)
                nm.notify(NOTIFICATION_ID_ONGOING, notification)
            }
        }
    }

    fun cancelAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        nm.cancel(NOTIFICATION_ID_INCOMING)
        nm.cancel(NOTIFICATION_ID_ONGOING)
    }

    private fun buildIncomingCallNotification(
        context: Context,
        uiState: ActiveCallUiState,
        avatar: Bitmap?
    ): Notification {
        val callerName = uiState.callerName?.takeIf { it.isNotBlank() }
            ?: uiState.number.ifBlank { "Unknown caller" }
        val subtitle = buildString {
            append("Incoming call")
            if (!uiState.simLabel.isNullOrBlank()) {
                append(" · ")
                append(uiState.simLabel)
            }
            if (!uiState.callerName.isNullOrBlank() && uiState.number.isNotBlank()) {
                append(" · ")
                append(uiState.number)
            }
        }

        val contentIntent = createInCallActivityPendingIntent(context, REQ_CONTENT)
        val answerIntent = createActionPendingIntent(
            context,
            CallActionReceiver.ACTION_ANSWER_CALL,
            REQ_ANSWER
        )
        val declineIntent = createActionPendingIntent(
            context,
            CallActionReceiver.ACTION_DECLINE_CALL,
            REQ_DECLINE
        )

        val personBuilder = Person.Builder()
            .setName(callerName)
            .setImportant(true)
        if (avatar != null) {
            personBuilder.setIcon(IconCompat.createWithBitmap(avatar))
        }
        val caller = personBuilder.build()

        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(SAGE_NOTIFICATION_COLOR)
            .setColorized(false)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentTitle(callerName)
            .setContentText(subtitle)
            .setContentIntent(contentIntent)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    caller,
                    declineIntent,
                    answerIntent
                )
            )

        // Attach full-screen intent ONLY when device is idle/locked AND Android permits it.
        if (isDeviceIdleOrLocked(context) && canUseFullScreenIntent(context)) {
            val fullScreenIntent = createInCallActivityPendingIntent(context, REQ_FULL_SCREEN)
            builder.setFullScreenIntent(fullScreenIntent, true)
        }

        return builder.build()
    }

    private fun buildOngoingCallNotification(
        context: Context,
        uiState: ActiveCallUiState,
        avatar: Bitmap?
    ): Notification {
        val callerName = uiState.callerName?.takeIf { it.isNotBlank() }
            ?: uiState.number.ifBlank { "Ongoing call" }
        val statusText = when (uiState.callState) {
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_DISCONNECTING -> "Ending call…"
            else -> if (uiState.isConference) "Conference call" else "Ongoing call"
        }

        val contentIntent = createInCallActivityPendingIntent(context, REQ_CONTENT)
        val hangUpIntent = createActionPendingIntent(
            context,
            CallActionReceiver.ACTION_HANG_UP_CALL,
            REQ_HANG_UP
        )

        val personBuilder = Person.Builder().setName(callerName)
        if (avatar != null) {
            personBuilder.setIcon(IconCompat.createWithBitmap(avatar))
        }
        val caller = personBuilder.build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(SAGE_NOTIFICATION_COLOR)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(callerName)
            .setContentText(statusText)
            .setContentIntent(contentIntent)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    caller,
                    hangUpIntent
                )
            )

        if (uiState.callState == Call.STATE_ACTIVE && uiState.connectTimeMillis > 0L) {
            builder.setWhen(uiState.connectTimeMillis)
            builder.setUsesChronometer(true)
            builder.setShowWhen(true)
        } else {
            builder.setShowWhen(false)
        }

        return builder.build()
    }

    private fun createInCallActivityPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, InCallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadCachedCircularAvatar(context: Context, uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        avatarCache[uriStr]?.let { return it }

        return try {
            val uri = Uri.parse(uriStr)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > 128) sample *= 2
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(
                    it,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
            } ?: return null

            val circular = toCircularBitmap(decoded)
            if (avatarCache.size >= 24) avatarCache.clear()
            avatarCache[uriStr] = circular
            circular
        } catch (_: Exception) {
            null
        }
    }

    private fun toCircularBitmap(src: Bitmap): Bitmap {
        val size = minOf(src.width, src.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val left = (src.width - size) / 2
        val top = (src.height - size) / 2
        canvas.drawBitmap(src, Rect(left, top, left + size, top + size), rect, paint)
        if (src != output) src.recycle()
        return output
    }
}
