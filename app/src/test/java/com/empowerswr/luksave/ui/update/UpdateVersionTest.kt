package com.empowerswr.luksave.ui.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test fun newerMajorMinorPatch() {
        assertTrue(UpdateVersion.isNewer("4.1", "4.0"))
        assertTrue(UpdateVersion.isNewer("5.0", "4.9"))
        assertTrue(UpdateVersion.isNewer("4.0.1", "4.0"))
    }

    @Test fun tenIsHigherThanNine() {
        assertTrue(UpdateVersion.isNewer("4.10", "4.9"))
        assertFalse(UpdateVersion.isNewer("4.9", "4.10"))
    }

    @Test fun oldBugCases() {
        // The old check compared part by part with "any bigger", so these two were wrong.
        assertFalse(UpdateVersion.isNewer("2.10", "3.0"))
        assertFalse(UpdateVersion.isNewer("3.0", "3.0"))
    }

    @Test fun equalOrOlderIsNotNewer() {
        assertFalse(UpdateVersion.isNewer("4.1", "4.1.0"))
        assertFalse(UpdateVersion.isNewer("2.1.5", "4.0"))
    }

    @Test fun blankOrMissingNeverPrompts() {
        assertFalse(UpdateVersion.isNewer(null, "4.0"))
        assertFalse(UpdateVersion.isNewer("", "4.0"))
        assertFalse(UpdateVersion.isNewer("4.1", ""))
    }
}
