package net.meekorah.hestia.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profile_sync_state")
data class ProfileSyncStateEntity(
    @PrimaryKey val sourceKey: String,
    val contentHash: String,
    val lastSyncedAt: Long,
    val rawContactId: Long? = null
)
