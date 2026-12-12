package net.meekorah.hestia.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrashedContactEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class HestiaDatabase : RoomDatabase() {
    abstract fun trashedContactDao(): TrashedContactDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS profile_sync_state (
                        sourceKey TEXT NOT NULL PRIMARY KEY,
                        contentHash TEXT NOT NULL,
                        lastSyncedAt INTEGER NOT NULL,
                        rawContactId INTEGER
                    )"""
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS private_contacts")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS profile_sync_state")
            }
        }
    }
}
