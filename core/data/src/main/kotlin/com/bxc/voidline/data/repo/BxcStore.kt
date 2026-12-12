package com.bxc.voidline.data.repo

import com.bxc.voidline.data.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * In-memory local store for the prototype. Local-first: no network, nothing persisted yet.
 */
class BxcStore(
    projects: List<Project> = MockData.projects,
    assets: List<Asset> = MockData.assets,
) {
    /** Random install id. Never derived from IMEI/serial. */
    val installId: String = "BXC-" + UUID.randomUUID().toString().take(8).uppercase()

    private val _projects = MutableStateFlow(projects)
    val projects: StateFlow<List<Project>> = _projects.asStateFlow()

    private val _assets = MutableStateFlow(assets)
    val assets: StateFlow<List<Asset>> = _assets.asStateFlow()

    private val _context = MutableStateFlow<WorkContext>(WorkContext.FreeSpace)
    val context: StateFlow<WorkContext> = _context.asStateFlow()

    private val _installed = MutableStateFlow(
        listOf(InstalledPlugin(MockData.catalog[0], enabled = true, previousVersion = "1.1.0"))
    )
    val installed: StateFlow<List<InstalledPlugin>> = _installed.asStateFlow()

    fun setContext(ctx: WorkContext) { _context.value = ctx }

    fun asset(id: String): Asset? = _assets.value.firstOrNull { it.id == id }

    fun assetsFor(ctx: WorkContext): List<Asset> = when (ctx) {
        WorkContext.FreeSpace -> _assets.value
        is WorkContext.InProject -> _assets.value.filter { it.projectId == ctx.project.id }
    }

    fun countFor(projectId: String) = _assets.value.count { it.projectId == projectId }

    fun createProject(name: String): Project {
        val p = Project("p-" + UUID.randomUUID().toString().take(6), name.trim(), "", "", "", "", ArtKind.LAKE)
        _projects.update { it + p }
        return p
    }

    /** Registers a capture in the active context. */
    fun addCapture(type: AssetType, art: ArtKind, uri: String?, now: String): Asset {
        val ctx = _context.value
        val id = "a-" + UUID.randomUUID().toString().take(6)
        val a = Asset(
            id = id,
            projectId = (ctx as? WorkContext.InProject)?.project?.id,
            title = if (type == AssetType.PHOTO) "Captura" else "Clip",
            type = type, art = art,
            resolution = if (type == AssetType.PHOTO) "4000×3000 (12 MP)" else "1920×1080 · 30 FPS",
            format = if (type == AssetType.PHOTO) "JPG" else "MP4",
            location = "/Pictures/BXC/", createdAt = now,
            versions = listOf(AssetVersion("$id-v0", "Original", AssetOrigin.CAPTURE, null, createdAt = now)),
            isMock = uri == null, uri = uri,
        )
        _assets.update { listOf(a) + it }
        return a
    }

    /** Adds a derived version. The original is never modified. */
    fun addDerivedVersion(assetId: String, profile: String, provider: String, model: String, params: Map<String, String>, now: String): AssetVersion? {
        var created: AssetVersion? = null
        _assets.update { list ->
            list.map { a ->
                if (a.id != assetId) a else {
                    val v = AssetVersion(
                        "${a.id}-v${a.versions.size}", "v${a.versions.size} · AI", AssetOrigin.AI_DERIVED,
                        a.versions.last().id, profile, provider, model, params, now,
                    )
                    created = v
                    a.copy(versions = a.versions + v)
                }
            }
        }
        return created
    }

    fun moveAsset(assetId: String, projectId: String?) {
        _assets.update { l -> l.map { if (it.id == assetId) it.copy(projectId = projectId) else it } }
    }

    fun toggleFavorite(assetId: String) {
        _assets.update { l -> l.map { if (it.id == assetId) it.copy(favorite = !it.favorite) else it } }
    }

    fun install(manifest: PluginManifest): ManifestCheck {
        val check = validateManifest(manifest, MockData.APP_VERSION)
        if (check is ManifestCheck.Valid) {
            _installed.update { l -> l.filterNot { it.manifest.id == manifest.id } + InstalledPlugin(manifest, enabled = true) }
        }
        return check
    }

    fun setEnabled(id: String, enabled: Boolean) {
        _installed.update { l -> l.map { if (it.manifest.id == id) it.copy(enabled = enabled) else it } }
    }

    fun uninstall(id: String) { _installed.update { l -> l.filterNot { it.manifest.id == id } } }

    fun rollback(id: String) {
        _installed.update { l ->
            l.map {
                val prev = it.previousVersion
                if (it.manifest.id == id && prev != null) it.copy(manifest = it.manifest.copy(version = prev), previousVersion = null) else it
            }
        }
    }
}
