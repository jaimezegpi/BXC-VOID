package com.bxc.voidline.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.core.content.FileProvider
import com.bxc.voidline.AppState
import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.model.UpdateState
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.data.updates.GitHubReleases
import com.bxc.voidline.data.updates.ReleaseInfo
import com.bxc.voidline.data.updates.UpdateCheck
import com.bxc.voidline.data.updates.sha256Hex
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Downloads, verifies and hands the APK to Android's installer. Never installs silently. */
object ApkInstaller {
    private fun dir(context: Context) = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Returns the verified file, or an error message. */
    fun download(context: Context, r: ReleaseInfo): Result<File> = runCatching {
        val url = r.apkUrl ?: error("La release no tiene APK")
        val expected = r.sha256 ?: error("La release no publica SHA-256: no se instala")
        val resp = Http().get(url)
        if (!resp.ok) error("Descarga falló (HTTP ${resp.code})")
        val got = sha256Hex(resp.body)
        if (!got.equals(expected, ignoreCase = true)) error("SHA-256 no coincide: archivo corrupto o alterado")
        dir(context).listFiles()?.forEach { it.delete() }
        File(dir(context), "bxc-${r.version}.apk").apply { writeBytes(resp.body) }
    }

    fun canInstall(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** 16 · Update Center. App updates from GitHub Releases; plugins are handled in Plugin Hub. */
@Composable
fun UpdateCenterScreen(app: AppState, back: () -> Unit) {
    val context = LocalContext.current
    val src = MockData.updateSource
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val check = app.updateCheck
    val release = (check as? UpdateCheck.Available)?.release

    fun runCheck() = scope.launch {
        app.updateState = UpdateState.CHECKING; error = null; apk = null
        val c = withContext(Dispatchers.IO) { GitHubReleases().check(src.repositoryUrl, MockData.APP_VERSION, app.updateChannel == "beta") }
        app.updateCheck = c
        app.updateState = when (c) { is UpdateCheck.Available -> UpdateState.UPDATE_AVAILABLE; is UpdateCheck.UpToDate -> UpdateState.UP_TO_DATE; is UpdateCheck.Error -> UpdateState.FAILED }
        if (c is UpdateCheck.Error) error = c.message
    }
    fun runDownload(r: ReleaseInfo) = scope.launch {
        app.updateState = UpdateState.DOWNLOADING; error = null
        val res = withContext(Dispatchers.IO) { ApkInstaller.download(context, r) }
        res.onSuccess { apk = it; app.updateState = UpdateState.READY_TO_INSTALL }
            .onFailure { error = it.message; app.updateState = UpdateState.FAILED }
    }
    LaunchedEffect(Unit) { if (app.updateCheck == null && app.autoCheckUpdates) runCheck() }

    ConsoleScreen("Update Center", "Actualización desde GitHub Releases", "16", onBack = back, actions = { StatusChip("REAL", Tone.OK) }) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp)) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = Void.Text, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                StatusChip(if (check == null && app.updateState == UpdateState.UP_TO_DATE) "SIN COMPROBAR" else app.updateState.label, when (app.updateState) { UpdateState.UP_TO_DATE, UpdateState.READY_TO_INSTALL -> Tone.OK; UpdateState.FAILED -> Tone.ERROR; else -> Tone.NEUTRAL })
                Spacer(Modifier.height(8.dp))
                when {
                    release != null -> {
                        Text("Nueva versión disponible", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                        Text("Instalada ${MockData.APP_VERSION}  →  Disponible ${release.version}", style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                        Spacer(Modifier.height(8.dp))
                        SectionLabel("Changelog")
                        Text(release.changelog.ifBlank { "Sin notas." }, style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                        Spacer(Modifier.height(8.dp))
                        KeyValue("Tag", release.tag); KeyValue("Canal", if (release.prerelease) "beta" else "stable")
                        KeyValue("APK", release.apkName ?: "—"); KeyValue("Tamaño", release.apkSize?.let { "%.1f MB".format(it / 1_048_576.0) } ?: "—")
                        KeyValue("SHA-256", release.sha256?.take(16)?.plus("…") ?: "No publicado"); KeyValue("Publicado", release.publishedAt)
                    }
                    check is UpdateCheck.UpToDate -> {
                        Text("Estás al día", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                        Text("Instalada ${MockData.APP_VERSION}", style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                        Text(check.latest?.let { "Última release: ${it.tag}" } ?: "El repositorio aún no tiene releases publicadas.", style = MaterialTheme.typography.bodySmall, color = Void.TextDim)
                    }
                    app.updateState == UpdateState.CHECKING -> { Text("Consultando GitHub…", style = MaterialTheme.typography.titleMedium, color = Void.Text); ProgressLine() }
                    else -> Text("Sin comprobar todavía.", style = MaterialTheme.typography.titleMedium, color = Void.Text)
                }
                error?.let { Spacer(Modifier.height(8.dp)); StatusChip(it, Tone.ERROR) }
            }
            VerticalDivider(color = Void.Line)
            Column(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Progreso")
                val steps = listOf(UpdateState.DOWNLOADING to "Descargar APK", UpdateState.VERIFYING to "Verificar SHA-256", UpdateState.READY_TO_INSTALL to "Listo para instalar")
                steps.forEach { (_, label) ->
                    val done = apk != null
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (done) Void.Text else Void.TextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp)); Text(label, style = MaterialTheme.typography.bodySmall, color = Void.Text)
                    }
                }
                if (app.updateState == UpdateState.DOWNLOADING) ProgressLine()
                if (release != null && app.updateState != UpdateState.DOWNLOADING && apk == null)
                    VoidButton("Descargar ${release.version}", { confirm = true }, Modifier.fillMaxWidth(), primary = true, enabled = release.apkUrl != null)
                apk?.let { f ->
                    VoidButton("Instalar", {
                        if (ApkInstaller.canInstall(context)) ApkInstaller.install(context, f) else ApkInstaller.openInstallPermission(context)
                    }, Modifier.fillMaxWidth(), primary = true)
                    Text("Android abrirá su instalador y pedirá confirmación. Si es la primera vez, primero pide permiso para instalar desde BXC.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                }
                VoidButton(if (app.updateState == UpdateState.CHECKING) "Consultando…" else "Buscar actualizaciones", { runCheck() }, Modifier.fillMaxWidth(),
                    enabled = app.updateState != UpdateState.CHECKING && app.updateState != UpdateState.DOWNLOADING)
                SectionLabel("Origen")
                KeyValue("Repo", src.repositoryUrl.removePrefix("https://")); KeyValue("Tipo", src.sourceType)
                SegmentedTabs(listOf("stable", "beta"), if (app.updateChannel == "stable") 0 else 1, { app.updateChannel = if (it == 0) "stable" else "beta"; app.updateCheck = null })
                Text("stable = releases normales. beta = incluye pre-releases. Solo releases con APK adjunto y digest SHA-256.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
                Text("Revertir: Android no permite instalar una versión menor sobre otra; habría que desinstalar.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
            }
        }
    }
    if (confirm && release != null) VoidConfirm("Descargar ${release.version}",
        "${release.apkSize?.let { "%.1f MB".format(it / 1_048_576.0) } ?: ""}. Se verifica el SHA-256 publicado por GitHub antes de ofrecer la instalación.", "Descargar",
        onConfirm = { confirm = false; runDownload(release) }, onDismiss = { confirm = false })
}
