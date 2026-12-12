package com.bxc.voidline.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val purpose: String,
    val aesthetic: String,
    val genre: String,
    val notes: String,
    val art: String,
    val directorPresetId: String?,
    val aiProfile: String?,
    val position: Int,
)

@Entity(tableName = "assets", indices = [Index("projectId")])
data class AssetEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val title: String,
    val type: String,
    val art: String,
    val resolution: String,
    val format: String,
    val location: String,
    val createdAt: String,
    val favorite: Boolean,
    val isMock: Boolean,
    val uri: String?,
)

/** Versions are append-only: the original (index 0) is never rewritten by AI processing. */
@Entity(
    tableName = "asset_versions",
    foreignKeys = [ForeignKey(entity = AssetEntity::class, parentColumns = ["id"], childColumns = ["assetId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("assetId")],
)
data class AssetVersionEntity(
    @PrimaryKey val id: String,
    val assetId: String,
    val idx: Int,
    val label: String,
    val origin: String,
    val parentVersionId: String?,
    val profile: String?,
    val provider: String?,
    val model: String?,
    /** JSON object of parameters. */
    val params: String,
    val createdAt: String,
    val uri: String? = null,
)

@Entity(tableName = "installed_plugins")
data class InstalledPluginEntity(
    @PrimaryKey val manifestId: String,
    val version: String,
    val enabled: Boolean,
    val previousVersion: String?,
)

@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)
