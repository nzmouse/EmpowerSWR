package com.empowerswr.luksave

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushNotificationPayloadTest {
    @Test
    fun prefersDataTitleAndBody() {
        val data = mapOf(
            "notification_title" to "Data title",
            "notification_body" to "Data body",
            "title" to "Alt title",
            "body" to "Alt body"
        )
        assertEquals("Data title", PushNotificationPayload.title(data, "Tray title"))
        assertEquals("Data body", PushNotificationPayload.body(data, "Tray body"))
    }

    @Test
    fun fallsBackToNotificationPayloadThenAltKeys() {
        assertEquals("Tray title", PushNotificationPayload.title(emptyMap(), "Tray title"))
        assertEquals("Alt title", PushNotificationPayload.title(mapOf("title" to "Alt title"), null))
        assertEquals(PushNotificationPayload.DEFAULT_TITLE, PushNotificationPayload.title(emptyMap(), null))
        assertEquals("Tray body", PushNotificationPayload.body(emptyMap(), "Tray body"))
        assertEquals(PushNotificationPayload.DEFAULT_BODY, PushNotificationPayload.body(emptyMap(), "  "))
    }

    @Test
    fun snackbarMessageKeepsTitleAndBodyOnSeparateLines() {
        assertEquals("Job\nReport at 8am", PushNotificationPayload.snackbarMessage("Job", "Report at 8am"))
        assertEquals("Only body", PushNotificationPayload.snackbarMessage("  ", "Only body"))
        assertEquals("Only title", PushNotificationPayload.snackbarMessage("Only title", ""))
    }

    @Test
    fun trayIdIsStableForTheSameMessage() {
        val first = PushNotificationPayload.trayNotificationId("abc", "n1", "Job", "Body")
        val second = PushNotificationPayload.trayNotificationId("abc", "n1", "Job", "Body")
        assertEquals(first, second)
        assertTrue(first >= 0)
    }

    @Test
    fun trayPostSkippedWhenFcmAlreadyDisplayedTheNotification() {
        assertTrue(PushNotificationPayload.shouldPostTrayNotification(true, appInForeground = true))
        assertTrue(PushNotificationPayload.shouldPostTrayNotification(false, appInForeground = true))
        assertFalse(PushNotificationPayload.shouldPostTrayNotification(true, appInForeground = false))
        assertTrue(PushNotificationPayload.shouldPostTrayNotification(false, appInForeground = false))
    }

    @Test
    fun pushSnackbarUsesOnePointFiveTimesBodySize() {
        assertEquals(1.5f, PushNotificationStyle.FONT_SCALE)
        assertEquals(24f, PushNotificationStyle.TITLE_SP)
        assertEquals(24f, PushNotificationStyle.BODY_SP)
        assertTrue(PushNotificationStyle.BODY_LINE_HEIGHT_SP >= PushNotificationStyle.BODY_SP)
        assertTrue(PushNotificationStyle.HORIZONTAL_PADDING_DP >= 16)
        assertTrue(PushNotificationStyle.VERTICAL_PADDING_DP >= 16)
    }
}
