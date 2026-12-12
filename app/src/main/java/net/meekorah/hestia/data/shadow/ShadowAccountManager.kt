package net.meekorah.hestia.data.shadow

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log

object ShadowConstants {
    const val ACCOUNT_TYPE = "net.meekorah.shadow"
    const val ACCOUNT_NAME = "Shadow Store"
    const val METADATA_MIMETYPE = "vnd.net.meekorah.shadow/metadata"
    // DATA1 = key, DATA2 = value, DATA3 = detail
}

class ShadowAccountManager(private val context: Context) {

    companion object {
        private const val TAG = "ShadowAccountMgr"
    }

    private val account: Account
        get() = Account(ShadowConstants.ACCOUNT_NAME, ShadowConstants.ACCOUNT_TYPE)

    fun accountExists(): Boolean {
        return try {
            val am = AccountManager.get(context)
            am.getAccountsByType(ShadowConstants.ACCOUNT_TYPE).isNotEmpty()
        } catch (e: Exception) {
            Log.e(TAG, "Error checking account", e)
            false
        }
    }

    fun ensureAccountExists() {
        if (accountExists()) return
        try {
            val am = AccountManager.get(context)
            val added = am.addAccountExplicitly(account, null, null)
            if (added) {
                Log.i(TAG, "Shadow account created")
                configureAccountVisibility()
            } else {
                Log.w(TAG, "Shadow account already exists or could not be created")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating shadow account", e)
        }
    }

    private fun configureAccountVisibility() {
        try {
            val cr = context.contentResolver
            val values = ContentValues().apply {
                put(ContactsContract.Settings.ACCOUNT_NAME, ShadowConstants.ACCOUNT_NAME)
                put(ContactsContract.Settings.ACCOUNT_TYPE, ShadowConstants.ACCOUNT_TYPE)
                put(ContactsContract.Settings.UNGROUPED_VISIBLE, 0)
                put(ContactsContract.Settings.SHOULD_SYNC, 0)
            }
            cr.insert(ContactsContract.Settings.CONTENT_URI, values)
            Log.i(TAG, "Shadow account visibility configured: UNGROUPED_VISIBLE=0, SHOULD_SYNC=0")
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring account visibility", e)
        }
    }
}
