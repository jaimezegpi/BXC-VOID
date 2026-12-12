package com.bxc.voidline.data.repo

import com.bxc.voidline.data.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Local-first store. State lives in memory as StateFlows; when a [BxcPersistence] is given,
 * every change is written through and [restore] loads the saved state on launch.
 */
class BxcStore(
    projects: List<Project> = MockData.projects,
    assets: List<Asset> = MockData.assets,
    private val persistence: BxcPersistence? = null,
    private val scope: CoroutineScope? = null,
) {
    /** Random install id. Never derived from IMEI/serial. Persisted on first launch. */
    var installId: String = newInstallId()
        private set

    private fun persist(block: suspend BxcPersistence.() -> Unit) {
        val p = persistence ?: return
        scope?.launch { p.block() }
    }

    /** Loads saved state, or seeds storage with the sample data on first launch. */
    suspend fun restore() {
        val p = persistence ?: return
        installId = p.getSetting(KEY_INSTALL_ID) ?: installId.also { p.putSetting(KEY_INSTALL_ID, it) }
        val snap = p.load()
        if (snap == null) {
            _projects.value.forEach { p.saveProject(it) }
            _assets.value.forEach { p.saveAsset(it) }
            p.replaceInstalled(_installed.value.map { it.toRecord() })
        } else {
            _projects.value = snap.projects
            _assets.value = snap.assets.sortedByDescending { it.createdAt }
            _installed.value = snap.installed.mapNotNull { r ->
                val m = MockData.catalog.firstOrNull { it.id == r.manifestId } ?: p.getSetting(pluginKey(r.manifestId))?.let { decodeInstalled(it)?.first }
                m?.let { InstalledPlugin(it.copy(version = r.version), r.enabled, r.previousVersion) }
            }
            _pluginContent.value = loadContent()
        }
        val ctxId = p.getSetting(KEY_CONTEXT)
        _context.value = _projects.value.firstOrNull { it.id == ctxId }?.let { WorkContext.InProject(it) } ?: WorkContext.FreeSpace
    }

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

    private val _pluginContent = MutableStateFlow(com.bxc.voidline.data.plugins.PluginContent())
    /** Content contributed by installed and enabled real plugins. */
    val pluginContent: StateFlow<com.bxc.voidline.data.plugins.PluginContent> = _pluginContent.asStateFlow()

    private suspend fun loadContent(): com.bxc.voidline.data.plugins.PluginContent {
        val p = persistence ?: return com.bxc.voidline.data.plugins.PluginContent()
        val cat = com.bxc.voidline.data.plugins.PluginCatalog()
        return _installed.value.filter { it.enabled }.mapNotNull { ip ->
            p.getSetting(pluginKey(ip.manifest.id))?.let { decodeInstalled(it) }?.let { (_, pkg) -> runCatching { cat.parseContent(pkg, ip.manifest.id) }.getOrNull() }
        }.fold(com.bxc.voidline.data.plugins.PluginContent()) { a, b -> a + b }
    }

    /** Installs a real plugin whose package was already downloaded and hash-verified. */
    suspend fun installPackage(manifest: PluginManifest, packageJson: String): ManifestCheck {
        val check = validateManifest(manifest, MockData.APP_VERSION)
        if (check !is ManifestCheck.Valid) return check
        val content = runCatching { com.bxc.voidline.data.plugins.PluginCatalog().parseContent(packageJson, manifest.id) }.getOrNull()
            ?: return ManifestCheck.Invalid(listOf("Paquete inválido"))
        persistence?.putSetting(pluginKey(manifest.id), encodeInstalled(manifest, packageJson))
        _installed.update { l -> l.filterNot { it.manifest.id == manifest.id } + InstalledPlugin(manifest, enabled = true) }
        saveInstalled()
        _pluginContent.value = if (persistence != null) loadContent() else _pluginContent.value + content
        return check
    }

    private fun refreshContent() { val p = persistence ?: return; scope?.launch { _pluginContent.value = loadContent() } }

    fun setContext(ctx: WorkContext) {
        _context.value = ctx
        persist { putSetting(KEY_CONTEXT, (ctx as? WorkContext.InProject)?.project?.id.orEmpty()) }
    }

    private fun saveAsset(id: String) { asset(id)?.let { a -> persist { saveAsset(a) } } }
    private fun saveInstalled() { val l = _installed.value.map { it.toRecord() }; persist { replaceInstalled(l) } }

    fun asset(id: String): Asset? = _assets.value.firstOrNull { it.id == id }

    fun assetsFor(ctx: WorkContext): List<Asset> = when (ctx) {
        WorkContext.FreeSpace -> _assets.value
        is WorkContext.InProject -> _assets.value.filter { it.projectId == ctx.project.id }
    }

    fun countFor(projectId: String) = _assets.value.count { it.projectId == projectId }

    fun createProject(name: String): Project {
        val p = Project("p-" + UUID.randomUUID().toString().take(6), name.trim(), "", "", "", "", ArtKind.LAKE)
        _projects.update { it + p }
        persist { saveProject(p) }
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
        persist { saveAsset(a) }
        return a
    }

    /** Adds a derived version. The original is never modified. */
    fun addDerivedVersion(assetId: String, profile: String, provider: String, model: String, params: Map<String, String>, now: String, uri: String? = null): AssetVersion? {
        var created: AssetVersion? = null
        _assets.update { list ->
            list.map { a ->
                if (a.id != assetId) a else {
                    val v = AssetVersion(
                        "${a.id}-v${a.versions.size}", "v${a.versions.size} · AI", AssetOrigin.AI_DERIVED,
                        a.versions.last().id, profile, provider, model, params, now, uri,
                    )
                    created = v
                    a.copy(versions = a.versions + v)
                }
            }
        }
        saveAsset(assetId)
        return created
    }

    /** Creates a new asset from a text-to-image result, in the active context. */
    fun addGenerated(uri: String, prompt: String, provider: String, model: String, now: String): Asset {
        val id = "a-" + UUID.randomUUID().toString().take(6)
        val a = Asset(
            id = id, projectId = (_context.value as? WorkContext.InProject)?.project?.id,
            title = prompt.take(40).ifBlank { "Generada" }, type = AssetType.PHOTO, art = ArtKind.PLANET,
            resolution = "1536×1024", format = "JPG", location = "/Pictures/BXC/", createdAt = now,
            versions = listOf(AssetVersion("$id-v0", "Generada · AI", AssetOrigin.AI_DERIVED, null, "Generar", provider, model, mapOf("prompt" to prompt), now, uri)),
            isMock = false, uri = uri,
        )
        _assets.update { listOf(a) + it }
        persist { saveAsset(a) }
        return a
    }

    /** Adds restored projects/assets. Never replaces existing ones. */
    fun importRestored(projects: List<Project>, assets: List<Asset>) {
        val newProjects = projects.filter { p -> _projects.value.none { it.id == p.id } }
        val newAssets = assets.filter { a -> _assets.value.none { it.id == a.id } }
        _projects.update { it + newProjects }
        _assets.update { (newAssets + it).sortedByDescending { a -> a.createdAt } }
        newProjects.forEach { p -> persist { saveProject(p) } }
        newAssets.forEach { a -> persist { saveAsset(a) } }
    }

    fun moveAsset(assetId: String, projectId: String?) {
        _assets.update { l -> l.map { if (it.id == assetId) it.copy(projectId = projectId) else it } }
        saveAsset(assetId)
    }

    fun toggleFavorite(assetId: String) {
        _assets.update { l -> l.map { if (it.id == assetId) it.copy(favorite = !it.favorite) else it } }
        saveAsset(assetId)
    }

    fun install(manifest: PluginManifest): ManifestCheck {
        val check = validateManifest(manifest, MockData.APP_VERSION)
        if (check is ManifestCheck.Valid) {
            _installed.update { l -> l.filterNot { it.manifest.id == manifest.id } + InstalledPlugin(manifest, enabled = true) }
            saveInstalled()
        }
        return check
    }

    fun setEnabled(id: String, enabled: Boolean) {
        _installed.update { l -> l.map { if (it.manifest.id == id) it.copy(enabled = enabled) else it } }
        saveInstalled()
        refreshContent()
    }

    fun uninstall(id: String) {
        _installed.update { l -> l.filterNot { it.manifest.id == id } }
        saveInstalled()
        persist { putSetting(pluginKey(id), "") }
        refreshContent()
    }

    fun rollback(id: String) {
        _installed.update { l ->
            l.map {
                val prev = it.previousVersion
                if (it.manifest.id == id && prev != null) it.copy(manifest = it.manifest.copy(version = prev), previousVersion = null) else it
            }
        }
        saveInstalled()
    }

    companion object {
        const val KEY_INSTALL_ID = "install_id"
        const val KEY_CONTEXT = "context"
        fun pluginKey(id: String) = "plugin:$id"
        fun encodeInstalled(m: PluginManifest, pkg: String): String = kotlinx.serialization.json.buildJsonObject {
            put("manifest", com.bxc.voidline.data.plugins.encodeManifest(m))
            put("package", kotlinx.serialization.json.JsonPrimitive(pkg))
        }.toString()
        fun decodeInstalled(s: String): Pair<PluginManifest, String>? = runCatching {
            val o = kotlinx.serialization.json.Json.parseToJsonElement(s) as kotlinx.serialization.json.JsonObject
            val m = o["manifest"] as kotlinx.serialization.json.JsonObject
            com.bxc.voidline.data.plugins.decodeManifest(m, "", PluginTrust.CUSTOM) to (o["package"] as kotlinx.serialization.json.JsonPrimitive).content
        }.getOrNull()
        fun newInstallId() = "BXC-" + UUID.randomUUID().toString().take(8).uppercase()
    }
}

private fun InstalledPlugin.toRecord() = InstalledRecord(manifest.id, manifest.version, enabled, previousVersion)
