package com.empowerswr.luksave

/**
 * Reads title/body/id from an FCM data map and optional notification payload,
 * and formats the in-app snackbar text.
 */
object PushNotificationPayload {
    const val DEFAULT_TITLE = "No Title"
    const val DEFAULT_BODY = "No Body"

    fun title(data: Map<String, String>, notificationTitle: String?): String {
        return firstNonBlank(
            data["notification_title"],
            notificationTitle,
            data["title"]
        ) ?: DEFAULT_TITLE
    }

    fun body(data: Map<String, String>, notificationBody: String?): String {
        return firstNonBlank(
            data["notification_body"],
            notificationBody,
            data["body"]
        ) ?: DEFAULT_BODY
    }

    fun notificationId(data: Map<String, String>, messageId: String?): String {
        return firstNonBlank(data["notification_id"], messageId) ?: "unknown"
    }

    fun snackbarMessage(title: String, body: String): String {
        val trimmedTitle = title.trim()
        val trimmedBody = body.trim()
        return when {
            trimmedTitle.isEmpty() -> trimmedBody
            trimmedBody.isEmpty() -> trimmedTitle
            else -> "$trimmedTitle\n$trimmedBody"
        }
    }

    fun trayNotificationId(
        messageId: String?,
        notificationId: String?,
        title: String,
        body: String
    ): Int {
        val key = firstNonBlank(messageId, notificationId?.takeUnless { it == "unknown" })
            ?: "$title|$body"
        return key.hashCode() and 0x7fffffff
    }

    /**
     * Post a local tray notification only when FCM has not already displayed one.
     * In the foreground FCM never draws the tray item, so the app must post it.
     * In the background a notification payload is drawn by the system; a data-only
     * message still needs a local post.
     */
    fun shouldPostTrayNotification(
        hasNotificationPayload: Boolean,
        appInForeground: Boolean
    ): Boolean {
        return appInForeground || !hasNotificationPayload
    }

    fun firstNonBlank(vararg values: String?): String? {
        return values.firstOrNull { !it.isNullOrBlank() }?.trim()
    }
}
