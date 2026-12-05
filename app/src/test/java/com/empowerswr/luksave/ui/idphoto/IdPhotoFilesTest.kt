package com.empowerswr.luksave.ui.idphoto

import com.empowerswr.luksave.network.FileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdPhotoFilesTest {

    private fun item(name: String, url: String = "https://files.example/$name", modified: Any? = null, etag: String? = null) =
        FileItem(name = name, url = url, extension = "jpg", modified = modified, etag = etag)

    @Test
    fun recognisesPhotoSuffixCaseInsensitive() {
        assertTrue(IdPhotoFiles.isIdPhotoName("Jane Doe - PHOTO.jpg"))
        assertTrue(IdPhotoFiles.isIdPhotoName("jane doe - photo.JPG"))
        assertTrue(IdPhotoFiles.isIdPhotoName("Jane Doe - Photo.Jpg"))
        assertFalse(IdPhotoFiles.isIdPhotoName("Jane Doe - NID.jpg"))
        assertFalse(IdPhotoFiles.isIdPhotoName("PHOTO.jpg"))
        assertFalse(IdPhotoFiles.isIdPhotoName("Jane Doe PHOTO.jpg"))
    }

    @Test
    fun recognisesEncodedUrlName() {
        val url = "https://files.example/123/Jane%20Doe%20-%20PHOTO.jpg"
        assertTrue(IdPhotoFiles.isIdPhotoName(url))
        assertTrue(IdPhotoFiles.isIdPhoto(item(name = "scan.JPG", url = url)))
    }

    @Test
    fun newestUsesModifiedWhenPresent() {
        val older = item("Ann Lee - PHOTO.jpg", modified = "2026-01-01T10:00:00Z")
        val newer = item("Ann Lee - PHOTO.jpg", modified = "2026-12-05T06:20:00Z")
        val mid = item("Ann Lee - photo.JPG", modified = 1_700_000_000) // seconds
        val picked = IdPhotoFiles.newestIdPhoto(listOf(older, mid, newer, item("Ann Lee - NID.jpg", modified = "2026-12-06T00:00:00Z")))
        assertEquals(newer, picked)
    }

    @Test
    fun newestFallsBackToLastMatchWhenNoDates() {
        val a = item("A Person - PHOTO.jpg")
        val b = item("A Person - PHOTO.jpg", url = "https://files.example/newer.jpg")
        assertEquals(b, IdPhotoFiles.newestIdPhoto(listOf(item("other.pdf"), a, b)))
        assertNull(IdPhotoFiles.newestIdPhoto(listOf(item("A Person - NID.jpg"), item("notes.txt"))))
    }

    @Test
    fun cacheKeyPrefersEtagOverModified() {
        val f = item("Ann Lee - PHOTO.jpg", modified = "2026-12-05", etag = "abc123")
        assertEquals("Ann Lee - PHOTO.jpg|etag:abc123", IdPhotoFiles.cacheKey(f))
        val noEtag = item("Ann Lee - PHOTO.jpg", modified = "2026-12-05")
        assertEquals("Ann Lee - PHOTO.jpg|mod:2026-12-05", IdPhotoFiles.cacheKey(noEtag))
    }

    @Test
    fun parseModifiedAcceptsSecondsAndIso() {
        val sec = IdPhotoFiles.parseModified(1_700_000_000L)
        assertNotNull(sec)
        assertTrue(sec!! > 1_000_000_000_000L)
        val iso = IdPhotoFiles.parseModified("2026-12-05T06:20:00Z")
        assertNotNull(iso)
    }
}
