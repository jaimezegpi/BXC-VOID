package com.bxc.voidline.feature.capture

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.AssetType
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.nav.Routes

@Composable
fun CaptureResultScreen(app: AppState, id: String, go: (String) -> Unit, back: () -> Unit) {
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val asset = assets.firstOrNull { it.id == id }
    val context = LocalContext.current
    ConsoleScreen("Resultado", screenId = "14", onBack = back) {
        if (asset == null) { StateView(UiState.ERROR, "No se encontró la captura.", actionLabel = "Volver", onAction = back); return@ConsoleScreen }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                AssetImage(asset, Modifier.fillMaxSize())
                if (asset.isMock) MockBadge(Modifier.align(Alignment.TopStart).padding(8.dp), if (asset.type == AssetType.VIDEO) "VIDEO SIMULADO" else "CAPTURA SIMULADA")
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = Void.Ok, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (asset.type == AssetType.PHOTO) "Foto guardada" else "Video guardado", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                }
                Spacer(Modifier.height(16.dp))
                KeyValue("Resolución", asset.resolution)
                KeyValue("Formato", asset.format)
                KeyValue("Ubicación", asset.location)
                KeyValue("Proyecto", projects.firstOrNull { it.id == asset.projectId }?.name ?: "Espacio Libre")
                KeyValue("Fecha", asset.createdAt)
                KeyValue("Versiones", "${asset.versions.size} (original intacto)")
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (asset.uri != null) VoidButton(if (asset.type == AssetType.VIDEO) "Reproducir" else "Abrir", { asset.uri?.let { u -> com.bxc.voidline.feature.MediaIO.open(context, u, asset.type == AssetType.VIDEO) } }, Modifier.weight(1f))
                    else VoidButton("Ver", { go(Routes.asset(asset.id)) }, Modifier.weight(1f))
                    VoidButton("Compartir", {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            if (asset.uri != null) { type = if (asset.type == AssetType.VIDEO) "video/mp4" else "image/jpeg"; putExtra(Intent.EXTRA_STREAM, Uri.parse(asset.uri)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            else { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "BXC · ${asset.title} (muestra del prototipo)") }
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, "Compartir")) }
                    }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoidButton(if (asset.type == AssetType.VIDEO) "Cinema" else "Editar AI", { go(if (asset.type == AssetType.VIDEO) Routes.CINEMA else Routes.aiStudio(asset.id)) }, Modifier.weight(1f))
                    VoidButton("Cerrar", back, Modifier.weight(1f), primary = true)
                }
            }
        }
    }
}
