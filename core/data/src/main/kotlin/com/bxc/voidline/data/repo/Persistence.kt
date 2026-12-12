package com.bxc.voidline.data.repo

import com.bxc.voidline.data.model.Asset
import com.bxc.voidline.data.model.Project

/** Installed plugin state as stored locally. The manifest is resolved from the catalog by id. */
data class InstalledRecord(val manifestId: String, val version: String, val enabled: Boolean, val previousVersion: String?)

data class Snapshot(
    val projects: List<Project>,
    val assets: List<Asset>,
    val installed: List<InstalledRecord>,
)

/**
 * Local-first storage contract. Implemented by :core:database (Room).
 * The store keeps state in memory and writes through on every change.
 */
interface BxcPersistence {
    /** Returns null when nothing has been stored yet (first launch). */
    suspend fun load(): Snapshot?
    suspend fun saveProject(project: Project)
    suspend fun saveAsset(asset: Asset)
    suspend fun replaceInstalled(records: List<InstalledRecord>)
    suspend fun getSetting(key: String): String?
    suspend fun putSetting(key: String, value: String)
}

/** In-memory implementation for tests and previews. */
class MemoryPersistence : BxcPersistence {
    val projects = linkedMapOf<String, Project>()
    val assets = linkedMapOf<String, Asset>()
    var installed = listOf<InstalledRecord>()
    val settings = mutableMapOf<String, String>()
    var writes = 0; private set

    override suspend fun load(): Snapshot? =
        if (projects.isEmpty() && assets.isEmpty()) null else Snapshot(projects.values.toList(), assets.values.toList(), installed)
    override suspend fun saveProject(project: Project) { projects[project.id] = project; writes++ }
    override suspend fun saveAsset(asset: Asset) { assets[asset.id] = asset; writes++ }
    override suspend fun replaceInstalled(records: List<InstalledRecord>) { installed = records; writes++ }
    override suspend fun getSetting(key: String) = settings[key]
    override suspend fun putSetting(key: String, value: String) { settings[key] = value; writes++ }
}
