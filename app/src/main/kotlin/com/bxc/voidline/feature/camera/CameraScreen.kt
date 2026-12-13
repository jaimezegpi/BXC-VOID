package com.bxc.voidline.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.data.model.LookParams
import com.bxc.voidline.data.lens.CompositeRecipes
import com.bxc.voidline.feature.displayUri
import com.bxc.voidline.feature.AssetImage
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.ArtKind
import com.bxc.voidline.data.model.AssetType
import com.bxc.voidline.data.model.LensProfile
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.Routes
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun CameraScreen(app: AppState, initialOverlay: String, go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    var overlay by remember { mutableStateOf(initialOverlay) }
    var video by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableIntStateOf(0) }
    var facing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var caps by remember { mutableStateOf<CameraCaps?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var videoCapture by remember { mutableStateOf<androidx.camera.video.VideoCapture<androidx.camera.video.Recorder>?>(null) }
    var recordingHandle by remember { mutableStateOf<androidx.camera.video.Recording?>(null) }
    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { audioGranted = it }
    var manual by remember { mutableStateOf(ManualSettings()) }
    val assets by app.store.assets.collectAsStateWithLifecycle()
    val ctx by app.store.context.collectAsStateWithLifecycle()
    val pluginContent by app.store.pluginContent.collectAsStateWithLifecycle()
    val lens = (MockData.simpleLenses + pluginContent.lensProfiles).firstOrNull { it.id == app.simpleLensId } ?: MockData.simpleLenses.first()
    val composite = MockData.compositeLenses.firstOrNull { it.id == app.compositeLensId }
    val compositeLook = CompositeRecipes.forLens(composite?.id)?.live
    val runningJob = app.lensJobs.values.firstOrNull { it.state == LensJobState.RUNNING }
    val realCamera = granted && cameraError == null
    LaunchedEffect(realCamera) { if (realCamera && videoCapture == null) videoCapture = newVideoCapture() }
    LaunchedEffect(manual, camera) { val c = camera; val k = caps; if (c != null && k != null) applyManual(c, k.manual, manual) }

    LaunchedEffect(recording) { recSeconds = 0; while (recording) { delay(1000); recSeconds++ } }
    // Real zoom for focal presets when the camera is bound.
    LaunchedEffect(app.simpleLensId, camera) {
        val z = when (app.simpleLensId) { "l-35" -> 1.4f; "l-50" -> 2f; "l-85" -> 3.4f; else -> 1f }
        camera?.cameraControl?.setZoomRatio(z.coerceAtMost(caps?.maxZoom ?: 1f))
    }

    fun mockCapture(type: AssetType) {
        val a = app.store.addCapture(type, ArtKind.MOUNTAIN, null, app.now())
        go(Routes.result(a.id))
    }

    fun shutter() {
        if (video) {
            val vc = videoCapture
            if (realCamera && camera != null && vc != null) {
                if (recording) { recordingHandle?.stop(); recordingHandle = null; recording = false; busy = true }
                else {
                    recordingHandle = startRecording(context, vc, audioGranted) { uri, err ->
                        busy = false
                        if (uri != null) { val a = app.store.addCapture(AssetType.VIDEO, ArtKind.NIGHT, uri, app.now()); go(Routes.result(a.id)) }
                        else cameraError = err
                    }
                    recording = true
                }
            } else {
                if (recording) { recording = false; mockCapture(AssetType.VIDEO) } else recording = true
            }
            return
        }
        if (realCamera && camera != null) {
            busy = true
            takePhoto(context, imageCapture, onSaved = { uri ->
                busy = false
                val a = app.store.addCapture(AssetType.PHOTO, ArtKind.MOUNTAIN, uri, app.now())
                if (uri != null && composite != null) LensJobs.start(context, app, a.id, uri, composite)
                go(Routes.result(a.id))
            }, onError = { busy = false; cameraError = it })
        } else mockCapture(AssetType.PHOTO)
    }

    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        val ctrl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        ctrl?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { ctrl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    Box(Modifier.fillMaxSize().background(Void.Black)) {
        // Viewfinder
        if (realCamera) {
            CameraPreview(Modifier.fillMaxSize(), imageCapture, videoCapture, video, facing, onBound = { c, k -> camera = c; caps = k }, onError = { cameraError = it })
        } else {
            GenerativeArt(ArtKind.MOUNTAIN, Modifier.fillMaxSize())
        }
        lens.look?.let { LensLook(it, Modifier.fillMaxSize()) }
        compositeLook?.let { LensLook(it, Modifier.fillMaxSize()) }
        // Preview and look fill the whole screen; controls stay clear of bars and cutouts.
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (overlay != "hide_all") ViewfinderOverlay(Modifier.fillMaxSize(), grid = app.showGrid)

        // Top bar
        if (overlay != "hide_all" && overlay != "quick") Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 80.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) { Icon(Icons.Outlined.Close, "Cerrar cámara", tint = Void.Text) }
            BxcLogo(); Spacer(Modifier.width(10.dp))
            Text("CÁMARA", style = MaterialTheme.typography.titleSmall, color = Void.Text)
            Spacer(Modifier.width(12.dp))
            StatusChip(ctx.label)
            Spacer(Modifier.width(8.dp))
            if (!realCamera) MockBadge(text = if (!granted) "SIN PERMISO · VISOR SIMULADO" else "VISOR SIMULADO")
            if (realCamera && video && !audioGranted) { Spacer(Modifier.width(6.dp)); StatusChip("SIN AUDIO", Tone.WARN) }
            Spacer(Modifier.weight(1f))
            if (recording) { Box(Modifier.size(8.dp).clip(CircleShape).background(Void.Rec)); Text("  REC %02d:%02d   ".format(recSeconds / 60, recSeconds % 60), color = Void.Rec, style = MaterialTheme.typography.labelLarge) }
            if (app.showInfo) Text(if (video) "4K · 30 FPS" else "12MP  4:3", style = MaterialTheme.typography.labelLarge, color = Void.Text)
            Spacer(Modifier.width(12.dp))
            Text(lens.name + if (lens.physical) " · FÍSICA" else if (lens.id in setOf("l-35", "l-50")) " · ZOOM DIGITAL" else " · LOOK", style = MaterialTheme.typography.labelSmall, color = Void.TextDim, maxLines = 1)
        }
        // Composite lens and background work: always visible while something is active.
        if (overlay != "hide_all" && overlay != "quick" && (composite != null || runningJob != null)) Row(
            Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 48.dp, end = 80.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (composite != null) {
                StatusChip("COMPUESTO · ${composite.name}" + if (video) " · SOLO FOTOS" else " · VISTA PREVIA", if (video) Tone.WARN else Tone.OK)
                Text("✕", Modifier.clickable { app.compositeLensId = null }.padding(horizontal = 6.dp).semantics { contentDescription = "Quitar lente compuesto" }, color = Void.TextDim)
            }
            if (runningJob != null) {
                StatusChip("PROCESANDO ${runningJob.lensName.uppercase()} ${(runningJob.progress * 100).toInt()}%")
            }
        }

        if (!granted && asked && overlay == "none") {
            Box(Modifier.align(Alignment.Center).width(420.dp).background(Void.Panel.copy(alpha = 0.92f)).border(1.dp, Void.LineStrong)) {
                StateView(UiState.PERMISSION_DENIED, "Sin permiso de cámara. Puedes seguir explorando con el visor simulado.", Modifier.height(200.dp), "Pedir de nuevo") { launcher.launch(Manifest.permission.CAMERA) }
            }
        }
        cameraError?.let { err ->
            Box(Modifier.align(Alignment.Center).width(420.dp).background(Void.Panel.copy(alpha = 0.92f)).border(1.dp, Void.LineStrong)) {
                StateView(UiState.ERROR, err, Modifier.height(200.dp), "Reintentar") { cameraError = null }
            }
        }

        // Right rail: consoles by intent
        if (overlay == "none") Column(
            // Own column on the right edge: the top bar and bottom controls reserve 80 dp so nothing overlaps.
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp, top = 8.dp, bottom = 8.dp).background(Void.Black.copy(alpha = 0.55f)).border(1.dp, Void.Line)
                .verticalScroll(rememberScrollState()),
        ) {
            RailButton(Icons.Outlined.Tune, "Controles rápidos") { overlay = "quick" }
            RailButton(Icons.Outlined.Camera, "Lens Lab") { overlay = "lens_simple" }
            RailButton(Icons.Outlined.Grid3x3, "Guías") { app.showGrid = !app.showGrid }
            RailButton(Icons.Outlined.BarChart, "Histograma") { app.showHistogram = !app.showHistogram }
            RailButton(Icons.Outlined.CenterFocusWeak, "Director") { overlay = "director" }
            RailButton(Icons.Outlined.VisibilityOff, "Ocultar overlays") { overlay = "hide_all" }
        }
        if (app.showHistogram && overlay == "none") Histogram(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 70.dp).size(160.dp, 60.dp).background(Void.Black.copy(alpha = 0.5f)))

        if (overlay == "hide_all") {
            Box(Modifier.fillMaxSize().clickable { overlay = "none" }.semantics { contentDescription = "Mostrar overlays" })
        }

        // Bottom controls (always available except in full-hide mode)
        if (overlay != "hide_all") Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            when (overlay) {
                "quick" -> QuickControls(camera, caps, manual, { manual = it }, onClose = { overlay = "none" })
                "director" -> DirectorTip(app, onClose = { overlay = "none" }, openDirector = { go(Routes.DIRECTOR) })
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 80.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val last = assets.firstOrNull()
                Box(Modifier.size(56.dp).border(1.dp, Void.LineStrong).clickable { go(Routes.GALLERY) }.semantics { contentDescription = "Galería" }) {
                    if (last != null) { val u = last.displayUri; if (u != null) AssetImage(last, Modifier.fillMaxSize(), uriOverride = u, maxSide = 200) else GenerativeArt(last.art, Modifier.fillMaxSize(), seed = last.id.hashCode()) }
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SegmentedTabs(listOf("Video", "Foto"), if (video) 0 else 1, {
                        if (!recording) {
                            video = it == 0
                            if (video && !audioGranted) audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    })
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).border(2.dp, Void.Text, CircleShape).padding(6.dp).clip(CircleShape)
                            .background(if (video) Void.Rec else Void.Text).clickable(enabled = !busy) { shutter() }
                            .testTag("shutter").semantics { contentDescription = if (video) (if (recording) "Detener grabación" else "Grabar") else "Disparar" },
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    facing = if (facing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    manual = ManualSettings()
                }, enabled = caps?.hasFront != false && !recording) { Icon(Icons.Outlined.Cameraswitch, "Cambiar cámara", tint = Void.Text) }
            }
        }

        // Lens Lab side console
        if (overlay == "lens_simple" || overlay == "lens_composite") {
            LensLabPanel(
                app = app,
                composite = overlay == "lens_composite",
                onTab = { overlay = if (it) "lens_composite" else "lens_simple" },
                onClose = { overlay = "none" },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        }
    }
}

@Composable
private fun RailButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) { Icon(icon, label, tint = Void.Text) }
}

/** Live digital look from the lens profile's declarative [LookParams] (built-in or plugin). */
@Composable
private fun LensLook(look: LookParams, modifier: Modifier) {
    val tint = remember(look.tint) { look.tint?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } }
    Canvas(modifier) {
        tint?.let { drawRect(it) }
        if (look.soften > 0f) drawRect(Color.White.copy(alpha = look.soften))
        if (look.vignette > 0f) drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = look.vignette)), center = center, radius = size.maxDimension * 0.65f))
        if (look.grain > 0f) { val r = Random(7); repeat(1400) { drawRect(Color.White.copy(alpha = r.nextFloat() * look.grain), Offset(r.nextFloat() * size.width, r.nextFloat() * size.height), Size(1.5f, 1.5f)) } }
        if (look.letterbox) { val bar = (size.height - size.width / 2.39f) / 2f; if (bar > 0) { drawRect(Color.Black, Offset.Zero, Size(size.width, bar)); drawRect(Color.Black, Offset(0f, size.height - bar), Size(size.width, bar)) } }
    }
}

@Composable
private fun QuickControls(camera: Camera?, caps: CameraCaps?, manual: ManualSettings, onManual: (ManualSettings) -> Unit, onClose: () -> Unit) {
    var ev by remember { mutableIntStateOf(0) }
    val evRange = caps?.evRange ?: -6..6
    LaunchedEffect(ev, camera) { if (caps?.evSupported == true) camera?.cameraControl?.setExposureCompensationIndex(ev) }
    val m = caps?.manual
    val real = camera != null && m != null
    fun <T> next(list: List<T>, cur: T): T = if (list.isEmpty()) cur else list[(list.indexOf(cur) + 1) % list.size]

    val isoList: List<Int?> = listOf<Int?>(null) + (m?.isoOptions ?: emptyList())
    val shutterList: List<Long?> = listOf<Long?>(null) + (m?.shutterOptions ?: emptyList())
    val focusList = m?.focusOptions ?: listOf(FocusSetting.AF)
    val wbList = m?.wbOptions ?: emptyList()
    val sensorOk = real && m!!.manualSensor

    Column(Modifier.fillMaxWidth().background(Void.Bg.copy(alpha = 0.94f)).border(1.dp, Void.Line)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CONTROLES RÁPIDOS", style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
            Spacer(Modifier.width(8.dp)); Text("06", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
            Spacer(Modifier.weight(1f))
            if (!real) MockBadge(text = "SIN CÁMARA · VALORES DE EJEMPLO")
            else if (!sensorOk) StatusChip("ISO/VELOCIDAD MANUAL NO SOPORTADO EN ESTE EQUIPO", Tone.WARN)
            else StatusChip("CAMERA2 · REAL", Tone.OK)
            if (real && manual != ManualSettings()) TextButton(onClick = { onManual(ManualSettings()) }) { Text("AUTO", color = Void.Text, style = MaterialTheme.typography.labelLarge) }
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Cerrar controles", tint = Void.Text) }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Dial(Icons.Outlined.Iso, "ISO", manual.iso?.toString() ?: "Auto", enabled = !real || sensorOk) { onManual(manual.copy(iso = next(isoList, manual.iso))) }
            Dial(Icons.Outlined.Timer, "Velocidad", shutterLabel(manual.shutterNs), enabled = !real || sensorOk) { onManual(manual.copy(shutterNs = next(shutterList, manual.shutterNs))) }
            Dial(Icons.Outlined.CenterFocusStrong, "Enfoque", manual.focus.label) { onManual(manual.copy(focus = next(focusList, manual.focus))) }
            Dial(Icons.Outlined.WbSunny, "Balance", wbLabel(manual.awb), enabled = !real || wbList.size > 1) { onManual(manual.copy(awb = next(wbList.ifEmpty { listOf(manual.awb) }, manual.awb))) }
            Dial(Icons.Outlined.Exposure, "Compensación", if (manual.iso != null || manual.shutterNs != null) "—" else "%+.1f".format(ev / 3f), enabled = caps?.evSupported != false) {
                ev = if (ev + 1 > evRange.last) evRange.first else ev + 1
            }
        }
        if (real && m != null) Text(
            "ISO ${m.isoRange?.let { "${it.first}–${it.last}" } ?: "—"} · Velocidad ${m.exposureRangeNs?.let { "${shutterLabel(it.last)}–${shutterLabel(it.first)}" } ?: "—"} · " +
                (if (m.minFocusDiopters > 0f) "Enfoque manual disponible" else "Enfoque fijo") + if (manual.iso != null || manual.shutterNs != null) " · Exposición manual: EV desactivado" else "",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = Void.TextMuted,
        )
        Histogram(Modifier.padding(horizontal = 120.dp, vertical = 8.dp).fillMaxWidth().height(48.dp))
    }
}

@Composable
private fun RowScope.Dial(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).border(0.5.dp, Void.Line).clickable(enabled = enabled, onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (enabled) Void.Text else Void.TextMuted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (enabled) Void.Text else Void.TextMuted)
        Text(value, style = MaterialTheme.typography.labelSmall, color = Void.TextDim)
    }
}

@Composable
private fun DirectorTip(app: AppState, onClose: () -> Unit, openDirector: () -> Unit) {
    val preset = MockData.directorPresets.first()
    Row(Modifier.padding(16.dp).width(520.dp).background(Void.Bg.copy(alpha = 0.94f)).border(1.dp, Void.Line).padding(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text("DIRECTOR · ${preset.name.uppercase()}", style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
            Spacer(Modifier.height(6.dp))
            Text("Encuadre: ${preset.framing}", style = MaterialTheme.typography.bodySmall, color = Void.Text)
            Text("Luz: ${preset.light} · ${preset.exposure} · ${preset.whiteBalance}", style = MaterialTheme.typography.bodySmall, color = Void.Text)
            Text("No cambia la cámara sin tu confirmación.", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VoidButton("Aplicar guía", { app.showGrid = true; onClose() }, primary = true)
            VoidButton("Más", openDirector)
        }
    }
}

@Composable
private fun LensLabPanel(app: AppState, composite: Boolean, onTab: (Boolean) -> Unit, onClose: () -> Unit, modifier: Modifier) {
    var consentAsk by remember { mutableStateOf<LensProfile?>(null) }
    val pluginContent by app.store.pluginContent.collectAsStateWithLifecycle()
    Column(modifier.fillMaxHeight().width(360.dp).background(Void.Bg.copy(alpha = 0.96f)).border(1.dp, Void.Line)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("LENS LAB", style = MaterialTheme.typography.titleSmall, color = Void.Text)
            Spacer(Modifier.width(6.dp)); Text(if (composite) "05" else "04", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Cerrar Lens Lab", tint = Void.Text) }
        }
        SegmentedTabs(listOf("Simple", "Compuesto"), if (composite) 1 else 0, { onTab(it == 1) }, Modifier.padding(horizontal = 4.dp))
        HorizontalDivider(color = Void.Line)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            val list = if (composite) MockData.compositeLenses else MockData.simpleLenses + pluginContent.lensProfiles
            if (composite) Row(
                Modifier.fillMaxWidth().background(if (app.compositeLensId == null) Void.PanelHi else Color.Transparent).clickable { app.compositeLensId = null }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = app.compositeLensId == null, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Void.Text, unselectedColor = Void.TextDim))
                Spacer(Modifier.width(10.dp)); Text("Ninguno", style = MaterialTheme.typography.bodyMedium, color = Void.Text)
            }
            list.forEach { l ->
                val sel = if (composite) app.compositeLensId == l.id else app.simpleLensId == l.id
                Row(
                    Modifier.fillMaxWidth().background(if (sel) Void.PanelHi else Color.Transparent).clickable {
                        if (composite) { app.compositeLensId = l.id; if (l.requiresCloud && !app.cloudConsent) consentAsk = l } else app.simpleLensId = l.id
                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = sel, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Void.Text, unselectedColor = Void.TextDim))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = MaterialTheme.typography.bodyMedium, color = Void.Text)
                        Text(l.description, style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, maxLines = 2)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        StatusChip(l.capability.label, if (l.capability.name == "LIVE") Tone.OK else Tone.NEUTRAL)
                        if (!composite) Text(if (l.pluginId != null) "PLUGIN" else if (l.physical) "FÍSICA*" else "DIGITAL", style = MaterialTheme.typography.labelSmall, color = Void.TextMuted)
                        if (l.requiresCloud) Text("CLOUD", style = MaterialTheme.typography.labelSmall, color = Void.Warn)
                    }
                }
            }
            Text(
                if (composite) "En el visor se ve una aproximación en vivo. Al capturar una FOTO, el lente se procesa en segundo plano (en el equipo, o con IA si es CLOUD y hay proveedor real con consentimiento) y se guarda como versión nueva. El original no se toca."
                else "*FÍSICA solo si el equipo tiene esa cámara. Si no, se usa recorte digital y se indica en el visor.",
                Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = Void.TextMuted,
            )
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            VoidButton("Cancelar", onClose)
            VoidButton("Aplicar", onClose, primary = true)
        }
    }
    consentAsk?.let { l ->
        VoidConfirm(
            "¿Usar IA en la nube?",
            "${l.name} funciona en el equipo. Si autorizas, además envía la foto al proveedor de IA activo en AI HUB para un resultado mejor (puede tener coste). Sin autorización se usa solo el proceso local.",
            "Autorizar IA",
            onConfirm = { app.cloudConsent = true; consentAsk = null },
            onDismiss = { consentAsk = null },
        )
    }
}
