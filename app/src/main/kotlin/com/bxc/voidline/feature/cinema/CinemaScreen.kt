package com.bxc.voidline.feature.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.AiProviders
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CinemaScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val videos = assets.filter { it.type == AssetType.VIDEO }
    var source by remember { mutableStateOf<Asset?>(null) }
    var profile by remember { mutableStateOf(MockData.cinemaProfiles.first()) }
    var strength by remember { mutableFloatStateOf(0.7f) }
    var grain by remember { mutableFloatStateOf(0.4f) }
    var keepIdentity by remember { mutableStateOf(true) }
    var keepAudio by remember { mutableStateOf(true) }
    var state by remember { mutableStateOf(CinemaJobState.IMPORT_EMPTY) }
    var progress by remember { mutableFloatStateOf(0f) }
    var compareAfter by remember { mutableStateOf(true) }
    var confirmRender by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val engine = AiProviders.domo

    fun simulate(target: CinemaJobState, then: CinemaJobState, stepMs: Long) = scope.launch {
        state = target; progress = 0f
        while (progress < 1f && state == target) { delay(stepMs); progress = (progress + 0.05f).coerceAtMost(1f) }
        if (state == target) {
            state = then
            if (then == CinemaJobState.DONE) source?.let { app.store.addDerivedVersion(it.id, "Cinema · ${profile.name}", engine.name, engine.defaultModel, mapOf("strength" to "${(strength * 100).toInt()}%", "audio" to if (keepAudio) "original" else "sin audio"), app.now()) }
        }
    }

    ConsoleScreen("Cinema Engine", "Video a video", "15", onBack = back, actions = {
        StatusChip("CLOUD · ${engine.name}"); Spacer(Modifier.width(6.dp)); MockBadge()
        Spacer(Modifier.width(6.dp)); StatusChip(state.name.replace('_', ' '), when (state) { CinemaJobState.DONE -> Tone.OK; CinemaJobState.FAILED -> Tone.ERROR; else -> Tone.NEUTRAL })
    }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Void.Line)) {
                    val s = source
                    if (s == null) {
                        StateView(UiState.EMPTY, "Importa un video desde la Biblioteca para empezar.")
                    } else {
                        GenerativeArt(s.art, Modifier.fillMaxSize(), seed = s.id.hashCode(), tone = if (compareAfter && state in setOf(CinemaJobState.PREVIEW_READY, CinemaJobState.DONE)) 1.3f else 1f)
                        Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusChip(if (compareAfter && state in setOf(CinemaJobState.PREVIEW_READY, CinemaJobState.DONE)) "PREVIEW · ${profile.name}" else "ORIGINAL")
                            StatusChip(s.resolution)
                        }
                        if (state == CinemaJobState.PREVIEW_PROCESSING || state == CinemaJobState.RENDERING) {
                            Column(Modifier.align(Alignment.Center).width(320.dp).background(Void.Bg.copy(alpha = 0.9f)).border(1.dp, Void.Line).padding(16.dp)) {
                                Text(if (state == CinemaJobState.RENDERING) "RENDER COMPLETO" else "GENERANDO PREVIEW (3 s, baja resolución)", style = MaterialTheme.typography.labelMedium, color = Void.Text)
                                Spacer(Modifier.height(8.dp)); ProgressLine(progress)
                                Text("${(progress * 100).toInt()}% · estimado ${if (state == CinemaJobState.RENDERING) "≈ 4 min · 12 créditos" else "≈ 20 s"}", style = MaterialTheme.typography.labelSmall, color = Void.TextDim, modifier = Modifier.padding(top = 6.dp))
                                Spacer(Modifier.height(8.dp)); VoidButton("Cancelar", { confirmCancel = true })
                            }
                        }
                    }
                }
                // Profile strip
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
            Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("1 · Video fuente")
                if (videos.isEmpty()) Text("No hay videos en la biblioteca.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                videos.forEach { v -> SideItem(v.title, selected = v == source, trailing = v.resolution.substringAfter("· ")) { source = v; state = CinemaJobState.VIDEO_SELECTED } }
                SectionLabel("2 · Perfil · ${profile.category.label}")
                Text(profile.description, style = MaterialTheme.typography.bodySmall, color = Void.Text)
                SectionLabel("3 · Tratamiento")
                LabeledSlider("Intensidad", strength, { strength = it })
                LabeledSlider("Grano / textura", grain, { grain = it })
                LabeledSwitch("Preservar identidad del sujeto", keepIdentity, { keepIdentity = it })
                LabeledSwitch("Conservar audio original", keepAudio, { keepAudio = it })
                Text("Límites ${engine.name}: 1–10 s por clip. ${engine.costNote}", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                Spacer(Modifier.height(6.dp))
                when (state) {
                    CinemaJobState.IMPORT_EMPTY -> {}
                    CinemaJobState.VIDEO_SELECTED, CinemaJobState.CANCELLED, CinemaJobState.FAILED ->
                        VoidButton("Generar preview", { simulate(CinemaJobState.PREVIEW_PROCESSING, CinemaJobState.PREVIEW_READY, 80) }, Modifier.fillMaxWidth(), primary = true)
                    CinemaJobState.PREVIEW_READY -> {
                        VoidButton(if (compareAfter) "Ver original" else "Ver preview", { compareAfter = !compareAfter }, Modifier.fillMaxWidth())
                        VoidButton("Aprobar y renderizar", { confirmRender = true }, Modifier.fillMaxWidth(), primary = true)
                    }
                    CinemaJobState.DONE -> {
                        StatusChip("Nueva versión guardada · fuente intacta", Tone.OK)
                        VoidButton("Nuevo render", { state = CinemaJobState.VIDEO_SELECTED }, Modifier.fillMaxWidth())
                    }
                    else -> {}
                }
            }
        }
    }

    if (confirmRender) VoidConfirm(
        "Render completo", "Se subirá el clip a ${engine.name}. Coste estimado: 12 créditos (MOCK). El video fuente no se modifica.", "Renderizar",
        onConfirm = { confirmRender = false; simulate(CinemaJobState.RENDERING, CinemaJobState.DONE, 150) }, onDismiss = { confirmRender = false },
    )
    if (confirmCancel) VoidConfirm(
        "Cancelar proceso", "Se detendrá el trabajo actual. Los créditos ya usados no se recuperan.", "Detener",
        onConfirm = { confirmCancel = false; state = CinemaJobState.CANCELLED }, onDismiss = { confirmCancel = false },
    )
}
