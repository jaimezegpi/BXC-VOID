package com.bxc.voidline.feature.modules

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes
import com.bxc.voidline.data.plugins.FetchResult
import com.bxc.voidline.data.plugins.PluginCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads the catalog of a real repository and stores it in [AppState.remoteCatalogs]. Returns an error message or null. */
suspend fun syncRepo(app: AppState, repo: PluginRepository): String? {
    if (repo.isMock) return null
    app.repoSync[repo.id] = "Sincronizando…"
    return when (val r = withContext(Dispatchers.IO) { PluginCatalog().fetchCatalog(repo) }) {
        is FetchResult.Ok -> { app.remoteCatalogs[repo.id] = r.value; app.repoSync[repo.id] = app.now(); null }
        is FetchResult.Error -> { app.repoSync[repo.id] = "Error"; r.message }
    }
}

private val catIcons = mapOf(
    PluginCategory.LENS_PROFILES to Icons.Outlined.Camera, PluginCategory.AI_TOOLS to Icons.Outlined.AutoAwesome,
    PluginCategory.EFFECTS to Icons.Outlined.BlurOn, PluginCategory.CREATIVE_PACKS to Icons.Outlined.Palette,
    PluginCategory.EXPORT to Icons.Outlined.IosShare, PluginCategory.AUTOMATION to Icons.Outlined.Bolt,
)

@Composable
fun ModulesScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val installed by app.store.installed.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var cat by remember { mutableStateOf<PluginCategory?>(null) }
    LaunchedEffect(Unit) { app.repositories().filter { !it.isMock && it.id !in app.remoteCatalogs }.forEach { syncRepo(app, it) } }
    ConsoleScreen("Modules", "Plugin Hub", "11", onBack = back, actions = {
        TextButton(onClick = { go(Routes.UPDATES) }) { Text("UPDATE CENTER ›", color = Void.Text, style = MaterialTheme.typography.labelLarge) }
    }) {
        SplitPane(side = {
            SideItem("Todo", Icons.Outlined.Apps, cat == null) { cat = null }
            PluginCategory.entries.forEach { c -> SideItem(c.label, catIcons[c], cat == c, showChevron = true) { cat = c } }
            SectionLabel("  Repositorios")
            app.repositories().forEach { r -> SideItem(r.name, Icons.Outlined.Storage, trailing = if (r.isMock) "MOCK" else null) { go(Routes.repo(r.id)) } }
        }) {
            Column(Modifier.fillMaxSize()) {
                SegmentedTabs(listOf("Explorar", "Instalados"), tab, { tab = it }, Modifier.padding(horizontal = 8.dp))
                val list = if (tab == 0) app.allPlugins().filter { cat == null || it.category == cat } else installed.map { it.manifest }.filter { cat == null || it.category == cat }
                if (list.isEmpty()) StateView(UiState.EMPTY, if (tab == 1) "No hay plugins instalados en esta categoría." else "Sin plugins en esta categoría.")
                else LazyVerticalGrid(GridCells.Adaptive(240.dp), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { m ->
                        val inst = installed.firstOrNull { it.manifest.id == m.id }
                        VoidCard(onClick = { go(Routes.plugin(m.id)) }) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(catIcons[m.category] ?: Icons.Outlined.Extension, null, tint = Void.Text)
                                    Spacer(Modifier.width(10.dp))
                                    Text(m.name, style = MaterialTheme.typography.titleSmall, color = Void.Text, modifier = Modifier.weight(1f))
                                }
                                Text("v${m.version} · ${m.author}", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
                                Spacer(Modifier.height(6.dp))
                                Text(m.description, style = MaterialTheme.typography.bodySmall, color = Void.TextDim, maxLines = 2)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusChip(m.trust.name, if (m.trust == PluginTrust.OFFICIAL) Tone.OK else Tone.NEUTRAL)
                                    if (m.packageUrl == null) MockBadge()
                                    if (inst != null) StatusChip(if (inst.enabled) "Activo" else "Desactivado")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PluginDetailScreen(app: AppState, id: String, go: (String) -> Unit, back: () -> Unit) {
    val installed by app.store.installed.collectAsStateWithLifecycle()
    val inst = installed.firstOrNull { it.manifest.id == id }
    val m = app.allPlugins().firstOrNull { it.id == id } ?: inst?.manifest
    var askInstall by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()
    fun doInstall(target: PluginManifest) = scope.launch {
        busy = true; result = null
        result = if (target.packageUrl == null) {
            val c = app.store.install(target)
            (c == ManifestCheck.Valid) to if (c == ManifestCheck.Valid) "Instalado (simulado)" else (c as ManifestCheck.Invalid).reasons.joinToString()
        } else when (val d = withContext(Dispatchers.IO) { PluginCatalog().downloadPackage(target) }) {
            is FetchResult.Error -> false to d.message
            is FetchResult.Ok -> {
                val c = app.store.installPackage(target, d.value)
                (c == ManifestCheck.Valid) to if (c == ManifestCheck.Valid) "Instalado · SHA-256 verificado" else (c as ManifestCheck.Invalid).reasons.joinToString()
            }
        }
        busy = false
    }
    ConsoleScreen("Plugin", m?.name, "11", onBack = back, actions = { if (m != null && m.packageUrl == null) MockBadge() else if (m != null) StatusChip("REAL", Tone.OK) }) {
        if (m == null) { StateView(UiState.ERROR, "Plugin no encontrado."); return@ConsoleScreen }
        val pre = validateManifest(m, MockData.APP_VERSION)
        val updatable = inst != null && compareVersions(m.version, inst.manifest.version) > 0
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(m.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                Text(m.description, style = MaterialTheme.typography.bodyMedium, color = Void.TextDim)
                Spacer(Modifier.height(12.dp))
                SectionLabel("Manifiesto")
                KeyValue("ID", m.id); KeyValue("Versión", m.version + if (inst != null) "  (instalada ${inst.manifest.version})" else ""); KeyValue("Autor", m.author)
                KeyValue("Categoría", m.category.label); KeyValue("Compatibilidad", "App ≥ ${m.minAppVersion}")
                KeyValue("Tipo", if (m.declarative) "Declarativo (sin código)" else "Extensión nativa")
                KeyValue("Dependencias", m.dependencies.ifEmpty { listOf("Ninguna") }.joinToString())
                KeyValue("SHA-256", m.sha256.take(16) + "…")
                KeyValue("Repositorio", app.repositories().firstOrNull { it.id == m.repositoryId }?.name ?: m.repositoryId)
                m.packageUrl?.let { KeyValue("Paquete", it.substringAfterLast('/')) }
                SectionLabel("Permisos")
                m.permissions.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Void.Text) }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Validación")
                when (pre) {
                    ManifestCheck.Valid -> StatusChip("Manifiesto válido", Tone.OK)
                    is ManifestCheck.Invalid -> pre.reasons.forEach { StatusChip(it, Tone.ERROR) }
                }
                Spacer(Modifier.height(8.dp))
                if (busy) { Text("Descargando y verificando…", style = MaterialTheme.typography.bodySmall, color = Void.Text); ProgressLine() }
                else if (inst == null) {
                    val trusted = m.trust != PluginTrust.CUSTOM || m.repositoryId in app.trustedRepos
                    VoidButton("Instalar", { askInstall = true }, Modifier.fillMaxWidth(), primary = true, enabled = pre == ManifestCheck.Valid && trusted)
                    if (!trusted) Text("Repositorio sin confianza: marca \"Confiar\" en el repositorio para instalar.", style = MaterialTheme.typography.bodySmall, color = Void.Warn)
                }
                else {
                    LabeledSwitch("Habilitado", inst.enabled, { app.store.setEnabled(m.id, it) })
                    VoidButton(if (updatable) "Actualizar a ${m.version}" else "Al día", { doInstall(m) }, Modifier.fillMaxWidth(), enabled = updatable)
                    VoidButton("Revertir a ${inst.previousVersion ?: "—"}", { app.store.rollback(m.id) }, Modifier.fillMaxWidth(), enabled = inst.previousVersion != null)
                    VoidButton("Desinstalar", { app.store.uninstall(m.id) }, Modifier.fillMaxWidth())
                }
                result?.let { (ok, msg) -> StatusChip(msg, if (ok) Tone.OK else Tone.ERROR) }
                if (m.packageUrl == null) MockBadge(text = "INSTALACIÓN SIMULADA")
                else Text("El paquete se descarga, se compara su SHA-256 con el catálogo y solo entonces se instala. No contiene código.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
            }
        }
    }
    if (askInstall && m != null) VoidConfirm(
        "Permisos de ${m.name}", "Este plugin solicita: ${m.permissions.joinToString()}. Puedes desactivarlo o desinstalarlo después.", "Permitir e instalar",
        onConfirm = { askInstall = false; doInstall(m) }, onDismiss = { askInstall = false },
    )
}

/** 18 · Plugin repository detail. */
@Composable
fun RepoDetailScreen(app: AppState, id: String, go: (String) -> Unit, back: () -> Unit) {
    val repo = app.repositories().firstOrNull { it.id == id }
    var syncError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    ConsoleScreen("Repositorio", repo?.name, "18", onBack = back, actions = {
        VoidButton("+ Agregar repo", { adding = true })
    }) {
        if (repo == null) { StateView(UiState.ERROR, "Repositorio no encontrado."); return@ConsoleScreen }
        val plugins = if (repo.isMock) MockData.catalog.filter { it.repositoryId == repo.id } else app.remoteCatalogs[repo.id].orEmpty()
        val lastSync = if (repo.isMock) repo.lastSync else app.repoSync[repo.id] ?: "Nunca"
        val syncing = lastSync == "Sincronizando…"
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(repo.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                KeyValue("URL", repo.url); KeyValue("Tipo", repo.type); KeyValue("Confianza", repo.trust.name)
                KeyValue("Firmado", if (repo.signed) "Sí" else "No"); KeyValue("Última sync", lastSync)
                KeyValue("Manifiestos", plugins.size.toString())
                Spacer(Modifier.height(8.dp))
                LabeledSwitch("Confiar en este repositorio", repo.trust != PluginTrust.CUSTOM || repo.id in app.trustedRepos, { on -> if (on) app.trustedRepos.add(repo.id) else app.trustedRepos.remove(repo.id) }, "Sin confianza, solo se listan manifiestos; no se instala nada.")
                Spacer(Modifier.height(8.dp))
                if (repo.isMock) MockBadge(text = "REPOSITORIO DE EJEMPLO")
                else {
                    KeyValue("Catálogo", repo.catalogPath)
                    VoidButton(if (syncing) "Sincronizando…" else "Sincronizar catálogo", { scope.launch { syncError = syncRepo(app, repo) } }, Modifier.fillMaxWidth(), enabled = !syncing)
                    syncError?.let { StatusChip(it, Tone.ERROR) }
                }
                if (!repo.signed) StatusChip("Repositorio sin firma: instalar con precaución", Tone.WARN)
                Text("Flujo: repositorio → manifiesto → compatibilidad, hash, permisos → instalar. Nunca se ejecuta código arbitrario.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp)) {
                SectionLabel("Catálogo")
                if (plugins.isEmpty()) StateView(if (lastSync == "Nunca" || lastSync == "Error") UiState.OFFLINE else UiState.EMPTY, if (lastSync == "Nunca" || lastSync == "Error") "Aún no se sincroniza o falló. Revisa la URL: debe contener ${repo.catalogPath}." else "Sin plugins.")
                plugins.forEach { m ->
                    val ok = validateManifest(m, MockData.APP_VERSION) == ManifestCheck.Valid
                    Row(Modifier.fillMaxWidth().border(1.dp, Void.Line).clickable { go(Routes.plugin(m.id)) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${m.name}  v${m.version}", style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                            Text(m.id, style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
                        }
                        StatusChip(if (ok) "Válido" else "Rechazado", if (ok) Tone.OK else Tone.ERROR)
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
    if (adding) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
            title = { Text("AGREGAR REPOSITORIO", style = MaterialTheme.typography.titleSmall) },
            text = { Column { VoidTextField(url, { url = it }, "URL Git (GitHub, GitLab, privado)"); Text("GitHub o GitLab público, o URL directa a un .json. Debe tener bxc-plugins.json en la raíz. Repos privados: pendiente.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted) } },
            confirmButton = { VoidButton("Agregar", { if (url.trim() !in app.customRepos) app.customRepos.add(url.trim()); adding = false }, primary = true, enabled = url.startsWith("https://")) },
            dismissButton = { VoidButton("Cancelar", { adding = false }) },
        )
    }
}
