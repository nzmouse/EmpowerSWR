package com.empowerswr.luksave.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentsToSignTest {

    @Test
    fun unsignedHintNoLongerSaysToTapThePen() {
        val hint = toSignRowHint(signed = false, stale = false)
        assertEquals("Tap to read and sign", hint)
        assertFalse(hint.contains("pen", ignoreCase = true))
    }

    @Test
    fun staleAndSignedHintsStayAsTheyWere() {
        assertEquals("A new version needs your signature again", toSignRowHint(signed = false, stale = true))
        assertEquals("Signed. Tap to view your signed copy", toSignRowHint(signed = true, stale = false))
    }

    @Test
    fun secondTapInsideTwoSecondsIsBlocked() {
        val first = 10_000L
        assertTrue(isDocumentOpenAllowed(first, lastClickMillis = 0L))
        assertFalse(isDocumentOpenAllowed(first + DOCUMENT_OPEN_GUARD_MS, first))
        assertTrue(isDocumentOpenAllowed(first + DOCUMENT_OPEN_GUARD_MS + 1, first))
    }
}
