package com.bxc.voidline.feature.cloud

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
import com.bxc.voidline.data.model.ConnectorStatus
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CloudScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    ConsoleScreen("Nube", "Backup y sincronización", "12", onBack = back) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)) {
                SectionLabel("Destinos")
                MockData.connectors.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            LabeledSwitch(c.name, app.connectorEnabled[c.id] == true, { on ->
                                if (c.status == ConnectorStatus.PENDING) go(Routes.cloudSetup(c.id)) else app.connectorEnabled[c.id] = on
                            }, detail = "${c.auth} · ${c.status.label}")
                        }
                        IconButton(onClick = { go(Routes.cloudSetup(c.id)) }) { Icon(Icons.Outlined.ChevronRight, "Configurar ${c.name}", tint = Void.TextDim) }
                    }
                }
                Text("PENDIENTE = conector diseñado, aún no implementado ni probado.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, modifier = Modifier.padding(top = 8.dp))
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (running) Icons.Outlined.CloudSync else Icons.Outlined.CloudDone, null, tint = if (running) Void.Text else Void.Ok, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(8.dp))
                Text(if (running) "Respaldando…" else if (app.backupPaused) "En pausa" else "Respaldado", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                Text("Última copia: ${app.lastBackup}", style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                if (running) ProgressLine(progress, Modifier.padding(vertical = 8.dp).width(260.dp))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoidButton("Respaldar ahora", {
                        running = true; progress = 0f
                        scope.launch { while (progress < 1f) { delay(120); progress += 0.05f }; running = false; app.lastBackup = app.now() }
                    }, primary = true, enabled = !running && !app.backupPaused)
                    VoidButton(if (app.backupPaused) "Reanudar" else "Pausar", { app.backupPaused = !app.backupPaused })
                    VoidButton("Restaurar", { go(Routes.cloudSetup("local")) })
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.width(420.dp)) {
                    SectionLabel("Política")
                    LabeledSwitch("Backup automático", app.autoBackup, { app.autoBackup = it }, "Copia de seguridad, no sincronización bidireccional.")
                    LabeledSwitch("Solo Wi-Fi", app.wifiOnly, { app.wifiOnly = it })
                    SectionLabel("Incluir")
                    var photos by remember { mutableStateOf(true) }; var videos by remember { mutableStateOf(false) }
                    var derived by remember { mutableStateOf(true) }; var meta by remember { mutableStateOf(true) }
                    LabeledSwitch("Fotos", photos, { photos = it }); LabeledSwitch("Videos", videos, { videos = it })
                    LabeledSwitch("Derivados AI", derived, { derived = it }); LabeledSwitch("Metadata y proyectos", meta, { meta = it })
                    MockBadge(text = "BACKUP SIMULADO")
                }
            }
        }
    }
}

/** 17 · Cloud provider setup and restore. */
@Composable
fun CloudSetupScreen(app: AppState, id: String, back: () -> Unit) {
    val c = MockData.connectors.firstOrNull { it.id == id }
    var step by remember { mutableIntStateOf(0) }
    var url by remember { mutableStateOf("") }
    var restoreSel by remember { mutableIntStateOf(0) }
    var confirmRestore by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }
    ConsoleScreen("Nube", c?.name, "17", onBack = back) {
        if (c == null) { StateView(UiState.ERROR, "Conector no encontrado."); return@ConsoleScreen }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Configurar destino")
                SegmentedTabs(listOf("1 Autorizar", "2 Carpeta", "3 Probar"), step, { step = it })
                when (step) {
                    0 -> {
                        Text("Autorización: ${c.auth}. No se guarda tu contraseña.", style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                        if (c.auth.startsWith("OAuth")) VoidButton("Iniciar sesión con ${c.name}", { step = 1 }, primary = true)
                        else { VoidTextField(url, { url = it }, "URL del servidor", placeholder = "https://"); VoidButton("Continuar", { step = 1 }, primary = true) }
                        Text("No requiere cuenta BXC. ID de instalación: ${app.store.installId}", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                    }
                    1 -> {
                        Text("Carpeta destino: /BXC-Backup/${app.store.installId}", style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                        LabeledSwitch("Cifrar antes de subir", true, {}, "Cifrado en reposo (planificado).", enabled = false)
                        VoidButton("Continuar", { step = 2 }, primary = true)
                    }
                    else -> {
                        if (c.status == ConnectorStatus.PENDING) StateView(UiState.OFFLINE, "Conector ${c.name} pendiente de implementación. Diseño de flujo listo.", Modifier.height(220.dp))
                        else StateView(UiState.SUCCESS, "Conexión OK.", Modifier.height(220.dp))
                    }
                }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(360.dp).fillMaxHeight().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Restaurar")
                val points = listOf("Hoy 17:42 · 1.2 GB", "Ayer 21:10 · 1.1 GB", "08 dic 09:00 · 0.9 GB")
                points.forEachIndexed { i, p -> SideItem(p, Icons.Outlined.History, i == restoreSel) { restoreSel = i } }
                Text("Se restauran capturas, derivados, metadata y proyectos. Ajustes y keys de AI no se incluyen.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                Spacer(Modifier.weight(1f))
                if (restored) StatusChip("Restauración simulada completa", Tone.OK)
                VoidButton("Restaurar punto", { confirmRestore = true }, Modifier.fillMaxWidth(), primary = true)
            }
        }
    }
    if (confirmRestore) VoidConfirm(
        "Restaurar", "Los archivos existentes no se sobrescriben; los conflictos se guardan como copia.", "Restaurar",
        onConfirm = { confirmRestore = false; restored = true }, onDismiss = { confirmRestore = false },
    )
}
