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

