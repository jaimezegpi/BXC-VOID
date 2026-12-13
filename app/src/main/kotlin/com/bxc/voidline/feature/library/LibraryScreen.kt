package com.bxc.voidline.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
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
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.feature.AssetThumb
import com.bxc.voidline.feature.displayUri
import com.bxc.voidline.nav.Routes

@Composable
fun LibraryScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val assets by app.store.assets.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("all") }
    var listMode by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val list = assets.filter {
        when (filter) {
            "photo" -> it.type == AssetType.PHOTO; "video" -> it.type == AssetType.VIDEO
            "fav" -> it.favorite; "derived" -> it.derivedCount > 0; "free" -> it.projectId == null
            "real" -> !it.isMock; "ai" -> it.versions.any { v -> v.origin == AssetOrigin.AI_DERIVED && v.uri != null }; "sample" -> it.isMock; else -> true
        } && it.title.contains(query, ignoreCase = true)
    }
    ConsoleScreen("Biblioteca", screenId = "10", onBack = back, actions = {
        IconButton(onClick = { listMode = !listMode }) { Icon(if (listMode) Icons.Outlined.GridView else Icons.Outlined.ViewList, "Cambiar vista", tint = Void.Text) }
    }) {
        SplitPane(sideWidth = 220.dp, side = {
            SideItem("Todo", Icons.Outlined.PhotoLibrary, filter == "all", assets.size.toString()) { filter = "all" }
            SideItem("Mis capturas", Icons.Outlined.PhotoCamera, filter == "real", assets.count { !it.isMock }.toString()) { filter = "real" }
            SideItem("Resultados IA", Icons.Outlined.AutoAwesome, filter == "ai", assets.count { a -> a.versions.any { it.origin == AssetOrigin.AI_DERIVED && it.uri != null } }.toString()) { filter = "ai" }
            SideItem("Fotos", Icons.Outlined.Image, filter == "photo") { filter = "photo" }
            SideItem("Videos", Icons.Outlined.Videocam, filter == "video") { filter = "video" }
            SideItem("Favoritos", Icons.Outlined.StarOutline, filter == "fav") { filter = "fav" }
            SideItem("Con versiones", Icons.Outlined.History, filter == "derived") { filter = "derived" }
            SideItem("Espacio Libre", Icons.Outlined.AllInclusive, filter == "free") { filter = "free" }
            SideItem("Ejemplos (MOCK)", Icons.Outlined.Science, filter == "sample") { filter = "sample" }
            SideItem("Proyectos ›", Icons.Outlined.Folder) { go(Routes.PROJECTS) }
        }) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                VoidTextField(query, { query = it }, "Buscar…")
                Spacer(Modifier.height(8.dp))
                if (list.isEmpty()) StateView(UiState.EMPTY, if (filter == "real" || filter == "ai") "Aún no hay elementos reales. Captura con la cámara o genera en AI Studio." else "Nada coincide con el filtro.")
                else if (listMode) LazyColumn {
                    items(list, key = { it.id }) { a ->
                        Row(Modifier.fillMaxWidth().clickable { go(Routes.asset(a.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val shown = a.displayUri
                            if (shown != null) AssetImage(a, Modifier.size(64.dp, 48.dp), uriOverride = shown, maxSide = 160)
                            else GenerativeArt(a.art, Modifier.size(64.dp, 48.dp), seed = a.id.hashCode())
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.title, style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                                Text("${a.type} · ${a.resolution} · ${a.createdAt}", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                            }
                            if (a.derivedCount > 0) StatusChip("${a.versions.size} v")
                        }
                        HorizontalDivider(color = Void.Line)
                    }
                }
                else LazyVerticalGrid(GridCells.Adaptive(170.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { a -> AssetThumb(a) { go(Routes.asset(a.id)) } }
                }
            }
        }
    }
}

@Composable
fun AssetDetailScreen(app: AppState, id: String, go: (String) -> Unit, back: () -> Unit) {
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val asset = assets.firstOrNull { it.id == id }
    var versionIdx by remember(id) { mutableIntStateOf(maxOf(0, (asset?.versions?.size ?: 1) - 1)) }
    var moving by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    ConsoleScreen("Asset", asset?.title, "10", onBack = back) {
        if (asset == null) { StateView(UiState.ERROR, "Asset no encontrado.", actionLabel = "Volver", onAction = back); return@ConsoleScreen }
        val v = asset.versions.getOrElse(versionIdx) { asset.original }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                if (versionIdx == 0 || v.uri != null) AssetImage(asset, Modifier.fillMaxSize(), uriOverride = v.uri)
                else GenerativeArt(asset.art, Modifier.fillMaxSize(), seed = asset.id.hashCode(), tone = 1.3f)
                Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusChip(if (v.origin == AssetOrigin.AI_DERIVED) "DERIVADO" else "ORIGINAL", if (v.origin == AssetOrigin.AI_DERIVED) Tone.NEUTRAL else Tone.OK)
                    if (asset.isMock) MockBadge()
                }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)) {
                SectionLabel("Historial de versiones")
                asset.versions.forEachIndexed { i, ver ->
                    SideItem(ver.label + (ver.profile?.let { " · $it" } ?: ""), if (ver.origin == AssetOrigin.AI_DERIVED) Icons.Outlined.AutoAwesome else Icons.Outlined.Image, i == versionIdx) { versionIdx = i }
                }
                SectionLabel("Metadata")
                KeyValue("Tipo", "${asset.type} · ${asset.format}")
                KeyValue("Resolución", asset.resolution)
                KeyValue("Proyecto", projects.firstOrNull { it.id == asset.projectId }?.name ?: "Espacio Libre")
                KeyValue("Origen", v.origin.name)
                v.provider?.let { KeyValue("Proveedor", "$it · ${v.model}") }
                v.params.forEach { (k, x) -> KeyValue(k, x) }
                KeyValue("Fecha", v.createdAt)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoidButton(if (asset.favorite) "★" else "☆", { app.store.toggleFavorite(asset.id) })
                    VoidButton("Mover", { moving = true }, Modifier.weight(1f))
                    VoidButton("Exportar", { exporting = true }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (asset.type == AssetType.PHOTO) VoidButton("AI Studio", { go(Routes.aiStudio(asset.id)) }, Modifier.weight(1f), primary = true)
                    else VoidButton("Cinema Engine", { go(Routes.CINEMA) }, Modifier.weight(1f), primary = true)
                }
            }
        }
    }
    if (moving && asset != null) AlertDialog(
        onDismissRequest = { moving = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
        title = { Text("MOVER A", style = MaterialTheme.typography.titleSmall) },
        text = {
            Column {
                SideItem("Espacio Libre", Icons.Outlined.AllInclusive, asset.projectId == null) { app.store.moveAsset(asset.id, null); moving = false }
                projects.forEach { p -> SideItem(p.name, Icons.Outlined.Folder, asset.projectId == p.id) { app.store.moveAsset(asset.id, p.id); moving = false } }
            }
        },
        confirmButton = { VoidButton("Cancelar", { moving = false }) },
    )
    if (exporting) {
        var fmt by remember { mutableIntStateOf(0) }; var q by remember { mutableFloatStateOf(0.9f) }
        AlertDialog(
            onDismissRequest = { exporting = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
            title = { Text("EXPORTAR", style = MaterialTheme.typography.titleSmall) },
            text = { Column { SegmentedTabs(listOf("JPG", "PNG", "HEIF"), fmt, { fmt = it }); LabeledSlider("Calidad", q, { q = it }); MockBadge(text = "EXPORT MOCK") } },
            confirmButton = { VoidButton("Exportar", { exporting = false }, primary = true) },
            dismissButton = { VoidButton("Cancelar", { exporting = false }) },
        )
    }
}
