package com.empowerswr.luksave.ui.pdf

import com.itextpdf.forms.PdfAcroForm
import com.itextpdf.forms.fields.PdfFormField
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.pdf.PdfDictionary
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfName
import com.itextpdf.kernel.pdf.PdfPage
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfString
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.annot.PdfWidgetAnnotation
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import java.io.File
import java.io.OutputStream

/**
 * Fills and signs the fillable LOO / IEA PDFs that File Bot produces.
 *
 * This file deliberately uses NO Android classes (only iText + plain Kotlin) so it
 * can be run and tested on a normal computer as well as on the phone.
 *
 * Nothing here is tied to one employer's template. Every rule works by pattern,
 * discovered when the PDF is opened:
 *  - Signature spots: any text (or unsigned /Sig) field whose name ends in "signature",
 *    or whose tooltip is "Your signature". The signature image is drawn into EVERY such
 *    spot, scaled to fit the box, and the empty field is removed so it can't cover it.
 *  - Checkboxes: any /Btn field that is not a radio or push button. Boxes that arrive
 *    ticked are never cleared. Only the boxes the worker tapped are switched on, using
 *    the field's own "on" appearance (e.g. /Yes) that is already inside the PDF.
 *  - Dates and everything else: left exactly as File Bot filled them.
 *
 * PDFs with no form fields at all are reported as such so the caller can fall back to
 * the older free-placement behaviour.
 */
object PdfFormSigner {

    /** A checkbox the app can show to the worker. Coordinates are PDF points, origin bottom-left. */
    data class CheckboxInfo(
        val name: String,
        val label: String,
        val pageIndex: Int,          // 0-based, -1 if unknown
        val rect: FloatArray,        // x0, y0, x1, y1
        val onState: String,
        val initiallyTicked: Boolean,
        // An OPTIONAL choice (File Bot marked the field name or tooltip with "(optional)", or named the field choice_...):
        // the worker answers Yes / No and may switch it off again. Printed page text is never used. Every other box is a
        // condition: ticked boxes stay ticked.
        val optional: Boolean = false,
        // PDF /TU tooltip, when the file has one. Used as an explanation if it is a real sentence.
        val tooltip: String? = null
    )

    data class SignatureSpot(
        val name: String,
        val pageIndex: Int,          // 0-based
        val rect: FloatArray,        // x0, y0, x1, y1 (PDF points, origin bottom-left)
        // Fixed box of a known visa form: the signature is scaled to sit FULLY inside it ([PlacementMath.fitInside]),
        // instead of the field-box "anchor" sizing below. [nudgeX] = points moved right of the box's left edge.
        val fitInside: Boolean = false,
        val nudgeX: Float = 0f
    )

    data class FormInfo(
        val pageCount: Int,
        val hasFormFields: Boolean,
        val checkboxes: List<CheckboxInfo>,
        val signatureSpots: List<SignatureSpot>,
        val dateFieldNames: List<String>,
        // Sign-only visa form (956A / INZ1142): no ticks to ask for, the signature goes in a fixed box ([KnownForms]).
        val signOnly: Boolean = false,
        val fallbackSpots: List<SignatureSpot> = emptyList()
    ) {
        /** Conditions still unticked (optional choices are the worker's own decision, so they are never "missing"). */
        val untickedCheckboxes get() = if (signOnly) emptyList() else checkboxes.filter { !it.initiallyTicked && !it.optional }
        /** The required conditions (everything that is not an optional choice). */
        val conditions get() = if (signOnly) emptyList() else checkboxes.filter { !it.optional }
        /** The optional choices, answered Yes / No by the worker. */
        val choices get() = if (signOnly) emptyList() else checkboxes.filter { it.optional }
    }

    data class SignResult(
        val success: Boolean,
        val signaturesPlaced: Int = 0,
        val checkboxesTicked: Int = 0,
        val message: String = ""
    )

    // PDF field flag bits (PDF 32000-1, 12.7.4.2)
    private const val FF_RADIO = 1 shl 15
    private const val FF_PUSHBUTTON = 1 shl 16
    private val OFF = PdfName("Off")

    // ---------------------------------------------------------------- discovery

    fun isSignatureFieldName(name: String): Boolean =
        name.trim().lowercase().endsWith("signature")

    fun isDateFieldName(name: String): Boolean {
        val n = name.substringAfterLast('.').lowercase()
        return n.endsWith("date") || n == "dob" || n.endsWith("_dob") ||
            n.endsWith("_dd") || n.endsWith("_mm") || n.endsWith("_yyyy")
    }

    /** Opens [file] read-only and lists what the signing screen needs. Never modifies the file. */
    /**
     * @param fileName the name the worker knows the file by (e.g. "Daniel Dempsey - 956A.pdf"). Only used for forms with
     *                 no signature field of their own ([KnownForms]); null = field-based signature spots only.
     */
    fun inspect(file: File, fileName: String? = null): FormInfo {
        // A throw-away writer: iText may need to register fonts while reading fields of PDFs
        // that lack /DR, which it can only do in write mode. Nothing is saved; [file] is untouched.
        val discard = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {}
        }
        PdfDocument(PdfReader(file), PdfWriter(discard)).use { doc ->
            patchFormFonts(doc)
            val form = PdfAcroForm.getAcroForm(doc, false)
            val fields = form?.formFields ?: emptyMap()
            if (fields.isEmpty()) {
                val known = fileName?.let { KnownForms.find(it, doc.numberOfPages) }
                    ?: return FormInfo(doc.numberOfPages, false, emptyList(), emptyList(), emptyList())
                val fixed = listOf(SignatureSpot(KnownForms.spotName(known), known.pageIndex, known.rect, true, known.nudgeX))
                return FormInfo(doc.numberOfPages, true, emptyList(), fixed, emptyList(), signOnly = true, fallbackSpots = fixed)
            }
            val boxes = mutableListOf<CheckboxInfo>()
            val spots = mutableListOf<SignatureSpot>()
            val dates = mutableListOf<String>()
            for ((name, field) in fields) {
                if (field.widgets.isEmpty()) continue   // parent-only nodes
                when {
                    isCheckbox(field) -> {
                        val w = field.widgets.first()
                        val rect = rectOf(w)
                        val tip = field.alternativeName?.toUnicodeString()?.trim()?.takeIf { it.isNotEmpty() }
                        boxes += CheckboxInfo(
                            name = name,
                            label = labelFor(name, field),
                            pageIndex = pageIndexOf(doc, w),
                            rect = rect,
                            onState = onStateOf(field),
                            initiallyTicked = isTicked(field),
                            optional = isChoiceField(name, tip),
                            tooltip = tip
                        )
                    }
                    isSignatureSpot(name, field) -> field.widgets.forEach { w ->
                        spots += SignatureSpot(name, pageIndexOf(doc, w), rectOf(w))
                    }
                    isDateFieldName(name) -> dates += name
                }
            }
            boxes.sortWith(compareBy<CheckboxInfo>({ it.pageIndex }, { -it.rect[3] }, { it.rect[0] }))
            spots.sortWith(compareBy<SignatureSpot>({ it.pageIndex }, { -it.rect[3] }))
            if (spots.isEmpty()) {
                // No signature field: a sign-only visa form with a known fixed signature box?
                val known = fileName?.let { KnownForms.find(it, doc.numberOfPages) }
                if (known != null) {
                    val fixed = listOf(SignatureSpot(KnownForms.spotName(known), known.pageIndex, known.rect, true, known.nudgeX))
                    return FormInfo(doc.numberOfPages, true, boxes, fixed, dates, signOnly = true, fallbackSpots = fixed)
                }
            }
            return FormInfo(doc.numberOfPages, true, boxes, spots, dates)
        }
    }

    // ---------------------------------------------------------------- signing

    /**
     * Writes a signed copy of [input] to [output].
     *
     * @param signature    the worker's cropped signature and its baseline (transparent background works best),
     *                     or null to leave signature spots untouched (used for previews before signing).
     * @param tickedByWorker names of checkboxes the worker tapped on. Boxes already ticked in the PDF stay
     *                     ticked whether or not they are in this set. Only OPTIONAL boxes can be switched off, via [untickedByWorker].
     * @param flatten      true = bake every field into the page so the signed copy can't be edited.
     */
    fun signForm(
        input: File,
        output: File,
        signature: SignatureImage?,
        tickedByWorker: Set<String>,
        flatten: Boolean = true,
        fallbackSpots: List<SignatureSpot> = emptyList(),   // fixed signature boxes, used only when the PDF has no signature field
        untickedByWorker: Set<String> = emptySet()           // OPTIONAL boxes the worker switched off (never applies to a condition)
    ): SignResult {
        return try {
            PdfDocument(PdfReader(input), PdfWriter(output)).use { doc ->
                patchFormFonts(doc)
                val form = PdfAcroForm.getAcroForm(doc, false)
                val fields = form?.formFields ?: emptyMap()
                if (fields.isEmpty() && fallbackSpots.isEmpty()) return SignResult(false, message = "PDF has no form fields")

                // 1) Checkboxes the worker tapped. Never touches anything else.
                var ticked = 0
                for (name in tickedByWorker) {
                    val field = fields[name] ?: continue
                    if (!isCheckbox(field) || isTicked(field)) continue
                    tick(field)
                    ticked++
                }
                // 1b) Optional choices the worker answered "No" on although the PDF had them ticked. Only boxes the PDF itself
                //     marks as optional can be switched off; conditions are never un-ticked, whatever the caller asks.
                if (untickedByWorker.isNotEmpty()) {
                    val optionalNames = optionalCheckboxNames(doc, fields)
                    for (name in untickedByWorker) {
                        val field = fields[name] ?: continue
                        if (name !in optionalNames || !isCheckbox(field) || !isTicked(field)) continue
                        untick(field)
                    }
                }

                // 2) Signature spots.
                var placed = 0
                if (signature != null) {
                    val image = ImageDataFactory.create(signature.png)
                    val spots = fields.filter { (n, f) -> f.widgets.isNotEmpty() && isSignatureSpot(n, f) }
                    // Collect page + rect first, then remove the empty fields, then draw.
                    val targets = spots.flatMap { (_, f) ->
                        f.widgets.mapNotNull { w -> pageOf(doc, w)?.let { it to rectOf(w) } }
                    }
                    // Things a signature should avoid: typed values of other fields and the page's own text.
                    val filled = fields.filter { (n, f) -> !spots.containsKey(n) && f.formType == PdfName.Tx && f.widgets.isNotEmpty() }
                    val obstaclesByPage = HashMap<PdfPage, List<FloatArray>>()
                    for ((page, _) in targets) {
                        if (obstaclesByPage.containsKey(page)) continue
                        val list = ArrayList<FloatArray>()
                        list += pageTextBoxes(page)
                        for ((_, f) in filled) {
                            val text = f.valueAsString ?: ""
                            if (text.isBlank()) continue
                            val size = f.fontSize.takeIf { it > 0f } ?: 10f
                            for (w in f.widgets) {
                                if (pageOf(doc, w) !== page) continue
                                val r = rectOf(w)
                                list += floatArrayOf(r[0], r[1], minOf(r[2], r[0] + text.length * size * 0.55f), r[3])
                            }
                        }
                        obstaclesByPage[page] = list
                    }
                    if (form != null) spots.keys.forEach { form.removeField(it) }
                    // No signature field in the PDF: use the fixed box(es) of a known sign-only form
                    val fixedTargets = if (targets.isEmpty()) fallbackSpots.mapNotNull { s ->
                        if (s.pageIndex in 0 until doc.numberOfPages) doc.getPage(s.pageIndex + 1) to s else null
                    } else emptyList()
                    // Field-box signature (LOO / IEA): the box is only an anchor, see placeSignature.
                    for ((page, r) in targets) {
                        placeSignature(doc, page, image, r, obstaclesByPage[page].orEmpty(), signature.baselineFromTop)
                        placed++
                    }
                    for ((page, spot) in fixedTargets) {
                        if (spot.fitInside) placeSignatureInside(doc, page, image, spot.rect, spot.nudgeX)
                        else placeSignature(doc, page, image, spot.rect, pageTextBoxes(page), signature.baselineFromTop)
                        placed++
                    }
                }

                // 3) Lock the document.
                if (flatten && form != null) form.flattenFields()

                SignResult(true, placed, ticked, "ok")
            }
        } catch (e: Exception) {
            SignResult(false, message = "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /**
     * The worker's signature ready for stamping: a tightly-cropped PNG, plus where its baseline is.
     * [baselineFromTop] is a fraction of the image height (0 = top edge, 1 = bottom edge). The baseline
     * is put on the PDF signature line; anything below it (tails of g, y, q ...) hangs below the line.
     */
    class SignatureImage(val png: ByteArray, val baselineFromTop: Float = 1f)

    /** Where to cut the drawn signature (pixels; right/bottom exclusive) and its baseline inside the cut. */
    data class SignatureCrop(
        val left: Int, val top: Int, val right: Int, val bottom: Int,
        val baselineFromTop: Float,   // fraction of the cut height
        val usedPadLine: Boolean
    )

    /**
     * Crops a drawn signature tightly to its ink (plus [pad] pixels), wherever on the pad it was drawn.
     *
     * Baseline:
     *  - If the worker signed ON the pad's "sign on the line" line (at pixel row [lineY]): the ink reaches
     *    the line (touches or crosses it) and most of the ink is above it, so the pad line is the baseline.
     *    Tails below it will hang below the PDF line, like handwriting on paper.
     *  - Otherwise (no line, or the signature is clearly away from it): the lowest ink is the baseline.
     * Returns null if nothing was drawn.
     */
    fun cropSignature(argb: IntArray, width: Int, height: Int, pad: Int = 4, lineY: Float? = null): SignatureCrop? {
        val b = inkBounds(argb, width, height) ?: return null
        val l = maxOf(0, b[0] - pad); val t = maxOf(0, b[1] - pad)
        val r = minOf(width, b[2] + pad); val bt = minOf(height, b[3] + pad)
        val inkTop = b[1].toFloat(); val inkBottom = (b[3] - 1).toFloat()
        val inkH = maxOf(1f, inkBottom - inkTop)

        var usesLine = false
        if (lineY != null) {
            val tol = maxOf(6f, height * 0.04f)
            // ink pixels above the line vs total
            var above = 0; var total = 0
            for (y in b[1] until b[3]) {
                val row = y * width
                var n = 0
                for (x in b[0] until b[2]) if (isInk(argb[row + x])) n++
                total += n
                if (y <= lineY + tol) above += n
            }
            val reachesLine = inkBottom >= lineY - tol          // touches or crosses the line
            val mostlyAbove = total > 0 && above >= total * 0.6f // body of the signature sits above it
            val startsAbove = inkTop < lineY - tol
            // A descender part should be a minority of the height
            val belowShare = (inkBottom - lineY) / inkH
            usesLine = reachesLine && mostlyAbove && startsAbove && belowShare <= 0.6f
        }
        val baselinePx = if (usesLine) lineY!!.coerceIn(inkTop, inkBottom) else inkBottom
        val frac = ((baselinePx - t) / (bt - t).toFloat()).coerceIn(0.05f, 1f)
        return SignatureCrop(l, t, r, bt, if (usesLine) frac else 1f, usesLine)
    }

    private fun isInk(p: Int): Boolean {
        val a = (p ushr 24) and 0xFF
        if (a < 24) return false
        val lum = (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
        return lum <= 235
    }

    /**
     * Bounding box of the "ink" in an ARGB pixel array (as returned by Android's Bitmap.getPixels),
     * i.e. pixels that are not transparent and not near-white. Returns [left, top, right, bottom]
     * (right/bottom exclusive) or null if the image is empty. Used to crop the blank margin around a
     * signature so it fills the small signature box instead of being shrunk to a dot.
     */
    fun inkBounds(argb: IntArray, width: Int, height: Int): IntArray? {
        var l = width; var t = height; var r = -1; var b = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (!isInk(argb[row + x])) continue
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        return if (r < 0) null else intArrayOf(l, t, r + 1, b + 1)
    }

    // ---------------------------------------------------------------- helpers

    private fun isCheckbox(field: PdfFormField): Boolean {
        if (field.formType != PdfName.Btn) return false
        val flags = field.fieldFlags
        return flags and FF_RADIO == 0 && flags and FF_PUSHBUTTON == 0
    }

    private fun isSignatureSpot(name: String, field: PdfFormField): Boolean {
        val type = field.formType
        if (type != PdfName.Tx && type != PdfName.Sig) return false
        if (type == PdfName.Sig && field.value != null) return false // already digitally signed
        val tip = field.alternativeName?.toUnicodeString()?.trim()?.lowercase()
        return isSignatureFieldName(name) || tip == "your signature"
    }

    /** The checkbox's own "on" appearance name, e.g. "Yes". Falls back to "Yes". */
    private fun onStateOf(field: PdfFormField): String =
        field.appearanceStates.firstOrNull { it != "Off" } ?: "Yes"

    private fun isTicked(field: PdfFormField): Boolean {
        val v = field.pdfObject.getAsName(PdfName.V)
        if (v != null && v != OFF) return true
        // Some generators only set /AS on the widget.
        return field.widgets.any { w ->
            val s = w.appearanceState
            s != null && s != OFF
        }
    }

    /** Switches an (optional) checkbox off: value and every widget's appearance go to Off. */
    private fun untick(field: PdfFormField) {
        field.pdfObject.put(PdfName.V, OFF)
        field.widgets.forEach { w -> w.setAppearanceState(OFF) }
        field.pdfObject.setModified()
    }

    // ---------------------------------------------------------------- optional choices

    private val OPTIONAL_WORD = Regex("""(\(\s*optional\s*\))|(?<![A-Za-z])optional(?![A-Za-z])""", RegexOption.IGNORE_CASE)

    /**
     * True if [text] carries File Bot's optional-choice marker: "(optional)" in any case, or the word on its own
     * ("require_advance_optional", "Mobile phone - optional"). Used only on the field name and the tooltip.
     */
    fun isOptionalText(text: String?): Boolean = text != null && OPTIONAL_WORD.containsMatchIn(text.replace('_', ' ').replace('-', ' '))

    /**
     * True if this checkbox is a worker Yes / No choice. File Bot marks it in the PDF field, never by printed page text:
     *  - the field name or tooltip (`/TU`) contains "(optional)" or the standalone word "optional", or
     *  - the field name (the part after the last dot) starts with `choice_` (any case), e.g. `choice_mobile_phone`.
     * Everything else is a locked required condition, even if the printed label says "(Optional)".
     */
    fun isChoiceField(name: String, tooltip: String? = null): Boolean {
        if (isOptionalText(name) || isOptionalText(tooltip)) return true
        return name.substringAfterLast('.').trim().startsWith("choice_", ignoreCase = true)
    }

    /** The question shown for an optional choice: the label without "(optional)", the "I agree:" prefix or a trailing colon. */
    fun choiceQuestion(label: String): String {
        var t = label.replace(Regex("""\(\s*optional\s*\)""", RegexOption.IGNORE_CASE), " ")
        t = t.replace(Regex("""(?<![A-Za-z])optional(?![A-Za-z])""", RegexOption.IGNORE_CASE), " ")
        t = t.replace(Regex("""^\s*(I agree|Deduction|Choice)\s*:\s*""", RegexOption.IGNORE_CASE), "")
        t = t.replace(Regex("""^\s*choice[_ ]""", RegexOption.IGNORE_CASE), "")
        t = t.replace('_', ' ').replace('-', ' ')
        t = t.replace(Regex("""\s+"""), " ").trim().trim('-', ':', ' ')
        return t.replaceFirstChar { it.uppercase() }
    }

    private fun optionalCheckboxNames(doc: PdfDocument, fields: Map<String, PdfFormField>): Set<String> =
        fields.filter { (name, field) -> !field.widgets.isEmpty() && isCheckbox(field) && isChoiceField(name, field.alternativeName?.toUnicodeString()) }.keys

    private fun tick(field: PdfFormField) {
        val on = PdfName(onStateOf(field))
        val widgetsWithOnLook = field.widgets.filter { hasNormalAppearance(it, on) }
        if (widgetsWithOnLook.isNotEmpty()) {
            // Use the tick drawing that is already in the PDF; just switch it on.
            field.pdfObject.put(PdfName.V, on)
            field.widgets.forEach { w -> w.setAppearanceState(if (hasNormalAppearance(w, on)) on else OFF) }
            field.pdfObject.setModified()
        } else {
            // No ready-made tick in the file: let iText draw one.
            field.setValue(on.value)
        }
    }

    private fun hasNormalAppearance(w: PdfWidgetAnnotation, state: PdfName): Boolean {
        val n = w.appearanceDictionary?.get(PdfName.N) as? PdfDictionary ?: return false
        return n.containsKey(state)
    }

    /**
     * Production LOOs have no form-level default appearance (/DA) or font resources (/DR),
     * yet their fields say "/Helv ... Tf". iText looks those fonts up as soon as it reads the
     * form and fails with "Dictionary doesn't have supported font data" if they're missing.
     * So, BEFORE iText reads the fields, add any font the fields mention but /DR lacks, plus a
     * default /DA. Existing entries are never replaced. Must be called before getAcroForm().
     */
    private fun patchFormFonts(doc: PdfDocument) {
        val acro = doc.catalog.pdfObject.getAsDictionary(PdfName.AcroForm) ?: return
        val fieldsArr = acro.getAsArray(PdfName.Fields) ?: return
        val wanted = linkedSetOf("Helv")
        val fontRef = Regex("/([^\\s/\\[\\]()<>]+)\\s+[-\\d.]+\\s+Tf")
        fun collect(d: PdfDictionary, depth: Int) {
            if (depth > 12) return
            d.getAsString(PdfName.DA)?.toUnicodeString()?.let { da ->
                fontRef.findAll(da).forEach { wanted += it.groupValues[1] }
            }
            val kids = d.getAsArray(PdfName.Kids) ?: return
            for (i in 0 until kids.size()) kids.getAsDictionary(i)?.let { collect(it, depth + 1) }
        }
        for (i in 0 until fieldsArr.size()) fieldsArr.getAsDictionary(i)?.let { collect(it, 0) }

        if (acro.getAsString(PdfName.DA) == null) acro.put(PdfName.DA, PdfString("/Helv 0 Tf 0 g"))
        var dr = acro.getAsDictionary(PdfName.DR)
        if (dr == null) { dr = PdfDictionary(); acro.put(PdfName.DR, dr) }
        var fonts = dr.getAsDictionary(PdfName.Font)
        if (fonts == null) { fonts = PdfDictionary(); dr.put(PdfName.Font, fonts) }
        for (name in wanted) {
            val key = PdfName(name)
            if (fonts.getAsDictionary(key) != null) continue
            val base = when (name) {
                "ZaDb" -> "ZapfDingbats"
                "TiRo" -> "Times-Roman"
                "Cour" -> "Courier"
                "HeBo" -> "Helvetica-Bold"
                else -> "Helvetica"
            }
            val f = PdfDictionary()
            f.put(PdfName.Type, PdfName.Font)
            f.put(PdfName.Subtype, PdfName.Type1)
            f.put(PdfName.BaseFont, PdfName(base))
            if (base != "ZapfDingbats") f.put(PdfName.Encoding, PdfName.WinAnsiEncoding)
            fonts.put(key, f)
        }
        acro.setModified()
    }

    /**
     * Draws the signature using the field box as an ANCHOR, not a hard limit.
     *
     * The printed signature boxes are tiny (about 15-23 pt tall), which would shrink a normal signature to a
     * few pixels. So the signature's BASELINE sits on the bottom edge of the box (the signature line):
     *  - about 42 pt of signature above the line (then 38, 35, 30, 26 if that doesn't fit);
     *  - tails below the baseline (g, y, q ...) hang below the line, a little into the space below;
     *  - aspect ratio always kept (one scale factor for both directions);
     *  - width limited to the box width, or 150 pt if the box is narrower, and to the page margin;
     *  - never above the top page margin;
     *  - slides sideways (a little past a narrow box's right end if needed) so the part above the box,
     *    and any tail below the line, don't touch other text or typed values (names, dates).
     *    If no spot is clear even at the smallest size, the 35 pt position with the least overlap is used.
     */
    private fun placeSignature(
        doc: PdfDocument,
        page: PdfPage,
        image: com.itextpdf.io.image.ImageData,
        r: FloatArray,
        obstacles: List<FloatArray>,
        baselineFromTop: Float = 1f
    ) {
        val boxW = r[2] - r[0]
        val boxH = r[3] - r[1]
        if (boxW <= 0 || boxH <= 0 || image.width <= 0 || image.height <= 0) return
        val pageBox = page.pageSize
        val margin = 24f
        val aspect = image.width.toFloat() / image.height.toFloat()
        val baseFrac = baselineFromTop.coerceIn(0.05f, 1f)
        val line = r[1] + 1f          // PDF y of the signature line
        val maxTop = pageBox.top - margin
        val maxW = minOf(maxOf(boxW, 150f), pageBox.right - margin - r[0])

        // Returns [width, height, below]: total image size and how far it hangs below the line.
        fun sizeFor(aboveTarget: Float): FloatArray {
            var h = minOf(aboveTarget, maxTop - line) / baseFrac
            var w = h * aspect
            if (w > maxW) { w = maxW; h = w / aspect }
            val below = h * (1f - baseFrac)
            if (line - below < pageBox.bottom + margin) {           // never off the bottom margin
                h = (line - pageBox.bottom - margin) / (1f - baseFrac); w = h * aspect
            }
            return floatArrayOf(w, h, h * (1f - baseFrac))
        }
        fun overlapArea(x: Float, s: FloatArray): Float {
            val top = line - s[2] + s[1]
            var sum = 0f
            for (o in obstacles) {
                val ox = minOf(x + s[0], o[2]) - maxOf(x, o[0])
                if (ox <= 0f) continue
                // part rising above the box
                if (top > r[3]) {
                    val oy = minOf(top, o[3]) - maxOf(r[3], o[1])
                    if (oy > 0f) sum += ox * oy
                }
                // tail hanging below the line
                if (s[2] > 0.5f) {
                    val oy = minOf(line, o[3]) - maxOf(line - s[2], o[1])
                    if (oy > 0f) sum += ox * oy
                }
            }
            return sum
        }
        fun xCandidates(w: Float): List<Float> {
            // May run a little past the right end of a narrow box (the printed line continues there).
            val overflow = maxOf(boxW * 0.5f, 60f)
            val xmax = maxOf(r[0], minOf(r[2] - w + overflow, pageBox.right - margin - w))
            val out = ArrayList<Float>()
            var x = r[0] + 1f
            while (x < xmax) { out += x; x += 6f }
            out += xmax
            return out
        }

        var best: Triple<Float, FloatArray, Float>? = null   // x, size, overlap
        for (target in floatArrayOf(42f, 38f, 35f, 30f, 26f)) {
            val sz = sizeFor(target)
            val clear = xCandidates(sz[0]).firstOrNull { overlapArea(it, sz) == 0f }
            if (clear != null) { best = Triple(clear, sz, 0f); break }
        }
        if (best == null) {
            val sz = sizeFor(35f)
            best = xCandidates(sz[0]).map { Triple(it, sz, overlapArea(it, sz)) }.minByOrNull { it.third }
        }
        val (x, sz, _) = best ?: return
        val canvas = PdfCanvas(page.newContentStreamAfter(), page.resources, doc)
        canvas.saveState()
        canvas.addImageWithTransformationMatrix(image, sz[0], 0f, 0f, sz[1], x, line - sz[2])
        canvas.restoreState()
        canvas.release()
    }

    /**
     * Draws the signature FULLY inside the printed box [r] (known visa forms): scaled to fit with a small padding, aspect
     * ratio kept, vertically centred, [nudgeX] points in from the left edge, never past the right edge. The image is the
     * signature cropped to its ink, so no blank margin is wasted and no ink is cut off or outside the box.
     */
    private fun placeSignatureInside(doc: PdfDocument, page: PdfPage, image: com.itextpdf.io.image.ImageData, r: FloatArray, nudgeX: Float) {
        if (image.width <= 0 || image.height <= 0) return
        val b = PlacementMath.fitInside(r, image.width.toInt(), image.height.toInt(), nudgeX)
        if (b.width <= 0f || b.height <= 0f) return
        val canvas = PdfCanvas(page.newContentStreamAfter(), page.resources, doc)
        canvas.saveState()
        canvas.addImageWithTransformationMatrix(image, b.width, 0f, 0f, b.height, b.left, b.bottom)
        canvas.restoreState()
        canvas.release()
    }

    /** Rectangles (PDF points) of every piece of text drawn on the page. */
    private fun pageTextBoxes(page: PdfPage): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        val listener = object : com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener {
            override fun eventOccurred(data: com.itextpdf.kernel.pdf.canvas.parser.data.IEventData, type: com.itextpdf.kernel.pdf.canvas.parser.EventType) {
                val t = data as? com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo ?: return
                // Dotted / underscore leader lines are not "text" a signature needs to avoid.
                if (t.text.isNullOrBlank() || t.text.none { it.isLetterOrDigit() }) return
                val a = t.ascentLine; val d = t.descentLine
                val xs = floatArrayOf(a.startPoint.get(0), a.endPoint.get(0), d.startPoint.get(0), d.endPoint.get(0))
                val ys = floatArrayOf(a.startPoint.get(1), a.endPoint.get(1), d.startPoint.get(1), d.endPoint.get(1))
                out += floatArrayOf(xs.min(), ys.min(), xs.max(), ys.max())
            }
            override fun getSupportedEvents(): Set<com.itextpdf.kernel.pdf.canvas.parser.EventType> =
                setOf(com.itextpdf.kernel.pdf.canvas.parser.EventType.RENDER_TEXT)
        }
        try {
            com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor(listener).processPageContent(page)
        } catch (e: Exception) {
            // If the page can't be read, place the signature without avoiding text.
        }
        return out
    }

    private fun rectOf(w: PdfWidgetAnnotation): FloatArray {
        val a = w.rectangle ?: return floatArrayOf(0f, 0f, 0f, 0f)
        val x0 = a.getAsNumber(0).floatValue(); val y0 = a.getAsNumber(1).floatValue()
        val x1 = a.getAsNumber(2).floatValue(); val y1 = a.getAsNumber(3).floatValue()
        return floatArrayOf(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
    }

    /** The page holding this widget. Uses /P when present, otherwise searches page /Annots. */
    private fun pageOf(doc: PdfDocument, w: PdfWidgetAnnotation): PdfPage? {
        w.page?.let { return it }
        val target = w.pdfObject
        for (i in 1..doc.numberOfPages) {
            val annots = doc.getPage(i).pdfObject.getAsArray(PdfName.Annots) ?: continue
            for (j in 0 until annots.size()) {
                if (annots.get(j, true) === target || annots.get(j, false)?.indirectReference == target.indirectReference && target.indirectReference != null) {
                    return doc.getPage(i)
                }
            }
        }
        return null
    }

    private fun pageIndexOf(doc: PdfDocument, w: PdfWidgetAnnotation): Int =
        pageOf(doc, w)?.let { doc.getPageNumber(it) - 1 } ?: -1

    /** Human label: tooltip if the PDF has one, otherwise the field name tidied up. */
    private fun labelFor(name: String, field: PdfFormField): String {
        field.alternativeName?.toUnicodeString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val short = name.substringAfterLast('.')
        val (prefix, rest) = when {
            short.startsWith("accept_") -> "I agree: " to short.removePrefix("accept_")
            short.startsWith("deduct_") -> "Deduction: " to short.removePrefix("deduct_")
            short.startsWith("choice_", ignoreCase = true) -> "" to short.substring("choice_".length)
            else -> "" to short
        }
        val words = rest.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        return prefix + words.replaceFirstChar { it.uppercase() }
    }
}
