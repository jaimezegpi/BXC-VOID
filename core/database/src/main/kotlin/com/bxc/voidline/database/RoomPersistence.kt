package com.bxc.voidline.database

import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.BxcPersistence
import com.bxc.voidline.data.repo.InstalledRecord
import com.bxc.voidline.data.repo.Snapshot
import org.json.JSONObject

/** Room implementation of the local-first storage contract. */
class RoomPersistence(private val db: BxcDatabase) : BxcPersistence {
    private val dao get() = db.dao()

    override suspend fun load(): Snapshot? {
        if (dao.projectCount() == 0 && dao.assetCount() == 0) return null
        val versions = dao.versions().groupBy { it.assetId }
        return Snapshot(
            projects = dao.projects().map { it.toModel() },
            assets = dao.assets().map { a -> a.toModel(versions[a.id].orEmpty().sortedBy { it.idx }.map { it.toModel() }) },
            installed = dao.installed().map { InstalledRecord(it.manifestId, it.version, it.enabled, it.previousVersion) },
        )
    }

    override suspend fun saveProject(project: Project) {
        val pos = dao.projects().indexOfFirst { it.id == project.id }.let { if (it >= 0) it else dao.projectCount() }
        dao.upsertProject(project.toEntity(pos))
    }

    override suspend fun saveAsset(asset: Asset) {
        dao.saveAsset(asset.toEntity(), asset.versions.mapIndexed { i, v -> v.toEntity(asset.id, i) })
    }

    override suspend fun replaceInstalled(records: List<InstalledRecord>) {
        dao.replaceInstalled(records.map { InstalledPluginEntity(it.manifestId, it.version, it.enabled, it.previousVersion) })
    }

    override suspend fun getSetting(key: String): String? = dao.setting(key)

    override suspend fun putSetting(key: String, value: String) = dao.putSetting(SettingEntity(key, value))
}

internal fun Project.toEntity(position: Int) = ProjectEntity(id, name, purpose, aesthetic, genre, notes, art.name, directorPresetId, aiProfile, position)

internal fun ProjectEntity.toModel() = Project(id, name, purpose, aesthetic, genre, notes, enumOr(art, ArtKind.LAKE), directorPresetId, aiProfile)

internal fun Asset.toEntity() = AssetEntity(id, projectId, title, type.name, art.name, resolution, format, location, createdAt, favorite, isMock, uri)

internal fun AssetEntity.toModel(versions: List<AssetVersion>) = Asset(
    id, projectId, title, enumOr(type, AssetType.PHOTO), enumOr(art, ArtKind.LAKE), resolution, format, location, createdAt,
    favorite, versions, isMock, uri,
)

internal fun AssetVersion.toEntity(assetId: String, idx: Int) = AssetVersionEntity(
    id, assetId, idx, label, origin.name, parentVersionId, profile, provider, model, JSONObject(params).toString(), createdAt, uri,
)

internal fun AssetVersionEntity.toModel(): AssetVersion {
    val json = JSONObject(params)
    val map = json.keys().asSequence().associateWith { json.getString(it) }
    return AssetVersion(id, label, enumOr(origin, AssetOrigin.CAPTURE), parentVersionId, profile, provider, model, map, createdAt, uri)
}

private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
    runCatching { enumValueOf<E>(name) }.getOrDefault(fallback)
