package com.empowerswr.luksave.ui.pdf

/**
 * Sign-only government visa forms that Empower pre-populates (nothing for the worker to tick or type) and that
 * have NO signature form field of their own, so [PdfFormSigner] cannot find a signature spot by field name.
 * For these the worker's signature goes in a fixed box, found from the file name code and checked against the
 * page count so a new version of the form is never stamped blindly (it then falls back to the old behaviour).
 *
 * Coordinates are PDF points on an A4 page (595 x 842), origin bottom-left, measured on File Bot's own
 * pre-populated forms (all identical): see docs/luksave-forms/FORM-SIGNING.md.
 *
 * A better long-term fix is for File Bot to add a signature field called `applicant_signature` at the same place
 * when it populates the form: any PDF with such a field works with no entry in this table.
 *
 * Pure Kotlin (no Android classes) so it can be tested on a computer.
 */
object KnownForms {

    data class Known(
        val code: String,          // as in "<Firstname Surname> - <code>.pdf"
        val pageCount: Int,        // the form version we measured; any other count = not recognised
        val pageIndex: Int,        // 0-based page holding the worker's signature
        val rect: FloatArray,      // x0, y0, x1, y1
        val label: String,         // for the worker
        val nudgeX: Float = 0f     // PDF points the signature is moved right of the box's left edge (stays fully inside the box)
    )

    val FORMS: List<Known> = listOf(
        // Form 956A (PALM, AU), Part C Q30 "Your signature" (box 188 x 40). The authorised-recipient box on the left
        // and the "other persons" boxes below are not the worker's.
        // The signature is scaled to sit FULLY inside the box (see PlacementMath.fitInside) and sits 20 pt in from the left (Dan 5 Dec).
        Known("956A", 5, 3, floatArrayOf(380.13f, 460.09f, 567.88f, 499.85f), "Visa form", nudgeX = 20f),
        // INZ 1142 (RSE, June 2025 edition), Section H "Signature of applicant" (a single 295 x 14 pt line box, page 8).
        // Page 10 "Signature of person assisting" is the adviser's, not the worker's. The box is a thin line (14 pt high),
        // so a signature fitted inside it is small: that is the price of never touching the text around it.
        Known("INZ1142", 14, 7, floatArrayOf(134f, 328f, 429f, 342f), "Visa form")
    )

    private val CODE = Regex("""\s-\s(956A|INZ\s?1142)\s*\.pdf$""", RegexOption.IGNORE_CASE)

    /** "956A" or "INZ1142" from a file name like "Daniel Dempsey - 956A.pdf", else null. */
    fun codeOf(fileName: String): String? =
        CODE.find(ContractFiles.fileNameOf(fileName))?.groupValues?.get(1)?.uppercase()?.replace(" ", "")

    /** The known form for this file name and page count, or null (unknown form or a different version). */
    fun find(fileName: String, pageCount: Int): Known? {
        val code = codeOf(fileName) ?: return null
        return FORMS.firstOrNull { it.code == code && it.pageCount == pageCount }
    }

    /** Shown above a document that has no signing spot: the worker places the signature by hand (ManualPlacementDialog). */
    const val MANUAL_HINT = "Tap the pen, draw your signature, then drag it to where you sign."

    /**
     * A document in "To Sign/" with no signature field and no box in [FORMS] has no automatic signing spot. It is NOT
     * refused any more: the worker drags their signature to the right place by hand. (Saving it unsigned is still blocked.)
     */
    fun hasNoSigningSpot(isToSign: Boolean, signatureSpotCount: Int): Boolean = isToSign && signatureSpotCount == 0

    /** Name given to the fixed signature spot (a real field would have its own name). */
    fun spotName(k: Known) = "fixed:" + k.code
}
