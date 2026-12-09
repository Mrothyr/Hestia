package net.meekorah.hestia.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PrivateContactEntity::class,
        TrashedContactEntity::class,
        ProfileSyncStateEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class HestiaDatabase : RoomDatabase() {
    abstract fun privateContactDao(): PrivateContactDao
    abstract fun trashedContactDao(): TrashedContactDao
    abstract fun profileSyncStateDao(): ProfileSyncStateDao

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
    }
}
