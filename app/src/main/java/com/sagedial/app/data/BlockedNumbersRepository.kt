package com.sagedial.app.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BlockedEntry(
    val id: Long,
    val originalNumber: String,
    val e164Number: String?
)

object BlockedNumbersRepository {

    fun canManageBlockedNumbers(context: Context): Boolean {
        return try {
            BlockedNumberContract.canCurrentUserBlockNumbers(context)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun loadBlockedNumbers(context: Context): List<BlockedEntry> =
        withContext(Dispatchers.IO) {
            if (!canManageBlockedNumbers(context)) return@withContext emptyList()
            val list = mutableListOf<BlockedEntry>()
            try {
                context.contentResolver.query(
                    BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    arrayOf(
                        BlockedNumberContract.BlockedNumbers.COLUMN_ID,
                        BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
                        BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER
                    ),
                    null,
                    null,
                    "${BlockedNumberContract.BlockedNumbers.COLUMN_ID} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_ID)
                    val numIdx = cursor.getColumnIndex(
                        BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER
                    )
                    val e164Idx = cursor.getColumnIndex(
                        BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER
                    )
                    while (cursor.moveToNext()) {
                        val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        if (number.isBlank()) continue
                        list.add(
                            BlockedEntry(
                                id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L,
                                originalNumber = number,
                                e164Number = if (e164Idx >= 0) cursor.getString(e164Idx) else null
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            list
        }

    suspend fun blockNumber(context: Context, rawNumber: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!canManageBlockedNumbers(context)) return@withContext false
            val cleaned = rawNumber.trim()
            if (cleaned.isEmpty()) return@withContext false
            return@withContext try {
                val values = ContentValues().apply {
                    put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, cleaned)
                }
                context.contentResolver.insert(
                    BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    values
                ) != null
            } catch (_: Exception) {
                false
            }
        }

    suspend fun unblockNumber(context: Context, rawNumber: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!canManageBlockedNumbers(context)) return@withContext false
            return@withContext try {
                val deleted = BlockedNumberContract.unblock(context, rawNumber.trim())
                deleted > 0
            } catch (_: Exception) {
                false
            }
        }
}
