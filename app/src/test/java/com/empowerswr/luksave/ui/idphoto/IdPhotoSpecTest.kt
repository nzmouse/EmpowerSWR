package com.empowerswr.luksave.ui.idphoto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.abs

class IdPhotoSpecTest {

    private fun rect(l: Int, t: Int, r: Int, b: Int) = IdPhotoSpec.RectI(l, t, r, b)

    @Test
    fun cropKeepsThreeByFourAspect() {
        val face = rect(400, 200, 800, 800) // 400×600
        val crop = IdPhotoSpec.cropRect(1200, 1600, face)
        val ratio = crop.width.toDouble() / crop.height
        assertTrue("aspect $ratio size=${crop.width}x${crop.height}", abs(ratio - 0.75) < 0.02)
    }

    @Test
    fun cropPlacesHeadNearSeventyFivePercent() {
        val face = rect(400, 250, 800, 850) // height 600
        val crop = IdPhotoSpec.cropRect(1600, 2000, face)
        val ratio = face.height.toDouble() / crop.height
        assertTrue("head ratio $ratio crop=${crop.width}x${crop.height}", abs(ratio - IdPhotoSpec.HEAD_TARGET) < 0.03)
    }

    @Test
    fun cropStaysInsideImage() {
        val face = rect(10, 10, 200, 300)
        val crop = IdPhotoSpec.cropRect(400, 400, face)
        assertTrue(crop.left >= 0 && crop.top >= 0)
        assertTrue(crop.right <= 400 && crop.bottom <= 400)
        assertTrue(crop.width > 0 && crop.height > 0)
    }

    @Test
    fun cropUsesEyeLineInTopHalf() {
        val face = rect(300, 200, 700, 800)
        val eyeY = 350.0
        val crop = IdPhotoSpec.cropRect(1200, 1600, face, eyeY)
        val rel = (eyeY - crop.top) / crop.height
        assertTrue("eye line at $rel", rel <= 0.50)
    }

    /** Plain light-grey 200×200 image with a darker 80×100 “head” in the middle. */
    private fun samplePlain(): Triple<IntArray, Int, Int> {
        val w = 200
        val h = 200
        val px = IntArray(w * h) { 0xFFD0D0D0.toInt() }
        for (y in 50 until 150) for (x in 60 until 140) px[y * w + x] = 0xFF886644.toInt()
        return Triple(px, w, h)
    }

    private fun gray(luma: Int): Int {
        val y = luma.coerceIn(0, 255)
        return (0xFF shl 24) or (y shl 16) or (y shl 8) or y
    }

    @Test
    fun brightnessOnPlainSampleIsInRange() {
        val (px, _, _) = samplePlain()
        val m = IdPhotoSpec.meanLuma(px)
        assertTrue("luma $m", m in 80.0..200.0)
    }

    @Test
    fun darkImageFailsBrightness() {
        val px = IntArray(100) { 0xFF101010.toInt() }
        val m = IdPhotoSpec.meanLuma(px)
        val r = IdPhotoSpec.evaluate(0, null, 10, 10, m, null, null)
        assertTrue(r.checks.any { it.id == "brightness" && it.severity == IdPhotoSpec.Severity.FAIL })
    }

    @Test
    fun uniformImageIsBlurryByLaplacian() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { 0xFFCCCCCC.toInt() }
        val v = IdPhotoSpec.laplacianVariance(px, w, h)
        assertTrue("variance $v should be ~0", v < 1.0)
        val r = IdPhotoSpec.evaluate(0, null, w, h, 180.0, v, null)
        assertTrue(r.checks.any { it.id == "blur" && it.severity == IdPhotoSpec.Severity.FAIL })
    }

    @Test
    fun checkerboardIsSharp() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if ((x + y) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        val v = IdPhotoSpec.laplacianVariance(px, w, h)
        assertTrue("variance $v", v > IdPhotoSpec.BLUR_MIN)
    }

    @Test
    fun lightPlainBackgroundPasses() {
        val (px, w, h) = samplePlain()
        val face = rect(60, 50, 140, 150)
        val bg = IdPhotoSpec.backgroundStats(px, w, h, face)
        assertTrue("bg mean ${bg.mean}", bg.mean >= IdPhotoSpec.BG_LUMA_MIN)
        assertTrue("bg var ${bg.variance}", bg.variance <= IdPhotoSpec.BG_VARIANCE_MAX)
    }

    @Test
    fun busyBackgroundWarns() {
        val w = 80
        val h = 80
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Highly patterned outside a centre box
            if (x in 30..50 && y in 25..55) 0xFF886644.toInt()
            else if ((x / 4 + y / 4) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF202020.toInt()
        }
        val bg = IdPhotoSpec.backgroundStats(px, w, h, rect(30, 25, 50, 55))
        val r = IdPhotoSpec.evaluate(1, IdPhotoSpec.FaceGeom(rect(30, 25, 50, 55)), w, h, 140.0, 200.0, bg)
        assertTrue("var=${bg.variance} ${r.checks}", r.checks.any { it.id == "background" && it.severity != IdPhotoSpec.Severity.PASS })
    }

    @Test
    fun lightGreyBackgroundWithGradientPasses() {
        val w = 200
        val h = 240
        val face = rect(70, 60, 130, 150)
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Light grey around luma 120, with a smooth left-to-right and top-to-bottom falloff.
            val yv = 120 + ((x - w / 2) * 40) / w + ((y - h / 2) * 24) / h
            gray(yv)
        }
        for (y in face.top until face.bottom) for (x in face.left until face.right) {
            px[y * w + x] = 0xFF886644.toInt()
        }
        // Dark shirt / shoulders below the chin must not be treated as background.
        for (y in face.bottom until h) for (x in 40 until 160) {
            px[y * w + x] = 0xFF223355.toInt()
        }
        val bg = IdPhotoSpec.backgroundStats(px, w, h, face)
        val r = IdPhotoSpec.evaluate(1, IdPhotoSpec.FaceGeom(face), w, h, 130.0, 200.0, bg)
        assertTrue(
            "mean=${bg.mean} spread=${bg.variance} face=${bg.faceMean} sample=${bg.sample} ${r.checks}",
            r.checks.any { it.id == "background" && it.severity == IdPhotoSpec.Severity.PASS }
        )
        assertTrue("expected light-grey mean around 120, got ${bg.mean}", bg.mean in 100.0..145.0)
    }

    @Test
    fun whiteBackgroundPasses() {
        val w = 160
        val h = 200
        val face = rect(50, 40, 110, 130)
        val px = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        for (y in face.top until face.bottom) for (x in face.left until face.right) {
            px[y * w + x] = 0xFF886644.toInt()
        }
        val bg = IdPhotoSpec.backgroundStats(px, w, h, face)
        val r = IdPhotoSpec.evaluate(1, IdPhotoSpec.FaceGeom(face), w, h, 180.0, 200.0, bg)
        assertTrue("mean=${bg.mean} spread=${bg.variance} ${r.checks}", r.checks.any { it.id == "background" && it.severity == IdPhotoSpec.Severity.PASS })
    }

    @Test
    fun darkBackgroundWarns() {
        val w = 160
        val h = 200
        val face = rect(50, 40, 110, 130)
        val px = IntArray(w * h) { 0xFF303030.toInt() } // luma 48
        for (y in face.top until face.bottom) for (x in face.left until face.right) {
            px[y * w + x] = 0xFFC4A882.toInt() // lit face
        }
        val bg = IdPhotoSpec.backgroundStats(px, w, h, face)
        val r = IdPhotoSpec.evaluate(1, IdPhotoSpec.FaceGeom(face), w, h, 120.0, 200.0, bg)
        assertTrue("mean=${bg.mean} face=${bg.faceMean} ${r.checks}", r.checks.any {
            it.id == "background" && it.severity == IdPhotoSpec.Severity.WARN && it.hintEn.contains("light background")
        })
        assertTrue("dark wall should be well under the floor, got ${bg.mean}", bg.mean < IdPhotoSpec.BG_LUMA_MIN)
    }

    @Test
    fun oneFacePassZeroFaceFail() {
        val face = IdPhotoSpec.FaceGeom(rect(200, 150, 600, 950))
        val ok = IdPhotoSpec.evaluate(1, face, 800, 1200, 140.0, 200.0, null, rect(0, 0, 800, 1200))
        assertTrue(ok.checks.any { it.id == "faces" && it.ok })
        val none = IdPhotoSpec.evaluate(0, null, 800, 1200, 140.0, 200.0, null)
        assertTrue(none.checks.any { it.id == "faces" && it.severity == IdPhotoSpec.Severity.FAIL })
        val two = IdPhotoSpec.evaluate(2, null, 800, 1200, 140.0, 200.0, null)
        assertTrue(two.checks.any { it.id == "faces" && it.severity == IdPhotoSpec.Severity.FAIL })
    }

    @Test
    fun tooFarAndTooClose() {
        // frame 1000 tall; head 500 = 50% (too far); head 900 = 90% (too close)
        val far = IdPhotoSpec.evaluate(
            1, IdPhotoSpec.FaceGeom(rect(300, 250, 700, 750)), 1000, 1000, 140.0, 200.0, null, rect(0, 0, 1000, 1000)
        )
        assertTrue(far.checks.any { it.id == "head_size" && it.severity == IdPhotoSpec.Severity.FAIL && it.hintBi.contains("kolosap") })
        val close = IdPhotoSpec.evaluate(
            1, IdPhotoSpec.FaceGeom(rect(200, 50, 800, 950)), 1000, 1000, 140.0, 200.0, null, rect(0, 0, 1000, 1000)
        )
        assertTrue(close.checks.any { it.id == "head_size" && it.severity == IdPhotoSpec.Severity.FAIL && it.hintBi.contains("go bak") })
    }

    @Test
    fun yawAndSmileAndEyes() {
        val face = IdPhotoSpec.FaceGeom(
            box = rect(250, 150, 750, 1050),
            yawDeg = 25f, smiling = 0.8f, leftEyeOpen = 0.1f, rightEyeOpen = 0.9f
        )
        val r = IdPhotoSpec.evaluate(1, face, 1000, 1333, 140.0, 200.0, null, rect(0, 0, 1000, 1333))
        assertTrue(r.checks.any { it.id == "yaw" && it.severity == IdPhotoSpec.Severity.FAIL && it.hintBi.contains("Tanem fes i stret") })
        assertTrue(r.checks.any { it.id == "expression" && it.severity == IdPhotoSpec.Severity.WARN })
        assertTrue(r.checks.any { it.id == "eyes" && it.severity == IdPhotoSpec.Severity.FAIL && it.hintBi.contains("Openem ae") })
    }

    @Test
    fun submitAllowedEvenWhenChecksFail() {
        val r = IdPhotoSpec.evaluate(0, null, 100, 100, 10.0, 0.0, null)
        assertTrue(r.canSubmit)
        assertTrue(r.warnings.isNotEmpty())
        assertTrue(r.asMetadata().contains("faces=0"))
        assertTrue(r.asMetadata().contains("faces=FAIL"))
    }

    @Test
    fun outputSizeStepsUpWhenFileTooSmall() {
        assertEquals(1200 to 1600, IdPhotoSpec.outputSizeForFile(IdPhotoSpec.MIN_BYTES, 1200, 1600))
        assertEquals(IdPhotoSpec.LARGE_W to IdPhotoSpec.LARGE_H, IdPhotoSpec.outputSizeForFile(100_000, 1200, 1600))
        assertEquals(IdPhotoSpec.MAX_W to IdPhotoSpec.MAX_H, IdPhotoSpec.outputSizeForFile(100_000, IdPhotoSpec.LARGE_W, IdPhotoSpec.LARGE_H))
    }

    @Test
    fun fileSizeBoundsMatchNzPublicPage() {
        assertEquals(512 * 1024, IdPhotoSpec.MIN_BYTES)
        assertTrue(IdPhotoSpec.MAX_BYTES in 3_200_000..3_300_000)
    }
}
