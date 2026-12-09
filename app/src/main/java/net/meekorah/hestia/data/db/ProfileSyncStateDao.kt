package net.meekorah.hestia.data.db

import androidx.room.*

@Dao
interface ProfileSyncStateDao {
    @Query("SELECT * FROM profile_sync_state")
    fun getAll(): List<ProfileSyncStateEntity>

    @Query("SELECT * FROM profile_sync_state WHERE sourceKey = :key")
    fun getByKey(key: String): ProfileSyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(state: ProfileSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(states: List<ProfileSyncStateEntity>)

    @Query("DELETE FROM profile_sync_state WHERE sourceKey = :key")
    fun deleteByKey(key: String)

    @Query("DELETE FROM profile_sync_state")
    fun deleteAll()
}
