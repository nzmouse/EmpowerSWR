package com.empowerswr.luksave.ui.idphoto

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Style D guide cartoons for the ID-photo Do / Don't list.
 * Geometry is in a 96 dp design space (same as the Python preview) and
 * ports the character from render_guide_cartoons.py.
 * No image assets, no network.
 */
@Composable
fun IdPhotoGuideArt(kind: IdPhotoCopy.Art, modifier: Modifier = Modifier) {
    Canvas(modifier.size(96.dp)) {
        when (kind) {
            IdPhotoCopy.Art.NEUTRAL -> {
                fillBg(Col.Bg)
                drawMan()
                badge(good = true)
            }
            IdPhotoCopy.Art.SMILE -> {
                fillBg(Col.Bg)
                drawMan(smile = true)
                badge(good = false)
            }
            IdPhotoCopy.Art.EYES -> {
                fillBg(Col.Bg)
                drawMan(eyesOpen = false)
                badge(good = false)
            }
            IdPhotoCopy.Art.GLASSES -> {
                fillBg(Col.Bg)
                drawMan(withGlasses = true)
                badge(good = false)
            }
            IdPhotoCopy.Art.HAT -> {
                fillBg(Col.Bg)
                drawMan(withHat = true)
                badge(good = false)
            }
            IdPhotoCopy.Art.LIGHT -> {
                fillBg(Color(0xFFC4C4C6))
                drawMan(withShadow = true)
                badge(good = false)
            }
            IdPhotoCopy.Art.SIDE -> {
                fillBg(Col.Bg)
                drawMan(turn = 0.58f, cx = CX + 3.2f)
                badge(good = false)
            }
            IdPhotoCopy.Art.TILT -> {
                drawTiltTile()
                badge(good = false)
            }
            IdPhotoCopy.Art.BACKGROUND -> {
                drawBusyBackground()
                drawMan()
                badge(good = false)
            }
            IdPhotoCopy.Art.SIZE -> {
                drawSizeTile()
            }
            IdPhotoCopy.Art.BLUR -> {
                fillBg(Col.Bg)
                val offsets = listOf(
                    Triple(-9f, 0f, 70), Triple(-5f, 0f, 110), Triple(-2f, 1f, 150),
                    Triple(0f, 0f, 210), Triple(3f, -1f, 150), Triple(6f, 0f, 100),
                    Triple(10f, 1f, 65)
                )
                for ((dx, dy, a) in offsets) {
                    translate(u(dx), u(dy)) {
                        withAlpha(a / 255f) { drawMan() }
                    }
                }
                badge(good = false)
            }
        }
    }
}

// --- Design space (96 dp) ----------------------------------------------------

private const val TILE = 96f
private const val CX = 48f
private const val CY = 44f
private const val RX = 30.5f
private const val RY = 31.2f
private const val STROKE = 2.30f
private const val STROKE_FINE = 1.55f

private object Col {
    val Skin = Color(0xFF8B5A3C)
    val SkinDeep = Color(0xFF6E432D)
    val SkinShadow = Color(0x28160E0C) // ~#28160C at ~40% — used as 40,22,12,110
    val Hair = Color(0xFF160E0A)
    val HairHi = Color(0xFF2A1C14)
    val Outline = Color(0xFF301E16)
    val EyeWhite = Color(0xFFF8F6F2)
    val Iris = Color(0xFF281810)
    val Brow = Color(0xFF1C120C)
    val Lip = Color(0xFF82443C)
    val Teeth = Color(0xFFFFFCF7)
    val Mouth = Color(0xFF583026)
    val Shirt = Color(0xFF245C96)
    val ShirtDk = Color(0xFF184474)
    val Collar = Color(0xFF306EAA)
    val Bg = Color(0xFFD9D9D9)
    val Guide = Color(0x5A8C8C94)
    val GlassFrame = Color(0xFF161618)
    val Glare = Color(0xE6FFFFFF)
    val TickGreen = Color(0xFF1B5E20)
    val CrossRed = Color(0xFFB71C1C)
    val BadgeFill = Color(0xFFFFFFFF)
    val Lens = Color(0x50B4D2E6)
}

private fun DrawScope.u(v: Float) = v * size.minDimension / TILE
private fun DrawScope.pt(x: Float, y: Float) = Offset(u(x), u(y))

private fun DrawScope.fillBg(color: Color) {
    drawRect(color)
}

private fun DrawScope.oval(x: Float, y: Float, w: Float, h: Float, fill: Color?, stroke: Color? = null, sw: Float = STROKE) {
    val tl = pt(x, y)
    val sz = Size(u(w), u(h))
    if (fill != null) drawOval(fill, topLeft = tl, size = sz)
    if (stroke != null) drawOval(stroke, topLeft = tl, size = sz, style = Stroke(width = u(sw)))
}

private fun DrawScope.rect(x: Float, y: Float, w: Float, h: Float, fill: Color?, stroke: Color? = null, sw: Float = STROKE, radius: Float = 0f) {
    val tl = pt(x, y)
    val sz = Size(u(w), u(h))
    if (radius > 0f) {
        val cr = CornerRadius(u(radius), u(radius))
        if (fill != null) drawRoundRect(fill, topLeft = tl, size = sz, cornerRadius = cr)
        if (stroke != null) drawRoundRect(stroke, topLeft = tl, size = sz, cornerRadius = cr, style = Stroke(width = u(sw)))
    } else {
        if (fill != null) drawRect(fill, topLeft = tl, size = sz)
        if (stroke != null) drawRect(stroke, topLeft = tl, size = sz, style = Stroke(width = u(sw)))
    }
}

private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, sw: Float) {
    drawLine(color, pt(x1, y1), pt(x2, y2), strokeWidth = u(sw), cap = StrokeCap.Round)
}

private fun DrawScope.poly(pts: List<Offset>, fill: Color? = null, stroke: Color? = null, sw: Float = STROKE) {
    if (pts.size < 2) return
    val path = Path().apply {
        moveTo(u(pts[0].x), u(pts[0].y))
        for (i in 1 until pts.size) lineTo(u(pts[i].x), u(pts[i].y))
        close()
    }
    if (fill != null) drawPath(path, fill)
    if (stroke != null) drawPath(path, stroke, style = Stroke(width = u(sw), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.polyline(pts: List<Offset>, color: Color, sw: Float) {
    if (pts.size < 2) return
    val path = Path().apply {
        moveTo(u(pts[0].x), u(pts[0].y))
        for (i in 1 until pts.size) lineTo(u(pts[i].x), u(pts[i].y))
    }
    drawPath(path, color, style = Stroke(width = u(sw), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.dashedLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, sw: Float = 1.05f, dash: Float = 3.2f, gap: Float = 2.2f) {
    val dx = x2 - x1
    val dy = y2 - y1
    val length = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / length
    val uy = dy / length
    var pos = 0f
    var drawing = true
    while (pos < length) {
        val span = if (drawing) dash else gap
        val a = pos
        val b = (pos + span).coerceAtMost(length)
        if (drawing) line(x1 + ux * a, y1 + uy * a, x1 + ux * b, y1 + uy * b, color, sw)
        drawing = !drawing
        pos += span
    }
}

private fun DrawScope.dashedEllipse(x: Float, y: Float, w: Float, h: Float, color: Color, sw: Float = 1.05f, dash: Float = 2.6f, gap: Float = 2.0f) {
    val n = 64
    val pts = (0 until n).map { i ->
        val a = (2.0 * PI * i / n).toFloat()
        Offset(x + w / 2 + (w / 2) * cos(a), y + h / 2 + (h / 2) * sin(a))
    }
    var acc = 0f
    var drawing = true
    val buf = mutableListOf(pts[0])
    for (i in 1..n) {
        val p0 = pts[i - 1]
        val p1 = pts[i % n]
        acc += hypot(p1.x - p0.x, p1.y - p0.y)
        buf.add(p1)
        val limit = if (drawing) dash else gap
        if (acc >= limit) {
            if (drawing && buf.size >= 2) polyline(buf.toList(), color, sw)
            drawing = !drawing
            acc = 0f
            buf.clear()
            buf.add(p1)
        }
    }
    if (drawing && buf.size >= 2) polyline(buf, color, sw)
}

private fun DrawScope.withAlpha(alpha: Float, block: DrawScope.() -> Unit) {
    // Layer with a uniform alpha; used for the BLUR tile's offset copies.
    val paint = androidx.compose.ui.graphics.Paint().apply { this.alpha = alpha }
    drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
    block()
    drawContext.canvas.restore()
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun qBez(p0: Offset, p1: Offset, p2: Offset, n: Int = 24): List<Offset> {
    return (0..n).map { i ->
        val t = i / n.toFloat()
        val u = 1 - t
        Offset(
            u * u * p0.x + 2 * u * t * p1.x + t * t * p2.x,
            u * u * p0.y + 2 * u * t * p1.y + t * t * p2.y
        )
    }
}

private fun cBez(p0: Offset, p1: Offset, p2: Offset, p3: Offset, n: Int = 24): List<Offset> {
    return (0..n).map { i ->
        val t = i / n.toFloat()
        val u = 1 - t
        Offset(
            u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x,
            u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y
        )
    }
}

private fun resample(pts: List<Offset>, step: Float = 1.55f): List<Offset> {
    if (pts.size < 2) return pts
    val out = mutableListOf(pts[0])
    var leftover = 0f
    for (i in 1 until pts.size) {
        val x0 = pts[i - 1].x
        val y0 = pts[i - 1].y
        val x1 = pts[i].x
        val y1 = pts[i].y
        val dx = x1 - x0
        val dy = y1 - y0
        val d = hypot(dx, dy)
        if (d < 1e-9f) continue
        var pos = step - leftover
        while (pos <= d + 1e-9f) {
            val t = pos / d
            out.add(Offset(x0 + dx * t, y0 + dy * t))
            pos += step
        }
        leftover = d - (pos - step)
    }
    return out
}

// Simple LCG so hair coils are stable (not Python's MT, so curl placement can differ slightly).
private class Rng(seed: Int) {
    private var s = seed.toLong() and 0xffffffffL
    fun next(): Float {
        s = (s * 1664525L + 1013904223L) and 0xffffffffL
        return s / 4294967296f
    }
    fun range(a: Float, b: Float) = a + (b - a) * next()
    fun int(n: Int) = (next() * n).toInt().coerceIn(0, n - 1)
}

private fun headPath(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float = 0f): List<Offset> {
    val t = turn
    val k = 0.5523f
    val rl = rx * (1.00f - 0.10f * t)
    val rr = rx * (1.00f + 0.14f * t)
    val ox = cx + rx * 0.06f * t
    val chinX = ox + rx * 0.16f * t
    val top = Offset(ox, cy - ry)
    val right = Offset(ox + rr, cy)
    val bot = Offset(chinX, cy + ry)
    val left = Offset(ox - rl, cy)
    val pts = mutableListOf<Offset>()
    pts += cBez(top, Offset(ox + k * rr, cy - ry), Offset(ox + rr, cy - k * ry), right)
    pts += cBez(right, Offset(ox + rr, cy + k * ry), Offset(chinX + k * rr, cy + ry), bot).drop(1)
    pts += cBez(bot, Offset(chinX - k * rl, cy + ry), Offset(ox - rl, cy + k * ry), left).drop(1)
    pts += cBez(left, Offset(ox - rl, cy - k * ry), Offset(ox - k * rl, cy - ry), top).drop(1)
    return pts
}

private fun almond(cx: Float, cy: Float, w: Float, h: Float, squint: Float = 0f): List<Offset> {
    val up = h * (1f - 0.55f * squint)
    val dn = h * (1f + 0.15f * squint)
    return cBez(Offset(cx - w, cy), Offset(cx - w * 0.45f, cy - up), Offset(cx + w * 0.45f, cy - up), Offset(cx + w, cy)) +
        cBez(Offset(cx + w, cy), Offset(cx + w * 0.45f, cy + dn), Offset(cx - w * 0.45f, cy + dn), Offset(cx - w, cy)).drop(1)
}

private fun DrawScope.shirtAndCollar(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float) {
    val neckTop = cy + ry * 0.78f
    val neckBot = cy + ry * 1.22f
    val neckW = rx * 0.42f
    val off = rx * 0.10f * turn
    oval(cx - rx * 1.55f + off * 0.4f, cy + ry * 1.00f, rx * 3.10f, ry * 1.55f, fill = Col.Shirt, stroke = Col.Outline, sw = STROKE)
    poly(
        listOf(
            Offset(cx - neckW + off * 0.3f, neckTop),
            Offset(cx + neckW + off * 0.3f, neckTop),
            Offset(cx + neckW * 0.95f + off * 0.3f, neckBot),
            Offset(cx - neckW * 0.95f + off * 0.3f, neckBot)
        ),
        fill = Col.Skin, stroke = Col.Outline, sw = STROKE
    )
    val vX = cx + off * 0.4f
    val vY = neckTop + (neckBot - neckTop) * 0.72f
    poly(
        listOf(
            Offset(vX - 1f, vY),
            Offset(cx - neckW * 1.15f + off * 0.2f, neckTop - 1.2f),
            Offset(cx - neckW * 1.55f + off * 0.2f, neckTop + 3.5f),
            Offset(cx - neckW * 0.70f + off * 0.3f, vY + 2f)
        ),
        fill = Col.Collar, stroke = Col.Outline, sw = STROKE_FINE
    )
    poly(
        listOf(
            Offset(vX + 1f, vY),
            Offset(cx + neckW * 1.15f + off * 0.2f, neckTop - 1.2f),
            Offset(cx + neckW * 1.55f + off * 0.2f, neckTop + 3.5f),
            Offset(cx + neckW * 0.70f + off * 0.3f, vY + 2f)
        ),
        fill = Col.Collar, stroke = Col.Outline, sw = STROKE_FINE
    )
    poly(
        listOf(
            Offset(vX - 1.2f, vY),
            Offset(vX + 1.2f, vY),
            Offset(vX + 1.6f, neckBot + 8f),
            Offset(vX - 1.6f, neckBot + 8f)
        ),
        fill = Col.ShirtDk
    )
}

private fun hairCapPath(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float, pad: Float = 4.2f): List<Offset> {
    val t = turn
    val L = -rx * (1.00f - 0.10f * t)
    val R = rx * (1.00f + 0.14f * t)
    val hl = cy - ry * 0.37f
    val tl = Offset(cx + L * 1.00f, cy - ry * 0.16f)
    val tr = Offset(cx + R * 1.00f, cy - ry * 0.16f)
    val top = cy - ry - pad
    val pts = mutableListOf<Offset>()
    pts += cBez(tl, Offset(cx + L * 1.12f, cy - ry * 0.62f), Offset(cx - rx * 0.62f, top + 0.6f), Offset(cx, top))
    pts += cBez(Offset(cx, top), Offset(cx + rx * 0.62f, top + 0.6f), Offset(cx + R * 1.12f, cy - ry * 0.62f), tr).drop(1)
    pts += qBez(tr, Offset(cx + rx * 0.28f + rx * 0.08f * t, hl + 0.8f), Offset(cx + rx * 0.06f * t, hl - 0.2f)).drop(1)
    pts += qBez(Offset(cx + rx * 0.06f * t, hl - 0.2f), Offset(cx - rx * 0.28f + rx * 0.08f * t, hl + 0.8f), tl).drop(1)
    return pts
}

private fun hairOuterArc(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float, pad: Float = 4.2f): List<Offset> {
    val t = turn
    val L = -rx * (1.00f - 0.10f * t)
    val R = rx * (1.00f + 0.14f * t)
    val tl = Offset(cx + L * 1.00f, cy - ry * 0.16f)
    val tr = Offset(cx + R * 1.00f, cy - ry * 0.16f)
    val top = cy - ry - pad
    val pts = mutableListOf<Offset>()
    pts += cBez(tl, Offset(cx + L * 1.12f, cy - ry * 0.62f), Offset(cx - rx * 0.62f, top + 0.6f), Offset(cx, top))
    pts += cBez(Offset(cx, top), Offset(cx + rx * 0.62f, top + 0.6f), Offset(cx + R * 1.12f, cy - ry * 0.62f), tr).drop(1)
    return pts
}

private fun DrawScope.shortHair(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float) {
    val cap = hairCapPath(cx, cy, rx, ry, turn, pad = 4.2f)
    poly(cap, fill = Col.Hair)
    val rng = Rng(21 + (turn * 50).toInt() + cx.toInt() + (cy * 3).toInt())
    val pts = resample(hairOuterArc(cx, cy, rx, ry, turn, 4.2f), step = 1.65f)
    for (p in pts) {
        val vx = p.x - cx
        val vy = p.y - (cy - 8f)
        val n = hypot(vx, vy).coerceAtLeast(1f)
        val ux = vx / n
        val uy = vy / n
        repeat(2) { k ->
            val rad = lerp(1.35f, 2.15f, rng.next())
            val ox = p.x + ux * lerp(0f, 1.25f, rng.next()) + rng.range(-0.4f, 0.4f)
            val oy = p.y + uy * lerp(0f, 1.25f, rng.next()) + rng.range(-0.35f, 0.35f)
            val col = if (k == 0 || rng.next() < 0.7f) Col.Hair else Col.HairHi
            oval(ox - rad, oy - rad * 0.92f, rad * 2, rad * 1.84f, fill = col)
        }
    }
    repeat(16) {
        val p = pts[rng.int(pts.size.coerceAtLeast(1))]
        val t = rng.range(0.18f, 0.50f)
        val ix = p.x * (1 - t) + cx * t
        val iy = p.y * (1 - t) + (cy - 10f) * t
        val rad = rng.range(1.0f, 1.7f)
        oval(ix - rad, iy - rad, rad * 2, rad * 2, fill = if (rng.next() < 0.4f) Col.HairHi else Col.Hair)
    }
    val hl = cy - ry * 0.37f
    for (i in 0..10) {
        val uu = i / 10f
        val x = lerp(cx - rx * (0.86f - 0.08f * turn), cx + rx * (0.86f + 0.12f * turn), uu)
        val y = hl + 0.8f * sin(uu * PI.toFloat())
        val rad = 1.15f + 0.25f * sin(uu * PI.toFloat())
        oval(x - rad, y - rad * 1.4f, rad * 2, rad * 2.2f, fill = Col.Hair)
    }
    val L = -rx * (1.00f - 0.10f * turn)
    val R = rx * (1.00f + 0.14f * turn)
    val sides = mutableListOf(Offset(cx + L * 0.99f, cy - ry * 0.14f))
    if (turn < 0.18f) sides.add(Offset(cx + R * 0.99f, cy - ry * 0.14f))
    for (s in sides) {
        for (k in 0..2) {
            val rad = 1.1f
            oval(s.x - rad, s.y + k * 1.55f - rad, rad * 2, rad * 2, fill = Col.Hair)
        }
    }
}

private fun DrawScope.ear(cx: Float, cy: Float, rx: Float, ry: Float, left: Boolean) {
    val s = if (left) -1f else 1f
    val ex = cx + s * (rx * 0.98f)
    val ey = cy + ry * 0.02f
    val w = rx * 0.26f
    val h = ry * 0.38f
    oval(ex - w / 2, ey - h / 2, w, h, fill = Col.SkinDeep, stroke = Col.Outline, sw = STROKE_FINE)
    oval(ex - w * 0.22f, ey - h * 0.12f, w * 0.36f, h * 0.40f, fill = null, stroke = Col.Outline, sw = 1.1f)
}

private fun DrawScope.drawEye(ex: Float, ey: Float, w: Float, h: Float, open: Boolean, squint: Float) {
    if (open) {
        poly(almond(ex, ey, w, h, squint), fill = Col.EyeWhite, stroke = Col.Outline, sw = 1.35f)
        val ir = minOf(w, h) * 0.92f
        oval(ex - ir, ey - ir * 0.92f, ir * 2, ir * 1.84f, fill = Col.Iris)
        oval(ex - ir * 0.15f, ey - ir * 0.45f, ir * 0.35f, ir * 0.35f, fill = Color(0xC8FFFFFF))
        polyline(
            cBez(
                Offset(ex - w, ey),
                Offset(ex - w * 0.4f, ey - h * (1f - 0.55f * squint)),
                Offset(ex + w * 0.4f, ey - h * (1f - 0.55f * squint)),
                Offset(ex + w, ey)
            ),
            Col.Outline, 1.5f
        )
    } else {
        polyline(
            cBez(Offset(ex - w * 1.05f, ey), Offset(ex - w * 0.3f, ey + h * 0.55f), Offset(ex + w * 0.3f, ey + h * 0.55f), Offset(ex + w * 1.05f, ey)),
            Col.Outline, 2.0f
        )
        polyline(
            cBez(Offset(ex - w * 1.05f, ey), Offset(ex - w * 0.3f, ey - h * 0.25f), Offset(ex + w * 0.3f, ey - h * 0.25f), Offset(ex + w * 1.05f, ey)),
            Col.Outline, 1.4f
        )
    }
}

private fun DrawScope.drawBrows(ex: Float, ey: Float, w: Float, h: Float, turnAdjust: Float = 0f) {
    val y = ey - h * 1.85f
    polyline(
        qBez(Offset(ex - w * 1.15f, y + 1.0f), Offset(ex + w * 0.05f + turnAdjust, y - 1.6f), Offset(ex + w * 1.15f, y + 0.8f)),
        Col.Brow, 2.05f
    )
}

private fun DrawScope.drawNose(nx: Float, ny: Float, rx: Float, turn: Float) {
    val tipX = nx + rx * 0.36f * turn
    val tipY = ny + 0.3f * turn
    polyline(
        qBez(Offset(nx - 0.15f, ny - 4.4f), Offset(tipX + 1.1f + 1.4f * turn, ny + 1.4f), Offset(tipX + 1.5f + 1.2f * turn, tipY + 3.0f)),
        Col.Outline, 1.4f
    )
    if (turn > 0.25f) {
        polyline(
            qBez(Offset(tipX - 0.4f, tipY + 2.4f), Offset(tipX + 1.6f + 1.2f * turn, tipY + 3.3f), Offset(tipX + 0.2f, tipY + 3.6f)),
            Col.Outline, 1.15f
        )
    }
}

private fun DrawScope.drawNeutralMouth(mx: Float, my: Float, w: Float) {
    polyline(qBez(Offset(mx - w, my), Offset(mx, my + 0.7f), Offset(mx + w, my)), Col.Mouth, 1.7f)
}

private fun DrawScope.drawSmile(mx: Float, my: Float, w: Float) {
    val hw = w * 1.22f
    val left = Offset(mx - hw, my - 2.05f)
    val right = Offset(mx + hw, my - 2.05f)
    val upper = qBez(left, Offset(mx, my - 0.15f), right)
    val lower = qBez(right, Offset(mx, my + 5.4f), left)
    poly(upper + lower.drop(1), fill = Col.Lip, stroke = Col.Outline, sw = 1.4f)
    polyline(qBez(left, Offset(mx, my + 0.55f), right), Col.Mouth, 1.2f)
    val teeth = qBez(Offset(mx - hw * 0.70f, my + 0.70f), Offset(mx, my + 0.15f), Offset(mx + hw * 0.70f, my + 0.70f)) +
        qBez(Offset(mx + hw * 0.70f, my + 0.70f), Offset(mx, my + 3.15f), Offset(mx - hw * 0.70f, my + 0.70f)).drop(1)
    poly(teeth, fill = Col.Teeth, stroke = Col.Outline, sw = 0.6f)
}

private fun DrawScope.faceShadow(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float) {
    val head = headPath(cx, cy, rx, ry, turn)
    val mid = cx + rx * 0.04f * turn
    val pts = mutableListOf(Offset(mid, cy - ry * 1.2f))
    for (p in head) if (p.x >= mid - 0.2f) pts.add(p)
    pts.add(Offset(mid, cy + ry * 1.1f))
    val headP = Path().apply {
        if (head.isNotEmpty()) {
            moveTo(u(head[0].x), u(head[0].y))
            for (i in 1 until head.size) lineTo(u(head[i].x), u(head[i].y))
            close()
        }
    }
    val shade = Path().apply {
        if (pts.size >= 3) {
            moveTo(u(pts[0].x), u(pts[0].y))
            for (i in 1 until pts.size) lineTo(u(pts[i].x), u(pts[i].y))
            close()
        }
    }
    clipPath(headP) {
        drawPath(shade, Color(0x6E28160C))
    }
}

private fun DrawScope.glasses(cx: Float, eyeY: Float, dx: Float, turn: Float) {
    val off = RX * 0.22f * turn
    val lw = 11.2f
    val lh = 8.0f
    val sw = 3.4f
    for ((sign, scale) in listOf(-1f to (1.0f - 0.06f * turn), 1f to (1.0f - 0.16f * maxOf(0f, turn)))) {
        val ex = cx + off + sign * dx * (1.0f - 0.18f * kotlin.math.abs(turn) * (if (sign == 1f) 1f else 0.3f))
        val ww = lw * scale
        val hh = lh * (0.96f + 0.04f * scale)
        rect(ex - ww, eyeY - hh * 0.72f, ww * 2, hh * 1.44f, fill = Col.Lens, stroke = Col.GlassFrame, sw = sw, radius = 2.4f)
    }
    line(cx + off - dx + lw * 0.15f, eyeY, cx + off + dx - lw * 0.25f, eyeY, Col.GlassFrame, 2.6f)
    line(cx + off - dx - lw, eyeY, cx + off - RX * 1.02f, eyeY - 1.0f, Col.GlassFrame, 2.4f)
    if (turn < 0.2f) {
        line(cx + off + dx + lw * 0.85f, eyeY, cx + off + RX * 1.02f, eyeY - 1.0f, Col.GlassFrame, 2.4f)
    }
    val gx = cx + off - dx
    line(gx - lw * 0.55f, eyeY - 2.2f, gx + lw * 0.40f, eyeY + 3.4f, Col.Glare, 3.6f)
    oval(cx + off + dx - 2.2f, eyeY - 3.4f, 3.4f, 2.6f, fill = Col.Glare)
}

private fun DrawScope.hat(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float) {
    val cap = Color(0xFF222226)
    val visor = Color(0xFF16161A)
    val off = rx * 0.08f * turn
    val bandY = cy - ry * 0.16f
    val top = cy - ry - 5.0f
    val cl = cx - rx * 0.90f + off
    val cr = cx + rx * 0.90f + off
    val crown = cBez(Offset(cl, bandY), Offset(cl - 1f, cy - ry * 0.65f), Offset(cx - rx * 0.38f + off, top), Offset(cx + off, top)) +
        cBez(Offset(cx + off, top), Offset(cx + rx * 0.38f + off, top), Offset(cr + 1f, cy - ry * 0.65f), Offset(cr, bandY)).drop(1) +
        listOf(Offset(cr, bandY + 1f), Offset(cl, bandY + 1f))
    poly(crown, fill = cap, stroke = Col.Outline, sw = STROKE)
    oval(cx - 1.8f + off, top - 0.6f, 3.6f, 2.4f, fill = Color(0xFF323236), stroke = Col.Outline, sw = 1.0f)
    val vw = rx * 0.92f
    val bill = qBez(Offset(cx - vw + off, bandY + 0.4f), Offset(cx + off, bandY - 1.2f), Offset(cx + vw + off, bandY + 0.4f)) +
        qBez(Offset(cx + vw + off, bandY + 0.4f), Offset(cx + off, bandY + 8.8f), Offset(cx - vw + off, bandY + 0.4f)).drop(1)
    poly(bill, fill = visor, stroke = Col.Outline, sw = STROKE)
}

private fun DrawScope.badge(good: Boolean, bx: Float = 80f, by: Float = 15.5f, br: Float = 11.5f) {
    val color = if (good) Col.TickGreen else Col.CrossRed
    oval(bx - br, by - br, br * 2, br * 2, fill = Col.BadgeFill, stroke = color, sw = 2.3f)
    if (good) {
        polyline(listOf(Offset(bx - 5.2f, by + 0.5f), Offset(bx - 1.3f, by + 5.0f), Offset(bx + 6.0f, by - 4.6f)), color, 2.5f)
    } else {
        line(bx - 4.6f, by - 4.6f, bx + 4.6f, by + 4.6f, color, 2.5f)
        line(bx + 4.6f, by - 4.6f, bx - 4.6f, by + 4.6f, color, 2.5f)
    }
}

private fun DrawScope.drawMan(
    smile: Boolean = false,
    eyesOpen: Boolean = true,
    withGlasses: Boolean = false,
    withHat: Boolean = false,
    withShadow: Boolean = false,
    turn: Float = 0f,
    cx: Float = CX,
    cy: Float = CY,
    rx: Float = RX,
    ry: Float = RY,
    withShirt: Boolean = true
) {
    if (withShirt) {
        shirtAndCollar(cx, cy, rx, ry, turn)
    } else {
        val off = rx * 0.10f * turn
        val neckW = rx * 0.42f
        poly(
            listOf(
                Offset(cx - neckW + off * 0.3f, cy + ry * 0.70f),
                Offset(cx + neckW + off * 0.3f, cy + ry * 0.70f),
                Offset(cx + neckW * 0.95f + off * 0.3f, cy + ry * 1.05f),
                Offset(cx - neckW * 0.95f + off * 0.3f, cy + ry * 1.05f)
            ),
            fill = Col.Skin, stroke = Col.Outline, sw = STROKE
        )
        oval(cx - neckW + off * 0.3f, (cy + ry * 1.05f) - neckW * 0.45f, neckW * 2, neckW * 0.9f, fill = Col.Skin)
    }
    ear(cx, cy, rx, ry, left = true)
    if (turn < 0.18f) ear(cx, cy, rx, ry, left = false)
    poly(headPath(cx, cy, rx, ry, turn), fill = Col.Skin, stroke = Col.Outline, sw = STROKE)
    if (!withHat) shortHair(cx, cy, rx, ry, turn)
    val mid = cx + rx * 0.34f * turn
    val eyeY = cy - ry * 0.08f
    val leftX = mid - rx * 0.40f * (1f - 0.08f * turn)
    val rightX = mid + rx * 0.38f * (1f - 0.50f * maxOf(0f, turn))
    val leftW = 6.8f
    val rightW = 6.8f * (1f - 0.40f * maxOf(0f, turn))
    val leftH = 3.8f
    val rightH = 3.8f * (1f - 0.22f * maxOf(0f, turn))
    val squint = if (smile) 0.42f else 0f
    drawEye(leftX, eyeY, leftW, leftH, open = eyesOpen, squint = squint)
    drawEye(rightX, eyeY, rightW, rightH, open = eyesOpen, squint = squint)
    drawBrows(leftX, eyeY, leftW, leftH)
    drawBrows(rightX, eyeY, rightW, rightH, turnAdjust = 0.6f * turn)
    drawNose(mid, cy + ry * 0.22f, rx, turn)
    val mouthY = cy + ry * 0.55f
    val mouthW = rx * 0.36f
    val mouthX = mid + rx * 0.04f * turn
    if (smile) drawSmile(mouthX, mouthY, mouthW) else drawNeutralMouth(mouthX, mouthY, mouthW)
    if (withGlasses) glasses(mid, eyeY, rightX - mid, turn)
    if (withHat) hat(cx, cy, rx, ry, turn)
    if (withShadow) faceShadow(cx, cy, rx, ry, turn)
}

private fun DrawScope.drawBusyBackground() {
    rect(0f, 0f, 96f, 96f, fill = Color(0xFFD6C8B2))
    rect(0f, 0f, 36f, 96f, fill = Color(0xFF842A32))
    for (row in -1..7) {
        for (col in 0..2) {
            val x = 2f + col * 12f
            val y = 2f + row * 14f + if (col % 2 == 0) 0f else 6f
            val fill = if ((row + col) % 2 == 0) Color(0xFFC69646) else Color(0xFF5A1C24)
            poly(
                listOf(Offset(x + 5f, y), Offset(x + 11f, y + 7f), Offset(x + 5f, y + 14f), Offset(x - 1f, y + 7f)),
                fill = fill
            )
        }
    }
    rect(34f, 0f, 3.2f, 96f, fill = Color(0xFF5A1C24))
    rect(64f, 8f, 5f, 88f, fill = Color(0xFF5C3A20), stroke = Col.Outline, sw = 1.1f)
    rect(89f, 8f, 5f, 88f, fill = Color(0xFF5C3A20), stroke = Col.Outline, sw = 1.1f)
    rect(64f, 8f, 30f, 5f, fill = Color(0xFF5C3A20), stroke = Col.Outline, sw = 1.1f)
    rect(69f, 13f, 20f, 62f, fill = Color(0xFFA0BCD2))
    rect(66f, 58f, 28f, 2.4f, fill = Color(0xFF3C2818))
    rect(68f, 44f, 5f, 14f, fill = Color(0xFF284682), stroke = Col.Outline, sw = 0.8f)
    rect(74f, 40f, 5f, 18f, fill = Color(0xFF8C3228), stroke = Col.Outline, sw = 0.8f)
    rect(80f, 46f, 4.5f, 12f, fill = Color(0xFFC8AA46), stroke = Col.Outline, sw = 0.8f)
    oval(85f, 48f, 7f, 10f, fill = Color(0xFF286E46), stroke = Col.Outline, sw = 0.8f)
    rect(86.5f, 56f, 4f, 2.2f, fill = Color(0xFF966E46))
}

private fun DrawScope.drawTiltTile() {
    fillBg(Col.Bg)
    val cx = CX
    val cy = CY
    val rx = RX
    val ry = RY
    val pivot = Offset(cx, cy + ry * 1.05f)
    oval(cx - rx * 1.55f, cy + ry * 1.00f, rx * 3.10f, ry * 1.55f, fill = Col.Shirt, stroke = Col.Outline, sw = STROKE)
    val neckW = rx * 0.42f
    oval(pivot.x - neckW, pivot.y - neckW * 0.50f, neckW * 2, neckW * 1.00f, fill = Col.Skin)
    rotate(-18f, pivot = pt(pivot.x, pivot.y)) {
        drawMan(withShirt = false)
    }
    val inner = neckW * 0.98f
    val outer = neckW * 1.62f
    val pts = mutableListOf<Offset>()
    var deg = 18
    while (deg <= 162) {
        val a = Math.toRadians(deg.toDouble()).toFloat()
        pts.add(Offset(pivot.x + outer * cos(a), pivot.y + outer * sin(a)))
        deg += 3
    }
    deg = 162
    while (deg >= 18) {
        val a = Math.toRadians(deg.toDouble()).toFloat()
        pts.add(Offset(pivot.x + inner * cos(a), pivot.y + inner * sin(a)))
        deg -= 3
    }
    poly(pts, fill = Col.Collar, stroke = Col.Outline, sw = STROKE_FINE)
    line(cx, pivot.y + inner, cx, pivot.y + outer + 7f, Col.ShirtDk, 2.0f)
    dashedLine(48f, 2f, 48f, 94f, Col.Guide, sw = 1.05f)
    val eyeY = CY - RY * 0.08f
    dashedLine(2f, eyeY, 94f, eyeY, Col.Guide, sw = 1.05f)
}

private fun DrawScope.drawSizeTile() {
    fillBg(Col.Bg)
    line(48f, 2f, 48f, 94f, Color(0xB4AAAAB0), 0.9f)
    val gh = 70f
    val gw = 50f
    for (halfCx in listOf(24f, 72f)) {
        dashedEllipse(halfCx - gw / 2, 48f - gh / 2 - 1f, gw, gh, Col.Guide, sw = 1.05f)
        val top = 48f - gh / 2 - 1f
        val bot = 48f + gh / 2 - 1f
        line(halfCx - 6f, top, halfCx + 6f, top, Col.Guide, 0.9f)
        line(halfCx - 6f, bot, halfCx + 6f, bot, Col.Guide, 0.9f)
    }
    clipRect(0f, 0f, u(48f), size.height) {
        translate(u(24f), u(49f)) {
            scale(0.38f, 0.38f, pivot = Offset.Zero) {
                translate(-u(CX), -u(CY)) {
                    drawMan()
                }
            }
        }
    }
    clipRect(u(48f), 0f, size.width, size.height) {
        drawMan(cx = 72f, cy = 50f, rx = RX * 1.85f, ry = RY * 1.92f)
    }
    badge(good = false, bx = 38.5f, by = 14.5f, br = 9.0f)
    badge(good = false, bx = 86.0f, by = 14.5f, br = 9.0f)
}
