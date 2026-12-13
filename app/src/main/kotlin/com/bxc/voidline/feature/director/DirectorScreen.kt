package com.bxc.voidline.feature.director

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.ArtKind
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes

@Composable
fun DirectorScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val pluginContent by app.store.pluginContent.collectAsStateWithLifecycle()
    val presets = MockData.directorPresets + pluginContent.directorPresets
    var sel by remember { mutableStateOf(MockData.directorPresets.first()) }
    var confirm by remember { mutableStateOf(false) }
    ConsoleScreen("Director", "Guía creativa", "09", onBack = back) {
        SplitPane(side = {
            presets.forEach { p -> SideItem(p.name, Icons.Outlined.Movie, selected = p == sel, trailing = if (p.id.contains('/')) "PLUGIN" else null) { sel = p } }
        }) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                    GenerativeArt(when (sel.sceneType) { "Arquitectura" -> ArtKind.CITY; "Retrato" -> ArtKind.PORTRAIT; "Urbano nocturno" -> ArtKind.NIGHT; else -> ArtKind.MOUNTAIN }, Modifier.fillMaxSize())
                    ViewfinderOverlay(Modifier.fillMaxSize(), grid = true)
                }
                Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(sel.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Escena", sel.sceneType)
                    KeyValue("Mood", sel.mood)
                    KeyValue("Encuadre", sel.framing)
                    KeyValue("Luz", sel.light)
                    KeyValue("FPS", sel.fps.toString())
                    KeyValue("Exposición", sel.exposure)
                    KeyValue("Balance", sel.whiteBalance)
                    KeyValue("Movimiento", sel.movement)
                    Spacer(Modifier.height(8.dp))
                    Text("Inspirado en características generales de género. No imita a ningún autor.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                    Spacer(Modifier.height(12.dp))
                    VoidButton("Aplicar a la cámara", { confirm = true }, Modifier.fillMaxWidth(), primary = true)
                }
            }
        }
    }
    if (confirm) VoidConfirm(
        "Aplicar sugerencia", "Se activará la guía de tercios y se proponen ${sel.exposure}, WB ${sel.whiteBalance} y ${sel.fps} FPS. Puedes cambiarlo en cualquier momento.", "Aplicar",
        onConfirm = { app.showGrid = true; confirm = false; go(Routes.camera()) }, onDismiss = { confirm = false },
    )
}
