package com.bxc.voidline.feature.ai

import com.bxc.voidline.data.ai.PromptLibrary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.*
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.feature.MediaIO
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var prompt by remember { mutableStateOf(PromptLibrary.default(AiCapability.ENHANCE, 0.7f)) }
    /** True once the user typed or picked a prompt: intensity changes then stop rewriting it. */
    var promptEdited by remember { mutableStateOf(false) }
    var showPool by remember { mutableStateOf(false) }
    var saveAs by remember { mutableStateOf(false) }
    LaunchedEffect(cap, intensity) { if (!promptEdited) prompt = PromptLibrary.default(cap, intensity) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val info = AiProviders.all.first { it.id == app.activeProviderId }
    val adapter = remember(info.id) { AiProviders.adapterFor(info) }
    val supported = cap in info.capabilities
    val generate = cap == AiCapability.GENERATE
    val promptReady = prompt.isNotBlank() && !prompt.contains(PromptLibrary.PLACEHOLDER)
    val realSourceMissing = !adapter.isMock && !generate && asset?.uri == null

    fun start() {
        val cfg = app.providerConfigs.getValue(info.id).copy(consentGiven = app.cloudConsent || info.kind == ProviderKind.LOCAL)
        val params = buildMap {
            put("intensidad", "${(intensity * 100).toInt()}%")
            put("prompt", prompt.trim())
        }
        job = scope.launch {
            val secret = if (info.requiresKey) app.secrets?.get(info.id) else null
            val input = if (!adapter.isMock && !generate) asset?.uri?.let { u -> withContext(Dispatchers.IO) { MediaIO.readForUpload(context, u) } } else null
            if (!adapter.isMock && !generate && input == null) { update = AiJobUpdate(AiJobState.FAILED, 0f, "No se pudo leer la imagen original"); return@launch }
            val req = AiJobRequest(info.id, cap, currentId, params, prompt = prompt, input = input, intensity = intensity, rawPrompt = true)
            adapter.run(req, cfg, secret).collect { u ->
                if (u.state != AiJobState.DONE) { update = u; return@collect }
                val out = u.output
                if (out == null) {
                    // Mock adapters: metadata-only version.
                    app.store.addDerivedVersion(currentId, cap.label, info.name, cfg.model, params, app.now())
                    update = u; showAfter = true; return@collect
                }
                val uri = withContext(Dispatchers.IO) { MediaIO.saveImage(context, out, "BXC_AI", u.outputMime ?: "image/jpeg") }
                if (uri == null) { update = AiJobUpdate(AiJobState.FAILED, 0f, "No se pudo guardar el resultado"); return@collect }
                if (generate) {
                    val a = app.store.addGenerated(uri, prompt.trim(), info.name, cfg.model, app.now())
                    currentId = a.id; showAfter = false
                } else {
                    app.store.addDerivedVersion(currentId, cap.label, info.name, cfg.model, params, app.now(), uri)
                    showAfter = true
                }
                update = u
            }
        }
    }

    ConsoleScreen("AI Studio", info.name, "08", onBack = back, actions = {
        StatusChip(if (info.kind == ProviderKind.LOCAL) "LOCAL" else "CLOUD")
        Spacer(Modifier.width(6.dp))
        if (adapter.isMock) MockBadge() else StatusChip("REAL", Tone.OK)
        TextButton(onClick = { go(Routes.AI_HUB) }) { Text("AI HUB ›", color = Void.Text, style = MaterialTheme.typography.labelLarge) }
    }) {
        SplitPane(sideWidth = 220.dp, side = {
            capIcons.forEach { (c, icon) ->
                SideItem(c.label, icon, selected = c == cap, trailing = if (c in info.capabilities) null else "N/D") { cap = c; update = null; promptEdited = false }
            }
        }) {
            // Natural sizes and one scroll: the preview never gets squeezed on short screens.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().height(240.dp).padding(12.dp)) {
                    if (asset == null) StateView(UiState.EMPTY, "Importa o elige una imagen.", actionLabel = "Elegir", onAction = { pickAsset = true })
                    else {
                        val last = asset.versions.last()
                        if (showAfter && last.uri != null) AssetImage(asset, Modifier.fillMaxSize(), uriOverride = last.uri)
                        else if (showAfter) GenerativeArt(asset.art, Modifier.fillMaxSize(), seed = asset.id.hashCode(), tone = 1.35f)
                        else AssetImage(asset, Modifier.fillMaxSize(), uriOverride = asset.original.uri)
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
                    if (supported && realSourceMissing) Text("Esta es una imagen de muestra (MOCK). Elige una foto real capturada con la cámara para enviarla a ${info.name}.", style = MaterialTheme.typography.bodySmall, color = Void.Warn)
                    if (supported) {
                        OutlinedTextField(
                            prompt, { prompt = it; promptEdited = true }, Modifier.fillMaxWidth().padding(top = 4.dp), minLines = 2, maxLines = 4,
                            label = { Text(if (generate) "Prompt · describe la imagen" else "Prompt que se enviará (editable)", style = MaterialTheme.typography.labelMedium) },
                            placeholder = { Text(if (generate) "Ej.: paisaje de montaña al amanecer, niebla, plano general" else "", color = Void.TextMuted) },
                            textStyle = MaterialTheme.typography.bodySmall, shape = RectangleShapeCompat,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Void.Text, unfocusedBorderColor = Void.Line, focusedLabelColor = Void.Text, unfocusedLabelColor = Void.TextDim, cursorColor = Void.Text, focusedTextColor = Void.Text, unfocusedTextColor = Void.Text),
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            VoidButton("Prompts…", { showPool = true })
                            VoidButton("Guardar como mío", { saveAs = true }, enabled = promptReady)
                            VoidButton("Restablecer", { promptEdited = false; prompt = PromptLibrary.default(cap, intensity) }, enabled = promptEdited)
                            if (prompt.contains(PromptLibrary.PLACEHOLDER)) Text("Reemplaza ${PromptLibrary.PLACEHOLDER} por lo que quieres.", style = MaterialTheme.typography.labelSmall, color = Void.Warn)
                            else if (promptEdited) Text("Intensidad no cambia un prompt editado.", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { LabeledSlider("Intensidad", intensity, { intensity = it }) }
                        Spacer(Modifier.width(16.dp))
                        val running = update?.state in setOf(AiJobState.QUEUED, AiJobState.UPLOADING, AiJobState.PROCESSING)
                        if (running) VoidButton("Cancelar", { job?.cancel(); update = AiJobUpdate(AiJobState.CANCELLED, 0f, "Cancelado") })
                        else VoidButton("Aplicar", {
                            if (info.kind == ProviderKind.CLOUD && !app.cloudConsent) askConsent = true else start()
                        }, primary = true, enabled = supported && (generate || asset != null) && !realSourceMissing && promptReady)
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
        (if (generate) "El texto se enviará a un servicio externo. " else "La imagen se enviará a un servicio externo. ") + "${info.costNote} El original no se modifica; el resultado se guarda como nueva versión.",
        "Autorizar y aplicar",
        onConfirm = { app.cloudConsent = true; askConsent = false; start() },
        onDismiss = { askConsent = false },
    )
    if (showPool) {
        val pool = PromptLibrary.forCapability(cap, app.customPrompts)
        AlertDialog(
            onDismissRequest = { showPool = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
            title = { Text("PROMPTS · ${cap.label.uppercase()}", style = MaterialTheme.typography.titleSmall) },
            text = {
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    if (pool.isEmpty()) Text("Sin prompts para esta función.", color = Void.TextDim)
                    pool.forEach { pp ->
                        Row(Modifier.fillMaxWidth().clickable { prompt = pp.text; promptEdited = true; showPool = false }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pp.title, style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                                Text(pp.text, style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, maxLines = 2)
                            }
                            if (pp.custom) {
                                StatusChip("MÍO")
                                IconButton(onClick = { app.customPrompts.removeAll { it.id == pp.id } }) { Icon(Icons.Outlined.Delete, "Borrar prompt", tint = Void.TextDim) }
                            }
                        }
                        HorizontalDivider(color = Void.Line)
                    }
                }
            },
            confirmButton = { VoidButton("Cerrar", { showPool = false }) },
        )
    }
    if (saveAs) {
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveAs = false }, containerColor = Void.Panel, shape = RectangleShapeCompat,
            title = { Text("GUARDAR PROMPT", style = MaterialTheme.typography.titleSmall) },
            text = { Column { VoidTextField(title, { title = it }, "Nombre"); Text(prompt, style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, maxLines = 4) } },
            confirmButton = { VoidButton("Guardar", { app.customPrompts.add(0, PromptLibrary.newCustom(cap, title, prompt)); saveAs = false }, primary = true) },
            dismissButton = { VoidButton("Cancelar", { saveAs = false }) },
        )
    }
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
