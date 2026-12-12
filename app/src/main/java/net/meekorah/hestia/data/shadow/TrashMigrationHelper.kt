package net.meekorah.hestia.data.shadow

import android.content.Context
import android.util.Log
import net.meekorah.hestia.data.db.TrashedContactDao

class TrashMigrationHelper(
    private val context: Context,
    private val trashedContactDao: TrashedContactDao,
    private val shadowContactsManager: ShadowContactsManager
) {
    companion object {
        private const val TAG = "TrashMigration"
        private const val TRASH_TAG = "hestia.trash"
        private const val PREFS_NAME = "shadow_migration"
        private const val KEY_MIGRATED = "trash_migrated"
    }

    fun migrateIfNeeded() {
        if (isMigrated()) return
        try {
            migrate()
        } catch (e: Exception) {
            Log.e(TAG, "Migration failed", e)
        }
    }

    private fun isMigrated(): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MIGRATED, false)
    }

    private fun markMigrated() {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MIGRATED, true)
            .apply()
    }

    private fun migrate() {
        val trashedEntities = trashedContactDao.getAll()
        if (trashedEntities.isEmpty()) {
            Log.i(TAG, "No trashed contacts to migrate")
            markMigrated()
            return
        }

        Log.i(TAG, "Migrating ${trashedEntities.size} trashed contacts to shadow")
        var migrated = 0
        var failed = 0

        for (entity in trashedEntities) {
            val contact = entity.toContact()
            if (contact == null) {
                Log.w(TAG, "Could not deserialize trashed contact localId=${entity.localId}")
                failed++
                continue
            }

            // Check if already migrated (idempotent)
            val existing = shadowContactsManager.getShadowContactByOriginalId(entity.originalId, TRASH_TAG)
            if (existing != null) {
                // Already in shadow — delete from Room
                trashedContactDao.deleteById(entity.localId)
                migrated++
                continue
            }

            val metadata = mapOf(
                "original_id" to entity.originalId,
                "trashed_at" to entity.trashedAt.toString(),
                "source_app" to "hestia"
            )

            val rawContactId = shadowContactsManager.addToShadow(contact, TRASH_TAG, metadata)
            if (rawContactId != null) {
                trashedContactDao.deleteById(entity.localId)
                migrated++
            } else {
                Log.w(TAG, "Failed to migrate trashed contact localId=${entity.localId}")
                failed++
            }
        }

        Log.i(TAG, "Migration complete: $migrated migrated, $failed failed")
        if (failed == 0) {
            markMigrated()
        }
    }
}
