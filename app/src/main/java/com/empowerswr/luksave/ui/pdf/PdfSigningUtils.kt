package com.empowerswr.luksave.ui.pdf

import android.graphics.Bitmap
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.forms.PdfAcroForm
import com.itextpdf.io.image.ImageData
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.io.font.constants.StandardFonts
import com.itextpdf.kernel.pdf.PdfName.BaseFont

data class PlacedAnnotation(
    val pageIndex: Int,          // 0-based
    val type: AnnotationType,
    val pdfX: Float,             // absolute PDF points (bottom-left origin)
    val pdfY: Float,
    val width: Float,
    val height: Float,
    val bitmap: Bitmap? = null,  // only for SIGNATURE
    // Manual placement (ManualPlacementDialog): where the stamp was dropped on the page AS SHOWN. When set, pdfX/pdfY/width/
    // height are ignored and the position is worked out from the page's own box and /Rotate (see PlacementMath).
    val shown: PlacementMath.Shown? = null
)

enum class AnnotationType { SIGNATURE, CHECKMARK }

object PdfSigningUtils {

    /**
     * Signs a PDF that has real form fields (File Bot's fillable LOO / IEA).
     * The signature goes into every field whose name ends in "signature"; only the checkboxes in
     * [tickedByWorker] are switched on; boxes that were already ticked are never cleared.
     * See [PdfFormSigner] for the rules. Returns the result so the caller can show a message.
     */
    fun signFormPdf(
        inputFile: File,
        outputFile: File,
        signature: DrawnSignature?,
        tickedByWorker: Set<String>,
        flatten: Boolean = true,
        fallbackSpots: List<PdfFormSigner.SignatureSpot> = emptyList(),
        untickedByWorker: Set<String> = emptySet(),
        manual: List<PlacedAnnotation> = emptyList()
    ): PdfFormSigner.SignResult {
        val prepared = signature?.let { signatureForStamping(it) }
        if (signature != null && prepared == null) {
            return PdfFormSigner.SignResult(false, message = "The signature is empty. Please draw it again.")
        }
        // A fillable form with no signature box of its own: the worker's hand-placed signature is stamped AFTER the form is
        // filled and flattened, in a second pass on a temporary copy.
        val target = if (manual.isEmpty()) outputFile else File(outputFile.parentFile, outputFile.name + ".form.tmp")
        val result = PdfFormSigner.signForm(inputFile, target, prepared, tickedByWorker, flatten, fallbackSpots, untickedByWorker)
        if (result.success && manual.isNotEmpty()) {
            val ok = fillAndSignContract(target, outputFile, emptyMap(), manual)
            target.delete()
            if (!ok) return PdfFormSigner.SignResult(false, message = "Could not place the signature on the page.")
            return result.copy(signaturesPlaced = result.signaturesPlaced + manual.count { it.type == AnnotationType.SIGNATURE })
        }
        if (manual.isNotEmpty()) target.delete()
        if (result.success) {
            Timber.i("signFormPdf: ${result.signaturesPlaced} signature(s), ${result.checkboxesTicked} box(es) ticked, flatten=$flatten")
        } else {
            Timber.e("signFormPdf failed: ${result.message}")
        }
        return result
    }

    /**
     * Crops the drawn signature tightly to its ink, wherever on the pad it was drawn, works out its
     * baseline (the pad's "sign on the line" line if the worker used it, otherwise the lowest ink), and
     * encodes it as PNG with a transparent background. Returns null if nothing was drawn.
     */
    fun signatureForStamping(signature: DrawnSignature): PdfFormSigner.SignatureImage? {
        val bitmap = signature.bitmap
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val crop = PdfFormSigner.cropSignature(pixels, w, h, lineY = signature.lineY) ?: return null
        Timber.i("Signature crop ${crop.right - crop.left}x${crop.bottom - crop.top}, baseline=${crop.baselineFromTop}, usedPadLine=${crop.usedPadLine}")
        val cropped = Bitmap.createBitmap(bitmap, crop.left, crop.top, crop.right - crop.left, crop.bottom - crop.top)
        val stream = ByteArrayOutputStream()
        cropped.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return PdfFormSigner.SignatureImage(stream.toByteArray(), crop.baselineFromTop)
    }

    /** Old behaviour, kept for PDFs that have no form fields. */

    fun fillAndSignContract(

        inputFile: File,
        outputFile: File,
        formValues: Map<String, String> = emptyMap(),
        annotations: List<PlacedAnnotation> = emptyList()
    ): Boolean {
        return try {
            Timber.i("fillAndSignContract called with ${annotations.size} annotations")
            PdfReader(inputFile).use { reader ->
                PdfWriter(outputFile).use { writer ->
                    val pdfDoc = PdfDocument(reader, writer)
                    val form = PdfAcroForm.getAcroForm(pdfDoc, true)

                    // Fill text fields
                    formValues.forEach { (fieldName, value) ->
                        form.getField(fieldName)?.setValue(value)
                    }

                    // Stamp annotations
                    annotations.forEach { ann ->
                        try {
                            Timber.d("Stamping annotation type=${ann.type} on page ${ann.pageIndex}")

                            val page = pdfDoc.getPage(ann.pageIndex + 1)
                            val canvas = PdfCanvas(page, true)   // true = old content wrapped in q/Q, so our drawing starts from a clean state
                            val shown = ann.shown
                            // Where the stamp goes in PDF user space. Dropped by hand: from the fractions of the page picture and the
                            // page's crop box + /Rotate. Otherwise (older callers): the box given in PDF points.
                            val cb = page.cropBox
                            val rot = page.rotation

                            when (ann.type) {
                                AnnotationType.SIGNATURE -> {
                                    ann.bitmap?.let { bmp ->
                                        val stream = ByteArrayOutputStream()
                                        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, stream)
                                        val imageData = ImageDataFactory.create(stream.toByteArray())
                                        if (shown != null) {
                                            val m = PlacementMath.imageMatrix(shown, cb.x, cb.y, cb.width, cb.height, rot)
                                            canvas.addImageWithTransformationMatrix(imageData, m[0], m[1], m[2], m[3], m[4], m[5], false)
                                        } else {
                                            // pdfX/pdfY = bottom-left of the box in PDF points, width/height = box size (aspect kept by the caller)
                                            canvas.addImageWithTransformationMatrix(imageData, ann.width, 0f, 0f, ann.height, ann.pdfX, ann.pdfY, false)
                                        }
                                        Timber.i("Stamped SIGNATURE on page ${ann.pageIndex}")
                                    }
                                }
                                AnnotationType.CHECKMARK -> {
                                    try {
                                        // Three points of the tick, in the stamp's own unit square (0..1, up), mapped like the image.
                                        val units = arrayOf(0.12f to 0.52f, 0.40f to 0.18f, 0.90f to 0.85f)
                                        val pts = units.map { (i, j) ->
                                            if (shown != null) PlacementMath.unitToPdf(shown, i, j, cb.x, cb.y, cb.width, cb.height, rot)
                                            else (ann.pdfX + ann.width * i) to (ann.pdfY + ann.height * j)
                                        }
                                        val lineW = (if (shown != null) shown.widthPt else ann.width) * 0.1f
                                        canvas.setStrokeColor(com.itextpdf.kernel.colors.DeviceRgb(0, 110, 0))
                                        canvas.setLineWidth(lineW.coerceIn(1.5f, 6f))
                                        canvas.setLineCapStyle(1)
                                        canvas.setLineJoinStyle(1)
                                        canvas.moveTo(pts[0].first.toDouble(), pts[0].second.toDouble())
                                        canvas.lineTo(pts[1].first.toDouble(), pts[1].second.toDouble())
                                        canvas.lineTo(pts[2].first.toDouble(), pts[2].second.toDouble())
                                        canvas.stroke()
                                        Timber.i("Tick on page ${ann.pageIndex}")
                                    } catch (e: Exception) {
                                        Timber.e(e, "Failed to stamp checkmark")
                                    }
                                }
                            }
                            canvas.release()
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to stamp annotation on page ${ann.pageIndex}")

                        }
                    }
                    Timber.i("Finished stamping ${annotations.size} annotations")
                    pdfDoc.close()
                }
            }
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to fill and sign PDF")
            false
        }
    }
}

private fun createImageDataFromBitmap(bitmap: Bitmap): com.itextpdf.io.image.ImageData {
    val stream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 90, stream)
    return ImageDataFactory.create(stream.toByteArray())
}
