package com.bxc.voidline.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bxc.voidline.designsystem.theme.Void

@Composable
fun BxcLogo(modifier: Modifier = Modifier, size: Int = 18) {
    Text("BXC", modifier, style = MaterialTheme.typography.titleMedium.copy(fontSize = size.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp), color = Void.Text)
}

/** Header "BXC  TITLE | SUBTITLE" used by every console screen. */
@Composable
fun BxcHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    screenId: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(Void.Bg).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver", tint = Void.Text) }
        }
        BxcLogo()
        Spacer(Modifier.width(14.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.titleSmall, color = Void.Text)
        if (subtitle != null) {
            Text("  |  ", color = Void.TextMuted, style = MaterialTheme.typography.titleSmall)
            Text(subtitle.uppercase(), style = MaterialTheme.typography.titleSmall, color = Void.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.weight(1f))
        actions()
        if (screenId != null) {
            Text(screenId, style = MaterialTheme.typography.labelSmall, color = Void.TextMuted, modifier = Modifier.padding(start = 8.dp))
        }
    }
    HorizontalDivider(color = Void.Line)
}

/** Full-screen console scaffold. */
@Composable
fun ConsoleScreen(
    title: String,
    subtitle: String? = null,
    screenId: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Void.Bg)) {
        BxcHeader(title, subtitle, onBack, screenId, actions)
        Column(Modifier.fillMaxSize(), content = content)
    }
}

/** Two-pane layout: side list + content, as in the VOIDLINE references. */
@Composable
fun SplitPane(
    sideWidth: Dp = 260.dp,
    side: @Composable ColumnScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(sideWidth).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), content = side)
        VerticalDivider(color = Void.Line)
        Box(Modifier.weight(1f).fillMaxHeight(), content = content)
    }
}

@Composable
fun SideItem(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    trailing: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .background(if (selected) Void.PanelHi else Color.Transparent)
            .border(BorderStroke(1.dp, if (selected) Void.LineStrong else Color.Transparent))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) Void.Text else Void.TextDim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) Void.Text else Void.TextDim, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = Void.TextDim)
        if (showChevron) Text(" ›", color = Void.TextDim)
    }
}

@Composable
fun VoidButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        enabled = enabled,
        shape = RectangleShapeCompat,
        border = BorderStroke(1.dp, if (enabled) (if (primary) Void.Text else Void.LineStrong) else Void.Line),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (primary) Void.Text else Color.Transparent,
            contentColor = if (primary) Void.Black else Void.Text,
            disabledContentColor = Void.TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

val RectangleShapeCompat = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)

enum class Tone { NEUTRAL, OK, WARN, ERROR }

@Composable
fun StatusChip(text: String, tone: Tone = Tone.NEUTRAL, modifier: Modifier = Modifier) {
    val c = when (tone) { Tone.NEUTRAL -> Void.TextDim; Tone.OK -> Void.Ok; Tone.WARN -> Void.Warn; Tone.ERROR -> Void.Error }
    Text(
        text.uppercase(),
        modifier.border(1.dp, c.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall, color = c,
    )
}

/** Marks sample/simulated content. Required by spec: separate mocks from real functions. */
@Composable
fun MockBadge(modifier: Modifier = Modifier, text: String = "MOCK") = StatusChip(text, Tone.WARN, modifier)

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = Void.TextMuted)
}

@Composable
fun VoidCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    var m = modifier.border(1.dp, Void.Line).background(Void.Panel)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m, content = content)
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (enabled) Void.Text else Void.TextMuted)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Void.TextMuted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Void.Black, checkedTrackColor = Void.Text,
                uncheckedThumbColor = Void.TextDim, uncheckedTrackColor = Void.Panel, uncheckedBorderColor = Void.LineStrong,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit, valueText: String = "${(value * 100).toInt()}%", enabled: Boolean = true) {
    val colors = SliderDefaults.colors(thumbColor = Void.Text, activeTrackColor = Void.Text, inactiveTrackColor = Void.LineStrong)
    Column(Modifier.fillMaxWidth()) {
        Row { Text(label, style = MaterialTheme.typography.bodySmall, color = Void.TextDim, modifier = Modifier.weight(1f)); Text(valueText, style = MaterialTheme.typography.bodySmall, color = Void.Text) }
        Slider(
            value = value, onValueChange = onChange, enabled = enabled, colors = colors,
            modifier = Modifier.height(32.dp),
            thumb = { Box(Modifier.size(width = 3.dp, height = 18.dp).background(Void.Text)) },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state, modifier = Modifier.height(2.dp), colors = colors,
                    drawStopIndicator = null, thumbTrackGapSize = 0.dp,
                )
            },
        )
    }
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text("$key:", style = MaterialTheme.typography.bodySmall, color = Void.TextMuted, modifier = Modifier.width(140.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = Void.Text)
    }
}

@Composable
fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        options.forEachIndexed { i, o ->
            Column(
                Modifier.clickable { onSelect(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(o.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (i == selected) Void.Text else Void.TextMuted)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.height(1.dp).width(28.dp).background(if (i == selected) Void.Text else Color.Transparent))
            }
        }
    }
}

/** Required UX states. */
enum class UiState { LOADING, EMPTY, ERROR, OFFLINE, PERMISSION_DENIED, SUCCESS }

@Composable
fun StateView(state: UiState, message: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        when (state) {
            UiState.LOADING -> CircularProgressIndicator(color = Void.Text, strokeWidth = 1.5.dp, modifier = Modifier.size(32.dp))
            UiState.EMPTY -> Icon(Icons.Outlined.Inbox, null, tint = Void.TextDim, modifier = Modifier.size(36.dp))
            UiState.ERROR -> Icon(Icons.Outlined.ErrorOutline, null, tint = Void.Error, modifier = Modifier.size(36.dp))
            UiState.OFFLINE -> Icon(Icons.Outlined.CloudOff, null, tint = Void.Warn, modifier = Modifier.size(36.dp))
            UiState.PERMISSION_DENIED -> Icon(Icons.Outlined.Lock, null, tint = Void.Warn, modifier = Modifier.size(36.dp))
            UiState.SUCCESS -> Icon(Icons.Outlined.TaskAlt, null, tint = Void.Ok, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(state.name.replace('_', ' '), style = MaterialTheme.typography.labelMedium, color = Void.TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Void.Text)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            VoidButton(actionLabel, onAction)
        }
    }
}

/** Corner brackets + center cross, as in the camera references. */
@Composable
fun ViewfinderOverlay(modifier: Modifier = Modifier, grid: Boolean = false) {
    Canvas(modifier) {
        val c = Void.Text.copy(alpha = 0.8f)
        val l = 28.dp.toPx(); val m = 24.dp.toPx(); val sw = 1.5f
        val w = size.width; val h = size.height
        listOf(Offset(m, m) to (1 to 1), Offset(w - m, m) to (-1 to 1), Offset(m, h - m) to (1 to -1), Offset(w - m, h - m) to (-1 to -1)).forEach { (p, d) ->
            drawLine(c, p, Offset(p.x + l * d.first, p.y), sw)
            drawLine(c, p, Offset(p.x, p.y + l * d.second), sw)
        }
        val cx = w / 2; val cy = h / 2; val k = 10.dp.toPx()
        drawLine(c, Offset(cx - k, cy), Offset(cx + k, cy), 1f)
        drawLine(c, Offset(cx, cy - k), Offset(cx, cy + k), 1f)
        if (grid) {
            val gc = Void.Text.copy(alpha = 0.25f)
            for (i in 1..2) {
                drawLine(gc, Offset(w * i / 3, 0f), Offset(w * i / 3, h), 1f)
                drawLine(gc, Offset(0f, h * i / 3), Offset(w, h * i / 3), 1f)
            }
        }
    }
}

@Composable
fun Histogram(modifier: Modifier = Modifier, seed: Int = 3) {
    Canvas(modifier) {
        val n = 96
        val r = kotlin.random.Random(seed)
        val bw = size.width / n
        for (i in 0 until n) {
            val x = i.toFloat() / n
            val v = (0.55f * kotlin.math.exp(-((x - 0.35f) * (x - 0.35f)) / 0.01f) + 0.8f * kotlin.math.exp(-((x - 0.7f) * (x - 0.7f)) / 0.006f) + 0.1f + r.nextFloat() * 0.15f).coerceAtMost(1f)
            drawLine(Void.TextDim, Offset(i * bw, size.height), Offset(i * bw, size.height * (1 - v)), bw * 0.7f)
        }
        drawLine(Void.Line, Offset(0f, size.height), Offset(size.width, size.height), 1f)
    }
}

@Composable
fun VoidTextField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, secret: Boolean = false, placeholder: String? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        placeholder = placeholder?.let { { Text(it, color = Void.TextMuted) } },
        visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        textStyle = MaterialTheme.typography.bodyMedium,
        shape = RectangleShapeCompat,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Void.Text, unfocusedBorderColor = Void.LineStrong,
            focusedLabelColor = Void.Text, unfocusedLabelColor = Void.TextDim, cursorColor = Void.Text,
        ),
    )
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { progress }, modifier = modifier.fillMaxWidth().height(3.dp),
        color = Void.Text, trackColor = Void.Line, drawStopIndicator = {},
    )
}

/** Indeterminate variant for work without known progress. */
@Composable
fun ProgressLine(modifier: Modifier = Modifier) {
    LinearProgressIndicator(modifier = modifier.fillMaxWidth().height(3.dp), color = Void.Text, trackColor = Void.Line)
}

/** Simple confirmation dialog in VOIDLINE style. */
@Composable
fun VoidConfirm(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Void.Panel, shape = RectangleShapeCompat,
        title = { Text(title.uppercase(), style = MaterialTheme.typography.titleSmall, color = Void.Text) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = Void.TextDim) },
        confirmButton = { VoidButton(confirm, onConfirm, primary = true) },
        dismissButton = { VoidButton("Cancelar", onDismiss) },
    )
}
