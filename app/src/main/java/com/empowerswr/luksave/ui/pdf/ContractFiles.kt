package com.empowerswr.luksave.ui.pdf

import java.net.URLDecoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Knows where documents to sign and signed copies live, so the Documents screen and the signing screen agree.
 * Pure Kotlin (no Android classes) so it can be tested on a computer.
 *
 * Folders in the worker's R2 folder (`<worker id>/`):
 *   `To Sign/<file>`     anything the worker has to sign (any document, not only contracts)
 *   `Signed/<file>`      the signed copy, uploaded by the app with the EXACT same file name
 * Every document that needs a signature goes in `To Sign/`; nothing in the root folder is "to sign".
 * Root files are ordinary uploaded documents: `<Name> - LOO.pdf` / `- IEA.pdf` are shown as "Contract" (they can still be
 * opened for signing if tapped; the signed copy then goes to `Signed/` as usual), and
 * `<Name> - CON.pdf` (older app versions) is shown as "Contract (old signed copy)".
 *
 * Folder names are found from the file's URL path (and from an optional `folder` field if the server ever sends one).
 * Matching is forgiving: upper/lower case, "To Sign" / "to_sign" / "ToSign", URL-encoded spaces and brackets
 * (%20, +, %28, %29).
 */
object ContractFiles {

    enum class Kind { TO_SIGN, SIGNED, OTHER }

    /** Name of the folder the app asks the server to put signed copies in. */
    const val SIGNED_FOLDER = "Signed"
    const val TO_SIGN_FOLDER = "To Sign"

    private val CONTRACT = Regex("""^(.*?)\s*-\s*(LOO|IEA|CON)\s*\.pdf$""", RegexOption.IGNORE_CASE)
    private val CODE_NAME = Regex("""^.*\s-\s([A-Za-z0-9_ ]{2,40})\.[A-Za-z0-9]{2,5}$""")

    /** Document code (the part after " - " in the file name) of the letters workers can upload, and how they are labelled. */
    private val LETTER_LABELS = mapOf(
        "956A" to "Visa form",
        "INZ1142" to "Visa form",
        "REF_CH" to "Chief letter",
        "REF_PS" to "Pastor letter",
        "SPO" to "Spouse letter",
        "FAM" to "Family letter",
        "REF" to "Reference letter"
    )

    /** "Chief letter", "Spouse letter" ... for `<Name> - REF_CH.pdf` etc.; null for any other file. */
    fun letterLabel(urlOrName: String): String? =
        CODE_NAME.matchEntire(fileNameOf(urlOrName))?.groupValues?.get(1)?.trim()?.uppercase()?.let { LETTER_LABELS[it] }

    /** Last part of a URL or path, URL-decoded, no query string. */
    fun fileNameOf(urlOrName: String): String = decoded(urlOrName.substringBefore("?").substringAfterLast("/"))
        .replace(Regex("\\s+"), " ").trim()

    private fun decoded(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")   // handles + and %20 %28 %29
    } catch (e: Exception) {
        s.replace("+", " ").replace("%20", " ").replace("%28", "(").replace("%29", ")")
    }

    private fun normFolder(seg: String) = seg.lowercase().replace(Regex("[\\s_-]+"), "")

    /** Folder of the file in its URL ("To Sign", "Signed" or another name), or null for the worker's root folder. */
    fun folderOf(urlOrName: String, folderHint: String? = null): String? {
        folderHint?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.trim('/').substringAfterLast('/') }
        val path = urlOrName.substringBefore("?").substringBefore("#")
        val afterHost = path.substringAfter("://", path).substringAfter('/', "")
        val segs = afterHost.split('/').map { decoded(it) }.filter { it.isNotEmpty() }
        if (segs.size < 2) return null
        val parent = segs[segs.size - 2]
        // A worker-id-only parent (e.g. "7983") means the root folder
        return if (parent.all { it.isDigit() }) null else parent
    }

    fun kindOf(urlOrName: String, folderHint: String? = null): Kind {
        val folder = folderOf(urlOrName, folderHint)?.let { normFolder(it) }
        if (folder == "tosign") return Kind.TO_SIGN
        if (folder == "signed") return Kind.SIGNED
        // Root folder: only the legacy "- CON.pdf" is special (an old signed copy). LOO / IEA are ordinary documents.
        return if (isLegacyCon(urlOrName, folderHint)) Kind.SIGNED else Kind.OTHER
    }

    /** A "<Name> - LOO.pdf" or "- IEA.pdf" in the root folder (not in To Sign / Signed): an ordinary "Contract" document. */
    fun isRootContract(urlOrName: String, folderHint: String? = null): Boolean {
        val f = folderOf(urlOrName, folderHint)?.let { normFolder(it) }
        if (f == "signed" || f == "tosign") return false
        return CONTRACT.matchEntire(fileNameOf(urlOrName))?.groupValues?.get(2)?.uppercase().let { it == "LOO" || it == "IEA" }
    }

    /** Key for pairing a to-sign file with its signed copy: the exact file name, lower case. */
    private fun pairKey(urlOrName: String) = fileNameOf(urlOrName).lowercase()

    /**
     * Short name of a document, e.g. "Contract" for LOO / IEA / CON, "Medical Form" for
     * "Daniel DEMPSEY - Medical Form.pdf", or the whole file name without its extension.
     */
    fun titleOf(urlOrName: String): String {
        val name = fileNameOf(urlOrName)
        CONTRACT.matchEntire(name)?.let { return "Contract" }
        letterLabel(name)?.let { return it }
        CODE_NAME.matchEntire(name)?.let { return it.groupValues[1].trim() }
        return name.substringBeforeLast('.', name)
    }

    /** Label shown to the worker, e.g. "Contract (to sign)", "Medical Form (signed)"; null for ordinary documents. */
    fun label(urlOrName: String, folderHint: String? = null): String? = when (kindOf(urlOrName, folderHint)) {
        Kind.TO_SIGN -> "${titleOf(urlOrName)} (to sign)"
        Kind.SIGNED ->
            if (isLegacyCon(urlOrName, folderHint)) "Contract (old signed copy)"
            else "${titleOf(urlOrName)} (signed)"
        Kind.OTHER -> if (isRootContract(urlOrName, folderHint)) "Contract" else letterLabel(urlOrName)
    }

    /** A "<Name> - CON.pdf" outside the To Sign / Signed folders: the old way signed contracts were saved. */
    fun isLegacyCon(urlOrName: String, folderHint: String? = null): Boolean {
        val f = folderOf(urlOrName, folderHint)?.let { normFolder(it) }
        if (f == "signed" || f == "tosign") return false
        return CONTRACT.matchEntire(fileNameOf(urlOrName))?.groupValues?.get(2)?.uppercase() == "CON"
    }

    /**
     * Files for the "Uploaded Documents" list. Leaves out To Sign/ files and the Signed/ copies that belong to them
     * (those are "Documents to Sign" or "Signed Documents").
     * A Signed/ copy whose To Sign/ file is gone is kept here, because Signed Documents only lists a copy that still
     * has its To Sign/ file. Root files (including LOO / IEA, shown as "Contract") and a legacy root "- CON.pdf"
     * ("Contract (old signed copy)") are kept.
     */
    fun <T> uploadedList(files: List<Entry<T>>): List<Entry<T>> {
        val covered = toSign(files).flatMap { listOfNotNull(it.unsigned, it.signed, it.staleSigned) }.toSet()
        return files.filter { it.kind != Kind.TO_SIGN && it !in covered }
    }

    /**
     * Does the worker have a signed contract? An up-to-date Signed/ copy of a To Sign/ document: yes.
     * A legacy "- CON.pdf" only counts when there is no Signed/ copy at all.
     */
    fun <T> hasSignedContract(files: List<Entry<T>>): Boolean {
        if (toSign(files).any { !it.needsSigning }) return true
        val anySignedFolderCopy = files.any { folderOf(it.url, it.folder)?.let { f -> normFolder(f) } == "signed" }
        return !anySignedFolderCopy && files.any { isLegacyCon(it.url, it.folder) }
    }

    /**
     * Where the app should put the signed copy of the opened file.
     * Returns the exact same file name and the folder to ask for, or null for a legacy / ordinary file
     * (which keeps the old behaviour).
     */
    data class SignedUpload(val fileName: String, val folder: String)

    fun signedUploadFor(openedUrlOrName: String, folderHint: String? = null): SignedUpload? =
        if (kindOf(openedUrlOrName, folderHint) == Kind.TO_SIGN || isRootContract(openedUrlOrName, folderHint))
            SignedUpload(fileNameOf(openedUrlOrName), SIGNED_FOLDER) else null

    // ------------------------------------------------------------------ "Documents to Sign"

    /** One file from the server's list, reduced to what is needed here. */
    data class Entry<T>(
        val item: T, val url: String, val modified: Long?, val folder: String? = null,
        val etag: String? = null, val signedFromEtag: String? = null
    ) {
        val kind get() = kindOf(url, folder)
    }

    /** A document the worker has to sign (or has signed). */
    data class ToSign<T>(
        val unsigned: Entry<T>,
        val signed: Entry<T>?,       // signed copy that is up to date, or null if still to sign
        val staleSigned: Entry<T>?   // a signed copy exists but the to-sign file is newer (re-sign)
    ) {
        val needsSigning get() = signed == null
    }

    /**
     * Rule: a file in To Sign/ "needs signing" if there is no copy with the SAME file name in Signed/, or the signed
     * copy was signed from a different version (its signed_from_etag differs from the To Sign file's etag; used when the
     * server sends both), or, without that, the to-sign file is NEWER than that signed copy. (So File Bot or staff
     * can ask for a re-sign or completion by uploading a new file to To Sign.) The newer-than check only works
     * when the server sends a modified date; without dates a document needs signing only while no signed copy exists.
     * A legacy "- CON.pdf" is not matched to anything.
     */
    fun <T> toSign(files: List<Entry<T>>): List<ToSign<T>> {
        val unsigned = files.filter { it.kind == Kind.TO_SIGN }
        val signedCopies = files.filter { it.kind == Kind.SIGNED && folderOf(it.url, it.folder)?.let { f -> normFolder(f) } == "signed" }
        return unsigned.map { u ->
            val copies = signedCopies.filter { pairKey(it.url) == pairKey(u.url) }
            val newest = copies.maxWithOrNull(compareBy { it.modified ?: Long.MIN_VALUE })
            when {
                newest == null -> ToSign(u, null, null)
                // Best evidence: the signed copy says which To Sign version it was signed from
                u.etag != null && newest.signedFromEtag != null ->
                    if (u.etag.trim('"') == newest.signedFromEtag.trim('"')) ToSign(u, newest, null) else ToSign(u, null, newest)
                // Otherwise: the To Sign file is newer than the signed copy
                u.modified != null && newest.modified != null && u.modified > newest.modified -> ToSign(u, null, newest)
                else -> ToSign(u, newest, null)
            }
        }
    }

    /**
     * "Documents to Sign": files that still need a signature. That includes a To Sign/ file that is newer than its
     * signed copy (or was signed from a different version). The up-to-date signed copy is not in this list.
     */
    fun <T> documentsToSign(files: List<Entry<T>>): List<ToSign<T>> =
        toSign(files).filter { it.needsSigning }

    /**
     * "Signed Documents": the up-to-date Signed/ copy of a To Sign/ file, the row that used to say "(signed)"
     * inside Documents to Sign. A stale signed copy stays with Documents to Sign (the worker must sign again).
     * A Signed/ file whose To Sign/ partner is gone is not here; [uploadedList] keeps it.
     */
    fun <T> signedDocuments(files: List<Entry<T>>): List<Entry<T>> =
        toSign(files).mapNotNull { it.signed }

    // ------------------------------------------------------------------ dates

    /** Reads whatever date the server sends: epoch seconds/millis, ISO-8601, or "yyyy-MM-dd HH:mm:ss" (taken as UTC). */
    fun parseDate(v: Any?): Long? {
        when (v) {
            null -> return null
            is Number -> return fromEpoch(v.toDouble())
            else -> {
                val s = v.toString().trim()
                if (s.isEmpty()) return null
                s.toDoubleOrNull()?.let { return fromEpoch(it) }
                try { return Instant.parse(s).toEpochMilli() } catch (_: Exception) {}
                try { return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() } catch (_: Exception) {}
                try {
                    return LocalDateTime.parse(s.replace('T', ' ').take(19), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        .toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: Exception) {}
                try {
                    return java.time.LocalDate.parse(s.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: Exception) {}
                return null
            }
        }
    }

    private fun fromEpoch(d: Double): Long = if (d > 1e11) d.toLong() else (d * 1000).toLong()
}
