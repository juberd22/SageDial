package com.sagedial.app.data

import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CallDirection {
    INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, OTHER
}

@Immutable
data class RecentCall(
    val id: String,
    val number: String,
    val cachedName: String?,
    val timestampMillis: Long,
    val durationSeconds: Long,
    val direction: CallDirection,
    val isSaved: Boolean,
    val phoneAccountId: String? = null,
    val contactLookupUri: String? = null,
    val photoUri: String? = null,
    val callCountForNumber: Int = 1,
    val relativeTimeLabel: String = ""
) {
    val displayTitle: String
        get() = if (!cachedName.isNullOrBlank()) cachedName else number
}

private data class ContactLookupInfo(
    val displayName: String?,
    val lookupUri: String?,
    val photoUri: String?
)

object CallLogRepository {

    suspend fun loadRecentCalls(
        context: Context,
        canReadContacts: Boolean,
        limit: Int = 80
    ): List<RecentCall> = withContext(Dispatchers.IO) {
        val rawResult = mutableListOf<RecentCall>()
        val countByTail = mutableMapOf<String, Int>()
        val lookupCache = mutableMapOf<String, ContactLookupInfo?>()

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.TYPE,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )

        try {
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(CallLog.Calls._ID)
                val numIdx = it.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = it.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val dateIdx = it.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = it.getColumnIndex(CallLog.Calls.DURATION)
                val typeIdx = it.getColumnIndex(CallLog.Calls.TYPE)
                val accountIdIdx = it.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

                var count = 0
                while (it.moveToNext() && count < limit) {
                    val rawNumber = if (numIdx >= 0) it.getString(numIdx).orEmpty() else ""
                    if (rawNumber.isBlank()) continue

                    val tailKey = rawNumber.filter { ch -> ch.isDigit() }.takeLast(10)
                        .ifEmpty { rawNumber.trim() }
                    countByTail[tailKey] = (countByTail[tailKey] ?: 0) + 1

                    val cachedName = if (nameIdx >= 0) it.getString(nameIdx) else null
                    val lookup = if (canReadContacts) {
                        lookupCache.getOrPut(tailKey) { lookupContact(context, rawNumber) }
                    } else {
                        null
                    }
                    val resolvedName = when {
                        !lookup?.displayName.isNullOrBlank() -> lookup?.displayName
                        !cachedName.isNullOrBlank() -> cachedName
                        else -> null
                    }
                    val typeInt = if (typeIdx >= 0) it.getInt(typeIdx) else 0
                    val direction = when (typeInt) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                        CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
                        CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                        else -> CallDirection.OTHER
                    }

                    rawResult.add(
                        RecentCall(
                            id = if (idIdx >= 0) it.getString(idIdx) else count.toString(),
                            number = rawNumber,
                            cachedName = resolvedName,
                            timestampMillis = if (dateIdx >= 0) it.getLong(dateIdx) else 0L,
                            durationSeconds = if (durIdx >= 0) it.getLong(durIdx) else 0L,
                            direction = direction,
                            isSaved = !resolvedName.isNullOrBlank(),
                            phoneAccountId = if (accountIdIdx >= 0) it.getString(accountIdIdx) else null,
                            contactLookupUri = lookup?.lookupUri,
                            photoUri = lookup?.photoUri
                        )
                    )
                    count++
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        val nowMillis = System.currentTimeMillis()
        val shortDateFormat = SimpleDateFormat("d MMM", Locale.getDefault())
        rawResult.map { call ->
            val tailKey = call.number.filter { ch -> ch.isDigit() }.takeLast(10)
                .ifEmpty { call.number.trim() }
            call.copy(
                callCountForNumber = countByTail[tailKey] ?: 1,
                relativeTimeLabel = formatFastRelativeTime(
                    timestampMillis = call.timestampMillis,
                    nowMillis = nowMillis,
                    shortDateFormat = shortDateFormat
                )
            )
        }
    }

    private fun formatFastRelativeTime(
        timestampMillis: Long,
        nowMillis: Long,
        shortDateFormat: SimpleDateFormat
    ): String {
        if (timestampMillis <= 0L) return ""
        val diff = nowMillis - timestampMillis
        if (diff < 60_000L) return "Just now"
        val minutes = diff / 60_000L
        if (minutes < 60L) return "${minutes}m ago"
        val hours = minutes / 60L
        if (hours < 24L) return "${hours}h ago"
        val days = hours / 24L
        if (days == 1L) return "Yesterday"
        if (days < 7L) return "${days}d ago"
        return shortDateFormat.format(Date(timestampMillis))
    }

    private fun lookupContact(context: Context, phoneNumber: String): ContactLookupInfo? {
        return try {
            val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(phoneNumber)
                .build()
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup._ID,
                    ContactsContract.PhoneLookup.LOOKUP_KEY,
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_URI
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    val lookupKey = cursor.getString(1)
                    val displayName = cursor.getString(2)
                    val photoUri = cursor.getString(3)
                    val lookupUri = if (!lookupKey.isNullOrBlank()) {
                        ContactsContract.Contacts.getLookupUri(id, lookupKey)?.toString()
                    } else {
                        null
                    }
                    ContactLookupInfo(
                        displayName = displayName,
                        lookupUri = lookupUri,
                        photoUri = photoUri
                    )
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
