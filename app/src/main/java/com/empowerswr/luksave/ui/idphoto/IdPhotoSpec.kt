package com.empowerswr.luksave.ui.idphoto

/**
 * Combined ID-photo specification (strictest of NZ visa/NZeTA, Australian visa/citizenship, and Vanuatu passport).
 *
 * Sources fetched 5 Dec 2026 (VUT):
 * - NZ public page: https://www.immigration.govt.nz/process-to-apply/applying-for-a-visa/applying-online/uploading-documents-and-photos/visa-and-nzeta-photos/
 *   Online: JPEG, 3:4 portrait, 512 KB–3.14 MB; face 70–80% of the image and centred; last 6 months;
 *   unedited (no filters, beautification, AI, or compositing onto a background); eyes open; neutral expression,
 *   mouth closed; head straight; plain neutral background, only the applicant; even lighting, no shadows;
 *   stand 0.5 m from the background, photographer 1.5 m in front. Paper applications: 35 mm × 45 mm.
 *   Prescription glasses are allowed if clear, not tinted, no heavy frames and no glare; INZ says remove them
 *   if they cause problems. Prefer someone else take the photo (not a selfie).
 * - NZ photographer PDF: https://www.immigration.govt.nz/assets/inz/documents/apply-for-a-visa/Taking-acceptable-visa-photos.pdf
 *   JPEG, 500 KB–3 MB, 900×1200 to 2250×3000 px; plain light-coloured (not white) background; head length 75%
 *   of the frame, head width 70% with equal side margins; eyes in the top half; only one face.
 * - AU official citizenship photos: https://immi.homeaffairs.gov.au/citizenship/photo-requirements-for-citizenship-applications
 *   JPEG 70 KB–3.5 MB, preferred 1200×1600; last 6 months; unedited; glasses must be removed (medical exception);
 *   religious head covering OK if the full face (chin to forehead, sides visible) shows; paper 35–40 × 45–50 mm,
 *   chin-to-crown 32–36 mm; neutral or light grey background that contrasts with the face.
 * - AU visa guide (cites Home Affairs, checked 28 Oct 2026): https://www.australianvisaonline.com/process-guides/australian-visa-photo-requirements
 *   Digital JPEG 70 KB–3.5 MB, min 600×500 px; paper 45 × 35 mm; plain white or light grey.
 * - Vanuatu Department of Immigration and Passport Services: https://immigration.gov.vu/vanuatu-citizen-passport/
 *   Two recent ID photographs “within the dimensions of 3.5cm X 4.5cm”, less than 6 months old.
 *   (Witness signature on the back applies to printed photos lodged with the application, not this digital file.)
 *   The “Guidelines for Passport Photographs” URL returned HTTP 404 on 5 Dec 2026. The current Passports page
 *   describes in-person enrolment dress, not a digital pixel/file-size rule.
 *
 * Combined (strictest intersection used by this app):
 * - Print size 35 × 45 mm (7:9). Online digital file is 3:4 (NZ online + AU preferred 1200×1600), which prints
 *   at 35 mm width as ~46.7 mm tall — close to 45 mm. Head/face height 70–80% (target 75%).
 * - Pixels 1200×1600, raised toward 1800×2400 or 2250×3000 if needed to reach the file-size floor (NZ PDF max).
 * - File size 512 KB–3.14 MB (NZ public page; tighter than AU 70 KB–3.5 MB).
 * - JPEG, colour, no EXIF location, no filters or edits beyond crop/scale/compress.
 * - Plain light background (light grey preferred: NZ PDF says not white; AU allows white or light grey).
 * - One face, head straight, eyes open and visible, neutral / mouth closed, recent (6 months — a reminder only).
 * - No hats; religious/medical coverings OK if the full face is visible. Glasses: warn to remove (AU citizenship
 *   requires it; NZ allows clear glasses — we warn, we do not block).
 */
object IdPhotoSpec {
    const val ASPECT_W = 3
    const val ASPECT_H = 4
    const val OUT_W = 1200
    const val OUT_H = 1600
    const val LARGE_W = 1800
    const val LARGE_H = 2400
    const val MAX_W = 2250
    const val MAX_H = 3000

    const val MIN_BYTES = 512 * 1024
    /** 3.14 MB, as on the NZ public page. */
    const val MAX_BYTES = 3_14 * 1024 * 1024 / 100

    const val HEAD_MIN = 0.70
    const val HEAD_MAX = 0.80
    const val HEAD_TARGET = 0.75
    /** Head width should be close to 70% of the frame (NZ photographer PDF). */
    const val HEAD_WIDTH_TARGET = 0.70
    const val HEAD_WIDTH_MIN = 0.55
    const val HEAD_WIDTH_MAX = 0.85

    const val YAW_MAX_DEG = 12f
    const val PITCH_MAX_DEG = 12f
    const val ROLL_MAX_DEG = 10f
    const val EYE_OPEN_MIN = 0.40f
    const val SMILE_MAX = 0.35f

    const val LUMA_MIN = 70
    const val LUMA_MAX = 210
    const val BLUR_MIN = 45.0
    /** Absolute floor for a "light" background. Light grey under phone auto-exposure is often 110–140. */
    const val BG_LUMA_MIN = 95
    /** Background may be this many luma points dimmer than the face and still count as "about as bright". */
    const val BG_FACE_SLACK = 10.0
    /**
     * Max robust spread (interquartile range of luma after removing a smooth lighting plane).
     * Only clearly busy backgrounds should exceed this; even falloff is ignored.
     */
    const val BG_VARIANCE_MAX = 32.0

    data class RectI(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val cx: Double get() = (left + right) / 2.0
        val cy: Double get() = (top + bottom) / 2.0
        fun intersected(o: RectI) = RectI(
            left.coerceAtLeast(o.left), top.coerceAtLeast(o.top),
            right.coerceAtMost(o.right), bottom.coerceAtMost(o.bottom)
        )
    }

    data class FaceGeom(
        val box: RectI,
        val eyeY: Double? = null,
        val yawDeg: Float? = null,
        val pitchDeg: Float? = null,
        val rollDeg: Float? = null,
        val leftEyeOpen: Float? = null,
        val rightEyeOpen: Float? = null,
        val smiling: Float? = null
    )

    enum class Severity { PASS, WARN, FAIL }

    data class Check(
        val id: String,
        val severity: Severity,
        val hintBi: String,
        val hintEn: String,
        val detail: String = ""
    ) {
        val ok: Boolean get() = severity == Severity.PASS
    }

    data class Report(
        val checks: List<Check>,
        val faceCount: Int,
        val headHeightRatio: Double? = null,
        val crop: RectI? = null
    ) {
        val failed: List<Check> get() = checks.filter { it.severity == Severity.FAIL }
        val warnings: List<Check> get() = checks.filter { it.severity != Severity.PASS }
        /** Submit is allowed even with failures — we flag them, we do not block. */
        val canSubmit: Boolean get() = true
        fun asMetadata(): String = buildString {
            append("id-photo-checks v1; faces=$faceCount")
            headHeightRatio?.let { append("; head=${"%.3f".format(it)}") }
            for (c in checks) {
                append("; ${c.id}=${c.severity}")
                if (c.detail.isNotBlank()) append("(${c.detail})")
            }
        }
    }

    /**
     * Crop a 3:4 portrait rectangle around the face so the head fills [HEAD_TARGET] of the crop height,
     * centred horizontally, with the eyes in the top half when we know an eye line.
     */
    fun cropRect(imageW: Int, imageH: Int, face: RectI, eyeY: Double? = null): RectI {
        if (imageW <= 0 || imageH <= 0) return RectI(0, 0, imageW.coerceAtLeast(0), imageH.coerceAtLeast(0))
        val faceH = face.height.coerceAtLeast(1).toDouble()
        var cropH = faceH / HEAD_TARGET
        var cropW = cropH * ASPECT_W / ASPECT_H
        val cx = face.cx
        // Default: equal leftover above and below the head.
        var top = face.top - (cropH - faceH) / 2.0
        if (eyeY != null) {
            // Eyes should sit in the top half; aim ~38% from the top of the crop.
            val desiredTop = eyeY - 0.38 * cropH
            top = desiredTop
        }
        var left = cx - cropW / 2.0

        // If the crop is larger than the image, shrink, keeping centre as close as we can.
        if (cropW > imageW) {
            val s = imageW / cropW
            cropW = imageW.toDouble()
            cropH *= s
            left = 0.0
        }
        if (cropH > imageH) {
            val s = imageH / cropH
            cropH = imageH.toDouble()
            cropW *= s
            top = 0.0
            left = cx - cropW / 2.0
        }
        if (left < 0) left = 0.0
        if (top < 0) top = 0.0
        if (left + cropW > imageW) left = imageW - cropW
        if (top + cropH > imageH) top = imageH - cropH

        val l = left.toInt().coerceIn(0, imageW - 1)
        val t = top.toInt().coerceIn(0, imageH - 1)
        val r = (left + cropW).toInt().coerceIn(l + 1, imageW)
        val b = (top + cropH).toInt().coerceIn(t + 1, imageH)
        return RectI(l, t, r, b)
    }

    fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    }

    fun meanLuma(pixels: IntArray): Double {
        if (pixels.isEmpty()) return 0.0
        var s = 0L
        for (p in pixels) s += luma(p)
        return s.toDouble() / pixels.size
    }

    /** 4-neighbour Laplacian variance of luma; low values mean a blurry (or very flat) image. */
    fun laplacianVariance(pixels: IntArray, width: Int, height: Int): Double {
        if (width < 3 || height < 3 || pixels.size < width * height) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val c = luma(pixels[row + x])
                val lap = luma(pixels[row + x - 1]) + luma(pixels[row + x + 1]) +
                    luma(pixels[row - width + x]) + luma(pixels[row + width + x]) - 4 * c
                val v = lap.toDouble()
                sum += v
                sumSq += v * v
                n++
            }
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return (sumSq / n) - mean * mean
    }

    data class BgStats(
        val mean: Double,
        /** Robust spread: IQR of luma residuals after a left-to-right / top-to-bottom plane fit. */
        val variance: Double,
        val sample: Int,
        val faceMean: Double = 0.0
    )

    /**
     * Plain-light background check. Samples only the bands above and beside the head
     * (top corners and side strips above shoulder level), well clear of a generously
     * expanded face box so hair is not treated as background. Clothing and shoulders
     * below the chin are ignored. [pad] is a minimum clearance; hair padding is larger.
     *
     * [BgStats.variance] is the interquartile range of luma after subtracting a fitted
     * lighting plane, so even falloff is not "busy". The brightness floor used in
     * [evaluate] is [BG_LUMA_MIN], or about as bright as the face, whichever lets a
     * plainly lit wall through. White still passes; the copy prefers light grey.
     */
    fun backgroundStats(pixels: IntArray, width: Int, height: Int, face: RectI, pad: Int = 8): BgStats {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return BgStats(0.0, 0.0, 0)
        val faceH = face.height.coerceAtLeast(1)
        val faceW = face.width.coerceAtLeast(1)
        val padTop = (faceH * 0.35).toInt().coerceAtLeast(pad).coerceAtLeast(12)
        val padSide = (faceW * 0.30).toInt().coerceAtLeast(pad).coerceAtLeast(12)
        val padChin = (faceH * 0.08).toInt().coerceAtLeast((pad / 2).coerceAtLeast(2))
        val exclude = RectI(
            (face.left - padSide).coerceAtLeast(0),
            (face.top - padTop).coerceAtLeast(0),
            (face.right + padSide).coerceAtMost(width),
            (face.bottom + padChin).coerceAtMost(height)
        )
        val shoulderY = face.bottom.coerceIn(0, height)

        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        val zs = ArrayList<Double>()
        val area = width.toLong() * height
        val stride = when {
            area > 400_000L -> 3
            area > 80_000L -> 2
            else -> 1
        }
        var sum = 0.0
        var y = 0
        while (y < shoulderY) {
            val row = y * width
            var x = 0
            while (x < width) {
                val inHead = x >= exclude.left && x < exclude.right && y >= exclude.top && y < exclude.bottom
                if (!inHead) {
                    val z = luma(pixels[row + x]).toDouble()
                    xs.add(x.toDouble())
                    ys.add(y.toDouble())
                    zs.add(z)
                    sum += z
                }
                x += stride
            }
            y += stride
        }
        val n = zs.size
        val mean = if (n == 0) 0.0 else sum / n
        val spread = robustSpreadAfterPlane(xs, ys, zs)
        val faceMean = faceMeanLuma(pixels, width, height, face)
        return BgStats(mean, spread, n, faceMean)
    }

    /** Mean luma of the inner face box (inset so hair and edges are left out). */
    fun faceMeanLuma(pixels: IntArray, width: Int, height: Int, face: RectI): Double {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return 0.0
        val insetX = (face.width * 0.20).toInt().coerceAtLeast(1)
        val insetY = (face.height * 0.20).toInt().coerceAtLeast(1)
        val left = (face.left + insetX).coerceAtLeast(0)
        val top = (face.top + insetY).coerceAtLeast(0)
        val right = (face.right - insetX).coerceAtMost(width)
        val bottom = (face.bottom - insetY).coerceAtMost(height)
        if (right <= left || bottom <= top) {
            var s = 0.0
            var n = 0
            for (y in face.top.coerceAtLeast(0) until face.bottom.coerceAtMost(height)) {
                val row = y * width
                for (x in face.left.coerceAtLeast(0) until face.right.coerceAtMost(width)) {
                    s += luma(pixels[row + x])
                    n++
                }
            }
            return if (n == 0) 0.0 else s / n
        }
        var s = 0.0
        var n = 0
        for (y in top until bottom) {
            val row = y * width
            for (x in left until right) {
                s += luma(pixels[row + x])
                n++
            }
        }
        return if (n == 0) 0.0 else s / n
    }

    /** IQR of residuals after fitting luma ≈ a + b·x + c·y. Falls back to raw IQR if the plane is degenerate. */
    internal fun robustSpreadAfterPlane(xs: List<Double>, ys: List<Double>, zs: List<Double>): Double {
        val n = zs.size
        if (n == 0) return 0.0
        if (n < 8) return interquartileRange(zs)
        val plane = fitPlane(xs, ys, zs) ?: return interquartileRange(zs)
        val (a, b, c) = plane
        val residuals = ArrayList<Double>(n)
        for (i in 0 until n) residuals.add(zs[i] - (a + b * xs[i] + c * ys[i]))
        return interquartileRange(residuals)
    }

    internal fun interquartileRange(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        return quantile(s, 0.75) - quantile(s, 0.25)
    }

    private fun quantile(sorted: List<Double>, p: Double): Double {
        if (sorted.size == 1) return sorted[0]
        val pos = p * (sorted.size - 1)
        val i = pos.toInt().coerceIn(0, sorted.size - 2)
        val f = pos - i
        return sorted[i] * (1.0 - f) + sorted[i + 1] * f
    }

    /** Least-squares plane z ≈ a + b·x + c·y, or null if the samples are degenerate. */
    private fun fitPlane(xs: List<Double>, ys: List<Double>, zs: List<Double>): Triple<Double, Double, Double>? {
        val n = zs.size
        if (n < 3) return null
        var s = 0.0
        var sx = 0.0
        var sy = 0.0
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        var sz = 0.0
        var sxz = 0.0
        var syz = 0.0
        for (i in 0 until n) {
            val x = xs[i]
            val y = ys[i]
            val z = zs[i]
            s += 1.0
            sx += x
            sy += y
            sxx += x * x
            sxy += x * y
            syy += y * y
            sz += z
            sxz += x * z
            syz += y * z
        }
        val sol = solve3(
            arrayOf(
                doubleArrayOf(s, sx, sy),
                doubleArrayOf(sx, sxx, sxy),
                doubleArrayOf(sy, sxy, syy)
            ),
            doubleArrayOf(sz, sxz, syz)
        ) ?: return null
        return Triple(sol[0], sol[1], sol[2])
    }

    private fun solve3(src: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val m = Array(3) { i -> src[i].copyOf() }
        val r = rhs.copyOf()
        for (col in 0..2) {
            var pivot = col
            var best = kotlin.math.abs(m[col][col])
            for (row in (col + 1)..2) {
                val v = kotlin.math.abs(m[row][col])
                if (v > best) {
                    best = v
                    pivot = row
                }
            }
            if (best < 1e-9) return null
            if (pivot != col) {
                val tmp = m[col]
                m[col] = m[pivot]
                m[pivot] = tmp
                val t = r[col]
                r[col] = r[pivot]
                r[pivot] = t
            }
            val div = m[col][col]
            for (row in (col + 1)..2) {
                val f = m[row][col] / div
                for (j in col..2) m[row][j] -= f * m[col][j]
                r[row] -= f * r[col]
            }
        }
        val x = DoubleArray(3)
        for (i in 2 downTo 0) {
            var acc = r[i]
            for (j in (i + 1)..2) acc -= m[i][j] * x[j]
            if (kotlin.math.abs(m[i][i]) < 1e-9) return null
            x[i] = acc / m[i][i]
        }
        return x
    }

    fun evaluate(
        faceCount: Int,
        face: FaceGeom?,
        imageW: Int,
        imageH: Int,
        meanLuma: Double?,
        blur: Double?,
        bg: BgStats?,
        crop: RectI? = null
    ): Report {
        val checks = ArrayList<Check>()
        when {
            faceCount == 1 -> checks += Check("faces", Severity.PASS, "Wan fes nomo — i stret.", "One face — good.")
            faceCount == 0 -> checks += Check(
                "faces", Severity.FAIL,
                "Stap long fes blong yu long frem. Faenem ples we i gat laet.",
                "Put your face in the frame. Find a place with good light."
            )
            else -> checks += Check(
                "faces", Severity.FAIL,
                "Wan fes nomo i mas stap long foto. Narafala man i mas aot.",
                "Only one face should be in the photo. Ask the other person to step out."
            )
        }

        var headRatio: Double? = null
        val frame = crop ?: RectI(0, 0, imageW, imageH)
        if (face != null && frame.height > 0) {
            headRatio = face.box.height.toDouble() / frame.height
            when {
                headRatio < HEAD_MIN -> checks += Check(
                    "head_size", Severity.FAIL,
                    "Muvum fes i kam kolosap.",
                    "Move your face closer.",
                    "head=${"%.2f".format(headRatio)}"
                )
                headRatio > HEAD_MAX -> checks += Check(
                    "head_size", Severity.FAIL,
                    "Muvum fes i go bak.",
                    "Move your face back a little.",
                    "head=${"%.2f".format(headRatio)}"
                )
                else -> checks += Check("head_size", Severity.PASS, "Saes blong fes i stret.", "Head size is good.", "head=${"%.2f".format(headRatio)}")
            }
            val widthRatio = face.box.width.toDouble() / frame.width.coerceAtLeast(1)
            if (widthRatio < HEAD_WIDTH_MIN) {
                checks += Check("head_width", Severity.WARN, "Muvum fes i kam kolosap.", "Move your face closer.", "width=${"%.2f".format(widthRatio)}")
            } else if (widthRatio > HEAD_WIDTH_MAX) {
                checks += Check("head_width", Severity.WARN, "Muvum fes i go bak.", "Move a little further back.", "width=${"%.2f".format(widthRatio)}")
            }

            val offX = kotlin.math.abs(face.box.cx - frame.cx) / frame.width.coerceAtLeast(1)
            if (offX > 0.12) {
                checks += Check("centred", Severity.WARN, "Putum fes i stap long middel.", "Keep your face in the middle of the frame.")
            } else {
                checks += Check("centred", Severity.PASS, "Fes i stap long middel.", "Face is centred.")
            }

            fun angle(id: String, value: Float?, limit: Float) {
                if (value == null) return
                val a = kotlin.math.abs(value)
                if (a > limit) checks += Check(
                    id, Severity.FAIL,
                    "Tanem fes i stret. Lukluk stret long kamera.",
                    "Turn your face so it is straight. Look at the camera.",
                    "deg=${"%.1f".format(value)}"
                ) else checks += Check(id, Severity.PASS, "Fes i stret.", "Head is straight.", "deg=${"%.1f".format(value)}")
            }
            angle("yaw", face.yawDeg, YAW_MAX_DEG)
            angle("pitch", face.pitchDeg, PITCH_MAX_DEG)
            angle("roll", face.rollDeg, ROLL_MAX_DEG)

            val eyes = listOfNotNull(face.leftEyeOpen, face.rightEyeOpen)
            if (eyes.isNotEmpty()) {
                val worst = eyes.min()
                if (worst < EYE_OPEN_MIN) checks += Check(
                    "eyes", Severity.FAIL,
                    "Openem ae, lukluk stret long kamera.",
                    "Open your eyes and look at the camera.",
                    "open=${"%.2f".format(worst)}"
                ) else checks += Check("eyes", Severity.PASS, "Ae i open.", "Eyes are open.")
            }

            face.smiling?.let { s ->
                if (s > SMILE_MAX) checks += Check(
                    "expression", Severity.WARN,
                    "Fes i stret nomo. No smol, sarem maot.",
                    "Keep a neutral expression. Don't smile, and close your mouth.",
                    "smile=${"%.2f".format(s)}"
                ) else checks += Check("expression", Severity.PASS, "Fes i stret.", "Expression is neutral.")
            }

            face.eyeY?.let { ey ->
                val rel = (ey - frame.top) / frame.height.coerceAtLeast(1)
                if (rel > 0.55) checks += Check(
                    "eye_line", Severity.WARN,
                    "Muvum kamera i kam antap smol, o fes i go daon smol.",
                    "Raise the camera a little, or lower your face slightly."
                )
            }
        }

        if (meanLuma != null) {
            when {
                meanLuma < LUMA_MIN -> checks += Check(
                    "brightness", Severity.FAIL,
                    "Faenem ples we i gat laet.",
                    "Find a place with more light.",
                    "luma=${"%.0f".format(meanLuma)}"
                )
                meanLuma > LUMA_MAX -> checks += Check(
                    "brightness", Severity.WARN,
                    "Laet i strong tumas. Stap bak bakgraon, no yusum flash i stret long fes.",
                    "The light is too strong. Stand back from the background, and don't use a direct flash.",
                    "luma=${"%.0f".format(meanLuma)}"
                )
                else -> checks += Check("brightness", Severity.PASS, "Laet i stret.", "Lighting looks even.", "luma=${"%.0f".format(meanLuma)}")
            }
        }
        if (blur != null) {
            if (blur < BLUR_MIN) checks += Check(
                "blur", Severity.FAIL,
                "Foto i no klia. Stap stret, tekem bakegen.",
                "The photo is blurry. Keep still and take it again.",
                "lap=${"%.1f".format(blur)}"
            ) else checks += Check("blur", Severity.PASS, "Foto i klia.", "The photo is sharp enough.", "lap=${"%.1f".format(blur)}")
        }
        if (bg != null && bg.sample > 50) {
            val brightEnough = bg.mean >= BG_LUMA_MIN ||
                (bg.faceMean > 0.0 && bg.mean >= bg.faceMean - BG_FACE_SLACK)
            when {
                !brightEnough -> checks += Check(
                    "background", Severity.WARN,
                    "Stap long plen laet bakgraon (laet grey i best).",
                    "Stand in front of a plain light background (light grey is best).",
                    "bgLuma=${"%.0f".format(bg.mean)} face=${"%.0f".format(bg.faceMean)}"
                )
                bg.variance > BG_VARIANCE_MAX -> checks += Check(
                    "background", Severity.WARN,
                    "Bakgraon i no plen. Movem ol samting, yusum wan laet wol.",
                    "The background is not plain. Clear objects away and use a light wall.",
                    "bgSpread=${"%.0f".format(bg.variance)}"
                )
                else -> checks += Check("background", Severity.PASS, "Bakgraon i plen mo laet.", "Background looks plain and light.", "bgLuma=${"%.0f".format(bg.mean)} spread=${"%.1f".format(bg.variance)}")
            }
        }
        return Report(checks, faceCount, headRatio, frame)
    }

    fun outputSizeForFile(currentBytes: Int, currentW: Int, currentH: Int): Pair<Int, Int> {
        if (currentBytes >= MIN_BYTES) return currentW to currentH
        return if (currentW < LARGE_W) LARGE_W to LARGE_H else MAX_W to MAX_H
    }
}
