package com.sagedial.app.data

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class DeviceContact(
    val id: String,
    val contactId: Long,
    val name: String,
    val number: String,
    val normalizedDigits: String,
    val t9FullName: String,
    val t9WordStarts: List<String>,
    val lookupUri: String? = null,
    val photoUri: String? = null,
    val initial: String = name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
)

data class ContactAccountOption(
    val label: String,
    val accountName: String?,
    val accountType: String?
)

enum class PhoneNumberType(val label: String, val contractType: Int) {
    MOBILE("Mobile", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
    HOME("Home", ContactsContract.CommonDataKinds.Phone.TYPE_HOME),
    WORK("Work", ContactsContract.CommonDataKinds.Phone.TYPE_WORK),
    OTHER("Other", ContactsContract.CommonDataKinds.Phone.TYPE_OTHER)
}

sealed class SaveContactResult {
    data object Success : SaveContactResult()
    data class Duplicate(val existingName: String) : SaveContactResult()
    data class Error(val message: String) : SaveContactResult()
}

object ContactsRepository {

    fun charToT9Digit(c: Char): Char? = when (c.lowercaseChar()) {
        'a', 'b', 'c' -> '2'
        'd', 'e', 'f' -> '3'
        'g', 'h', 'i' -> '4'
        'j', 'k', 'l' -> '5'
        'm', 'n', 'o' -> '6'
        'p', 'q', 'r', 's' -> '7'
        't', 'u', 'v' -> '8'
        'w', 'x', 'y', 'z' -> '9'
        in '0'..'9' -> c
        else -> null
    }

    private fun toT9Digits(text: String): String =
        buildString(text.length) {
            for (ch in text) {
                val mapped = charToT9Digit(ch)
                if (mapped != null) append(mapped)
            }
        }

    private fun computeT9WordStarts(name: String): List<String> {
        val words = name.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        for (i in words.indices) {
            val suffix = words.subList(i, words.size).joinToString("")
            result.add(toT9Digits(suffix))
        }
        return result
    }

    suspend fun loadContacts(context: Context): List<DeviceContact> = withContext(Dispatchers.IO) {
        val contacts = mutableListOf<DeviceContact>()
        val seenKeys = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI
        )

        try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )

            cursor?.use {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val lookupIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx =
                    it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)

                while (it.moveToNext()) {
                    val name = if (nameIdx >= 0) it.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNumber = if (numIdx >= 0) it.getString(numIdx)?.trim().orEmpty() else ""
                    if (name.isBlank() || rawNumber.isBlank()) continue

                    val digits = rawNumber.filter { ch -> ch.isDigit() }
                    if (digits.length < 3) continue

                    val dedupKey = "${name.lowercase()}|${digits.takeLast(10)}"
                    if (!seenKeys.add(dedupKey)) continue

                    val contactId = if (idIdx >= 0) it.getLong(idIdx) else 0L
                    val lookupKey = if (lookupIdx >= 0) it.getString(lookupIdx) else null
                    val photoUri = if (photoIdx >= 0) it.getString(photoIdx) else null
                    val lookupUri = if (contactId > 0L && !lookupKey.isNullOrBlank()) {
                        ContactsContract.Contacts.getLookupUri(contactId, lookupKey)?.toString()
                    } else {
                        null
                    }
                    contacts.add(
                        DeviceContact(
                            id = "$contactId-$digits",
                            contactId = contactId,
                            name = name,
                            number = rawNumber,
                            normalizedDigits = digits,
                            t9FullName = toT9Digits(name),
                            t9WordStarts = computeT9WordStarts(name),
                            lookupUri = lookupUri,
                            photoUri = photoUri,
                            initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        contacts
    }

    /**
     * Lists device-local account plus any available writable accounts found on the phone.
     */
    suspend fun loadAvailableAccounts(context: Context): List<ContactAccountOption> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf(
                ContactAccountOption(
                    label = "Device (local only)",
                    accountName = null,
                    accountType = null
                )
            )
            try {
                val seen = mutableSetOf<String>()
                val am = AccountManager.get(context)
                am.accounts.forEach { acc ->
                    val key = "${acc.type}|${acc.name}"
                    if (acc.type.contains("google", ignoreCase = true) ||
                        acc.type.contains("samsung", ignoreCase = true) ||
                        acc.type.contains("local", ignoreCase = true)
                    ) {
                        if (seen.add(key)) {
                            result.add(
                                ContactAccountOption(
                                    label = acc.name,
                                    accountName = acc.name,
                                    accountType = acc.type
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Always keep Device (local only) available
            }
            result
        }

    /**
     * Inserts a new contact via Android Contacts Provider on Dispatchers.IO.
     * Prevents accidental duplicate phone numbers unless explicitly ignored.
     */
    suspend fun saveNewContact(
        context: Context,
        firstName: String,
        lastName: String,
        phoneNumber: String,
        phoneType: PhoneNumberType,
        email: String,
        company: String,
        account: ContactAccountOption,
        allowDuplicate: Boolean = false
    ): SaveContactResult = withContext(Dispatchers.IO) {
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        val cleanPhone = phoneNumber.trim()
        val cleanEmail = email.trim()
        val cleanCompany = company.trim()

        val displayName = listOf(cleanFirst, cleanLast).filter { it.isNotEmpty() }.joinToString(" ")
        if (displayName.isEmpty()) {
            return@withContext SaveContactResult.Error("Please enter a first or last name")
        }
        val digits = cleanPhone.filter { it.isDigit() }
        if (digits.length < 3) {
            return@withContext SaveContactResult.Error("Please enter a valid phone number")
        }

        if (!allowDuplicate) {
            val existing = findExistingContactNameByNumber(context, cleanPhone)
            if (existing != null) {
                return@withContext SaveContactResult.Duplicate(existing)
            }
        }

        val ops = ArrayList<ContentProviderOperation>()

        // 1. RawContact row
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, account.accountType)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, account.accountName)
                .build()
        )

        // 2. StructuredName
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, cleanFirst)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, cleanLast)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, displayName)
                .build()
        )

        // 3. Phone number
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanPhone)
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType.contractType)
                .build()
        )

        // 4. Optional Email
        if (cleanEmail.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Email.DATA, cleanEmail)
                    .withValue(
                        ContactsContract.CommonDataKinds.Email.TYPE,
                        ContactsContract.CommonDataKinds.Email.TYPE_OTHER
                    )
                    .build()
            )
        }

        // 5. Optional Company
        if (cleanCompany.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, cleanCompany)
                    .withValue(
                        ContactsContract.CommonDataKinds.Organization.TYPE,
                        ContactsContract.CommonDataKinds.Organization.TYPE_WORK
                    )
                    .build()
            )
        }

        return@withContext try {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            SaveContactResult.Success
        } catch (_: SecurityException) {
            SaveContactResult.Error("Contacts write permission is required")
        } catch (_: Exception) {
            SaveContactResult.Error("Failed to save contact on this device")
        }
    }

    private fun findExistingContactNameByNumber(context: Context, phoneNumber: String): String? {
        return try {
            val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(phoneNumber)
                .build()
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun searchT9(
        contacts: List<DeviceContact>,
        rawQuery: String,
        limit: Int = 8
    ): List<DeviceContact> {
        val q = rawQuery.filter { it.isDigit() }
        if (q.isEmpty()) return emptyList()

        val scored = ArrayList<Pair<Int, DeviceContact>>()
        for (c in contacts) {
            val score = when {
                c.t9FullName.startsWith(q) -> 0
                c.t9WordStarts.any { it.startsWith(q) } -> 1
                c.normalizedDigits.startsWith(q) -> 2
                c.normalizedDigits.contains(q) -> 3
                c.t9FullName.contains(q) -> 4
                else -> -1
            }
            if (score >= 0) {
                scored.add(score to c)
            }
        }
        return scored
            .sortedWith(compareBy<Pair<Int, DeviceContact>> { it.first }.thenBy { it.second.name.lowercase() })
            .take(limit)
            .map { it.second }
    }

    fun searchContacts(contacts: List<DeviceContact>, query: String): List<DeviceContact> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return contacts
        val lower = trimmed.lowercase()
        val digitsOnly = trimmed.filter { it.isDigit() }

        return contacts.filter { c ->
            c.name.lowercase().contains(lower) ||
                c.number.lowercase().contains(lower) ||
                (digitsOnly.isNotEmpty() && c.normalizedDigits.contains(digitsOnly))
        }
    }
}
