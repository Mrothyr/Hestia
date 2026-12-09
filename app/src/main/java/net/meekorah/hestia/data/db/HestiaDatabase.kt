package net.meekorah.hestia.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        PrivateContactEntity::class,
        TrashedContactEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class HestiaDatabase : RoomDatabase() {
    abstract fun privateContactDao(): PrivateContactDao
    abstract fun trashedContactDao(): TrashedContactDao
}
