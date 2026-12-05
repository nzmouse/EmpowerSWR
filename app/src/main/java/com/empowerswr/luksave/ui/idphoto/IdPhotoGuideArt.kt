package com.empowerswr.luksave.ui.idphoto

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/** Simple Compose drawings for the Do / Don't guide — no image assets, no network. */
@Composable
fun IdPhotoGuideArt(kind: IdPhotoCopy.Art, modifier: Modifier = Modifier) {
    Canvas(modifier.size(96.dp)) {
        val goodBg = Color(0xFFD9D9D9)
        when (kind) {
            IdPhotoCopy.Art.BACKGROUND -> {
                // Good: plain light
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = false, eyesOpen = true)
            }
            IdPhotoCopy.Art.NEUTRAL, IdPhotoCopy.Art.LIGHT -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = false, eyesOpen = true)
            }
            IdPhotoCopy.Art.SMILE -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = true, eyesOpen = true)
            }
            IdPhotoCopy.Art.EYES -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = false, eyesOpen = false)
            }
            IdPhotoCopy.Art.GLASSES -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = false, eyesOpen = true, glasses = true)
            }
            IdPhotoCopy.Art.HAT -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63), smile = false, eyesOpen = true, hat = true)
            }
            IdPhotoCopy.Art.SIDE -> {
                drawRect(goodBg)
                rotate(18f, pivot = center) {
                    face(Color(0xFF8D6E63), smile = false, eyesOpen = true)
                }
            }
            IdPhotoCopy.Art.ONE_FACE -> {
                drawRect(goodBg)
                // two heads — don't
                face(Color(0xFF8D6E63), smile = false, eyesOpen = true, dx = -size.width * 0.16f, scale = 0.72f)
                face(Color(0xFF6D4C41), smile = false, eyesOpen = true, dx = size.width * 0.18f, scale = 0.72f)
            }
            IdPhotoCopy.Art.BLUR -> {
                drawRect(goodBg)
                face(Color(0xFF8D6E63).copy(alpha = 0.45f), smile = false, eyesOpen = true)
                face(Color(0xFF8D6E63).copy(alpha = 0.35f), smile = false, eyesOpen = true, dx = 4f, dy = 3f)
            }
        }
    }
}

private fun DrawScope.face(
    skin: Color,
    smile: Boolean,
    eyesOpen: Boolean,
    glasses: Boolean = false,
    hat: Boolean = false,
    dx: Float = 0f,
    dy: Float = 0f,
    scale: Float = 1f
) {
    val cx = center.x + dx
    val cy = center.y + dy + size.minDimension * 0.04f
    val r = size.minDimension * 0.28f * scale
    // shoulders
    drawOval(
        Color(0xFF1565C0),
        topLeft = Offset(cx - r * 1.5f, cy + r * 0.85f),
        size = Size(r * 3f, r * 1.6f)
    )
    drawCircle(skin, r, Offset(cx, cy))
    val eyeY = cy - r * 0.18f
    val eyeDx = r * 0.32f
    if (eyesOpen) {
        drawCircle(Color.White, r * 0.11f, Offset(cx - eyeDx, eyeY))
        drawCircle(Color.White, r * 0.11f, Offset(cx + eyeDx, eyeY))
        drawCircle(Color(0xFF3E2723), r * 0.055f, Offset(cx - eyeDx, eyeY))
        drawCircle(Color(0xFF3E2723), r * 0.055f, Offset(cx + eyeDx, eyeY))
    } else {
        drawLine(Color(0xFF3E2723), Offset(cx - eyeDx - r * 0.12f, eyeY), Offset(cx - eyeDx + r * 0.12f, eyeY), 3f, StrokeCap.Round)
        drawLine(Color(0xFF3E2723), Offset(cx + eyeDx - r * 0.12f, eyeY), Offset(cx + eyeDx + r * 0.12f, eyeY), 3f, StrokeCap.Round)
    }
    val mouthY = cy + r * 0.38f
    if (smile) {
        val p = Path().apply {
            moveTo(cx - r * 0.28f, mouthY - r * 0.04f)
            quadraticTo(cx, mouthY + r * 0.22f, cx + r * 0.28f, mouthY - r * 0.04f)
        }
        drawPath(p, Color(0xFF5D4037), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
    } else {
        drawLine(Color(0xFF5D4037), Offset(cx - r * 0.16f, mouthY), Offset(cx + r * 0.16f, mouthY), 3f, StrokeCap.Round)
    }
    if (glasses) {
        drawCircle(Color(0xFF212121), r * 0.18f, Offset(cx - eyeDx, eyeY), style = Stroke(3f))
        drawCircle(Color(0xFF212121), r * 0.18f, Offset(cx + eyeDx, eyeY), style = Stroke(3f))
        drawLine(Color(0xFF212121), Offset(cx - eyeDx + r * 0.18f, eyeY), Offset(cx + eyeDx - r * 0.18f, eyeY), 3f)
        // glare
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.07f, Offset(cx - eyeDx - r * 0.04f, eyeY - r * 0.05f))
    }
    if (hat) {
        drawOval(Color(0xFF212121), topLeft = Offset(cx - r * 1.15f, cy - r * 1.15f), size = Size(r * 2.3f, r * 0.7f))
        drawRect(Color(0xFF212121), topLeft = Offset(cx - r * 0.7f, cy - r * 1.45f), size = Size(r * 1.4f, r * 0.7f))
    }
}
