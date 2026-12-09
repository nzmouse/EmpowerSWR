package com.empowerswr.luksave.ui.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SavedSignatureStoreTest {

    private fun tempDir() = Files.createTempDirectory("saved-sig").toFile()

    @Test
    fun roundTripKeepsPngBytesAndExactLineY() {
        val dir = tempDir()
        try {
            val png = byteArrayOf(1, 2, 3, 4, 5, 9)
            val lineY = 1000f * 0.68f
            assertTrue(SavedSignatureStore.save(dir, "worker-17", png, lineY))
            val loaded = SavedSignatureStore.load(dir, "worker-17")
            assertTrue(loaded != null)
            assertTrue(png.contentEquals(loaded!!.png))
            assertEquals(lineY.toRawBits(), loaded.lineY!!.toRawBits())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun workersDoNotShareASignature() {
        val dir = tempDir()
        try {
            assertTrue(SavedSignatureStore.save(dir, "worker-a", byteArrayOf(1, 1), 10f))
            assertTrue(SavedSignatureStore.save(dir, "worker-b", byteArrayOf(2, 2), 20f))
            val a = SavedSignatureStore.load(dir, "worker-a")
            val b = SavedSignatureStore.load(dir, "worker-b")
            assertTrue(byteArrayOf(1, 1).contentEquals(a!!.png))
            assertTrue(byteArrayOf(2, 2).contentEquals(b!!.png))
            assertEquals(10f.toRawBits(), a.lineY!!.toRawBits())
            assertEquals(20f.toRawBits(), b.lineY!!.toRawBits())
            SavedSignatureStore.forget(dir, "worker-a")
            assertFalse(SavedSignatureStore.exists(dir, "worker-a"))
            assertNull(SavedSignatureStore.load(dir, "worker-a"))
            assertTrue(SavedSignatureStore.exists(dir, "worker-b"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun workerIdCannotEscapeTheStoreDirectory() {
        val dir = tempDir()
        try {
            val tricky = "../other-worker"
            assertTrue(SavedSignatureStore.save(dir, tricky, byteArrayOf(7, 8), 3f))
            val stored = dir.listFiles().orEmpty().filter { it.isFile }
            assertTrue(stored.isNotEmpty())
            assertTrue(stored.all { it.parentFile == dir })
            assertTrue(stored.all { it.name.matches(Regex("[0-9a-f]+\\.(png|meta)")) })
            assertNotEquals(SavedSignatureStore.keyFor(tricky), SavedSignatureStore.keyFor("other-worker"))
            assertNull(SavedSignatureStore.load(dir, "other-worker"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun blankWorkerAndEmptyPngAreNotStored() {
        val dir = tempDir()
        try {
            assertFalse(SavedSignatureStore.save(dir, "", byteArrayOf(1), 1f))
            assertFalse(SavedSignatureStore.save(dir, "   ", byteArrayOf(1), 1f))
            assertFalse(SavedSignatureStore.save(dir, "worker", byteArrayOf(), 1f))
            assertFalse(SavedSignatureStore.exists(dir, ""))
            assertNull(SavedSignatureStore.load(dir, ""))
            SavedSignatureStore.forget(dir, "")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun missingOrBrokenLineFallsBackWithoutDroppingThePng() {
        val dir = tempDir()
        try {
            assertTrue(SavedSignatureStore.save(dir, "worker", byteArrayOf(4, 5), 12f))
            val meta = dir.listFiles()?.first { it.name.endsWith(".meta") }!!
            meta.writeText("nope\n")
            val broken = SavedSignatureStore.load(dir, "worker")
            assertTrue(byteArrayOf(4, 5).contentEquals(broken!!.png))
            assertNull(broken.lineY)

            meta.delete()
            val missing = SavedSignatureStore.load(dir, "worker")
            assertTrue(byteArrayOf(4, 5).contentEquals(missing!!.png))
            assertNull(missing.lineY)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun metaCodecKeepsFiniteLineAndDropsTheRest() {
        val line = 812.25f
        assertEquals(line.toRawBits(), SavedSignatureStore.decodeMeta(SavedSignatureStore.encodeMeta(line))!!.toRawBits())
        assertNull(SavedSignatureStore.decodeMeta(SavedSignatureStore.encodeMeta(null)))
        assertNull(SavedSignatureStore.decodeMeta(SavedSignatureStore.encodeMeta(Float.NaN)))
        assertNull(SavedSignatureStore.decodeMeta("lineY=not-a-number\n"))
        assertNull(SavedSignatureStore.decodeMeta(""))
    }
}
