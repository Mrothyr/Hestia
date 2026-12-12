package net.meekorah.hestia.data.shadow

import android.accounts.Account
import android.app.Service
import android.content.AbstractThreadedSyncAdapter
import android.content.ContentProviderClient
import android.content.Context
import android.content.Intent
import android.content.SyncResult
import android.os.Bundle
import android.os.IBinder

class ShadowSyncService : Service() {

    private lateinit var syncAdapter: ShadowSyncAdapter

    override fun onCreate() {
        super.onCreate()
        syncAdapter = ShadowSyncAdapter(this, true)
    }

    override fun onBind(intent: Intent?): IBinder = syncAdapter.syncAdapterBinder

    private class ShadowSyncAdapter(
        context: Context,
        autoInitialize: Boolean
    ) : AbstractThreadedSyncAdapter(context, autoInitialize) {

        override fun onPerformSync(
            account: Account?,
            extras: Bundle?,
            authority: String?,
            provider: ContentProviderClient?,
            syncResult: SyncResult?
        ) {
            // No-op: shadow account never syncs
        }
    }
}
