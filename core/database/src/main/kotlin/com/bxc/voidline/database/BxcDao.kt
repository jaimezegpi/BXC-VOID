package com.bxc.voidline.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface BxcDao {
    @Query("SELECT * FROM projects ORDER BY position")
    suspend fun projects(): List<ProjectEntity>

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun projectCount(): Int

    @Upsert
    suspend fun upsertProject(p: ProjectEntity)

    @Query("SELECT * FROM assets")
    suspend fun assets(): List<AssetEntity>

    @Query("SELECT COUNT(*) FROM assets")
    suspend fun assetCount(): Int

    @Query("SELECT * FROM asset_versions ORDER BY assetId, idx")
    suspend fun versions(): List<AssetVersionEntity>

    @Upsert
    suspend fun upsertAsset(a: AssetEntity)

    /** Inserts new versions only. Existing versions are never overwritten. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVersions(v: List<AssetVersionEntity>)

    @Transaction
    suspend fun saveAsset(a: AssetEntity, v: List<AssetVersionEntity>) {
        upsertAsset(a)
        insertVersions(v)
    }

    @Query("SELECT * FROM installed_plugins")
    suspend fun installed(): List<InstalledPluginEntity>

    @Query("DELETE FROM installed_plugins")
    suspend fun clearInstalled()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstalled(l: List<InstalledPluginEntity>)

    @Transaction
    suspend fun replaceInstalled(l: List<InstalledPluginEntity>) {
        clearInstalled()
        insertInstalled(l)
    }

    @Query("SELECT value FROM settings WHERE `key` = :key")
    suspend fun setting(key: String): String?

    @Upsert
    suspend fun putSetting(s: SettingEntity)
}
