package com.bxc.voidline.feature.cinema

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.*
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.feature.MediaIO
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val DOMO_MODELS = listOf("illustration-v20", "illustration-v19", "illustration-v9.1", "illustration-v8.1", "anime-v10", "anime-v9.1", "anime-v5.5", "anime-v1.2")
private const val MAX_UPLOAD_BYTES = 40L * 1024 * 1024

@Composable
fun CinemaScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val videos = assets.filter { it.type == AssetType.VIDEO }
    var sourceId by remember { mutableStateOf<String?>(null) }
    val source = videos.firstOrNull { it.id == sourceId }
    var profile by remember { mutableStateOf(MockData.cinemaProfiles.first()) }
    var strength by remember { mutableFloatStateOf(0.7f) }
    var extra by remember { mutableStateOf("") }
    var keepAudio by remember { mutableStateOf(true) }
    var state by remember { mutableStateOf(CinemaJobState.IMPORT_EMPTY) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var compareAfter by remember { mutableStateOf(true) }
    var confirmRender by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var previewUri by remember { mutableStateOf<String?>(null) }
    var resultUri by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var frameMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val info = AiProviders.domo
    val adapter = remember { AiProviders.adapterFor(info) }
    val cfg = app.providerConfigs.getValue(info.id)
    val durationS = remember(source?.uri) { source?.uri?.let { MediaIO.videoDurationMs(context, it) }?.let { (it / 1000).toInt().coerceAtLeast(1) } }
    val real = source != null && !source.isMock && source.uri != null
    val durationMs = remember(source?.uri) { source?.uri?.let { MediaIO.videoDurationMs(context, it) } }
    LaunchedEffect(app.frameJob?.resultUri) {
        val fj = app.frameJob
        if (fj?.resultUri != null && fj.spec.assetId == sourceId) { resultUri = fj.resultUri; state = CinemaJobState.DONE; compareAfter = true }
    }
    val prompt = "${profile.name}: ${profile.description} Intensidad ${AiPrompts.strength(strength)}." + if (extra.isNotBlank()) " ${extra.trim()}" else ""

    fun simulate(target: CinemaJobState, then: CinemaJobState) {
        job = scope.launch {
            state = target; progress = 0f; statusText = "Simulación"
            while (progress < 1f) { delay(if (target == CinemaJobState.RENDERING) 150 else 80); progress = (progress + 0.05f).coerceAtMost(1f) }
            state = then
            if (then == CinemaJobState.DONE) source?.let { app.store.addDerivedVersion(it.id, "Cinema · ${profile.name}", info.name, cfg.model, mapOf("simulado" to "sí"), app.now()) }
        }
    }

    fun runReal(full: Boolean) {
        val src = source ?: return
        val uri = src.uri ?: return
        job = scope.launch {
            state = if (full) CinemaJobState.RENDERING else CinemaJobState.PREVIEW_PROCESSING
            progress = 0f; statusText = "Leyendo clip…"
            val bytes = withContext(Dispatchers.IO) { MediaIO.readBytes(context, uri, MAX_UPLOAD_BYTES) }
            if (bytes == null) { state = CinemaJobState.FAILED; statusText = "Clip ilegible o mayor a 40 MB. Graba uno más corto."; return@launch }
            val seconds = if (full) (durationS ?: 10).coerceIn(1, 10) else 3
            val secret = app.secrets?.get(info.id)
            val params = mapOf("seconds" to seconds.toString(), "intensidad" to "${(strength * 100).toInt()}%", "perfil" to profile.name, "audio" to if (keepAudio) "original (no procesado por DomoAI)" else "sin audio")
            val c = cfg.copy(consentGiven = app.cloudConsent)
            adapter.run(AiJobRequest(info.id, AiCapability.VIDEO_TO_VIDEO, src.id, params, prompt = prompt, input = bytes, intensity = strength), c, secret).collect { u ->
                progress = u.progress; statusText = u.message
                when (u.state) {
                    AiJobState.FAILED -> state = CinemaJobState.FAILED
                    AiJobState.DONE -> {
                        val out = u.output ?: return@collect
                        if (!full) {
                            val f = File(context.cacheDir, "cinema_preview.mp4")
                            withContext(Dispatchers.IO) { f.writeBytes(out) }
                            previewUri = Uri.fromFile(f).toString(); compareAfter = true
                            state = CinemaJobState.PREVIEW_READY
                        } else {
                            val saved = withContext(Dispatchers.IO) { MediaIO.saveVideo(context, out, "BXC_CINEMA") }
                            if (saved == null) { state = CinemaJobState.FAILED; statusText = "No se pudo guardar el video"; return@collect }
                            app.store.addDerivedVersion(src.id, "Cinema · ${profile.name}", info.name, c.model, params, app.now(), saved)
                            resultUri = saved; compareAfter = true
                            state = CinemaJobState.DONE
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun startPreview() {
        if (!real || adapter.isMock) simulate(CinemaJobState.PREVIEW_PROCESSING, CinemaJobState.PREVIEW_READY) else runReal(false)
    }

    val canRun = state in setOf(CinemaJobState.VIDEO_SELECTED, CinemaJobState.CANCELLED, CinemaJobState.FAILED, CinemaJobState.PREVIEW_READY, CinemaJobState.DONE)
    val needsKey = real && cfg.apiKeyRef == null
    val needsConsent = real && !app.cloudConsent

    ConsoleScreen("Cinema Engine", "Video a video", "15", onBack = back, actions = {
        StatusChip(if (frameMode) "FRAME A FRAME" else "CLOUD · ${info.name}"); Spacer(Modifier.width(6.dp))
        if (real) StatusChip("REAL", Tone.OK) else MockBadge(text = "SIMULADO")
        Spacer(Modifier.width(6.dp)); StatusChip(state.name.replace('_', ' '), when (state) { CinemaJobState.DONE -> Tone.OK; CinemaJobState.FAILED -> Tone.ERROR; else -> Tone.NEUTRAL })
    }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Void.Line).background(Void.Black)) {
                    val s = source
                    val showUri = when {
                        !compareAfter -> s?.uri
                        state == CinemaJobState.DONE && resultUri != null -> resultUri
                        state == CinemaJobState.PREVIEW_READY && previewUri != null -> previewUri
                        else -> s?.uri
                    }
                    val showingResult = showUri != null && showUri != s?.uri
                    if (s == null) {
                        StateView(UiState.EMPTY, if (videos.isEmpty()) "No hay videos. Graba uno con la cámara en modo VIDEO." else "Elige un video fuente a la derecha.")
                    } else if (showUri != null) {
                        key(showUri) { VideoPlayer(showUri, Modifier.fillMaxSize()) }
                    } else {
                        AssetImage(s, Modifier.fillMaxSize())
                        if (compareAfter && state in setOf(CinemaJobState.PREVIEW_READY, CinemaJobState.DONE)) GenerativeArt(s.art, Modifier.fillMaxSize(), seed = s.id.hashCode(), tone = 1.3f)
                    }
                    if (s != null) Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusChip(if (showingResult || (!real && compareAfter && state in setOf(CinemaJobState.PREVIEW_READY, CinemaJobState.DONE))) (if (state == CinemaJobState.DONE) "RESULTADO" else "PREVIEW") + " · ${profile.name}" else "ORIGINAL")
                        durationS?.let { StatusChip("$it s") }
                    }
                    if (state == CinemaJobState.PREVIEW_PROCESSING || state == CinemaJobState.RENDERING) {
                        Column(Modifier.align(Alignment.Center).width(340.dp).background(Void.Bg.copy(alpha = 0.92f)).border(1.dp, Void.Line).padding(16.dp)) {
                            Text(if (state == CinemaJobState.RENDERING) "RENDER COMPLETO" else "GENERANDO PREVIEW (3 s)", style = MaterialTheme.typography.labelMedium, color = Void.Text)
                            Spacer(Modifier.height(8.dp)); ProgressLine(progress)
                            Text("${(progress * 100).toInt()}% · $statusText", style = MaterialTheme.typography.labelSmall, color = Void.TextDim, modifier = Modifier.padding(top = 6.dp))
                            Spacer(Modifier.height(8.dp)); VoidButton("Cancelar", { confirmCancel = true })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MockData.cinemaProfiles.forEach { p ->
                        Column(Modifier.width(110.dp).border(1.dp, if (p == profile) Void.Text else Void.Line).clickable { profile = p }) {
                            GenerativeArt(p.art, Modifier.fillMaxWidth().height(56.dp), seed = p.id.hashCode())
                            Text(p.name, Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall, color = if (p == profile) Void.Text else Void.TextDim, maxLines = 1)
                        }
                    }
                }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(330.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SegmentedTabs(listOf("DomoAI · hasta 10 s", "Frame a frame"), if (frameMode) 1 else 0, { frameMode = it == 1 })
                SectionLabel("1 · Video fuente")
                if (videos.isEmpty()) VoidButton("Grabar video", { go(Routes.camera()) }, Modifier.fillMaxWidth())
                videos.forEach { v ->
                    SideItem(v.title, selected = v.id == sourceId, trailing = if (v.isMock) "MOCK" else "REAL") {
                        sourceId = v.id; state = CinemaJobState.VIDEO_SELECTED; previewUri = null; resultUri = null
                    }
                }
                if (frameMode) FramePanel(app, source, durationMs, go) else {
                SectionLabel("2 · Perfil · ${profile.category.label}")
                Text(profile.description, style = MaterialTheme.typography.bodySmall, color = Void.Text)
                SectionLabel("3 · Motor DomoAI")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DOMO_MODELS.forEach { m ->
                        Text(m, Modifier.border(1.dp, if (m == cfg.model) Void.Text else Void.Line).clickable { app.providerConfigs[info.id] = cfg.copy(model = m) }.padding(horizontal = 8.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall, color = if (m == cfg.model) Void.Text else Void.TextDim)
                    }
                }
                Text("DomoAI transforma con estilos anime e ilustración. El perfil de cine se envía como indicación de estilo; no garantiza un resultado fotorrealista.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                SectionLabel("4 · Tratamiento")
                LabeledSlider("Intensidad", strength, { strength = it })
                VoidTextField(extra, { extra = it }, "Indicaciones extra (opcional)")
                LabeledSwitch("Conservar audio original", keepAudio, { keepAudio = it }, "El audio no se envía a procesar.")
                Text("Límites: preview 3 s, render hasta 10 s, clip ≤ 40 MB. ${info.costNote}", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                if (needsKey) StatusChip("Falta API key de DomoAI en AI HUB", Tone.WARN)
                if (state == CinemaJobState.FAILED && statusText.isNotBlank()) Text(statusText, style = MaterialTheme.typography.bodySmall, color = Void.Error)
                Spacer(Modifier.height(6.dp))
                if (needsKey) VoidButton("Abrir AI HUB", { go(Routes.AI_HUB) }, Modifier.fillMaxWidth())
                when (state) {
                    CinemaJobState.VIDEO_SELECTED, CinemaJobState.CANCELLED, CinemaJobState.FAILED ->
                        VoidButton("Generar preview", { startPreview() }, Modifier.fillMaxWidth(), primary = true, enabled = canRun && !needsKey && !needsConsent)
                    CinemaJobState.PREVIEW_READY -> {
                        VoidButton(if (compareAfter) "Ver original" else "Ver preview", { compareAfter = !compareAfter }, Modifier.fillMaxWidth())
                        VoidButton("Aprobar y renderizar", { confirmRender = true }, Modifier.fillMaxWidth(), primary = true)
                    }
                    CinemaJobState.DONE -> {
                        StatusChip("Nueva versión guardada · fuente intacta", Tone.OK)
                        VoidButton(if (compareAfter) "Ver original" else "Ver resultado", { compareAfter = !compareAfter }, Modifier.fillMaxWidth())
                        VoidButton("Nuevo render", { state = CinemaJobState.VIDEO_SELECTED; previewUri = null; resultUri = null }, Modifier.fillMaxWidth())
                    }
                    else -> {}
                }
                if (needsConsent) LabeledSwitch("Autorizo subir este video a DomoAI", app.cloudConsent, { app.cloudConsent = it }, "Puede tener coste en créditos.")
                }
            }
        }
    }

    if (confirmRender) VoidConfirm(
        "Render completo",
        if (real) "Se subirán ${(durationS ?: 10).coerceIn(1, 10)} s del clip a DomoAI con ${cfg.model}. Consume créditos de tu cuenta. El video fuente no se modifica."
        else "Video de muestra: el render es simulado.",
        "Renderizar",
        onConfirm = { confirmRender = false; if (real && !adapter.isMock) runReal(true) else simulate(CinemaJobState.RENDERING, CinemaJobState.DONE) },
        onDismiss = { confirmRender = false },
    )
    if (confirmCancel) VoidConfirm(
        "Cancelar proceso", "Se deja de esperar el resultado. Si la tarea ya llegó a DomoAI, los créditos usados no se recuperan.", "Detener",
        onConfirm = { confirmCancel = false; job?.cancel(); state = CinemaJobState.CANCELLED }, onDismiss = { confirmCancel = false },
    )
}

/** Plays a video (content:// or file://) in a looping native VideoView. */
@Composable
private fun VideoPlayer(uri: String, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoURI(Uri.parse(uri))
                setOnPreparedListener { mp -> mp.isLooping = true; start() }
            }
        },
        modifier = modifier,
        onRelease = { it.stopPlayback() },
    )
}
