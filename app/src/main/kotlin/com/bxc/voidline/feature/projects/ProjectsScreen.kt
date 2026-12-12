package com.bxc.voidline.feature.projects

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.WorkContext
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetThumb
import com.bxc.voidline.nav.Routes

@Composable
fun ProjectsScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val ctx by app.store.context.collectAsStateWithLifecycle()
    var selectedId by remember { mutableStateOf<String?>((ctx as? WorkContext.InProject)?.project?.id ?: projects.firstOrNull()?.id) }
    var creating by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val selected = projects.firstOrNull { it.id == selectedId }

    ConsoleScreen("Proyectos", screenId = "02", onBack = back, actions = {
        IconButton(onClick = { searching = !searching }) { Icon(Icons.Outlined.Search, "Buscar", tint = Void.Text) }
    }) {
        SplitPane(side = {
            SideItem("Espacio Libre", Icons.Outlined.AllInclusive, selected = selectedId == null, trailing = assets.count { it.projectId == null }.toString()) { selectedId = null }
            projects.forEach { p ->
                SideItem(p.name, Icons.Outlined.Folder, selected = p.id == selectedId, trailing = assets.count { it.projectId == p.id }.toString()) { selectedId = p.id }
            }
            Spacer(Modifier.height(8.dp))
            SideItem("+ Nuevo Proyecto", onClick = { creating = true })
        }) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                if (searching) { VoidTextField(query, { query = it }, "Buscar en proyecto"); Spacer(Modifier.height(8.dp)) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selected?.name ?: "Espacio Libre", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                        Text(
                            selected?.let { listOf(it.purpose, it.aesthetic, it.genre).filter(String::isNotBlank).joinToString(" · ") } ?: "Sin proyecto. Todo lo que capturas sin contexto.",
                            style = MaterialTheme.typography.bodySmall, color = Void.TextDim,
                        )
                    }
                    val isActive = when (val c = ctx) { is WorkContext.InProject -> c.project.id == selectedId; WorkContext.FreeSpace -> selectedId == null }
                    if (isActive) StatusChip("Contexto activo", Tone.OK)
                    else VoidButton("Activar", {
                        app.store.setContext(selected?.let { WorkContext.InProject(it) } ?: WorkContext.FreeSpace)
                    })
                    Spacer(Modifier.width(8.dp))
                    VoidButton("Cámara", { go(Routes.camera()) }, primary = true)
                }
                Spacer(Modifier.height(12.dp))
                val list = assets.filter { it.projectId == selectedId && it.title.contains(query, ignoreCase = true) }
                if (list.isEmpty()) {
                    StateView(UiState.EMPTY, "Sin contenido. Captura o mueve assets aquí.", actionLabel = "Abrir cámara", onAction = { go(Routes.camera()) })
                } else {
                    LazyVerticalGrid(GridCells.Adaptive(180.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list, key = { it.id }) { a -> AssetThumb(a, showTitle = true) { go(Routes.asset(a.id)) } }
                    }
                }
            }
        }
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
            title = { Text("NUEVO PROYECTO", style = MaterialTheme.typography.titleSmall) },
            text = { Column { VoidTextField(name, { name = it }, "Nombre"); Text("Propósito, estética y defaults se pueden editar después. Opcional.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, modifier = Modifier.padding(top = 8.dp)) } },
            confirmButton = { VoidButton("Crear", { val p = app.store.createProject(name); selectedId = p.id; creating = false }, primary = true, enabled = name.isNotBlank()) },
            dismissButton = { VoidButton("Cancelar", { creating = false }) },
        )
    }
}
