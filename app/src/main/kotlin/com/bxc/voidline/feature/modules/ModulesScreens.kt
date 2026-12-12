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
    ConsoleScreen("Modules", "Plugin Hub", "11", onBack = back, actions = {
        TextButton(onClick = { go(Routes.UPDATES) }) { Text("UPDATE CENTER ›", color = Void.Text, style = MaterialTheme.typography.labelLarge) }
    }) {
        SplitPane(side = {
            SideItem("Todo", Icons.Outlined.Apps, cat == null) { cat = null }
            PluginCategory.entries.forEach { c -> SideItem(c.label, catIcons[c], cat == c, showChevron = true) { cat = c } }
            SectionLabel("  Repositorios")
            MockData.repositories.forEach { r -> SideItem(r.name, Icons.Outlined.Storage, trailing = r.trust.name.take(3)) { go(Routes.repo(r.id)) } }
        }) {
            Column(Modifier.fillMaxSize()) {
                SegmentedTabs(listOf("Explorar", "Instalados"), tab, { tab = it }, Modifier.padding(horizontal = 8.dp))
                val list = if (tab == 0) MockData.catalog.filter { cat == null || it.category == cat } else installed.map { it.manifest }.filter { cat == null || it.category == cat }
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
    val m = MockData.catalog.firstOrNull { it.id == id }
    var askInstall by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<ManifestCheck?>(null) }
    ConsoleScreen("Plugin", m?.name, "11", onBack = back) {
        if (m == null) { StateView(UiState.ERROR, "Plugin no encontrado."); return@ConsoleScreen }
        val inst = installed.firstOrNull { it.manifest.id == m.id }
        val pre = validateManifest(m, MockData.APP_VERSION)
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(m.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                Text(m.description, style = MaterialTheme.typography.bodyMedium, color = Void.TextDim)
                Spacer(Modifier.height(12.dp))
                SectionLabel("Manifiesto")
                KeyValue("ID", m.id); KeyValue("Versión", m.version); KeyValue("Autor", m.author)
                KeyValue("Categoría", m.category.label); KeyValue("Compatibilidad", "App ≥ ${m.minAppVersion}")
                KeyValue("Tipo", if (m.declarative) "Declarativo (sin código)" else "Extensión nativa")
                KeyValue("Dependencias", m.dependencies.ifEmpty { listOf("Ninguna") }.joinToString())
                KeyValue("SHA-256", m.sha256.take(16) + "…")
                KeyValue("Repositorio", MockData.repositories.first { it.id == m.repositoryId }.name)
                SectionLabel("Permisos")
                m.permissions.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Void.Text) }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(300.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Validación")
                when (pre) {
                    ManifestCheck.Valid -> StatusChip("Manifiesto válido", Tone.OK)
                    is ManifestCheck.Invalid -> pre.reasons.forEach { StatusChip(it, Tone.ERROR) }
                }
                Spacer(Modifier.height(8.dp))
                if (inst == null) VoidButton("Instalar", { askInstall = true }, Modifier.fillMaxWidth(), primary = true, enabled = pre == ManifestCheck.Valid)
                else {
                    LabeledSwitch("Habilitado", inst.enabled, { app.store.setEnabled(m.id, it) })
                    VoidButton("Actualizar", {}, Modifier.fillMaxWidth(), enabled = false)
                    VoidButton("Revertir a ${inst.previousVersion ?: "—"}", { app.store.rollback(m.id) }, Modifier.fillMaxWidth(), enabled = inst.previousVersion != null)
                    VoidButton("Desinstalar", { app.store.uninstall(m.id) }, Modifier.fillMaxWidth())
                }
                check?.let { if (it is ManifestCheck.Valid) StatusChip("Instalado", Tone.OK) }
                MockBadge(text = "INSTALACIÓN SIMULADA")
            }
        }
    }
    if (askInstall && m != null) VoidConfirm(
        "Permisos de ${m.name}", "Este plugin solicita: ${m.permissions.joinToString()}. Puedes revocarlos después.", "Permitir e instalar",
        onConfirm = { check = app.store.install(m); askInstall = false }, onDismiss = { askInstall = false },
    )
}

/** 18 · Plugin repository detail. */
@Composable
fun RepoDetailScreen(app: AppState, id: String, go: (String) -> Unit, back: () -> Unit) {
    val repo = MockData.repositories.firstOrNull { it.id == id }
    var syncing by remember { mutableStateOf(false) }
    var trusted by remember(id) { mutableStateOf(repo?.trust != PluginTrust.CUSTOM) }
    var adding by remember { mutableStateOf(false) }
    ConsoleScreen("Repositorio", repo?.name, "18", onBack = back, actions = {
        VoidButton("+ Agregar repo", { adding = true })
    }) {
        if (repo == null) { StateView(UiState.ERROR, "Repositorio no encontrado."); return@ConsoleScreen }
        val plugins = MockData.catalog.filter { it.repositoryId == repo.id }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(repo.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                KeyValue("URL", repo.url); KeyValue("Tipo", repo.type); KeyValue("Confianza", repo.trust.name)
                KeyValue("Firmado", if (repo.signed) "Sí" else "No"); KeyValue("Última sync", repo.lastSync)
                KeyValue("Manifiestos", plugins.size.toString())
                Spacer(Modifier.height(8.dp))
                LabeledSwitch("Confiar en este repositorio", trusted, { trusted = it }, "Sin confianza, solo se listan manifiestos; no se instala nada.")
                Spacer(Modifier.height(8.dp))
                VoidButton(if (syncing) "Sincronizando…" else "Sincronizar catálogo", { syncing = !syncing }, Modifier.fillMaxWidth())
                if (!repo.signed) StatusChip("Repositorio sin firma: instalar con precaución", Tone.WARN)
                Text("Flujo: repositorio → manifiesto → compatibilidad, hash, permisos → instalar. Nunca se ejecuta código arbitrario.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.weight(1f).padding(12.dp)) {
                SectionLabel("Catálogo")
                if (plugins.isEmpty()) StateView(if (repo.lastSync == "Nunca") UiState.OFFLINE else UiState.EMPTY, if (repo.lastSync == "Nunca") "Aún no se sincroniza. Revisa URL y credenciales." else "Sin plugins.")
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
            text = { Column { VoidTextField(url, { url = it }, "URL Git (GitHub, GitLab, privado)"); Text("Repos privados: token guardado en almacén seguro (pendiente).", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted) } },
            confirmButton = { VoidButton("Agregar", { app.customRepos.add(url); adding = false }, primary = true, enabled = url.startsWith("https://")) },
            dismissButton = { VoidButton("Cancelar", { adding = false }) },
        )
    }
}
