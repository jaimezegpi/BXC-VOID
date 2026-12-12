package com.bxc.voidline.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.UpdateState
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    var sec by remember { mutableStateOf("General") }
    var confirmReset by remember { mutableStateOf(false) }
    val sections = listOf(
        "General" to Icons.Outlined.Tune, "Cámara" to Icons.Outlined.PhotoCamera, "IA" to Icons.Outlined.AutoAwesome,
        "Pantalla" to Icons.Outlined.DisplaySettings, "Almacenamiento" to Icons.Outlined.SdStorage, "Privacidad" to Icons.Outlined.Shield,
        "Nube" to Icons.Outlined.Cloud, "Plugins" to Icons.Outlined.Extension, "Actualizaciones" to Icons.Outlined.SystemUpdate, "Acerca de" to Icons.Outlined.Info,
    )
    ConsoleScreen("Configuración", sec, "13", onBack = back) {
        SplitPane(side = { sections.forEach { (n, i) -> SideItem(n, i, n == sec) { sec = n } } }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (sec) {
                    "General" -> {
                        KeyValue("Idioma", "Español"); KeyValue("Tema", "VOIDLINE (monocromo)")
                        LabeledSwitch("Fondo de Home con imagen", app.homeBackgroundArt, { app.homeBackgroundArt = it }, "Apagado = negro puro.")
                        Spacer(Modifier.height(12.dp)); VoidButton("Restablecer preferencias", { confirmReset = true })
                    }
                    "Cámara" -> {
                        LabeledSwitch("Info en visor (resolución/FPS)", app.showInfo, { app.showInfo = it })
                        LabeledSwitch("Retícula de tercios", app.showGrid, { app.showGrid = it })
                        LabeledSwitch("Histograma", app.showHistogram, { app.showHistogram = it })
                        KeyValue("Formato foto", "JPG"); KeyValue("Destino", "Pictures/BXC")
                    }
                    "IA" -> { KeyValue("Proveedor activo", app.activeProviderId); VoidButton("Abrir AI HUB", { go(Routes.AI_HUB) }) }
                    "Pantalla" -> { KeyValue("Orientación", "Horizontal"); KeyValue("Tamaño de texto", "Sistema") }
                    "Almacenamiento" -> { KeyValue("Usado por BXC", "1.2 GB (MOCK)"); KeyValue("Libre", "38 GB (MOCK)"); VoidButton("Limpiar temporales", {}) }
                    "Privacidad" -> {
                        KeyValue("ID instalación", app.store.installId)
                        Text("Aleatorio. No usa IMEI ni serial. Se pierde al desinstalar si no hay backup.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                        LabeledSwitch("Consentimiento envío a IA cloud", app.cloudConsent, { app.cloudConsent = it })
                        LabeledSwitch("Telemetría", false, {}, "Desactivada. No se envía nada sin tu acción.", enabled = false)
                    }
                    "Nube" -> VoidButton("Abrir Nube", { go(Routes.CLOUD) })
                    "Plugins" -> VoidButton("Abrir Plugin Hub", { go(Routes.MODULES) })
                    "Actualizaciones" -> {
                        KeyValue("Versión instalada", MockData.APP_VERSION); KeyValue("Estado", app.updateState.label)
                        KeyValue("Repositorio", MockData.updateSource.repositoryUrl); KeyValue("Canal", app.updateChannel)
                        LabeledSwitch("Comprobar automáticamente", app.autoCheckUpdates, { app.autoCheckUpdates = it })
                        VoidButton("Abrir Update Center", { go(Routes.UPDATES) }, primary = true)
                    }
                    else -> {
                        BxcLogo(size = 28); Text("BXC Creative Suite · VOIDLINE", style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                        KeyValue("Versión", "${MockData.APP_VERSION} (prototipo)"); KeyValue("Lema", "Capture. Create. Transform.")
                        VoidButton("Índice de pantallas", { go(Routes.INDEX) })
                    }
                }
            }
        }
    }
    if (confirmReset) VoidConfirm("Restablecer", "Se restauran las preferencias por defecto. Tus archivos no se tocan.", "Restablecer", onConfirm = {
        app.showGrid = false; app.showHistogram = false; app.showInfo = true; app.homeBackgroundArt = true; confirmReset = false
    }, onDismiss = { confirmReset = false })
}

/** 16 · Update Center. App updates only; plugins are handled in Plugin Hub. */
@Composable
fun UpdateCenterScreen(app: AppState, back: () -> Unit) {
    val rel = MockData.availableRelease
    val src = MockData.updateSource
    var progress by remember { mutableFloatStateOf(0f) }
    var confirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run() = scope.launch {
        app.updateState = UpdateState.DOWNLOADING; progress = 0f
        while (progress < 1f) { delay(100); progress += 0.04f }
        app.updateState = UpdateState.VERIFYING; delay(900)
        app.updateState = UpdateState.READY_TO_INSTALL
    }
    ConsoleScreen("Update Center", "Actualización desde Git", "16", onBack = back, actions = { MockBadge() }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(24.dp)) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = Void.Text, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                StatusChip(app.updateState.label, when (app.updateState) { UpdateState.UP_TO_DATE, UpdateState.READY_TO_INSTALL -> Tone.OK; UpdateState.FAILED -> Tone.ERROR; else -> Tone.NEUTRAL })
                Spacer(Modifier.height(8.dp))
                Text(if (app.updateState == UpdateState.UP_TO_DATE) "Estás al día" else "Nueva versión disponible", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                Text("Instalada ${MockData.APP_VERSION}  →  Disponible ${rel.version}", style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                Spacer(Modifier.height(8.dp))
                SectionLabel("Changelog")
                rel.changelog.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Void.TextDim) }
                Spacer(Modifier.height(8.dp))
                KeyValue("Tamaño", "${rel.sizeMb} MB"); KeyValue("Requisitos", rel.platform); KeyValue("Mínima", rel.minimumVersion)
                KeyValue("SHA-256", rel.sha256.take(16) + "…"); KeyValue("Publicado", rel.publishedAt)
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Progreso")
                val steps = listOf(UpdateState.DOWNLOADING to "Descargando", UpdateState.VERIFYING to "Validando firma y checksum", UpdateState.READY_TO_INSTALL to "Listo para instalar")
                steps.forEach { (s, label) ->
                    val done = app.updateState.ordinal > s.ordinal || app.updateState == s && s == UpdateState.READY_TO_INSTALL
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (done) Void.Text else Void.TextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label + if (app.updateState == s && s == UpdateState.DOWNLOADING) "  ${(progress * 100).toInt()}%" else "", style = MaterialTheme.typography.bodySmall, color = Void.Text)
                    }
                }
                if (app.updateState == UpdateState.DOWNLOADING) ProgressLine(progress)
                when (app.updateState) {
                    UpdateState.UPDATE_AVAILABLE, UpdateState.FAILED -> VoidButton("Descargar", { confirm = true }, Modifier.fillMaxWidth(), primary = true)
                    UpdateState.READY_TO_INSTALL -> {
                        VoidButton("Instalar", { app.updateState = UpdateState.ROLLBACK_AVAILABLE }, Modifier.fillMaxWidth(), primary = true)
                        Text("Android abrirá su instalador. No hay instalación silenciosa.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                    }
                    UpdateState.ROLLBACK_AVAILABLE -> VoidButton("Revertir a ${MockData.APP_VERSION}", { app.updateState = UpdateState.UPDATE_AVAILABLE }, Modifier.fillMaxWidth())
                    UpdateState.UP_TO_DATE -> VoidButton("Buscar actualizaciones", { app.updateState = UpdateState.UPDATE_AVAILABLE }, Modifier.fillMaxWidth())
                    else -> {}
                }
                VoidButton("Simular fallo", { app.updateState = UpdateState.FAILED }, Modifier.fillMaxWidth())
                SectionLabel("Origen")
                KeyValue("Repo", src.repositoryUrl.removePrefix("https://")); KeyValue("Tipo", src.sourceType); KeyValue("Ref", src.branchOrTag)
                SegmentedTabs(listOf("stable", "beta"), if (app.updateChannel == "stable") 0 else 1, { app.updateChannel = if (it == 0) "stable" else "beta" })
                Text("Releases firmadas por tag. Ramas solo para desarrollo.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
            }
        }
    }
    if (confirm) VoidConfirm("Descargar ${rel.version}", "${rel.sizeMb} MB. Se validará checksum y firma antes de instalar.", "Descargar",
        onConfirm = { confirm = false; run() }, onDismiss = { confirm = false })
}
