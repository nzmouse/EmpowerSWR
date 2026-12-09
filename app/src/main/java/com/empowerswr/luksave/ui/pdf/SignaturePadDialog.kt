package com.empowerswr.luksave.ui.pdf

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.empowerswr.luksave.PrefsHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * What the pad hands back: the ink (transparent background, same size as the pad, nothing clipped)
 * and the pixel row of the "sign on the line" line in that image. The line itself is NOT in the bitmap.
 */
data class DrawnSignature(val bitmap: Bitmap, val lineY: Float?)

/** Where the signing line sits on the pad (fraction of the pad height from the top). */
private const val SIGN_LINE_FRACTION = 0.68f

// Bislama beside the new English labels. Drafts for a native speaker to confirm are listed in the PR.
private const val LABEL_CHOOSE_TITLE = "Saved signature  ·  Saen we i stap"
private const val LABEL_CHOOSE_BODY = "Use your saved signature, or draw a new one.  ·  Usem saen we yu kipim, o sainem wan niufala."
private const val LABEL_USE_SAVED = "Use saved signature  ·  Usem saen we i stap"
private const val LABEL_DRAW_NEW = "Draw a new one  ·  Sainem wan niufala"
private const val LABEL_FORGET = "Forget saved signature  ·  Fogetem saen we i stap"
private const val LABEL_REMEMBER_TITLE = "Remember this signature?  ·  Kipim saen ia?"
private const val LABEL_REPLACE_TITLE = "Replace your saved signature?  ·  Jenisem saen we i stap?"
private const val LABEL_REMEMBER_BODY = "This signature will be put on the document.  ·  Bae saen ia i go long pepa ia."
private const val LABEL_REMEMBER = "Remember this signature  ·  Kipim saen ia"
private const val LABEL_REPLACE = "Replace saved signature  ·  Jenisem saen we i stap"
private const val LABEL_ONLY_THIS_DOCUMENT = "Only this document  ·  Pepa ia nomo"

private enum class PadStep { CHOOSE, DRAW }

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
 *
 * When this phone already has a signature for the logged-in worker, the worker can use it or draw again.
 * After a new drawing, remembering it is a separate choice. It is never saved on its own.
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

    val context = LocalContext.current
    val workerId = remember { PrefsHelper.getWorkerId(context)?.takeIf { it.isNotBlank() } }
    val storeDir = remember { SavedSignatureStore.directory(context.filesDir) }
    var hasSaved by remember {
        mutableStateOf(workerId != null && SavedSignatureStore.exists(storeDir, workerId))
    }
    var step by remember { mutableStateOf(if (hasSaved) PadStep.CHOOSE else PadStep.DRAW) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            if (step == PadStep.CHOOSE && workerId != null) {
                SavedSignatureChooser(
                    workerId = workerId,
                    dir = storeDir,
                    onUseSaved = onSignatureCaptured,
                    onDrawNew = { step = PadStep.DRAW },
                    onForgot = {
                        hasSaved = false
                        step = PadStep.DRAW
                    },
                    onDismiss = onDismiss
                )
            } else {
                SignatureDrawPad(
                    hasSaved = hasSaved,
                    workerId = workerId,
                    dir = storeDir,
                    onRemembered = { hasSaved = true },
                    onSignatureCaptured = onSignatureCaptured,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun SavedSignatureChooser(
    workerId: String,
    dir: File,
    onUseSaved: (DrawnSignature) -> Unit,
    onDrawNew: () -> Unit,
    onForgot: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val gate = remember { OneShot() }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var previewReady by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }

    LaunchedEffect(workerId) {
        val bmp = withContext(Dispatchers.IO) { previewOfSaved(dir, workerId) }
        preview = bmp
        previewReady = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(LABEL_CHOOSE_TITLE, style = MaterialTheme.typography.titleSmall, color = Color.Black)
        Spacer(Modifier.height(4.dp))
        Text(LABEL_CHOOSE_BODY, style = MaterialTheme.typography.bodySmall, color = Color(0xFF616161))
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight()
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.dp, Color(0xFF9E9E9E)), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                val shown = preview
                when {
                    shown != null -> Image(
                        bitmap = shown.asImageBitmap(),
                        contentDescription = "Saved signature",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    !previewReady -> CircularProgressIndicator(color = Color(0xFF0A1030))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !opening,
                    onClick = {
                        if (!gate.take()) return@Button
                        opening = true
                        scope.launch {
                            val drawn = withContext(Dispatchers.IO) { loadDrawnSignature(dir, workerId) }
                            if (drawn == null) {
                                withContext(Dispatchers.IO) { SavedSignatureStore.forget(dir, workerId) }
                                opening = false
                                onForgot()
                            } else {
                                onUseSaved(drawn)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { BilingualLabel(LABEL_USE_SAVED) }
                OutlinedButton(
                    enabled = !opening,
                    onClick = { if (gate.take()) onDrawNew() },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, Color(0xFF616161)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                ) { BilingualLabel(LABEL_DRAW_NEW) }
                TextButton(
                    enabled = !opening,
                    onClick = {
                        if (!gate.take()) return@TextButton
                        SavedSignatureStore.forget(dir, workerId)
                        onForgot()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF757575))
                ) {
                    Text(
                        LABEL_FORGET,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
                OutlinedButton(
                    enabled = !opening,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, Color(0xFF616161)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                ) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun SignatureDrawPad(
    hasSaved: Boolean,
    workerId: String?,
    dir: File,
    onRemembered: () -> Unit,
    onSignatureCaptured: (DrawnSignature) -> Unit,
    onDismiss: () -> Unit
) {
    // Every finger stroke, in the pad's own pixel coordinates.
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var pending by remember { mutableStateOf<DrawnSignature?>(null) }
    var saving by remember { mutableStateOf(false) }
    val gate = remember { OneShot() }
    val density = LocalDensity.current
    val strokePx = with(density) { 4.dp.toPx() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val remembering = pending != null

    // Back from the remember question returns to the drawing. It does not throw the signature away.
    BackHandler(enabled = remembering) {
        if (gate.taken) return@BackHandler
        pending = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            when {
                pending == null -> "Sign on the line with your finger  ·  Sainem long laen"
                hasSaved -> LABEL_REPLACE_TITLE
                else -> LABEL_REMEMBER_TITLE
            },
            style = MaterialTheme.typography.titleSmall,
            color = Color.Black
        )
        if (remembering) {
            Text(LABEL_REMEMBER_BODY, style = MaterialTheme.typography.bodySmall, color = Color(0xFF616161))
        }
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
                    .pointerInput(remembering) {
                        if (remembering) return@pointerInput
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
            if (!remembering) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(start = 24.dp, top = maxHeight * SIGN_LINE_FRACTION + 4.dp)) {
                        Text("Sign on the line", color = Color(0xFF757575), style = MaterialTheme.typography.bodySmall)
                        Text("Sainem long laen", color = Color(0xFF9E9E9E), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        if (pending == null) {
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
                        val drawn = DrawnSignature(bitmap, padSize.height * SIGN_LINE_FRACTION)
                        if (workerId == null) {
                            onSignatureCaptured(drawn)
                        } else {
                            pending = drawn
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Use signature") }
            }
        } else {
            val drawn = pending
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    enabled = drawn != null && !saving,
                    onClick = {
                        val ready = drawn ?: return@Button
                        if (!gate.take()) return@Button
                        val id = workerId
                        if (id == null) {
                            onSignatureCaptured(ready)
                            return@Button
                        }
                        saving = true
                        scope.launch {
                            val kept = try {
                                withContext(Dispatchers.IO) {
                                    val png = bitmapToPng(ready.bitmap)
                                    SavedSignatureStore.save(dir, id, png, ready.lineY)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                            if (kept) {
                                onRemembered()
                            } else {
                                Toast.makeText(context, "Could not save the signature on this phone  ·  No kipim saen long fon ia", Toast.LENGTH_SHORT).show()
                            }
                            onSignatureCaptured(ready)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { BilingualLabel(if (hasSaved) LABEL_REPLACE else LABEL_REMEMBER) }
                OutlinedButton(
                    enabled = drawn != null && !saving,
                    onClick = {
                        val ready = drawn ?: return@OutlinedButton
                        if (!gate.take()) return@OutlinedButton
                        onSignatureCaptured(ready)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, Color(0xFF616161)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                ) { BilingualLabel(LABEL_ONLY_THIS_DOCUMENT) }
            }
        }
    }
}

@Composable
private fun BilingualLabel(text: String) {
    Text(text, textAlign = TextAlign.Center)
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

/** Stops a second tap (or Back) from also accepting, before the next frame disables the buttons. */
private class OneShot {
    var taken: Boolean = false
        private set

    fun take(): Boolean {
        if (taken) return false
        taken = true
        return true
    }
}

private fun bitmapToPng(bitmap: Bitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

private fun loadDrawnSignature(dir: File, workerId: String): DrawnSignature? {
    val saved = SavedSignatureStore.load(dir, workerId) ?: return null
    val bitmap = decodePng(saved.png) ?: return null
    return DrawnSignature(bitmap, saved.lineY)
}

/** Ink only, for the chooser preview. The stored bitmap (and its lineY) is left unchanged. */
private fun previewOfSaved(dir: File, workerId: String): Bitmap? {
    val saved = SavedSignatureStore.load(dir, workerId) ?: return null
    val full = decodePng(saved.png) ?: return null
    return cropToInkForPreview(full)
}

/** No density scaling, so the saved line row still matches the bitmap. */
private fun decodePng(png: ByteArray): Bitmap? {
    val opts = BitmapFactory.Options().apply { inScaled = false }
    return BitmapFactory.decodeByteArray(png, 0, png.size, opts)
}

private fun cropToInkForPreview(bitmap: Bitmap): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return bitmap
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val bounds = PdfFormSigner.inkBounds(pixels, w, h) ?: return bitmap
    val pad = 12
    val left = maxOf(0, bounds[0] - pad)
    val top = maxOf(0, bounds[1] - pad)
    val right = minOf(w, bounds[2] + pad)
    val bottom = minOf(h, bounds[3] + pad)
    if (right - left < 1 || bottom - top < 1) return bitmap
    if (left == 0 && top == 0 && right == w && bottom == h) return bitmap
    val cropped = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    if (cropped != bitmap) bitmap.recycle()
    return cropped
}
