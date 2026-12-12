package com.bxc.voidline.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.ArtKind
import com.bxc.voidline.data.model.WorkContext
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(app: AppState, go: (String) -> Unit) {
    val ctx by app.store.context.collectAsStateWithLifecycle()
    var pickContext by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize().background(Void.Bg)) {
        // Side menu
        Column(Modifier.width(280.dp).fillMaxHeight()) {
            Column(Modifier.padding(start = 24.dp, top = 20.dp, bottom = 16.dp)) {
                BxcLogo(size = 30)
                Text("CREATIVE SUITE", style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
            }
            HorizontalDivider(color = Void.Line)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                SideItem("Cámara / Crear", Icons.Outlined.PhotoCamera, selected = true, showChevron = true) { go(Routes.camera()) }
                SideItem("Proyectos", Icons.Outlined.Folder) { go(Routes.PROJECTS) }
                SideItem("AI Studio", Icons.Outlined.AutoAwesome) { go(Routes.aiStudio()) }
                SideItem("Cinema Engine", Icons.Outlined.Movie) { go(Routes.CINEMA) }
                SideItem("Director", Icons.Outlined.CenterFocusWeak) { go(Routes.DIRECTOR) }
                SideItem("Biblioteca", Icons.Outlined.PhotoLibrary) { go(Routes.LIBRARY) }
                SideItem("Módulos", Icons.Outlined.Extension) { go(Routes.MODULES) }
                SideItem("Nube", Icons.Outlined.Cloud) { go(Routes.CLOUD) }
                SideItem("Configuración", Icons.Outlined.Settings) { go(Routes.SETTINGS) }
            }
            HorizontalDivider(color = Void.Line)
            Text(
                "v${MockData.APP_VERSION} · PROTOTIPO",
                Modifier.fillMaxWidth().clickable { go(Routes.INDEX) }.padding(horizontal = 24.dp, vertical = 14.dp).testTag("version"),
                style = MaterialTheme.typography.labelSmall, color = Void.TextMuted,
            )
        }
        VerticalDivider(color = Void.Line)
        // Hero
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (app.homeBackgroundArt) GenerativeArt(ArtKind.PLANET, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.border(1.dp, Void.LineStrong).background(Void.Black.copy(alpha = 0.6f)).clickable { pickContext = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("CONTEXTO  ", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
                        Text(ctx.label, style = MaterialTheme.typography.labelLarge, color = Void.Text)
                        Icon(Icons.Outlined.ExpandMore, "Cambiar contexto", tint = Void.TextDim)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.clickable { go(Routes.CLOUD) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudDone, null, tint = Void.TextDim, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup local · ${app.lastBackup}", style = MaterialTheme.typography.labelSmall, color = Void.TextDim)
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.align(Alignment.End).width(300.dp)) {
                    Text("Tu espacio creativo\nsin límites.", style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.width(48.dp).height(1.dp).background(Void.Text))
                    Spacer(Modifier.height(20.dp))
                    VoidButton("CAPTURAR", { go(Routes.camera()) }, primary = true, modifier = Modifier.testTag("cta_camera"))
                }
                Spacer(Modifier.weight(1f))
                Row {
                    Text("Capture. Create. Transform.", style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
                    Spacer(Modifier.weight(1f))
                    Text(SimpleDateFormat("EEE, d MMM  HH:mm", Locale("es")).format(Date()).uppercase(), style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
                }
            }
        }
    }

    if (pickContext) ContextPicker(app, onDismiss = { pickContext = false }, onNewProject = { pickContext = false; go(Routes.PROJECTS) })
}

@Composable
fun ContextPicker(app: AppState, onDismiss: () -> Unit, onNewProject: () -> Unit) {
    val projects by app.store.projects.collectAsStateWithLifecycle()
    val ctx by app.store.context.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Void.Panel, shape = RectangleShapeCompat,
        title = { Text("CONTEXTO ACTIVO", style = MaterialTheme.typography.titleSmall) },
        text = {
            Column {
                SideItem("Espacio Libre", Icons.Outlined.AllInclusive, selected = ctx is WorkContext.FreeSpace) { app.store.setContext(WorkContext.FreeSpace); onDismiss() }
                projects.forEach { p ->
                    SideItem(p.name, Icons.Outlined.Folder, selected = (ctx as? WorkContext.InProject)?.project?.id == p.id) {
                        app.store.setContext(WorkContext.InProject(p)); onDismiss()
                    }
                }
            }
        },
        confirmButton = { VoidButton("+ Nuevo proyecto", onNewProject) },
    )
}
