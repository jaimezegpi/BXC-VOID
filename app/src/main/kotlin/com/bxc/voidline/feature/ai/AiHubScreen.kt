package com.bxc.voidline.feature.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.*
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import kotlinx.coroutines.launch

@Composable
fun AiHubScreen(app: AppState, back: () -> Unit) {
    var selectedId by remember { mutableStateOf(app.activeProviderId) }
    val info = AiProviders.all.first { it.id == selectedId }
    val cfg = app.providerConfigs.getValue(info.id)
    var endpoint by remember(selectedId) { mutableStateOf(cfg.endpoint) }
    var model by remember(selectedId) { mutableStateOf(cfg.model) }
    var key by remember(selectedId) { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var result by remember(selectedId) { mutableStateOf<ConnectionResult?>(null) }
    val scope = rememberCoroutineScope()

    ConsoleScreen("AI HUB", "Proveedores", "08B", onBack = back) {
        SplitPane(side = {
            AiProviders.all.forEach { p ->
                SideItem(p.name, if (p.kind == ProviderKind.LOCAL) Icons.Outlined.Computer else Icons.Outlined.Cloud, selected = p.id == selectedId, trailing = if (p.id == app.activeProviderId) "●" else null) { selectedId = p.id }
            }
            Text("Agregar proveedor (endpoint propio): próxima fase.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
        }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(info.name, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                    Spacer(Modifier.width(10.dp)); StatusChip(info.kind.name)
                    Spacer(Modifier.width(6.dp))
                    if (AiProviders.adapterFor(info).isMock) MockBadge(text = "ADAPTADOR MOCK") else StatusChip("ADAPTADOR REAL", Tone.OK)
                    Spacer(Modifier.weight(1f))
                    if (info.id == app.activeProviderId) StatusChip("Activo", Tone.OK) else VoidButton("Usar en AI Studio", { app.activeProviderId = info.id })
                }
                Text(info.notes, style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                Text("Capacidades: " + info.capabilities.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Void.Text)
                Text("Coste: ${info.costNote}", style = MaterialTheme.typography.bodySmall, color = Void.Text)
                Text("Docs: ${info.docsUrl}", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                VoidTextField(endpoint, { endpoint = it }, if (info.kind == ProviderKind.LOCAL) "URL de la app en tu PC (o solo la IP para detectar)" else "Endpoint")
                if (info.id == AiProviders.pinokio.id) {
                    var scanning by remember { mutableStateOf(false) }
                    var found by remember { mutableStateOf<List<Pair<String, LocalImageApp>>?>(null) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        VoidButton(if (scanning) "Buscando…" else "Detectar app", {
                            scanning = true
                            scope.launch {
                                found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PinokioAdapter().scan(endpoint) }
                                found?.firstOrNull()?.let { endpoint = it.first; app.providerConfigs[info.id] = cfg.copy(endpoint = it.first) }
                                scanning = false
                            }
                        }, enabled = !scanning)
                        found?.let { f ->
                            if (f.isEmpty()) StatusChip("Nada en puertos ${PinokioAdapter.PORTS.joinToString()}", Tone.WARN)
                            else f.forEach { (u, a) -> StatusChip("${a.label} · ${u.substringAfter("://")}", Tone.OK) }
                        }
                    }
                    Text("En Pinokio abre SD WebUI/Forge (con --api) o ComfyUI y copia la URL de red (no 127.0.0.1). El PC y el teléfono deben estar en la misma Wi-Fi. Modelo \"auto\" usa el cargado; o escribe el nombre exacto del checkpoint.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                }
                VoidTextField(model, { model = it }, "Modelo")
                if (info.requiresKey) VoidTextField(key, { key = it }, "API key", secret = true, placeholder = if (cfg.apiKeyRef != null) "•••• guardada" else "Pega tu key")
                Text(
                    if (info.requiresKey) (if (app.secrets != null) "La key se guarda cifrada (AES-256-GCM, clave en Android Keystore). Nunca se muestra de vuelta." else "Modo prueba: la key no se guarda.")
                    else if (info.kind == ProviderKind.LOCAL) "Solo direcciones de red local. No expongas Pinokio a Internet. El puente emparejado BXC Desktop es fase futura."
                    else "No requiere key. Uso anónimo con límite por IP.",
                    style = MaterialTheme.typography.bodySmall, color = Void.TextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    VoidButton("Guardar", {
                        val secret = key
                        app.providerConfigs[info.id] = cfg.copy(endpoint = endpoint, model = model, apiKeyRef = if (secret.isNotBlank()) "keystore:${info.id}" else cfg.apiKeyRef)
                        key = ""
                        if (secret.isNotBlank()) scope.launch { app.secrets?.put(info.id, secret) }
                    }, primary = true)
                    if (info.requiresKey && cfg.apiKeyRef != null) VoidButton("Borrar key", {
                        app.providerConfigs[info.id] = cfg.copy(apiKeyRef = null)
                        scope.launch { app.secrets?.remove(info.id) }
                    })
                    VoidButton(if (testing) "Probando…" else "Probar conexión", {
                        testing = true
                        scope.launch {
                            val c = app.providerConfigs.getValue(info.id).copy(endpoint = endpoint, model = model, apiKeyRef = if (key.isNotBlank()) "pending" else cfg.apiKeyRef)
                            val secret = key.ifBlank { null } ?: if (info.requiresKey) app.secrets?.get(info.id) else null
                            result = AiProviders.adapterFor(info).testConnection(c, secret); testing = false
                        }
                    }, enabled = !testing)
                    when (val r = result) {
                        is ConnectionResult.Ok -> StatusChip("OK · ${r.latencyMs} ms · ${r.detail}", Tone.OK)
                        is ConnectionResult.Error -> StatusChip("${r.code}: ${r.message}", Tone.ERROR)
                        null -> {}
                    }
                }
                if (info.kind == ProviderKind.CLOUD) LabeledSwitch("Consentimiento para enviar contenido a proveedores cloud", app.cloudConsent, { app.cloudConsent = it }, "Se puede revocar en cualquier momento.")
            }
        }
    }
}
