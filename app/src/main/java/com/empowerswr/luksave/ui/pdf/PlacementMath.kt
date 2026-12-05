package com.empowerswr.luksave.ui.pdf

/**
 * Where a signature (or tick) goes on a PDF page. Two jobs, both pure maths:
 *
 *  1. FIT INSIDE A BOX ([fitInside]): sign-only visa forms (956A, INZ1142) have a printed signature box. The signature is
 *     scaled (aspect ratio kept) so it sits fully inside that box, with a small padding, and is nudged to the right.
 *
 *  2. MANUAL PLACEMENT ([Shown], [imageMatrix], [unitToPdf]): the worker drags the signature to a spot on a picture of the
 *     page. The picture is exactly the page as the viewer shows it (PdfRenderer applies the page's /Rotate and uses the crop
 *     box), so the drop position is a fraction of the PICTURE (0..1, origin top-left). That fraction is converted to PDF
 *     user space (origin bottom-left, unrotated crop box) with the page's own /Rotate, so the stamp lands where it was
 *     dropped and reads upright on rotated pages too. No scroll, zoom or screen density is involved.
 *
 * Pure Kotlin (no Android classes) so it can be tested on a computer.
 */
object PlacementMath {

    /** A box in PDF points, origin bottom-left (what iText wants). */
    data class Box(val left: Float, val bottom: Float, val width: Float, val height: Float)

    const val SIGNATURE_WIDTH_PT = 150f
    const val TICK_SIZE_PT = 36f
    const val MAX_DEFAULT_SIGNATURE_WIDTH_PT = 170f
    const val MAX_DEFAULT_SIGNATURE_HEIGHT_PT = 50f

    // ------------------------------------------------------------------ 1. fit inside a printed box

    /** Padding kept between the signature and the printed box edge (smaller for a thin box). */
    fun fitPadding(boxW: Float, boxH: Float): Float = minOf(3f, minOf(boxW, boxH) * 0.12f)

    /**
     * The signature (cropped to its ink, [imgW] x [imgH] pixels) scaled to fit FULLY inside [rect] (x0, y0, x1, y1 in PDF
     * points), aspect ratio kept, vertically centred, left-aligned after the padding and then moved [nudgeX] points to the
     * right, but never so far that it leaves the box. A very wide signature fills the width, so there is nothing to nudge.
     */
    fun fitInside(rect: FloatArray, imgW: Int, imgH: Int, nudgeX: Float = 0f): Box {
        val bw = rect[2] - rect[0]
        val bh = rect[3] - rect[1]
        if (bw <= 0f || bh <= 0f || imgW <= 0 || imgH <= 0) return Box(rect[0], rect[1], maxOf(bw, 0f), maxOf(bh, 0f))
        val pad = fitPadding(bw, bh)
        val scale = minOf((bw - 2 * pad) / imgW, (bh - 2 * pad) / imgH)
        val w = imgW * scale
        val h = imgH * scale
        val maxLeft = rect[2] - pad - w
        val left = (rect[0] + pad + maxOf(nudgeX, 0f)).coerceAtMost(maxLeft).coerceAtLeast(rect[0] + pad)
        val bottom = rect[1] + (bh - h) / 2f
        return Box(left, bottom, w, h)
    }

    // ------------------------------------------------------------------ 2. manual placement

    /**
     * Where the worker dropped the stamp, in the page as SHOWN: centre as a fraction of the page picture (0..1, origin
     * top-left) and the stamp size in PDF points.
     */
    data class Shown(val fx: Float, val fy: Float, val widthPt: Float, val heightPt: Float)

    /** Stamp width in points for a freshly drawn signature: sensible size, not huge for a tall scribble. */
    fun defaultSignatureWidthPt(imgW: Int, imgH: Int): Float {
        val ratio = if (imgW > 0 && imgH > 0) imgH.toFloat() / imgW else 0.4f
        return minOf(MAX_DEFAULT_SIGNATURE_WIDTH_PT, MAX_DEFAULT_SIGNATURE_HEIGHT_PT / ratio).coerceAtLeast(60f)
    }

    /** Page rotation as 0, 90, 180 or 270 (anything else is treated as 0). */
    fun normRotation(r: Int): Int { val n = ((r % 360) + 360) % 360; return if (n % 90 == 0) n else 0 }

    /** Size of the page as shown: width and height swap on a page rotated 90 or 270 degrees. */
    fun shownSize(boxW: Float, boxH: Float, rotation: Int): Pair<Float, Float> =
        if (normRotation(rotation) % 180 == 90) boxH to boxW else boxW to boxH

    /** Centre (fx, fy) moved, if needed, so the whole stamp stays inside the page picture. */
    fun clampCentre(fx: Float, fy: Float, shownW: Float, shownH: Float, stampW: Float, stampH: Float): Pair<Float, Float> {
        val hx = if (shownW > 0f) minOf(stampW / 2f / shownW, 0.5f) else 0f
        val hy = if (shownH > 0f) minOf(stampH / 2f / shownH, 0.5f) else 0f
        return fx.coerceIn(hx, 1f - hx) to fy.coerceIn(hy, 1f - hy)
    }

    /** The stamp in the page as shown, as [left, top, width, height] in points from the top-left, kept inside the page. */
    fun shownRect(s: Shown, shownW: Float, shownH: Float): FloatArray {
        val w = minOf(s.widthPt, shownW)
        val h = minOf(s.heightPt, shownH)
        val (cx, cy) = clampCentre(s.fx, s.fy, shownW, shownH, w, h)
        return floatArrayOf(cx * shownW - w / 2f, cy * shownH - h / 2f, w, h)
    }

    /**
     * A point (u, v) of the page as shown (points, origin top-left, v down) in PDF user space of the unrotated page box
     * ([boxX], [boxY] = its bottom-left, [boxW] x [boxH] its size), for a page with /Rotate = [rotation] (clockwise).
     */
    fun toPdfPoint(u: Float, v: Float, boxX: Float, boxY: Float, boxW: Float, boxH: Float, rotation: Int): Pair<Float, Float> {
        val (x, y) = when (normRotation(rotation)) {
            90 -> v to u                       // unrotated bottom-left shows at the top-left
            180 -> (boxW - u) to v
            270 -> (boxW - v) to (boxH - u)
            else -> u to (boxH - v)
        }
        return (boxX + x) to (boxY + y)
    }

    /** Inverse of [toPdfPoint] (used by tests and by anything that needs to show a PDF point on the picture). */
    fun toShownPoint(px: Float, py: Float, boxX: Float, boxY: Float, boxW: Float, boxH: Float, rotation: Int): Pair<Float, Float> {
        val x = px - boxX
        val y = py - boxY
        return when (normRotation(rotation)) {
            90 -> y to x
            180 -> (boxW - x) to y
            270 -> (boxH - y) to (boxW - x)
            else -> x to (boxH - y)
        }
    }

    /**
     * A point of the stamp's own unit square (i right, j up; 0..1) in PDF user space, where the stamp sits as in [s]
     * (upright as the worker sees the page).
     */
    fun unitToPdf(s: Shown, i: Float, j: Float, boxX: Float, boxY: Float, boxW: Float, boxH: Float, rotation: Int): Pair<Float, Float> {
        val (sw, sh) = shownSize(boxW, boxH, rotation)
        val r = shownRect(s, sw, sh)
        return toPdfPoint(r[0] + i * r[2], r[1] + (1f - j) * r[3], boxX, boxY, boxW, boxH, rotation)
    }

    /**
     * The iText / PDF "cm" matrix [a b c d e f] that draws an image (unit square) as the stamp [s], upright as shown, on a
     * page whose unrotated box is ([boxX], [boxY], [boxW] x [boxH]) and /Rotate is [rotation].
     */
    fun imageMatrix(s: Shown, boxX: Float, boxY: Float, boxW: Float, boxH: Float, rotation: Int): FloatArray {
        val o = unitToPdf(s, 0f, 0f, boxX, boxY, boxW, boxH, rotation)
        val ix = unitToPdf(s, 1f, 0f, boxX, boxY, boxW, boxH, rotation)
        val iy = unitToPdf(s, 0f, 1f, boxX, boxY, boxW, boxH, rotation)
        return floatArrayOf(ix.first - o.first, ix.second - o.second, iy.first - o.first, iy.second - o.second, o.first, o.second)
    }

    // ------------------------------------------------------------------ older tap-to-place helpers (kept for tests)

    /** Signature box centred on the tap, aspect ratio of the signature image kept, kept fully inside the page. */
    fun signatureBox(fx: Float, fy: Float, pageW: Float, pageH: Float, imgW: Int, imgH: Int, widthPt: Float = SIGNATURE_WIDTH_PT): Box {
        val w = minOf(widthPt, pageW)
        val ratio = if (imgW > 0) imgH.toFloat() / imgW else 0.4f
        val h = minOf(w * ratio, pageH)
        return centred(fx, fy, pageW, pageH, w, h)
    }

    /** Square tick box centred on the tap, kept inside the page. */
    fun tickBox(fx: Float, fy: Float, pageW: Float, pageH: Float, size: Float = TICK_SIZE_PT): Box =
        centred(fx, fy, pageW, pageH, size, size)

    private fun centred(fx: Float, fy: Float, pageW: Float, pageH: Float, w: Float, h: Float): Box {
        val cx = fx.coerceIn(0f, 1f) * pageW
        val cyFromTop = fy.coerceIn(0f, 1f) * pageH
        val left = (cx - w / 2).coerceIn(0f, pageW - w)
        val bottom = (pageH - cyFromTop - h / 2).coerceIn(0f, pageH - h)
        return Box(left, bottom, w, h)
    }
}
