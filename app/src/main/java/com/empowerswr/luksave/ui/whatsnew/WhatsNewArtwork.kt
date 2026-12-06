package com.empowerswr.luksave.ui.whatsnew

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/*
 * Animated pictures for the walkthrough, drawn from shapes and Material icons only (no images, no Lottie).
 * Each one loops on a single 0..1 clock and shows its steps one after the other.
 */

/** Part of a 0..1 clock: 0 before [from], 1 after [to], a straight line between. */
internal fun part(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

/** Ease out with a small overshoot (a "pop"). */
internal fun backOut(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

internal fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t) * (1f - t)

/** The clock for one illustration: loops every [millis]. */
@Composable
internal fun rememberLoop(millis: Int): State<Float> =
    rememberInfiniteTransition(label = "whatsNewLoop").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
        label = "loop"
    )

/** The first [fraction] of a path. */
internal fun Path.trimmed(fraction: Float): Path {
    val measure = PathMeasure()
    measure.setPath(this, false)
    val out = Path()
    if (fraction > 0f) measure.getSegment(0f, measure.length * fraction.coerceAtMost(1f), out, true)
    return out
}

private fun DrawScope.drawIconAt(painter: Painter, center: Offset, sizePx: Float, color: Color, alpha: Float = 1f) {
    if (alpha <= 0f || sizePx <= 0f) return
    translate(center.x - sizePx / 2f, center.y - sizePx / 2f) {
        with(painter) { draw(Size(sizePx, sizePx), alpha, ColorFilter.tint(color)) }
    }
}

/** The picture for one feature. [size] is the square it is drawn in. */
@Composable
fun WhatsNewIllustration(art: WhatsNewArt, modifier: Modifier = Modifier, size: Dp = 260.dp) {
    Box(modifier.size(size)) {
        when (art) {
            WhatsNewArt.SIGN -> SignIllustration()
            WhatsNewArt.SUMMARY -> SummaryIllustration()
            WhatsNewArt.PHOTO -> PhotoIllustration()
            WhatsNewArt.CONTACT -> ContactIllustration()
            WhatsNewArt.SURVEY -> SurveyIllustration()
        }
    }
}

// ---------------------------------------------------------------------------------------------------- sign

@Composable
private fun SignIllustration() {
    val loop by rememberLoop(5200)
    val blue = MaterialTheme.colorScheme.primary
    val green = MaterialTheme.colorScheme.secondary
    val paper = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val penPainter = rememberVectorPainter(Icons.Default.Edit)
    val tickPainter = rememberVectorPainter(Icons.Default.Check)

    Canvas(Modifier.fillMaxSize()) {
        val w = this.size.width
        val h = this.size.height
        val fade = 1f - part(loop, 0.94f, 1f)           // everything fades out at the end of the loop
        val intro = backOut(part(loop, 0f, 0.1f))        // the page pops in

        // the page
        val pw = w * 0.64f
        val ph = h * 0.86f
        val left = (w - pw) / 2f
        val top = (h - ph) / 2f
        translate(0f, (1f - intro) * 30f) {
            drawRoundRect(Color.Black.copy(alpha = 0.10f * fade), Offset(left + 6f, top + 10f), Size(pw, ph), CornerRadius(22f))
            drawRoundRect(paper.copy(alpha = fade), Offset(left, top), Size(pw, ph), CornerRadius(22f))
            drawRoundRect(blue.copy(alpha = 0.5f * fade), Offset(left, top), Size(pw, ph), CornerRadius(22f), style = Stroke(3f))

            // heading and text lines
            drawRoundRect(blue.copy(alpha = fade), Offset(left + pw * 0.1f, top + ph * 0.07f), Size(pw * 0.5f, ph * 0.04f), CornerRadius(8f))
            for (i in 0..2) {
                drawRoundRect(
                    grey.copy(alpha = fade),
                    Offset(left + pw * 0.1f, top + ph * (0.15f + i * 0.055f)),
                    Size(pw * (0.8f - i * 0.12f), ph * 0.022f),
                    CornerRadius(6f)
                )
            }

            // two tick boxes, ticked one after the other
            for (i in 0..1) {
                val boxTop = top + ph * (0.36f + i * 0.13f)
                val boxLeft = left + pw * 0.1f
                val bs = pw * 0.14f
                drawRoundRect(blue.copy(alpha = fade), Offset(boxLeft, boxTop), Size(bs, bs), CornerRadius(6f), style = Stroke(4f))
                drawRoundRect(
                    grey.copy(alpha = fade),
                    Offset(boxLeft + bs * 1.5f, boxTop + bs * 0.35f),
                    Size(pw * 0.5f, ph * 0.022f),
                    CornerRadius(6f)
                )
                val t = backOut(part(loop, 0.14f + i * 0.12f, 0.22f + i * 0.12f))
                drawIconAt(tickPainter, Offset(boxLeft + bs / 2f, boxTop + bs / 2f), bs * 1.25f * t, green, fade)
            }

            // the signature: a loop and a flourish, drawn along the line with a pen
            val sigLeft = left + pw * 0.14f
            val sigBase = top + ph * 0.8f
            val sw = pw * 0.7f
            val sig = Path().apply {
                moveTo(sigLeft, sigBase)
                cubicTo(sigLeft + sw * 0.08f, sigBase - ph * 0.14f, sigLeft + sw * 0.2f, sigBase - ph * 0.1f, sigLeft + sw * 0.2f, sigBase - ph * 0.01f)
                cubicTo(sigLeft + sw * 0.2f, sigBase + ph * 0.05f, sigLeft + sw * 0.3f, sigBase - ph * 0.1f, sigLeft + sw * 0.4f, sigBase - ph * 0.04f)
                cubicTo(sigLeft + sw * 0.5f, sigBase + ph * 0.02f, sigLeft + sw * 0.5f, sigBase - ph * 0.1f, sigLeft + sw * 0.62f, sigBase - ph * 0.05f)
                cubicTo(sigLeft + sw * 0.75f, sigBase, sigLeft + sw * 0.85f, sigBase - ph * 0.06f, sigLeft + sw, sigBase - ph * 0.02f)
            }
            val drawn = easeOut(part(loop, 0.45f, 0.8f))
            drawLine(grey.copy(alpha = fade), Offset(sigLeft, sigBase + ph * 0.04f), Offset(sigLeft + sw, sigBase + ph * 0.04f), 3f)
            drawPath(
                sig.trimmed(drawn), ink.copy(alpha = fade), style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // the pen follows the end of the line
            if (drawn in 0.001f..0.999f) {
                val m = PathMeasure().also { it.setPath(sig, false) }
                val tip = m.getPosition(m.length * drawn)
                rotate(-35f, tip) {
                    drawIconAt(penPainter, Offset(tip.x + 14f, tip.y - 22f), pw * 0.2f, blue, fade)
                }
            }
        }

        // "sent" badge pops on the corner of the page
        val badge = backOut(part(loop, 0.84f, 0.92f))
        val bc = Offset(left + pw * 0.98f, top + ph * 0.04f)
        drawCircle(green.copy(alpha = fade), radius = pw * 0.15f * badge, center = bc)
        drawIconAt(tickPainter, bc, pw * 0.2f * badge, Color.White, fade)
    }
}

// ------------------------------------------------------------------------------------------------- summary

@Composable
private fun SummaryIllustration() {
    val loop by rememberLoop(5600)
    val blue = MaterialTheme.colorScheme.primary
    val green = MaterialTheme.colorScheme.secondary
    val card = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.outlineVariant
    val book = rememberVectorPainter(Icons.AutoMirrored.Filled.MenuBook)
    val placeP = rememberVectorPainter(Icons.Default.Place)
    val calP = rememberVectorPainter(Icons.Default.CalendarMonth)
    val payP = rememberVectorPainter(Icons.Default.Payments)
    val icons = listOf(placeP, calP, payP)
    val colors = listOf(blue, green, blue)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = 1f - part(loop, 0.94f, 1f)

        // the book badge on top
        val bookPop = backOut(part(loop, 0f, 0.1f))
        val bookC = Offset(w / 2f, h * 0.12f)
        drawCircle(green.copy(alpha = 0.18f * fade), radius = w * 0.1f * bookPop, center = bookC)
        drawIconAt(book, bookC, w * 0.13f * bookPop, green, fade)

        // three cards slide in from the right, one after the other
        val cardW = w * 0.82f
        val cardH = h * 0.2f
        for (i in 0..2) {
            val t = easeOut(part(loop, 0.12f + i * 0.2f, 0.28f + i * 0.2f))
            val x = (w - cardW) / 2f + (1f - t) * w * 0.6f
            val y = h * 0.26f + i * (cardH + h * 0.04f)
            val a = t * fade
            drawRoundRect(Color.Black.copy(alpha = 0.08f * a), Offset(x + 4f, y + 8f), Size(cardW, cardH), CornerRadius(26f))
            drawRoundRect(card.copy(alpha = a), Offset(x, y), Size(cardW, cardH), CornerRadius(26f))
            drawRoundRect(colors[i].copy(alpha = 0.45f * a), Offset(x, y), Size(cardW, cardH), CornerRadius(26f), style = Stroke(3f))
            // the icon circle: the pin bounces on the first card
            val bounce = if (i == 0) -kotlin.math.abs(sin(loop * 2f * PI.toFloat() * 3f)) * 10f * part(loop, 0.3f, 0.34f) else 0f
            val ic = Offset(x + cardH * 0.55f, y + cardH / 2f)
            drawCircle(colors[i].copy(alpha = 0.16f * a), radius = cardH * 0.34f, center = ic)
            drawIconAt(icons[i], Offset(ic.x, ic.y + bounce), cardH * 0.4f, colors[i], a)
            // text bars
            drawRoundRect(colors[i].copy(alpha = 0.8f * a), Offset(x + cardH * 1.1f, y + cardH * 0.28f), Size(cardW * 0.42f, cardH * 0.14f), CornerRadius(8f))
            drawRoundRect(grey.copy(alpha = a), Offset(x + cardH * 1.1f, y + cardH * 0.55f), Size(cardW * 0.55f, cardH * 0.11f), CornerRadius(8f))
        }
    }
}

// --------------------------------------------------------------------------------------------------- photo

@Composable
private fun PhotoIllustration() {
    val loop by rememberLoop(5400)
    val blue = MaterialTheme.colorScheme.primary
    val green = MaterialTheme.colorScheme.secondary
    val paper = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.outlineVariant
    val tick = rememberVectorPainter(Icons.Default.Check)
    val cam = rememberVectorPainter(Icons.Default.CameraAlt)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = 1f - part(loop, 0.94f, 1f)
        val pop = backOut(part(loop, 0f, 0.1f))

        // 35 x 45 frame
        val fh = h * 0.8f
        val fw = fh * 35f / 45f
        val left = (w - fw) / 2f - w * 0.06f
        val top = (h - fh) / 2f
        translate(0f, (1f - pop) * 30f) {
            drawRoundRect(paper.copy(alpha = fade), Offset(left, top), Size(fw, fh), CornerRadius(20f))
            drawRoundRect(blue.copy(alpha = 0.55f * fade), Offset(left, top), Size(fw, fh), CornerRadius(20f), style = Stroke(4f))

            // head and shoulders
            val headC = Offset(left + fw / 2f, top + fh * 0.4f)
            val headR = fw * 0.24f
            val shoulders = Path().apply {
                moveTo(left + fw * 0.12f, top + fh * 0.97f)
                cubicTo(left + fw * 0.12f, top + fh * 0.66f, left + fw * 0.3f, top + fh * 0.62f, left + fw / 2f, top + fh * 0.62f)
                cubicTo(left + fw * 0.7f, top + fh * 0.62f, left + fw * 0.88f, top + fh * 0.66f, left + fw * 0.88f, top + fh * 0.97f)
                close()
            }
            drawPath(shoulders, blue.copy(alpha = 0.28f * fade))
            drawCircle(blue.copy(alpha = 0.4f * fade), headR, headC)
            // two eyes and a calm mouth
            drawCircle(paper.copy(alpha = fade), headR * 0.12f, Offset(headC.x - headR * 0.4f, headC.y - headR * 0.1f))
            drawCircle(paper.copy(alpha = fade), headR * 0.12f, Offset(headC.x + headR * 0.4f, headC.y - headR * 0.1f))
            drawLine(
                paper.copy(alpha = fade), Offset(headC.x - headR * 0.3f, headC.y + headR * 0.45f),
                Offset(headC.x + headR * 0.3f, headC.y + headR * 0.45f), 5f, StrokeCap.Round
            )
            // dashed face guide
            drawOval(
                green.copy(alpha = 0.9f * fade),
                Offset(headC.x - fw * 0.3f, headC.y - fh * 0.2f), Size(fw * 0.6f, fh * 0.4f),
                style = Stroke(4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f)))
            )

            // the scan line goes down and back up
            val scan = part(loop, 0.18f, 0.6f)
            if (scan in 0.001f..0.999f) {
                val pos = if (scan < 0.5f) scan * 2f else (1f - scan) * 2f
                val y = top + fh * (0.06f + 0.88f * pos)
                drawLine(green.copy(alpha = fade), Offset(left + 8f, y), Offset(left + fw - 8f, y), 7f, StrokeCap.Round)
                drawRect(green.copy(alpha = 0.12f * fade), Offset(left + 8f, y - fh * 0.05f), Size(fw - 16f, fh * 0.05f))
            }
        }

        // checks appear beside the frame: face, light, sharp
        val cx = left + fw + w * 0.11f
        for (i in 0..2) {
            val t = backOut(part(loop, 0.62f + i * 0.08f, 0.7f + i * 0.08f))
            val c = Offset(cx, top + fh * (0.22f + i * 0.28f))
            drawCircle(green.copy(alpha = fade), w * 0.065f * t, c)
            drawIconAt(tick, c, w * 0.09f * t, Color.White, fade)
        }

        // camera badge, bottom left of the frame, pulses
        val pulse = 1f + 0.08f * sin(loop * 2f * PI.toFloat() * 4f)
        val cc = Offset(left + fw * 0.04f, top + fh * 0.97f)
        drawCircle(blue.copy(alpha = fade), w * 0.1f * pulse * pop, cc)
        drawIconAt(cam, cc, w * 0.12f * pulse * pop, Color.White, fade)
        // corner marks like a camera viewfinder
        val m = 22f
        for ((dx, dy) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)) {
            val px = left + dx * fw
            val py = top + dy * fh
            val sx = if (dx == 0f) 1f else -1f
            val sy = if (dy == 0f) 1f else -1f
            drawLine(grey.copy(alpha = fade), Offset(px - sx * 10f, py - sy * 10f), Offset(px - sx * 10f + sx * m, py - sy * 10f), 3f, StrokeCap.Round)
            drawLine(grey.copy(alpha = fade), Offset(px - sx * 10f, py - sy * 10f), Offset(px - sx * 10f, py - sy * 10f + sy * m), 3f, StrokeCap.Round)
        }
    }
}

// ------------------------------------------------------------------------------------------------ contact

@Composable
private fun ContactIllustration() {
    val loop by rememberLoop(5200)
    val blue = MaterialTheme.colorScheme.primary
    val green = MaterialTheme.colorScheme.secondary
    val paper = MaterialTheme.colorScheme.surface
    val ring = rememberVectorPainter(Icons.Default.Phone)
    val bubbles: List<ImageVector> = listOf(Icons.AutoMirrored.Filled.Chat, Icons.Default.Videocam, Icons.Default.ThumbUp, Icons.Default.Forum)
    val painters = bubbles.map { rememberVectorPainter(it) }
    val tick = rememberVectorPainter(Icons.Default.Check)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = 1f - part(loop, 0.94f, 1f)
        val centre = Offset(w / 2f, h / 2f)

        // the phone, shaking a little like a ring
        val shake = sin(loop * 2f * PI.toFloat() * 7f) * 6f * (1f - part(loop, 0.1f, 0.4f))
        val pw = w * 0.3f
        val ph = h * 0.52f
        val pop = backOut(part(loop, 0f, 0.1f))
        rotate(shake, centre) {
            drawRoundRect(blue.copy(alpha = fade), Offset(centre.x - pw / 2f, centre.y - ph / 2f), Size(pw, ph), CornerRadius(34f))
            drawRoundRect(
                paper.copy(alpha = fade), Offset(centre.x - pw * 0.42f, centre.y - ph * 0.42f), Size(pw * 0.84f, ph * 0.84f), CornerRadius(22f)
            )
            drawIconAt(ring, centre, pw * 0.5f * pop, green, fade)
        }

        // four bubbles pop up around the phone, each joined to it by a line that grows
        val spots = listOf(Offset(0.2f, 0.2f), Offset(0.8f, 0.2f), Offset(0.2f, 0.8f), Offset(0.8f, 0.8f))
        for (i in 0..3) {
            val start = 0.18f + i * 0.13f
            val grow = easeOut(part(loop, start, start + 0.1f))
            val t = backOut(part(loop, start + 0.04f, start + 0.16f))
            val target = Offset(spots[i].x * w, spots[i].y * h)
            val dir = target - centre
            val from = centre + dir * 0.35f
            val to = from + (target - from) * grow
            drawLine(blue.copy(alpha = 0.35f * fade), from, to, 5f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            val color = if (i % 2 == 0) green else blue
            drawCircle(color.copy(alpha = fade), w * 0.1f * t, target)
            drawIconAt(painters[i], target, w * 0.11f * t, Color.White, fade)
        }

        // a small tick: "sent to Empower to be checked"
        val ok = backOut(part(loop, 0.78f, 0.88f))
        val oc = Offset(centre.x + pw * 0.5f, centre.y + ph * 0.5f)
        drawCircle(green.copy(alpha = fade), w * 0.075f * ok, oc)
        drawIconAt(tick, oc, w * 0.1f * ok, Color.White, fade)
    }
}

// ------------------------------------------------------------------------------------------------- survey

/** A survey sheet: each question gets an answer ticked in turn, then a green "sent" badge pops up. */
@Composable
private fun SurveyIllustration() {
    val loop by rememberLoop(5200)
    val blue = MaterialTheme.colorScheme.primary
    val green = MaterialTheme.colorScheme.secondary
    val paper = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.outlineVariant
    val tick = rememberVectorPainter(Icons.Default.Check)
    val vote = rememberVectorPainter(Icons.Default.HowToVote)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = 1f - part(loop, 0.94f, 1f)
        val intro = backOut(part(loop, 0f, 0.1f))

        val pw = w * 0.64f
        val ph = h * 0.86f
        val left = (w - pw) / 2f
        val top = (h - ph) / 2f
        translate(0f, (1f - intro) * 30f) {
            drawRoundRect(Color.Black.copy(alpha = 0.10f * fade), Offset(left + 6f, top + 10f), Size(pw, ph), CornerRadius(22f))
            drawRoundRect(paper.copy(alpha = fade), Offset(left, top), Size(pw, ph), CornerRadius(22f))
            drawRoundRect(blue.copy(alpha = 0.5f * fade), Offset(left, top), Size(pw, ph), CornerRadius(22f), style = Stroke(3f))
            // heading
            drawRoundRect(blue.copy(alpha = fade), Offset(left + pw * 0.1f, top + ph * 0.07f), Size(pw * 0.55f, ph * 0.045f), CornerRadius(8f))

            // three questions, each with three answer circles; one answer per question is picked in turn
            val picks = listOf(1, 0, 2)
            for (q in 0..2) {
                val qy = top + ph * (0.2f + q * 0.24f)
                drawRoundRect(grey.copy(alpha = fade), Offset(left + pw * 0.1f, qy), Size(pw * 0.7f, ph * 0.03f), CornerRadius(6f))
                val start = 0.15f + q * 0.17f
                for (a in 0..2) {
                    val c = Offset(left + pw * (0.2f + a * 0.3f), qy + ph * 0.1f)
                    val r = pw * 0.065f
                    drawCircle(grey.copy(alpha = fade), r, c, style = Stroke(4f))
                    if (a == picks[q]) {
                        val t = backOut(part(loop, start, start + 0.1f))
                        drawCircle(green.copy(alpha = fade), r * t, c)
                        drawIconAt(tick, c, r * 1.4f * t, Color.White, fade)
                    }
                }
            }
        }

        // the "sent" badge pops in at the bottom right corner of the sheet
        val ok = backOut(part(loop, 0.72f, 0.84f))
        val oc = Offset(left + pw, top + ph)
        drawCircle(blue.copy(alpha = fade), w * 0.1f * ok, oc)
        drawIconAt(vote, oc, w * 0.12f * ok, Color.White, fade)
    }
}
