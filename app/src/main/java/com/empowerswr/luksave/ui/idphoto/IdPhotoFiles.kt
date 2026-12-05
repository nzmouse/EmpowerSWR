package com.empowerswr.luksave.ui.idphoto

import com.empowerswr.luksave.network.FileItem
import java.net.URLDecoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Detects the worker's passport-style ID photo in the list_files.php listing.
 * The upload is named "<Firstname Surname> - PHOTO.jpg".
 */
object IdPhotoFiles {
    private val PHOTO_SUFFIX = Regex("""\s+-\s+PHOTO\.jpe?g$""", RegexOption.IGNORE_CASE)

    fun displayName(raw: String): String {
        var n = raw.substringBefore('?').substringAfterLast('/')
        n = n.replace("+", " ")
        n = n.replace("%20", " ", ignoreCase = true)
        if ('%' in n) {
            n = try { URLDecoder.decode(n, "UTF-8") } catch (_: Exception) { n }
        }
        return n.trim()
    }

    fun isIdPhotoName(name: String): Boolean = PHOTO_SUFFIX.containsMatchIn(displayName(name))

    fun isIdPhoto(item: FileItem): Boolean = isIdPhotoName(item.name) || isIdPhotoName(item.url)

    /** Newest PHOTO.jpg in the list. Uses [FileItem.modified] when present, otherwise the last match. */
    fun newestIdPhoto(files: List<FileItem>): FileItem? {
        val matches = files.filter { isIdPhoto(it) }
        if (matches.isEmpty()) return null
        val dated = matches.mapNotNull { item -> modifiedEpochMillis(item)?.let { item to it } }
        return if (dated.isNotEmpty()) dated.maxBy { it.second }.first else matches.last()
    }

    fun cacheKey(item: FileItem, contentHash: String? = null): String {
        val name = displayName(item.name.ifBlank { item.url })
        val etag = item.etag?.trim().orEmpty()
        if (etag.isNotEmpty()) return "$name|etag:$etag"
        val mod = item.modified?.toString()?.trim().orEmpty()
        if (mod.isNotEmpty()) return "$name|mod:$mod"
        if (!contentHash.isNullOrBlank()) return "$name|hash:$contentHash"
        return "$name|url:${item.url}"
    }

    fun modifiedEpochMillis(item: FileItem): Long? = parseModified(item.modified)

    fun parseModified(value: Any?): Long? {
        if (value == null) return null
        when (value) {
            is Number -> return normalizeEpoch(value.toLong())
            is String -> {
                val t = value.trim()
                if (t.isEmpty()) return null
                t.toLongOrNull()?.let { return normalizeEpoch(it) }
                t.toDoubleOrNull()?.let { return normalizeEpoch(it.toLong()) }
                val instantFmts = listOf(
                    DateTimeFormatter.ISO_INSTANT,
                    DateTimeFormatter.ISO_OFFSET_DATE_TIME
                )
                for (f in instantFmts) {
                    try { return Instant.from(f.parse(t)).toEpochMilli() } catch (_: Exception) { }
                }
                val localDateTimes = listOf(
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd'T'HH:mm:ss",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS",
                    "dd-MMM-yyyy HH:mm:ss"
                )
                for (p in localDateTimes) {
                    try {
                        val dt = LocalDateTime.parse(t, DateTimeFormatter.ofPattern(p, Locale.US))
                        return dt.toInstant(ZoneOffset.UTC).toEpochMilli()
                    } catch (_: Exception) { }
                }
                try {
                    val d = LocalDate.parse(t, DateTimeFormatter.ISO_LOCAL_DATE)
                    return d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: Exception) { }
                return null
            }
            else -> return parseModified(value.toString())
        }
    }

    private fun normalizeEpoch(n: Long): Long {
        if (n <= 0L) return n
        // 10-digit seconds vs 13-digit millis (and some APIs send micros).
        return when {
            n < 10_000_000_000L -> n * 1000L
            n > 100_000_000_000_000L -> n / 1000L
            else -> n
        }
    }
}
