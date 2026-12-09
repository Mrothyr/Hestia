package net.meekorah.hestia.util

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract

object BlockedNumbersManager {

    fun isBlocked(context: Context, number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        return try {
            BlockedNumberContract.isBlocked(context, number)
        } catch (e: Exception) {
            false
        }
    }

    fun block(context: Context, number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        if (isBlocked(context, number)) return true
        return try {
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
            }
            context.contentResolver.insert(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                values
            ) != null
        } catch (e: Exception) {
            false
        }
    }

    fun unblock(context: Context, number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        return try {
            BlockedNumberContract.unblock(context, number)
            true
        } catch (e: Exception) {
            false
        }
    }
}
