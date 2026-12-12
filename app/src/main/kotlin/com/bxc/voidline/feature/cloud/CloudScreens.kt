package com.bxc.voidline.feature.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.cloud.WebDavBackup
import com.bxc.voidline.data.cloud.WebDavClient
import com.bxc.voidline.data.model.AssetOrigin
import com.bxc.voidline.data.model.AssetType
import com.bxc.voidline.data.model.ConnectorStatus
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.feature.MediaIO
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DAV_IDS = setOf("nextcloud", "webdav")
private const val SECRET = "webdav"

private suspend fun davBackup(app: AppState): WebDavBackup? {
    val pass = app.secrets?.get(SECRET) ?: return null
    if (app.davUrl.isBlank()) return null
    return WebDavBackup(WebDavClient(Http(), app.davUrl, app.davUser, pass))
}

private fun onWifi(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return cm.getNetworkCapabilities(cm.activeNetwork)?.let {
        it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    } == true
}

private fun statusOf(app: AppState, id: String, base: ConnectorStatus) =
    if (id in DAV_IDS) { if (app.davConnector == id && app.davUrl.isNotBlank()) ConnectorStatus.CONNECTED else ConnectorStatus.NOT_CONFIGURED } else base

@Composable
fun CloudScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val projects by app.store.projects.collectAsStateWithLifecycle()
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()
    val target = MockData.connectors.firstOrNull { it.id == app.davConnector && app.davUrl.isNotBlank() }
    val realCount = assets.count { !it.isMock && it.uri != null }

    fun backupNow() = scope.launch {
        val b = davBackup(app) ?: run { message = false to "Configura Nextcloud o WebDAV primero."; return@launch }
        if (app.wifiOnly && !onWifi(context)) { message = false to "Solo Wi-Fi está activo y no hay Wi-Fi."; return@launch }
        running = true; progress = 0f; message = null
        val selected = assets.filter { a -> !a.isMock && (if (a.type == AssetType.VIDEO) app.backupVideos else app.backupPhotos) }
            .map { a -> if (app.backupDerived) a else a.copy(versions = a.versions.filter { it.origin != AssetOrigin.AI_DERIVED }) }
        val r = withContext(Dispatchers.IO) {
            runCatching { b.backup(app.store.installId, projects, selected, { MediaIO.readBytes(context, it, 300L * 1024 * 1024) }) { i, n -> progress = i / n.toFloat() } }
        }
        running = false
        r.onSuccess {
            app.lastBackup = app.now()
            message = true to "Subidos ${it.uploaded} · ya estaban ${it.skipped}" + (if (it.missing > 0) " · ${it.missing} no legibles" else "") + " · %.1f MB".format(it.bytes / 1_048_576.0)
        }.onFailure { message = false to (it.message ?: "Error de red") }
    }

    ConsoleScreen("Nube", "Backup", "12", onBack = back, actions = { if (target != null) StatusChip("REAL · ${target.name}", Tone.OK) else MockBadge(text = "SIN DESTINO REAL") }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)) {
                SectionLabel("Destinos")
                MockData.connectors.forEach { c ->
                    val st = statusOf(app, c.id, c.status)
                    SideItem(c.name, if (st == ConnectorStatus.CONNECTED) Icons.Outlined.CloudDone else Icons.Outlined.Cloud, selected = c.id == app.davConnector, trailing = st.label, showChevron = true) { go(Routes.cloudSetup(c.id)) }
                }
                Text("Nextcloud y WebDAV: reales. Google Drive, OneDrive y Dropbox necesitan registrar una app OAuth propia: PENDIENTE.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, modifier = Modifier.padding(top = 8.dp))
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (running) Icons.Outlined.CloudSync else Icons.Outlined.CloudDone, null, tint = if (running) Void.Text else Void.TextDim, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(8.dp))
                Text(if (running) "Respaldando…" else if (target == null) "Sin destino configurado" else "Destino: ${target.name}", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                Text("Última copia: ${app.lastBackup} · $realCount elementos reales en la biblioteca", style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                if (running) ProgressLine(progress, Modifier.padding(vertical = 8.dp).width(260.dp))
                message?.let { (ok, t) -> StatusChip(t, if (ok) Tone.OK else Tone.ERROR, Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoidButton("Respaldar ahora", { backupNow() }, primary = true, enabled = !running && target != null)
                    VoidButton("Restaurar", { go(Routes.cloudSetup(target?.id ?: "nextcloud")) }, enabled = !running)
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.width(420.dp)) {
                    SectionLabel("Política")
                    LabeledSwitch("Solo Wi-Fi", app.wifiOnly, { app.wifiOnly = it })
                    LabeledSwitch("Backup automático", false, {}, "Programación automática: PENDIENTE. Hoy el backup es manual.", enabled = false)
                    SectionLabel("Incluir")
                    LabeledSwitch("Fotos", app.backupPhotos, { app.backupPhotos = it }); LabeledSwitch("Videos", app.backupVideos, { app.backupVideos = it }, "Pueden ser grandes.")
                    LabeledSwitch("Derivados AI", app.backupDerived, { app.backupDerived = it })
                    Text("Siempre se sube manifest.json con proyectos y metadata. Es una copia, no sincronización bidireccional. Los elementos MOCK no se respaldan. Incremental: lo que ya está en el servidor no se vuelve a subir.",
                        style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                }
            }
        }
    }
}

/** 17 · Cloud provider setup and restore. */
@Composable
fun CloudSetupScreen(app: AppState, id: String, back: () -> Unit) {
    val c = MockData.connectors.firstOrNull { it.id == id }
    if (c != null && c.id in DAV_IDS) { DavSetup(app, c.id, c.name, back); return }
    ConsoleScreen("Nube", c?.name, "17", onBack = back, actions = { MockBadge(text = "PENDIENTE") }) {
        if (c == null) { StateView(UiState.ERROR, "Conector no encontrado."); return@ConsoleScreen }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${c.name} · ${c.auth}", style = MaterialTheme.typography.titleMedium, color = Void.Text)
            StateView(UiState.OFFLINE, when (c.id) {
                "local" -> "Backup local en ZIP: pendiente. Usa Nextcloud o WebDAV."
                "s3" -> "S3 compatible: pendiente."
                else -> "${c.name} requiere registrar una app OAuth (client ID) a nombre del proyecto. Pendiente; mientras tanto usa Nextcloud o WebDAV."
            }, Modifier.height(240.dp))
        }
    }
}

@Composable
private fun DavSetup(app: AppState, id: String, name: String, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = app.davConnector == id
    var url by remember { mutableStateOf(if (current) app.davUrl else "") }
    var user by remember { mutableStateOf(if (current) app.davUser else "") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var backups by remember { mutableStateOf<List<Triple<String, String, Int>>>(emptyList()) }
    var restoreSel by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val hint = if (id == "nextcloud") "https://tu-nube.com/remote.php/dav/files/USUARIO" else "https://servidor/ruta-webdav"

    suspend fun loadBackups(b: WebDavBackup) {
        backups = withContext(Dispatchers.IO) { b.listBackups().map { iid -> b.manifestInfo(iid).let { Triple(iid, it?.first ?: "?", it?.second ?: 0) } } }
    }
    fun test() = scope.launch {
        busy = true; status = null
        val secret = pass.ifEmpty { app.secrets?.get(SECRET).orEmpty() }
        val b = WebDavBackup(WebDavClient(Http(), url.trim(), user.trim(), secret))
        val r = withContext(Dispatchers.IO) { runCatching { b.listBackups() } }
        r.onSuccess {
            if (pass.isNotEmpty()) app.secrets?.put(SECRET, pass)
            app.davConnector = id; app.davUrl = url.trim(); app.davUser = user.trim(); pass = ""
            status = true to "Conexión OK · guardado"
            loadBackups(b)
        }.onFailure { status = false to (it.message ?: "Error de conexión") }
        busy = false
    }
    LaunchedEffect(Unit) { if (current) davBackup(app)?.let { b -> runCatching { loadBackups(b) } } }
    fun restore(iid: String) = scope.launch {
        val b = davBackup(app) ?: return@launch
        busy = true; status = null
        val existing = app.store.assets.value.map { it.id }.toSet()
        val r = withContext(Dispatchers.IO) {
            runCatching { b.restore(iid, existing) { file, bytes, video -> if (video) MediaIO.saveVideo(context, bytes, "BXC_REST") else MediaIO.saveImage(context, bytes, "BXC_REST") } }
        }
        r.onSuccess {
            app.store.importRestored(it.projects, it.assets)
            status = (it.failedMedia == 0) to "Restaurados ${it.assets.size} elementos" + if (it.failedMedia > 0) " · ${it.failedMedia} archivos fallaron" else ""
        }.onFailure { status = false to (it.message ?: "Error al restaurar") }
        busy = false
    }

    ConsoleScreen("Nube", name, "17", onBack = back, actions = { StatusChip("REAL", Tone.OK) }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Configurar destino")
                VoidTextField(url, { url = it }, "URL WebDAV", placeholder = hint)
                VoidTextField(user, { user = it }, "Usuario")
                VoidTextField(pass, { pass = it }, if (current) "Contraseña de app (vacío = mantener la guardada)" else "Contraseña de app", secret = true)
                Text(if (id == "nextcloud") "En Nextcloud: Ajustes › Seguridad › Crear contraseña de aplicación. No uses tu contraseña principal." else "Usa un token o contraseña de aplicación si el servidor lo permite.",
                    style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                VoidButton(if (busy) "Probando…" else "Probar y guardar", { test() }, primary = true, enabled = !busy && url.startsWith("https://") && user.isNotBlank() && (pass.isNotEmpty() || current))
                status?.let { (ok, t) -> StatusChip(t, if (ok) Tone.OK else Tone.ERROR) }
                if (busy) ProgressLine()
                Text("Carpeta: /BXC-Backup/${app.store.installId}/ · contraseña cifrada con Android Keystore. Solo https.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                if (current) VoidButton("Desconectar", { scope.launch { app.secrets?.remove(SECRET); app.davConnector = ""; app.davUrl = ""; app.davUser = ""; backups = emptyList(); status = null } })
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Restaurar")
                if (backups.isEmpty()) Text(if (current) "No hay backups en el servidor." else "Conecta el destino para ver backups.", style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                backups.forEach { (iid, date, n) ->
                    SideItem("$iid · $n elementos", Icons.Outlined.History, iid == restoreSel, trailing = if (iid == app.store.installId) "ESTE EQUIPO" else date.take(16)) { restoreSel = iid }
                }
                Text("Se restauran capturas, derivados, metadata y proyectos que falten. Lo existente no se sobrescribe. Ajustes y keys de AI no se incluyen.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                VoidButton("Restaurar seleccionado", { confirmRestore = true }, Modifier.fillMaxWidth(), primary = true, enabled = restoreSel != null && !busy)
            }
        }
    }
    if (confirmRestore) VoidConfirm(
        "Restaurar", "Se descargan los elementos que no estén en este equipo a Pictures/BXC y Movies/BXC. Nada existente se sobrescribe.", "Restaurar",
        onConfirm = { confirmRestore = false; restoreSel?.let { restore(it) } }, onDismiss = { confirmRestore = false },
    )
}
