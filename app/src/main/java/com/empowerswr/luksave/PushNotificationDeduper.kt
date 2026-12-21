package com.empowerswr.luksave

/**
 * Drops a second delivery of the same FCM message.
 * [messageId] is unique per send, so a repeat is ignored for [messageIdWindowMs].
 * Identical title+body within [contentWindowMs] is also treated as a duplicate,
 * which covers servers that omit message ids or post the same alert twice.
 */
class PushNotificationDeduper(
    private val contentWindowMs: Long = CONTENT_WINDOW_MS,
    private val messageIdWindowMs: Long = MESSAGE_ID_WINDOW_MS
) {
    private val recentMessageIds = LinkedHashMap<String, Long>()
    private val recentContent = LinkedHashMap<String, Long>()

    @Synchronized
    fun shouldAccept(
        messageId: String?,
        title: String,
        body: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        prune(nowMs)
        val id = messageId?.trim().orEmpty()
        if (id.isNotEmpty() && recentMessageIds.containsKey(id)) {
            return false
        }
        val contentKey = contentKey(title, body)
        val lastSameContent = recentContent[contentKey]
        if (lastSameContent != null && nowMs - lastSameContent < contentWindowMs) {
            return false
        }
        if (id.isNotEmpty()) {
            recentMessageIds[id] = nowMs
        }
        recentContent[contentKey] = nowMs
        trim(recentMessageIds)
        trim(recentContent)
        return true
    }

    @Synchronized
    fun reset() {
        recentMessageIds.clear()
        recentContent.clear()
    }

    private fun prune(nowMs: Long) {
        pruneOlderThan(recentMessageIds, nowMs, messageIdWindowMs)
        pruneOlderThan(recentContent, nowMs, contentWindowMs)
    }

    private fun pruneOlderThan(entries: LinkedHashMap<String, Long>, nowMs: Long, windowMs: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val seenAt = iterator.next().value
            if (nowMs - seenAt >= windowMs) {
                iterator.remove()
            }
        }
    }

    private fun trim(entries: LinkedHashMap<String, Long>) {
        while (entries.size > MAX_TRACKED) {
            val first = entries.keys.firstOrNull() ?: break
            entries.remove(first)
        }
    }

    companion object {
        const val CONTENT_WINDOW_MS = 8_000L
        const val MESSAGE_ID_WINDOW_MS = 10 * 60_000L
        private const val MAX_TRACKED = 64

        val tray = PushNotificationDeduper()
        val inApp = PushNotificationDeduper()

        fun contentKey(title: String, body: String): String {
            return title.trim() + "\u0000" + body.trim()
        }
    }
}
