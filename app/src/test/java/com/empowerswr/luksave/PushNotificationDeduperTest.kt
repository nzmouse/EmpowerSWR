package com.empowerswr.luksave

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PushNotificationDeduperTest {
    private lateinit var deduper: PushNotificationDeduper

    @Before
    fun setUp() {
        deduper = PushNotificationDeduper(
            contentWindowMs = 8_000L,
            messageIdWindowMs = 60_000L
        )
    }

    @Test
    fun firstDeliveryIsAccepted() {
        assertTrue(deduper.shouldAccept("msg-1", "Job", "Report at 8am", nowMs = 1_000L))
    }

    @Test
    fun sameMessageIdIsRejected() {
        assertTrue(deduper.shouldAccept("msg-1", "Job", "Report at 8am", nowMs = 1_000L))
        assertFalse(deduper.shouldAccept("msg-1", "Job", "Report at 8am", nowMs = 1_500L))
        assertFalse(deduper.shouldAccept("msg-1", "Different", "Text", nowMs = 2_000L))
    }

    @Test
    fun sameTitleAndBodyWithinWindowIsRejected() {
        assertTrue(deduper.shouldAccept(null, "Job", "Report at 8am", nowMs = 1_000L))
        assertFalse(deduper.shouldAccept(null, "Job", "Report at 8am", nowMs = 5_000L))
        assertFalse(deduper.shouldAccept("msg-2", " Job ", "Report at 8am", nowMs = 6_000L))
    }

    @Test
    fun sameTitleAndBodyAfterWindowIsAccepted() {
        assertTrue(deduper.shouldAccept(null, "Job", "Report at 8am", nowMs = 1_000L))
        assertTrue(deduper.shouldAccept(null, "Job", "Report at 8am", nowMs = 9_000L))
    }

    @Test
    fun differentContentIsAccepted() {
        assertTrue(deduper.shouldAccept("msg-1", "Job", "Report at 8am", nowMs = 1_000L))
        assertTrue(deduper.shouldAccept("msg-2", "Flight", "Check in now", nowMs = 1_200L))
    }

    @Test
    fun messageIdCanBeAcceptedAgainAfterIdWindow() {
        assertTrue(deduper.shouldAccept("msg-1", "Job", "Report at 8am", nowMs = 1_000L))
        assertTrue(deduper.shouldAccept("msg-1", "Job later", "New body", nowMs = 62_000L))
    }
}
