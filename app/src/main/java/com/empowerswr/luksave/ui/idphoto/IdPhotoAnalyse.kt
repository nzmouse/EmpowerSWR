package com.empowerswr.luksave.ui.idphoto

import android.content.Context
import android.graphics.Bitmap
import com.empowerswr.luksave.network.FileItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Runs the same [IdPhotoSpec] checks used at capture time on an already-uploaded
 * (already cropped) ID photo, without recropping it.
 */
object IdPhotoAnalyse {

    fun evaluateExistingFile(path: String): IdPhotoSpec.Report {
        val bmp = IdPhotoEncoder.loadOriented(path)
        return try {
            evaluateBitmapAsIs(bmp)
        } finally {
            // loadOriented always returns a new bitmap we own here
        }
    }

    fun evaluateBitmapAsIs(bmp: Bitmap): IdPhotoSpec.Report {
        val faces = detectFaces(bmp)
        val main = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
        val geom = main?.let { toGeom(it) }
        val (px, pw, ph) = IdPhotoEncoder.argbPixels(bmp, step = 4)
        val scaleX = pw.toDouble() / bmp.width.coerceAtLeast(1)
        val scaleY = ph.toDouble() / bmp.height.coerceAtLeast(1)
        val facePx = geom?.let {
            IdPhotoSpec.RectI(
                (it.box.left * scaleX).toInt(),
                (it.box.top * scaleY).toInt(),
                (it.box.right * scaleX).toInt(),
                (it.box.bottom * scaleY).toInt()
            )
        }
        val mean = IdPhotoSpec.meanLuma(px)
        val blur = IdPhotoSpec.laplacianVariance(px, pw, ph)
        val bg = facePx?.let { IdPhotoSpec.backgroundStats(px, pw, ph, it) }
        return IdPhotoSpec.evaluate(
            faceCount = faces.size,
            face = geom,
            imageW = bmp.width,
            imageH = bmp.height,
            meanLuma = mean,
            blur = blur,
            bg = bg,
            crop = IdPhotoSpec.RectI(0, 0, bmp.width, bmp.height)
        )
    }

    fun evaluateDownloadedPhoto(context: Context, item: FileItem): IdPhotoCheckResult {
        val dest = File(context.cacheDir, "id-photo-check.jpg")
        download(item.url, dest)
        val report = evaluateExistingFile(dest.absolutePath)
        val hash = contentHash(dest)
        val result = IdPhotoCheckResult(
            compatible = report.warnings.isEmpty(),
            hintsBi = report.warnings.map { it.hintBi },
            hintsEn = report.warnings.map { it.hintEn }
        )
        IdPhotoCheckCache.put(context, item, result, hash)
        return result
    }

    fun contentHash(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { b -> "%02x".format(b) }.take(16)
    }

    private fun download(url: String, dest: File) {
        val client = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("empty body")
            dest.outputStream().use { out -> body.byteStream().copyTo(out) }
        }
        if (dest.length() < 100) throw IOException("Downloaded ID photo was empty")
    }

    private fun detectFaces(bmp: Bitmap): List<Face> {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.1f)
                .build()
        )
        val input = InputImage.fromBitmap(bmp, 0)
        return try {
            val task = detector.process(input)
            val latch = java.util.concurrent.CountDownLatch(1)
            var result: List<Face> = emptyList()
            var error: Exception? = null
            task.addOnCompleteListener {
                try {
                    result = task.result ?: emptyList()
                } catch (e: Exception) {
                    error = e
                }
                latch.countDown()
            }
            latch.await()
            error?.let { Timber.e(it, "ID photo face detect failed") }
            result
        } finally {
            detector.close()
        }
    }

    private fun toGeom(face: Face): IdPhotoSpec.FaceGeom {
        val b = face.boundingBox
        val left = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val right = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val eyeY = when {
            left != null && right != null -> (left.y + right.y) / 2.0
            left != null -> left.y.toDouble()
            right != null -> right.y.toDouble()
            else -> null
        }
        return IdPhotoSpec.FaceGeom(
            box = IdPhotoSpec.RectI(b.left, b.top, b.right, b.bottom),
            eyeY = eyeY,
            yawDeg = face.headEulerAngleY,
            pitchDeg = face.headEulerAngleX,
            rollDeg = face.headEulerAngleZ,
            leftEyeOpen = face.leftEyeOpenProbability,
            rightEyeOpen = face.rightEyeOpenProbability,
            smiling = face.smilingProbability
        )
    }
}
