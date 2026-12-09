package com.empowerswr.luksave.ui.pdf

import java.io.File
import java.security.MessageDigest

/**
 * One worker's signature, stored only on this phone.
 *
 * The PNG is the pad bitmap (transparent background, the "sign on the line" line is not drawn on it).
 * [Saved.lineY] is that line's pixel row inside the bitmap, the same value [DrawnSignature.lineY] carries,
 * so a reused signature lines up on a form the same way a freshly drawn one does.
 *
 * Files are named from the logged-in worker id ([com.empowerswr.luksave.PrefsHelper.getWorkerId]), so a
 * different worker on this phone does not get the previous signature. Nothing in this store is uploaded.
 */
object SavedSignatureStore {
    const val DIR_NAME = "saved-signatures"

    data class Saved(val png: ByteArray, val lineY: Float?)

    fun directory(filesDir: File): File = File(filesDir, DIR_NAME)

    fun exists(dir: File, workerId: String): Boolean {
        if (workerId.isBlank()) return false
        val png = pngFile(dir, workerId)
        return png.isFile && png.length() > 0L
    }

    /** Writes the PNG and its line row. Returns false when there is nothing to store. */
    fun save(dir: File, workerId: String, png: ByteArray, lineY: Float?): Boolean {
        if (workerId.isBlank() || png.isEmpty()) return false
        if (!dir.exists() && !dir.mkdirs()) return false
        val pngTarget = pngFile(dir, workerId)
        val metaTarget = metaFile(dir, workerId)
        if (!writeAtomically(pngTarget, png)) return false
        if (!writeAtomically(metaTarget, encodeMeta(lineY).toByteArray(Charsets.UTF_8))) {
            pngTarget.delete()
            return false
        }
        return true
    }

    fun load(dir: File, workerId: String): Saved? {
        if (workerId.isBlank()) return null
        val pngFile = pngFile(dir, workerId)
        if (!pngFile.isFile) return null
        val png = pngFile.readBytes()
        if (png.isEmpty()) return null
        val lineY = if (metaFile(dir, workerId).isFile) {
            decodeMeta(metaFile(dir, workerId).readText(Charsets.UTF_8))
        } else {
            null
        }
        return Saved(png, lineY)
    }

    fun forget(dir: File, workerId: String) {
        if (workerId.isBlank()) return
        pngFile(dir, workerId).delete()
        metaFile(dir, workerId).delete()
        File(dir, pngFile(dir, workerId).name + ".tmp").delete()
        File(dir, metaFile(dir, workerId).name + ".tmp").delete()
    }

    /** Stable file name for this worker. Hex only, so the id cannot escape [dir]. */
    fun keyFor(workerId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(workerId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun encodeMeta(lineY: Float?): String =
        if (lineY == null || !lineY.isFinite()) "lineY=\n" else "lineY=${lineY.toRawBits()}\n"

    internal fun decodeMeta(text: String): Float? {
        val raw = text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("lineY=") }
            ?.removePrefix("lineY=")
            ?.trim()
            ?: return null
        if (raw.isEmpty()) return null
        val bits = raw.toIntOrNull() ?: return null
        val value = Float.fromBits(bits)
        return if (value.isFinite()) value else null
    }

    private fun pngFile(dir: File, workerId: String) = File(dir, keyFor(workerId) + ".png")

    private fun metaFile(dir: File, workerId: String) = File(dir, keyFor(workerId) + ".meta")

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean {
        val tmp = File(target.parentFile, target.name + ".tmp")
        return try {
            tmp.writeBytes(bytes)
            if (target.exists() && !target.delete()) return false
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            target.isFile && target.length() == bytes.size.toLong()
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }
}
