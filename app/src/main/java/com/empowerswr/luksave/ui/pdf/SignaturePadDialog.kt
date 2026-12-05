package com.empowerswr.luksave.ui.pdf

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * What the pad hands back: the ink (transparent background, same size as the pad, nothing clipped)
 * and the pixel row of the "sign on the line" line in that image. The line itself is NOT in the bitmap.
 */
data class DrawnSignature(val bitmap: Bitmap, val lineY: Float?)

/** Where the signing line sits on the pad (fraction of the pad height from the top). */
private const val SIGN_LINE_FRACTION = 0.68f

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Dark ink, used both on screen and in the saved image. */
private val InkColor = Color(0xFF0A1030)

/**
 * Full-screen signing pad.
 *
 * - Always a plain white page with dark ink, whatever the phone's light/dark theme is.
 * - Uses the whole width of the screen (and most of its height).
 * - The returned bitmap is exactly as big as the drawing area (so nothing is cut off), has a
 *   TRANSPARENT background and dark ink, so it shows up on the white PDF page.
 *
 * - Turns the screen to landscape while open (and back afterwards). MainActivity declares
 *   android:configChanges for orientation, so turning does NOT restart the app or lose the worker's ticks.
 * - Shows a "Sign on the line" line; the PDF puts that line on the form's signature line.
 */
@Composable
fun SignaturePadDialog(
    onSignatureCaptured: (DrawnSignature) -> Unit,
    onDismiss: () -> Unit
) {
    // Landscape while the pad is open; put back whatever orientation the app had before.
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = previous }
    }

    // Every finger stroke, in the pad's own pixel coordinates.
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val strokePx = with(density) { 4.dp.toPx() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    "Sign on the line with your finger  ·  Sainem long laen",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.Black
                )
                Spacer(Modifier.height(4.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { padSize = it }
                            .background(Color.White, RoundedCornerShape(8.dp))
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset -> current = listOf(offset) },
                                    onDrag = { change, _ ->
                                        current = current + change.position
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (current.isNotEmpty()) strokes.add(current)
                                        current = emptyList()
                                    },
                                    onDragCancel = {
                                        if (current.isNotEmpty()) strokes.add(current)
                                        current = emptyList()
                                    }
                                )
                            }
                    ) {
                        // Faint border + signing line so the worker can see the area
                        drawRect(Color(0xFF9E9E9E), style = Stroke(width = 2f))
                        // The signing line (screen only, never saved): a clear line with a small x at its left.
                        val lineY = size.height * SIGN_LINE_FRACTION
                        val left = 24f + 40f
                        drawLine(Color(0xFF757575), Offset(left, lineY), Offset(size.width - 24f, lineY), strokeWidth = 3f)
                        val xs = 12f; val cx = 24f + 14f; val cy = lineY - xs - 4f
                        drawLine(Color(0xFF757575), Offset(cx - xs, cy - xs), Offset(cx + xs, cy + xs), strokeWidth = 3f)
                        drawLine(Color(0xFF757575), Offset(cx - xs, cy + xs), Offset(cx + xs, cy - xs), strokeWidth = 3f)
                        (strokes + listOf(current)).forEach { pts ->
                            if (pts.isEmpty()) return@forEach
                            val p = Path()
                            p.moveTo(pts[0].x, pts[0].y)
                            if (pts.size == 1) p.lineTo(pts[0].x + 0.1f, pts[0].y)
                            pts.drop(1).forEach { p.lineTo(it.x, it.y) }
                            drawPath(
                                p, InkColor,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                    // Label just under the line, at its left
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(start = 24.dp, top = maxHeight * SIGN_LINE_FRACTION + 4.dp)) {
                            Text("Sign on the line", color = Color(0xFF757575), style = MaterialTheme.typography.bodySmall)
                            Text("Sainem long laen", color = Color(0xFF9E9E9E), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color(0xFF616161)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                    ) { Text("Cancel") }
                    OutlinedButton(
                        onClick = { strokes.clear(); current = emptyList() },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color(0xFF616161)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                    ) { Text("Clear") }
                    Button(
                        enabled = strokes.isNotEmpty() && padSize.width > 0 && padSize.height > 0,
                        onClick = {
                            val bitmap = renderSignatureBitmap(strokes.toList(), padSize.width, padSize.height, strokePx)
                            onSignatureCaptured(DrawnSignature(bitmap, padSize.height * SIGN_LINE_FRACTION))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Use signature") }
                }
            }
        }
    }
}

/** Transparent bitmap, same size as the pad, dark ink. Nothing is clipped. */
private fun renderSignatureBitmap(strokes: List<List<Offset>>, w: Int, h: Int, strokePx: Float): Bitmap {
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint().apply {
        color = android.graphics.Color.rgb(10, 16, 48)
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        isAntiAlias = true
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    for (pts in strokes) {
        if (pts.isEmpty()) continue
        val p = AndroidPath()
        p.moveTo(pts[0].x, pts[0].y)
        if (pts.size == 1) p.lineTo(pts[0].x + 0.1f, pts[0].y)
        pts.drop(1).forEach { p.lineTo(it.x, it.y) }
        canvas.drawPath(p, paint)
    }
    return bitmap
}
