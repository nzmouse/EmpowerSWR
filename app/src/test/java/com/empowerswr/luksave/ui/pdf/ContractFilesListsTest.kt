package com.empowerswr.luksave.ui.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Documents to Sign holds only files that still need a signature. An up-to-date signed copy is
 * Signed Documents, and is not repeated under Documents to Sign or Uploaded Documents.
 */
class ContractFilesListsTest {

    private fun file(name: String, folder: String?, modified: Long? = null, etag: String? = null, signedFrom: String? = null) =
        ContractFiles.Entry(
            item = name,
            url = if (folder == null) "https://files.example/42/$name" else "https://files.example/42/$folder/$name",
            modified = modified,
            folder = folder,
            etag = etag,
            signedFromEtag = signedFrom
        )

    private fun names(entries: List<ContractFiles.Entry<String>>) =
        entries.map { ContractFiles.fileNameOf(it.url) }

    @Test
    fun waitingDocumentStaysUnderDocumentsToSign() {
        val waiting = file("Ann Lee - MED.pdf", "To Sign")
        val files = listOf(waiting)

        val toSign = ContractFiles.documentsToSign(files)
        assertEquals(listOf("Ann Lee - MED.pdf"), toSign.map { ContractFiles.fileNameOf(it.unsigned.url) })
        assertTrue(toSign.all { it.needsSigning })
        assertNull(toSign.single().staleSigned)
        assertTrue(ContractFiles.signedDocuments(files).isEmpty())
        assertTrue(ContractFiles.uploadedList(files).isEmpty())
    }

    @Test
    fun staleDocumentStaysUnderDocumentsToSign() {
        val newer = file("Ann Lee - LOO.pdf", "To Sign", modified = 2_000L)
        val olderSigned = file("Ann Lee - LOO.pdf", "Signed", modified = 1_000L)
        val files = listOf(newer, olderSigned)

        val toSign = ContractFiles.documentsToSign(files)
        assertEquals(listOf("Ann Lee - LOO.pdf"), toSign.map { ContractFiles.fileNameOf(it.unsigned.url) })
        assertEquals("Ann Lee - LOO.pdf", ContractFiles.fileNameOf(toSign.single().staleSigned!!.url))
        assertTrue(ContractFiles.signedDocuments(files).isEmpty())
        assertTrue(names(ContractFiles.uploadedList(files)).isEmpty())
    }

    @Test
    fun etagMismatchAlsoStaysUnderDocumentsToSign() {
        val newer = file("Ann Lee - IEA.pdf", "To Sign", modified = 1L, etag = "version-2")
        val signedFromOld = file("Ann Lee - IEA.pdf", "Signed", modified = 9L, etag = "sig", signedFrom = "version-1")
        val files = listOf(newer, signedFromOld)

        val toSign = ContractFiles.documentsToSign(files)
        assertEquals(1, toSign.size)
        assertTrue(toSign.single().staleSigned != null)
        assertTrue(ContractFiles.signedDocuments(files).isEmpty())
        assertTrue(ContractFiles.uploadedList(files).isEmpty())
    }

    @Test
    fun upToDateSignedCopyIsOnlyUnderSignedDocuments() {
        val unsigned = file("Ann Lee - LOO.pdf", "To Sign", modified = 1_000L)
        val signed = file("Ann Lee - LOO.pdf", "Signed", modified = 2_000L)
        val files = listOf(unsigned, signed)

        assertTrue(ContractFiles.documentsToSign(files).isEmpty())
        assertEquals(listOf(signed), ContractFiles.signedDocuments(files))
        assertTrue(ContractFiles.uploadedList(files).isEmpty())
    }

    @Test
    fun mixedListKeepsEachFileInOneSection() {
        val waiting = file("A Person - MED.pdf", "To Sign", modified = 100L)
        val currentUnsigned = file("B Person - LOO.pdf", "To Sign", modified = 100L)
        val currentSigned = file("B Person - LOO.pdf", "Signed", modified = 200L)
        val staleUnsigned = file("C Person - IEA.pdf", "To Sign", modified = 300L)
        val staleSigned = file("C Person - IEA.pdf", "Signed", modified = 100L)
        val orphanSigned = file("D Person - NID.pdf", "Signed", modified = 100L)
        val uploaded = file("E Person - PPT.pdf", folder = null)
        val files = listOf(waiting, currentUnsigned, currentSigned, staleUnsigned, staleSigned, orphanSigned, uploaded)

        assertEquals(
            listOf("A Person - MED.pdf", "C Person - IEA.pdf"),
            ContractFiles.documentsToSign(files).map { ContractFiles.fileNameOf(it.unsigned.url) }
        )
        assertEquals(listOf("B Person - LOO.pdf"), names(ContractFiles.signedDocuments(files)))
        assertEquals(currentSigned, ContractFiles.signedDocuments(files).single())
        assertEquals(
            listOf("D Person - NID.pdf", "E Person - PPT.pdf"),
            names(ContractFiles.uploadedList(files))
        )
    }
}
