package com.empowerswr.luksave.ui.pdf

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import kotlin.math.roundToInt

/**
 * Manual placement, for a document with no signature box of its own (no signature field, no entry in [KnownForms]).
 *
 *  - All pages of the document in one scrolling list (vertical scroll; zoom buttons, then scroll sideways).
 *  - The worker's signature is a stamp they press and DRAG to the right place and let go. Drag again to move it.
 *    Near the top or bottom edge the page scrolls by itself while dragging.
 *  - "Bigger" / "Smaller" resize the stamp. "Place here" confirms.
 *
 * Where the stamp lands is kept as page number + fraction of the page picture (the picture is the page exactly as shown,
 * so zoom, scroll and screen density do not matter). [PlacementMath] turns that into PDF coordinates, including page
 * rotation, when the signed copy is written.
 */
@Composable
fun ManualPlacementDialog(
    file: File,
    startPage: Int,
    isSignature: Boolean,
    stamp: Bitmap?,
    onPlaced: (page: Int, shown: PlacementMath.Shown) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val source = remember(file) { runCatching { PageSource(file) }.getOrNull() }
    DisposableEffect(source) { onDispose { source?.closeWhenIdle() } }

    var sizes by remember { mutableStateOf<List<Pair<Float, Float>>?>(null) }   // page size in points, as shown
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(source) {
        if (source == null) { error = "Could not open this document."; return@LaunchedEffect }
        val s = runCatching { source.sizes() }.getOrNull()
        if (s.isNullOrEmpty()) error = "Could not show this document." else sizes = s
    }

    val zoomSteps = remember { listOf(1f, 1.5f, 2f, 3f) }
    var zoomIdx by remember { mutableIntStateOf(0) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val listState = rememberLazyListState()
    val hState = rememberScrollState()
    val contentWidthPx = viewport.width * zoomSteps[zoomIdx]

    val aspect = if (isSignature && stamp != null && stamp.width > 0) stamp.height.toFloat() / stamp.width else 1f
    var widthPt by remember { mutableFloatStateOf(if (isSignature && stamp != null) PlacementMath.defaultSignatureWidthPt(stamp.width, stamp.height) else PlacementMath.TICK_SIZE_PT) }
    var anchor by remember { mutableStateOf<Anchor?>(null) }        // where the stamp is on the document (centre)
    var dragCentre by remember { mutableStateOf<Offset?>(null) }    // while dragging: centre in the viewport (pixels)

    fun pagePt(i: Int): Pair<Float, Float> = sizes?.getOrNull(i) ?: (595f to 842f)

    /** Keeps the whole stamp on the page, and turns a viewport point into an anchor on the page under it. */
    fun anchorAt(c: Offset): Anchor? {
        val items = listState.layoutInfo.visibleItemsInfo
        if (items.isEmpty() || contentWidthPx <= 0f) return null
        val item = items.firstOrNull { c.y >= it.offset && c.y < it.offset + it.size }
            ?: items.minByOrNull { minOf(kotlin.math.abs(c.y - it.offset), kotlin.math.abs(c.y - (it.offset + it.size))) }
            ?: return null
        val (pw, ph) = pagePt(item.index)
        val fx = (c.x + hState.value) / contentWidthPx
        val fy = (c.y - item.offset) / item.size.toFloat()
        val (cx, cy) = PlacementMath.clampCentre(fx, fy, pw, ph, minOf(widthPt, pw), minOf(widthPt * aspect, ph))
        return Anchor(item.index, cx, cy)
    }

    // First view: the page being looked at, stamp in the middle of the screen.
    LaunchedEffect(sizes, viewport) {
        val s = sizes ?: return@LaunchedEffect
        if (viewport.width == 0 || anchor != null) return@LaunchedEffect
        val start = startPage.coerceIn(0, s.size - 1)
        listState.scrollToItem(start)
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.index == start } }.first { it }
        anchor = anchorAt(Offset(viewport.width / 2f, viewport.height / 2f))
    }

    // While dragging near the top / bottom / sides of the document, scroll it.
    val dragging = dragCentre != null
    LaunchedEffect(dragging) {
        val edge = with(density) { 90.dp.toPx() }
        val step = with(density) { 10.dp.toPx() }
        while (dragging) {
            val c = dragCentre
            if (c != null) {
                val dy = when { c.y < edge -> -step; c.y > viewport.height - edge -> step; else -> 0f }
                val dx = when { c.x < edge -> -step; c.x > viewport.width - edge -> step; else -> 0f }
                if (dy != 0f) listState.scrollBy(dy)
                if (dx != 0f) hState.scrollBy(dx)
            }
            delay(16)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                // ---- instruction (blue bar also fills the status-bar area, text sits below it)
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        if (isSignature) "Drag your signature to where you sign" else "Drag the tick to where it goes",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        "Scroll to the page. Hold the signature and drag it. Then press Place here.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary
                    )
                }

                // ---- the document
                Box(
                    Modifier.weight(1f).fillMaxWidth().background(Color(0xFFE0E0E0)).onSizeChanged { viewport = it }
                ) {
                    val list = sizes
                    if (list == null || source == null || viewport.width == 0) {
                        Text(error ?: "Loading...", Modifier.align(Alignment.Center).padding(24.dp), style = MaterialTheme.typography.titleMedium)
                    } else {
                        Box(Modifier.fillMaxSize().horizontalScroll(hState)) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.width(with(density) { contentWidthPx.toDp() }).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(list.size) { i ->
                                    val (pw, ph) = list[i]
                                    val wPx = contentWidthPx.roundToInt().coerceAtLeast(1)
                                    val hPx = (contentWidthPx * ph / pw).roundToInt().coerceAtLeast(1)
                                    PageView(source, i, list.size, wPx, hPx)
                                }
                            }
                        }
                        StampOverlay(
                            listState = listState, hState = hState, anchor = anchor, dragCentre = dragCentre,
                            contentWidthPx = contentWidthPx, pagePt = ::pagePt, widthPt = widthPt, aspect = aspect,
                            isSignature = isSignature, stamp = stamp,
                            onDragStart = { c -> dragCentre = c },
                            onDragBy = { d ->
                                dragCentre = dragCentre?.let {
                                    Offset((it.x + d.x).coerceIn(0f, viewport.width.toFloat()), (it.y + d.y).coerceIn(0f, viewport.height.toFloat()))
                                }
                            },
                            onDrop = {
                                dragCentre?.let { c -> anchorAt(c)?.let { anchor = it } }
                                dragCentre = null
                            },
                            onShowStamp = { a -> scope.launch { listState.scrollToItem(a.page) } }
                        )
                        // page number
                        val first = listState.firstVisibleItemIndex
                        Surface(
                            color = Color(0xCC000000), shape = MaterialTheme.shapes.small,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        ) {
                            Text("Page ${first + 1} of ${list.size}", color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 14.sp)
                        }
                        // zoom
                        Column(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FloatingActionButton(onClick = { if (zoomIdx < zoomSteps.size - 1) zoomIdx++ }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.ZoomIn, "Zoom in")
                            }
                            FloatingActionButton(onClick = { if (zoomIdx > 0) zoomIdx-- }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.ZoomOut, "Zoom out")
                            }
                        }
                    }
                }

                // ---- buttons
                Surface(tonalElevation = 4.dp, shadowElevation = 4.dp) {
                    Column(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { resize(0.8f, anchor, aspect, ::pagePt, widthPt) { w, a -> widthPt = w; anchor = a } },
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Smaller") }
                            OutlinedButton(
                                onClick = { resize(1.25f, anchor, aspect, ::pagePt, widthPt) { w, a -> widthPt = w; anchor = a } },
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) { Text("Bigger") }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancel", fontSize = 18.sp) }
                            Button(
                                enabled = anchor != null && dragCentre == null,
                                onClick = {
                                    anchor?.let { a ->
                                        Timber.i("Manual placement: page ${a.page} at (${a.fx}, ${a.fy}), width ${widthPt}pt")
                                        onPlaced(a.page, PlacementMath.Shown(a.fx, a.fy, widthPt, widthPt * aspect))
                                    }
                                },
                                modifier = Modifier.weight(2f).height(56.dp)
                            ) { Text("Place here", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}

/** Where the stamp is on the document: page (0-based) and the stamp centre as a fraction of the page picture. */
private data class Anchor(val page: Int, val fx: Float, val fy: Float)

/** Stamp width x [factor], kept between a small size and most of the page width; the centre is moved to keep it on the page. */
private fun resize(factor: Float, anchor: Anchor?, aspect: Float, pagePt: (Int) -> Pair<Float, Float>, widthPt: Float, apply: (Float, Anchor?) -> Unit) {
    val pw = pagePt(anchor?.page ?: 0).first
    val ph = pagePt(anchor?.page ?: 0).second
    val maxW = minOf(pw * 0.9f, ph * 0.9f / aspect.coerceAtLeast(0.05f), 420f)
    val w = (widthPt * factor).coerceIn(minOf(36f, maxW), maxW)
    val a = anchor?.let {
        val (cx, cy) = PlacementMath.clampCentre(it.fx, it.fy, pw, ph, w, w * aspect)
        it.copy(fx = cx, fy = cy)
    }
    apply(w, a)
}

/** One page of the document as a picture (drawn when it scrolls into view, dropped when it scrolls away). */
@Composable
private fun PageView(source: PageSource, index: Int, count: Int, widthPx: Int, heightPx: Int) {
    val density = LocalDensity.current
    var bmp by remember(index, widthPx) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(index, widthPx) { bmp = source.render(index, minOf(widthPx, 1600)) }
    Box(
        Modifier
            .width(with(density) { widthPx.toDp() })
            .height(with(density) { heightPx.toDp() })
            .background(Color.White)
            .border(1.dp, Color(0xFFB0B0B0))
    ) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), "Page ${index + 1} of $count", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        else CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}

/**
 * The draggable stamp, drawn over the document at the place its anchor has on screen (it follows the page when the
 * worker scrolls or zooms). While being dragged it sits under the finger. If the page it is on is scrolled out of view
 * a button takes the worker back to it. Reading the scroll position here keeps the rest of the screen from redrawing.
 */
@Composable
private fun BoxScope.StampOverlay(
    listState: androidx.compose.foundation.lazy.LazyListState,
    hState: androidx.compose.foundation.ScrollState,
    anchor: Anchor?,
    dragCentre: Offset?,
    contentWidthPx: Float,
    pagePt: (Int) -> Pair<Float, Float>,
    widthPt: Float,
    aspect: Float,
    isSignature: Boolean,
    stamp: Bitmap?,
    onDragStart: (Offset) -> Unit,
    onDragBy: (Offset) -> Unit,
    onDrop: () -> Unit,
    onShowStamp: (Anchor) -> Unit
) {
    val density = LocalDensity.current
    val a = anchor ?: return
    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == a.page }
    val onScreen: Offset? = dragCentre ?: item?.let { Offset(a.fx * contentWidthPx - hState.value, it.offset + a.fy * it.size) }
    if (onScreen == null) {
        Button(onClick = { onShowStamp(a) }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).height(48.dp)) {
            Text("Show my signature (page ${a.page + 1})")
        }
        return
    }
    val pagePtW = pagePt(a.page).first
    val k = contentWidthPx / pagePtW                       // pixels per point at this zoom
    val wPx = widthPt * k
    val hPx = wPx * aspect
    val currentCentre by rememberUpdatedState(onScreen)
    val start by rememberUpdatedState(onDragStart)
    val dragBy by rememberUpdatedState(onDragBy)
    val drop by rememberUpdatedState(onDrop)
    Box(
        Modifier
            .offset { IntOffset((onScreen.x - wPx / 2f).roundToInt(), (onScreen.y - hPx / 2f).roundToInt()) }
            .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
            .background(Color.White.copy(alpha = 0.35f))
            .border(if (dragCentre != null) 3.dp else 2.dp, if (dragCentre != null) Color(0xFFE65100) else Color(0xFF1565C0))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start(currentCentre) },
                    onDrag = { change, amount -> change.consume(); dragBy(amount) },
                    onDragEnd = { drop() },
                    onDragCancel = { drop() }
                )
            }
    ) {
        if (isSignature && stamp != null) {
            Image(stamp.asImageBitmap(), "Your signature", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Text("\u2713", color = Color(0xFF008800), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** Draws pages of one PDF with [PdfRenderer], one at a time (it allows only one open page). */
private class PageSource(file: File) {
    private val fd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val lock = Mutex()
    private var closed = false

    /** Size of every page in points as shown (PdfRenderer applies the page's own rotation). */
    suspend fun sizes(): List<Pair<Float, Float>> = lock.withLock {
        withContext(Dispatchers.IO) {
            (0 until renderer.pageCount).map { i -> renderer.openPage(i).use { it.width.toFloat() to it.height.toFloat() } }
        }
    }

    suspend fun render(index: Int, widthPx: Int): Bitmap? = lock.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            try {
                renderer.openPage(index).use { pg ->
                    val w = widthPx.coerceAtLeast(1)
                    val h = (w * pg.height.toFloat() / pg.width).roundToInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AColor.WHITE)
                    pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            } catch (e: Exception) {
                Timber.e(e, "Could not draw page $index for placement")
                null
            }
        }
    }

    /** Closes after any page that is being drawn has finished. */
    fun closeWhenIdle() {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (!closed) { closed = true; runCatching { renderer.close() }; runCatching { fd.close() } }
            }
        }
    }
}
