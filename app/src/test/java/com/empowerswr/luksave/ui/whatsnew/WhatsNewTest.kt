package com.empowerswr.luksave.ui.whatsnew

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {

    private val newest = WhatsNewNotes.releases.maxOf { it.versionCode }

    @Test fun freshInstallSavesSilentlyAndShowsNothing() {
        val d = WhatsNewGate.decide(lastSeen = 0, current = newest, freshInstall = true)
        assertNull(d.show)
        assertEquals(newest, d.saveNow)
    }

    @Test fun updateFromBuildWithoutTheFeatureShowsNotes() {
        val d = WhatsNewGate.decide(lastSeen = 0, current = newest, freshInstall = false)
        assertNotNull(d.show)
        assertNull(d.saveNow)
    }

    @Test fun higherVersionCodeShowsOnce() {
        val d = WhatsNewGate.decide(lastSeen = newest - 1, current = newest, freshInstall = false)
        assertEquals(newest, d.show?.versionCode)
    }

    @Test fun sameOrLowerVersionCodeShowsNothing() {
        assertNull(WhatsNewGate.decide(newest, newest, false).show)
        assertNull(WhatsNewGate.decide(newest + 5, newest, false).show)
    }

    @Test fun buildWithoutItsOwnNotesShowsNewestEarlierEntryOnlyIfNotSeen() {
        assertEquals(newest, WhatsNewGate.decide(newest - 1, newest + 1, false).show?.versionCode)
        assertNull(WhatsNewGate.decide(newest, newest + 1, false).show)
    }

    @Test fun releasesAreUniqueAndEveryStringIsFilledInBothLanguages() {
        val codes = WhatsNewNotes.releases.map { it.versionCode }
        assertEquals(codes.size, codes.toSet().size)
        for (r in WhatsNewNotes.releases) {
            assertTrue(r.items.isNotEmpty())
            for (i in r.items) {
                for (b in listOf(i.title, i.short, i.detail)) {
                    assertTrue(b.bi.isNotBlank())
                    assertTrue(b.en.isNotBlank())
                    assertFalse("no em dashes", b.bi.contains('\u2014') || b.en.contains('\u2014'))
                }
            }
        }
    }

    @Test fun forCurrentFindsNotes() {
        assertEquals(newest, WhatsNewNotes.forCurrent(newest)?.versionCode)
        assertNotNull(WhatsNewNotes.forCurrent(1))
    }
}
