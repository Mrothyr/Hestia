package net.meekorah.hestia.data.shadow

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import net.meekorah.hestia.domain.model.Contact
import kotlinx.serialization.json.Json

/**
 * One-time migration: reads trashed contacts from the legacy Room database
 * (hestia_database) and moves them into the shadow ContactsProvider account.
 * After successful migration, deletes the Room database file.
 */
class TrashMigrationHelper(
    private val context: Context,
    private val shadowContactsManager: ShadowContactsManager
) {
    companion object {
        private const val TAG = "TrashMigration"
        private const val TRASH_TAG = "hestia.trash"
        private const val PREFS_NAME = "shadow_migration"
        private const val KEY_MIGRATED = "trash_migrated"
        private const val ROOM_DB_NAME = "hestia_database"

        private val migrationJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
            coerceInputValues = true
        }
    }

    fun migrateIfNeeded() {
        if (isMigrated()) return
        try {
            migrate()
        } catch (e: Exception) {
            Log.e(TAG, "Migration failed", e)
            // Mark migrated anyway to avoid retrying a broken DB forever
            markMigrated()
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
        val dbFile = context.getDatabasePath(ROOM_DB_NAME)
        if (!dbFile.exists()) {
            Log.i(TAG, "No legacy Room database found — nothing to migrate")
            markMigrated()
            return
        }

        val db = try {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            Log.e(TAG, "Could not open legacy database", e)
            markMigrated()
            return
        }

        var migrated = 0
        var failed = 0

        try {
            db.query(
                "trashed_contacts",
                arrayOf("localId", "originalId", "contactJson", "trashedAt"),
                null, null, null, null,
                "trashedAt DESC"
            )?.use { cursor ->
                val originalIdCol = cursor.getColumnIndex("originalId")
                val contactJsonCol = cursor.getColumnIndex("contactJson")
                val trashedAtCol = cursor.getColumnIndex("trashedAt")

                while (cursor.moveToNext()) {
                    val originalId = cursor.getString(originalIdCol) ?: continue
                    val contactJson = cursor.getString(contactJsonCol) ?: continue
                    val trashedAt = cursor.getLong(trashedAtCol)

                    val contact = runCatching {
                        migrationJson.decodeFromString<Contact>(contactJson)
                    }.getOrNull()

                    if (contact == null) {
                        Log.w(TAG, "Could not deserialize trashed contact originalId=$originalId")
                        failed++
                        continue
                    }

                    // Idempotent: skip if already in shadow
                    val existing = shadowContactsManager.getShadowContactByOriginalId(originalId, TRASH_TAG)
                    if (existing != null) {
                        migrated++
                        continue
                    }

                    val metadata = mapOf(
                        "original_id" to originalId,
                        "trashed_at" to trashedAt.toString(),
                        "source_app" to "hestia"
                    )

                    val rawContactId = shadowContactsManager.addToShadow(contact, TRASH_TAG, metadata, claimant = "net.meekorah.hestia")
                    if (rawContactId != null) {
                        migrated++
                    } else {
                        Log.w(TAG, "Failed to migrate trashed contact originalId=$originalId")
                        failed++
                    }
                }
            }
        } finally {
            db.close()
        }

        Log.i(TAG, "Migration complete: $migrated migrated, $failed failed")
        markMigrated()

        // Delete legacy Room database
        try {
            context.deleteDatabase(ROOM_DB_NAME)
            Log.i(TAG, "Legacy Room database deleted")
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete legacy database: ${e.message}")
        }
    }
}
