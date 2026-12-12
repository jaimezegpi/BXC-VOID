package com.bxc.voidline.feature.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.*
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val capIcons = mapOf(
    AiCapability.STYLE to Icons.Outlined.Palette, AiCapability.ENHANCE to Icons.Outlined.AutoFixHigh,
    AiCapability.REMOVE to Icons.Outlined.LayersClear, AiCapability.EXPAND to Icons.Outlined.OpenInFull,
    AiCapability.GENERATE to Icons.Outlined.AutoAwesome, AiCapability.UPSCALE to Icons.Outlined.ZoomIn,
    AiCapability.RELIGHT to Icons.Outlined.LightMode,
)
private val capText = mapOf(
    AiCapability.STYLE to "Aplica un estilo visual a la imagen.",
    AiCapability.ENHANCE to "Mejora la calidad y el detalle de tus imágenes con IA.",
    AiCapability.REMOVE to "Elimina objetos o personas no deseadas.",
    AiCapability.EXPAND to "Expande el encuadre más allá de los bordes.",
    AiCapability.GENERATE to "Genera una imagen nueva desde texto.",
    AiCapability.UPSCALE to "Aumenta la resolución.",
    AiCapability.RELIGHT to "Cambia la iluminación de la escena.",
)

@Composable
fun AiStudioScreen(app: AppState, assetId: String, go: (String) -> Unit, back: () -> Unit) {
    val assets by app.store.assets.collectAsStateWithLifecycle()
    var currentId by remember { mutableStateOf(assetId.ifBlank { assets.firstOrNull { it.type.name == "PHOTO" }?.id.orEmpty() }) }
    val asset = assets.firstOrNull { it.id == currentId }
    var cap by remember { mutableStateOf(AiCapability.ENHANCE) }
    var intensity by remember { mutableFloatStateOf(0.7f) }
    var showAfter by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<AiJobUpdate?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var askConsent by remember { mutableStateOf(false) }
    var pickAsset by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val info = AiProviders.all.first { it.id == app.activeProviderId }
    val adapter = remember(info.id) { MockAiAdapter(info) }
    val supported = cap in info.capabilities

    fun start() {
        val cfg = app.providerConfigs.getValue(info.id).copy(consentGiven = app.cloudConsent || info.kind == ProviderKind.LOCAL)
        job = scope.launch {
            adapter.run(AiJobRequest(info.id, cap, currentId, mapOf("intensidad" to "${(intensity * 100).toInt()}%")), cfg).collect { u ->
                update = u
                if (u.state == AiJobState.DONE) {
                    app.store.addDerivedVersion(currentId, cap.label, info.name, cfg.model, mapOf("intensidad" to "${(intensity * 100).toInt()}%"), app.now())
                    showAfter = true
                }
            }
        }
    }

    ConsoleScreen("AI Studio", info.name, "08", onBack = back, actions = {
        StatusChip(if (info.kind == ProviderKind.LOCAL) "LOCAL" else "CLOUD")
        Spacer(Modifier.width(6.dp)); MockBadge()
        TextButton(onClick = { go(Routes.AI_HUB) }) { Text("AI HUB ›", color = Void.Text, style = MaterialTheme.typography.labelLarge) }
    }) {
        SplitPane(sideWidth = 220.dp, side = {
            capIcons.forEach { (c, icon) ->
                SideItem(c.label, icon, selected = c == cap, trailing = if (c in info.capabilities) null else "—") { cap = c; update = null }
            }
        }) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
                    if (asset == null) StateView(UiState.EMPTY, "Importa o elige una imagen.", actionLabel = "Elegir", onAction = { pickAsset = true })
                    else {
                        AssetImage(asset, Modifier.fillMaxSize())
                        if (showAfter) GenerativeArt(asset.art, Modifier.fillMaxSize(), seed = asset.id.hashCode(), tone = 1.35f)
                        Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusChip(if (showAfter) "DESPUÉS" else "ANTES")
                            if (asset.derivedCount > 0) StatusChip("${asset.versions.size} versiones")
                        }
                        Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                            VoidButton(if (showAfter) "Ver antes" else "Ver después", { showAfter = !showAfter }, enabled = asset.derivedCount > 0)
                            Spacer(Modifier.width(6.dp))
                            VoidButton("Cambiar imagen", { pickAsset = true })
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().border(1.dp, Void.Line).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(capText[cap].orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                    if (!supported) Text("${info.name} no soporta ${cap.label}. Elige otro proveedor en AI HUB.", style = MaterialTheme.typography.bodySmall, color = Void.Warn)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { LabeledSlider("Intensidad", intensity, { intensity = it }) }
                        Spacer(Modifier.width(16.dp))
                        val running = update?.state in setOf(AiJobState.QUEUED, AiJobState.UPLOADING, AiJobState.PROCESSING)
                        if (running) VoidButton("Cancelar", { job?.cancel(); update = AiJobUpdate(AiJobState.CANCELLED, 0f, "Cancelado") })
                        else VoidButton("Aplicar", {
                            if (info.kind == ProviderKind.CLOUD && !app.cloudConsent) askConsent = true else start()
                        }, primary = true, enabled = supported && asset != null)
                    }
                    update?.let { u ->
                        ProgressLine(u.progress)
                        Text("${u.state} · ${u.message}", style = MaterialTheme.typography.labelSmall, color = if (u.state == AiJobState.FAILED) Void.Error else Void.TextDim, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }

    if (askConsent) VoidConfirm(
        "Enviar a ${info.name}",
        "La imagen se enviará a un servicio externo. ${info.costNote} El original no se modifica; el resultado se guarda como nueva versión.",
        "Autorizar y aplicar",
        onConfirm = { app.cloudConsent = true; askConsent = false; start() },
        onDismiss = { askConsent = false },
    )
    if (pickAsset) AlertDialog(
        onDismissRequest = { pickAsset = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
        title = { Text("ELEGIR IMAGEN", style = MaterialTheme.typography.titleSmall) },
        text = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                assets.filter { it.type.name == "PHOTO" }.forEach { a ->
                    Box(Modifier.size(120.dp, 90.dp).border(1.dp, if (a.id == currentId) Void.Text else Void.Line).clickable { currentId = a.id; showAfter = false; update = null; pickAsset = false }) {
                        AssetImage(a, Modifier.fillMaxSize())
                    }
                }
            }
        },
        confirmButton = { VoidButton("Cerrar", { pickAsset = false }) },
    )
}
