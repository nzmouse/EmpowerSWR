package com.empowerswr.luksave

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber

data class IncomingPushNotification(
    val title: String,
    val body: String,
    val messageId: String? = null
)

object NotificationHandler {
    private val _notificationFlow = MutableSharedFlow<IncomingPushNotification>(
        replay = 0,
        extraBufferCapacity = 16
    )
    val notificationFlow = _notificationFlow.asSharedFlow()

    suspend fun emitNotification(title: String, body: String, messageId: String? = null): Boolean {
        return try {
            _notificationFlow.emit(IncomingPushNotification(title, body, messageId))
            Timber.i("Notification emitted successfully")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to emit notification")
            false
        }
    }
}
