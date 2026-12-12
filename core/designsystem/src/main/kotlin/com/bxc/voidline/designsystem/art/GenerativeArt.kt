package com.bxc.voidline.designsystem.art

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.bxc.voidline.data.model.ArtKind
import kotlin.math.sin
import kotlin.random.Random

/**
 * Monochrome placeholder scenes drawn in code. They stand in for real photos
 * and are always paired with a MOCK label where the content is sample data.
 */
@Composable
fun GenerativeArt(kind: ArtKind, modifier: Modifier = Modifier, seed: Int = kind.ordinal, tone: Float = 1f) {
    Canvas(modifier.clipToBounds()) {
        val r = Random(seed * 7919 + 13)
        when (kind) {
            ArtKind.MOUNTAIN -> { sky(0.08f, 0.42f, tone); mountains(r, 0.68f, tone); water(0.68f, tone) }
            ArtKind.LAKE -> { sky(0.05f, 0.30f, tone); mountains(r, 0.55f, tone); water(0.55f, tone) }
            ArtKind.PLANET -> planet(r, tone)
            ArtKind.CITY -> { sky(0.10f, 0.45f, tone); city(r, tone); water(0.82f, tone) }
            ArtKind.NIGHT -> { sky(0.0f, 0.12f, tone); stars(r); city(r, tone * 0.6f, lights = true) }
            ArtKind.FIGURE -> { sky(0.12f, 0.50f, tone); ground(0.72f, tone); figure(tone) }
            ArtKind.PORTRAIT -> portrait(tone)
            ArtKind.DESERT -> { sky(0.15f, 0.55f, tone); dunes(r, tone) }
        }
    }
}

private fun g(v: Float) = Color(v.coerceIn(0f, 1f), v.coerceIn(0f, 1f), v.coerceIn(0f, 1f))

private fun DrawScope.sky(top: Float, bottom: Float, t: Float) {
    drawRect(Brush.verticalGradient(listOf(g(top * t), g(bottom * t))))
}

private fun DrawScope.water(y: Float, t: Float) {
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(g(0.30f * t), g(0.04f)), startY = h * y, endY = h), topLeft = Offset(0f, h * y), size = Size(size.width, h * (1 - y)))
    var yy = h * y + 4f
    while (yy < h) {
        drawLine(g(0.45f * t).copy(alpha = 0.25f), Offset(size.width * 0.1f, yy), Offset(size.width * 0.9f, yy), 1f)
        yy += 9f
    }
}

private fun DrawScope.ground(y: Float, t: Float) {
    drawRect(g(0.10f * t), topLeft = Offset(0f, size.height * y), size = Size(size.width, size.height * (1 - y)))
}

private fun DrawScope.mountains(r: Random, base: Float, t: Float) {
    val w = size.width; val h = size.height
    // Far to near: far ranges are lighter (atmospheric perspective), near ones darker.
    val shades = floatArrayOf(0.42f, 0.26f, 0.10f)
    val heights = floatArrayOf(0.42f, 0.30f, 0.16f)
    for (layer in 0..2) {
        val p = Path()
        p.moveTo(0f, h * base)
        var x = 0f
        val step = w / (14 + layer * 10)
        var y = h * base - h * heights[layer] * 0.5f
        while (x <= w + step) {
            y = (y + (r.nextFloat() - 0.5f) * h * heights[layer] * 0.55f)
                .coerceIn(h * base - h * heights[layer], h * base - h * heights[layer] * 0.15f)
            p.lineTo(x, y)
            x += step * (0.5f + r.nextFloat())
        }
        p.lineTo(w, h * base); p.close()
        drawPath(p, Brush.verticalGradient(listOf(g((shades[layer] + 0.25f) * t), g(shades[layer] * t)), startY = h * (base - heights[layer]), endY = h * base))
    }
}

private fun DrawScope.planet(r: Random, t: Float) {
    drawRect(g(0.01f))
    stars(r)
    val c = Offset(size.width * 0.25f, size.height * 0.65f)
    val rad = size.height * 0.95f
    drawCircle(Brush.radialGradient(listOf(g(0.55f * t), g(0.20f * t), g(0.02f)), center = Offset(c.x + rad * 0.45f, c.y - rad * 0.5f), radius = rad * 1.3f), rad, c)
    drawCircle(g(0.9f * t).copy(alpha = 0.18f), rad + 2f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
}

private fun DrawScope.stars(r: Random) {
    repeat(90) {
        drawCircle(g(0.5f + r.nextFloat() * 0.5f).copy(alpha = r.nextFloat()), 0.6f + r.nextFloat(), Offset(r.nextFloat() * size.width, r.nextFloat() * size.height))
    }
}

private fun DrawScope.city(r: Random, t: Float, lights: Boolean = false) {
    val w = size.width; val h = size.height
    var x = 0f
    while (x < w) {
        val bw = w * (0.03f + r.nextFloat() * 0.06f)
        val bh = h * (0.18f + r.nextFloat() * 0.55f)
        drawRect(g((0.08f + r.nextFloat() * 0.18f) * t), Offset(x, h * 0.82f - bh), Size(bw - 2f, bh))
        if (lights) repeat(6) {
            drawRect(g(0.85f).copy(alpha = 0.6f), Offset(x + r.nextFloat() * (bw - 6f), h * 0.82f - r.nextFloat() * bh), Size(2f, 2f))
        }
        x += bw
    }
}

private fun DrawScope.figure(t: Float) {
    val cx = size.width * 0.5f; val base = size.height * 0.78f; val s = size.height * 0.28f
    drawCircle(g(0.08f), s * 0.11f, Offset(cx, base - s * 0.92f))
    drawRect(g(0.08f), Offset(cx - s * 0.14f, base - s * 0.8f), Size(s * 0.28f, s * 0.45f))
    drawRect(g(0.08f), Offset(cx - s * 0.12f, base - s * 0.36f), Size(s * 0.09f, s * 0.36f))
    drawRect(g(0.08f), Offset(cx + s * 0.03f, base - s * 0.36f), Size(s * 0.09f, s * 0.36f))
    drawCircle(g(0.85f * t).copy(alpha = 0.15f), size.height * 0.2f, Offset(size.width * 0.75f, size.height * 0.35f))
}

private fun DrawScope.portrait(t: Float) {
    drawRect(Brush.horizontalGradient(listOf(g(0.04f), g(0.22f * t), g(0.05f))))
    val cx = size.width * 0.5f; val cy = size.height * 0.42f; val s = size.height * 0.24f
    drawOval(Brush.horizontalGradient(listOf(g(0.15f * t), g(0.62f * t), g(0.28f * t)), startX = cx - s, endX = cx + s), Offset(cx - s * 0.7f, cy - s), Size(s * 1.4f, s * 1.8f))
    drawRect(g(0.12f * t), Offset(cx - s * 1.6f, cy + s * 1.1f), Size(s * 3.2f, size.height))
}

private fun DrawScope.dunes(r: Random, t: Float) {
    val w = size.width; val h = size.height
    for (i in 0..3) {
        val p = Path(); val base = h * (0.55f + i * 0.12f)
        p.moveTo(0f, h)
        var x = 0f
        val ph = r.nextFloat() * 6f
        while (x <= w) { p.lineTo(x, base + sin(x / w * 6f + ph) * h * 0.05f); x += 8f }
        p.lineTo(w, h); p.close()
        drawPath(p, g((0.30f - i * 0.06f) * t))
    }
}
