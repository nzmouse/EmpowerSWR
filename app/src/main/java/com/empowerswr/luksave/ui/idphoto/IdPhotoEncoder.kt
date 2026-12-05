package com.empowerswr.luksave.ui.idphoto

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Crop, scale and JPEG-encode an ID photo. Bitmap.compress writes no EXIF; we also strip any that a source file had. */
object IdPhotoEncoder {

    fun loadOriented(path: String): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val orient = try {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
        val maxSide = 4000
        var sample = 1
        val w = bounds.outWidth
        val h = bounds.outHeight
        while (w / sample > maxSide || h / sample > maxSide) sample *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Could not read the photo")
        return applyExif(raw, orient)
    }

    private fun applyExif(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out != src) src.recycle()
        return out
    }

    fun crop(src: Bitmap, rect: IdPhotoSpec.RectI): Bitmap {
        val r = rect.intersected(IdPhotoSpec.RectI(0, 0, src.width, src.height))
        if (r.width <= 0 || r.height <= 0) return src
        return Bitmap.createBitmap(src, r.left, r.top, r.width, r.height)
    }

    fun scale(src: Bitmap, w: Int, h: Int): Bitmap {
        if (src.width == w && src.height == h) return src
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(src, Rect(0, 0, src.width, src.height), Rect(0, 0, w, h), paint)
        return out
    }

    fun encodeJpeg(src: Bitmap): ByteArray {
        var w = IdPhotoSpec.OUT_W
        var h = IdPhotoSpec.OUT_H
        var q = 92
        var bmp = scale(src, w, h)
        var bytes = compress(bmp, q)
        if (bytes.size < IdPhotoSpec.MIN_BYTES) {
            w = IdPhotoSpec.LARGE_W
            h = IdPhotoSpec.LARGE_H
            val bigger = scale(src, w, h)
            if (bigger != bmp && bmp != src) bmp.recycle()
            bmp = bigger
            q = 95
            bytes = compress(bmp, q)
        }
        if (bytes.size < IdPhotoSpec.MIN_BYTES) {
            w = IdPhotoSpec.MAX_W
            h = IdPhotoSpec.MAX_H
            val bigger = scale(src, w, h)
            if (bigger != bmp && bmp != src) bmp.recycle()
            bmp = bigger
            q = 98
            bytes = compress(bmp, q)
        }
        while (bytes.size > IdPhotoSpec.MAX_BYTES && q > 72) {
            q -= 4
            bytes = compress(bmp, q)
        }
        if (bmp != src) bmp.recycle()
        return bytes
    }

    private fun compress(bmp: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    /**
     * Write JPEG bytes to [file], then set a UserComment with the check report and delete GPS tags.
     * Bitmap.compress itself writes no EXIF; this only adds the comment.
     */
    fun writeJpeg(file: File, jpeg: ByteArray, comment: String) {
        FileOutputStream(file).use { it.write(jpeg) }
        try {
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, comment.take(600))
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null)
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, null)
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, null)
            exif.setAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD, null)
            exif.saveAttributes()
            // saveAttributes can re-introduce a thumbnail; GPS stays cleared.
        } catch (_: Exception) {
            // The JPEG is still valid without the comment.
        }
    }

    fun argbPixels(bmp: Bitmap, step: Int = 2): Triple<IntArray, Int, Int> {
        val w = (bmp.width / step).coerceAtLeast(1)
        val h = (bmp.height / step).coerceAtLeast(1)
        val small = if (step == 1) bmp else scale(bmp, w, h)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val sw = small.width
        val sh = small.height
        if (small != bmp) small.recycle()
        return Triple(px, sw, sh)
    }
}
