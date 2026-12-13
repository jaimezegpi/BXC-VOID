package com.bxc.voidline.feature.cinema

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.AiCapability
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.ai.PromptLibrary
import com.bxc.voidline.data.model.Asset
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.data.video.FramePlan
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (id, label) ->
            Text(label, Modifier.border(1.dp, if (id == selected) Void.Text else Void.Line).clickable { onPick(id) }.padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium, color = if (id == selected) Void.Text else Void.TextDim)
        }
    }
}

/** Cinema Engine · frame by frame: any image effect on every frame, no clip length limit. */
@Composable
fun FramePanel(app: AppState, source: Asset?, durationMs: Long?, go: (String) -> Unit) {
    val context = LocalContext.current
    val pending = remember(app.frameJob?.phase) { FrameEngine.pending(context) }
    val job = app.frameJob
    val running = job != null && job.phase in setOf(FramePhase.EXTRACT, FramePhase.AI, FramePhase.COMPOSE, FramePhase.ENCODE)
    var fps by remember { mutableIntStateOf(8) }
    var lensId by remember { mutableStateOf("") }
    val aiProviders = AiProviders.all.filter { p -> !AiProviders.adapterFor(p).isMock && AiCapability.STYLE in p.capabilities }
    var aiId by remember { mutableStateOf("") }
    var cap by remember { mutableStateOf(AiCapability.STYLE) }
    var prompt by remember { mutableStateOf(PromptLibrary.builtIn.first { it.capability == AiCapability.STYLE }.text) }
    var keyEvery by remember { mutableIntStateOf(2) }
    var blend by remember { mutableFloatStateOf(0.3f) }
    var cost by remember { mutableStateOf("0.04") }
    var keepAudio by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf(false) }

    val real = source != null && !source.isMock && source.uri != null && durationMs != null
    val plan = FramePlan(durationMs ?: 0, fps, if (aiId.isEmpty()) 1 else keyEvery, aiId.isNotEmpty(), blend)
    val provider0 = aiProviders.firstOrNull { it.id == aiId }
    val est = plan.estimate(if (provider0?.kind == com.bxc.voidline.data.ai.ProviderKind.LOCAL) 0.0 else cost.replace(',', '.').toDoubleOrNull() ?: 0.0, secondsPerAiCall = if (provider0?.kind == com.bxc.voidline.data.ai.ProviderKind.LOCAL) 8.0 else 25.0)
    val provider = aiProviders.firstOrNull { it.id == aiId }
    val needsKey = provider != null && provider.requiresKey && app.providerConfigs.getValue(provider.id).apiKeyRef == null
    val needsConsent = provider != null && provider.kind == com.bxc.voidline.data.ai.ProviderKind.CLOUD && !app.cloudConsent
    val tooLong = plan.frameCount > FramePlan.MAX_FRAMES
    val canStart = real && !running && (lensId.isNotEmpty() || aiId.isNotEmpty()) && !needsKey && !needsConsent && !tooLong &&
        (provider == null || (prompt.isNotBlank() && !prompt.contains(PromptLibrary.PLACEHOLDER)))

    fun spec() = FrameJobSpec(
        "f-" + System.currentTimeMillis(), source!!.id, source.uri!!, durationMs!!, fps, if (aiId.isEmpty()) 1 else keyEvery, blend,
        lensId.ifEmpty { null }, aiId.ifEmpty { null }, cap, prompt.trim(), keepAudio,
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (job != null && job.phase != FramePhase.DONE || pending != null && !running) {
            SectionLabel("Proceso")
            if (job != null) {
                Text("${job.phase.label} · ${job.done}/${job.total}", style = MaterialTheme.typography.bodySmall, color = Void.Text)
                ProgressLine(job.progress)
                Text(job.message, style = MaterialTheme.typography.labelSmall, color = if (job.phase == FramePhase.FAILED) Void.Error else Void.TextDim)
            }
            if (running) VoidButton("Pausar", { FrameEngine.stop(app) }, Modifier.fillMaxWidth())
            else if (pending != null) {
                Text("Hay un proceso sin terminar (${pending.plan.frameCount} frames a ${pending.fps} fps). Lo ya procesado se reutiliza.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoidButton("Reanudar", { FrameEngine.start(context, app, pending) }, Modifier.weight(1f), primary = true)
                    VoidButton("Descartar", { FrameEngine.discard(context, pending.id); app.frameJob = null }, Modifier.weight(1f))
                }
            }
            Text("Corre en segundo plano: puedes salir de esta pantalla. Si cierras la app, al volver puedes reanudar.", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
        }
        if (job?.phase == FramePhase.DONE) StatusChip("Video frame a frame guardado · fuente intacta", Tone.OK)

        SectionLabel("2 · Muestreo")
        Chips(FramePlan.FPS_OPTIONS.map { it.toString() to "$it fps" }, fps.toString()) { fps = it.toInt() }
        Text("Más fps = más fluido, más frames y más llamadas.", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)

        SectionLabel("3 · Lente local (en el equipo, gratis)")
        Chips(listOf("" to "Ninguno") + MockData.compositeLenses.map { it.id to it.name }, lensId) { lensId = it }

        SectionLabel("4 · IA de imagen")
        Chips(listOf("" to "Ninguna") + aiProviders.map { it.id to it.name }, aiId) { aiId = it }
        if (aiProviders.isEmpty()) Text("No hay proveedores de imagen con edición. Configura OpenAI o Pinokio en AI HUB.", style = MaterialTheme.typography.labelSmall, color = Void.Warn)
        if (provider != null) {
            Chips(listOf(AiCapability.STYLE, AiCapability.RELIGHT, AiCapability.ENHANCE).filter { it in provider.capabilities }.map { it.name to it.label }, cap.name) {
                cap = AiCapability.valueOf(it); prompt = PromptLibrary.builtIn.first { p -> p.capability == cap }.text
            }
            OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                label = { Text("Prompt fijo para todos los frames", style = MaterialTheme.typography.labelMedium) }, textStyle = MaterialTheme.typography.bodySmall, shape = RectangleShapeCompat,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Void.Text, unfocusedBorderColor = Void.Line, focusedTextColor = Void.Text, unfocusedTextColor = Void.Text, focusedLabelColor = Void.Text, unfocusedLabelColor = Void.TextDim, cursorColor = Void.Text))
            Chips(PromptLibrary.forCapability(cap, app.customPrompts).map { it.id to it.title }, "") { id -> PromptLibrary.forCapability(cap, app.customPrompts).firstOrNull { it.id == id }?.let { prompt = it.text } }
            Text("IA en keyframes: cada $keyEvery frames", style = MaterialTheme.typography.labelMedium, color = Void.Text)
            Chips(FramePlan.KEY_OPTIONS.map { it.toString() to if (it == 1) "Todos" else "1 de $it" }, keyEvery.toString()) { keyEvery = it.toInt() }
            Text("Entre keyframes se funde de uno al siguiente: menos llamadas y menos parpadeo, pero con movimiento rápido puede verse doble.", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
            if (provider.kind == com.bxc.voidline.data.ai.ProviderKind.CLOUD) VoidTextField(cost, { cost = it }, "Costo por imagen (USD, según tu plan)")
            else Text("Local en tu PC vía Pinokio: sin costo. Seed fija en todos los frames para más continuidad.", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
            if (needsKey) { StatusChip("Falta API key de ${provider.name}", Tone.WARN); VoidButton("Abrir AI HUB", { go(Routes.AI_HUB) }) }
            if (needsConsent) LabeledSwitch("Autorizo enviar los frames a ${provider.name}", app.cloudConsent, { app.cloudConsent = it }, "Tiene coste por imagen.")
        }

        SectionLabel("5 · Antiparpadeo y audio")
        LabeledSlider("Mezcla con el frame anterior", blend / 0.6f, { blend = it * 0.6f })
        LabeledSwitch("Conservar audio original", keepAudio, { keepAudio = it })

        SectionLabel("Estimación")
        KeyValue("Frames", if (real) "${est.frames}" else "—")
        KeyValue("Llamadas IA", if (real) "${est.aiCalls}" else "—")
        KeyValue("Costo aprox.", if (real && provider != null && est.costUsd > 0) "US$ %.2f".format(est.costUsd) else "US$ 0 (local)")
        KeyValue("Tiempo aprox.", if (real) "%.0f min".format(maxOf(1.0, est.minutes)) else "—")
        if (tooLong) StatusChip("Máximo ${FramePlan.MAX_FRAMES} frames: baja los fps", Tone.WARN)
        if (!real) Text("Elige un video real grabado con la cámara.", style = MaterialTheme.typography.bodySmall, color = Void.Warn)
        Text("Límite de la técnica: los modelos generativos procesan cada imagen por separado y no garantizan continuidad entre frames; puede haber parpadeo o detalles que cambian. Prompt fijo, keyframes espaciados y mezcla lo reducen, no lo eliminan. Los lentes locales no tienen este problema.",
            style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
        VoidButton("Procesar frame a frame", { confirm = true }, Modifier.fillMaxWidth(), primary = true, enabled = canStart)
    }

    if (confirm && real) VoidConfirm(
        "Procesar ${est.frames} frames",
        (if (provider != null) "${est.aiCalls} llamadas a ${provider.name} (~US$ %.2f). ".format(est.costUsd) else "Solo proceso local, sin costo. ") +
            "Tiempo aprox. %.0f min. El video fuente no se modifica; el resultado se guarda como versión nueva.".format(maxOf(1.0, est.minutes)),
        "Iniciar",
        onConfirm = { confirm = false; FrameEngine.start(context, app, spec()) }, onDismiss = { confirm = false },
    )
}
