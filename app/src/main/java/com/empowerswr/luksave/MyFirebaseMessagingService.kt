package com.empowerswr.luksave

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import timber.log.Timber
import com.empowerswr.luksave.network.BearerAuthInterceptor

class MyFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val api: EmpowerApi by lazy {
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerAuthInterceptor())
            .build()
        Retrofit.Builder()
            .baseUrl("https://db.nougro.com/api/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(EmpowerApi::class.java)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title = PushNotificationPayload.title(message.data, message.notification?.title)
        val body = PushNotificationPayload.body(message.data, message.notification?.body)
        val notificationId = PushNotificationPayload.notificationId(message.data, message.messageId)

        if (!PushNotificationDeduper.tray.shouldAccept(message.messageId, title, body)) {
            Timber.i("Dropping duplicate FCM message id=${message.messageId}")
            return
        }

        Timber.i("Firebase Message Received")

        val inForeground = isAppInForeground()
        val hasNotificationPayload = message.notification != null
        if (PushNotificationPayload.shouldPostTrayNotification(hasNotificationPayload, inForeground)) {
            showSystemNotification(title, body, notificationId, message.messageId)
        } else {
            Timber.i("Skipping local tray notification; FCM already displayed it")
        }

        serviceScope.launch(Dispatchers.Main) {
            NotificationHandler.emitNotification(title, body, message.messageId)
        }
    }

    private fun showSystemNotification(
        title: String,
        body: String,
        notificationId: String,
        messageId: String?
    ) {
        val channelId = CHANNEL_ID
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Luksave Notifications",
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("notification_title", title)
            putExtra("notification_body", body)
            putExtra("notification_id", notificationId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val trayId = PushNotificationPayload.trayNotificationId(messageId, notificationId, title, body)
        val pendingIntent = PendingIntent.getActivity(
            this,
            trayId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(trayId, notification)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Timber.i("New FCM Token Received")
        val workerId = PrefsHelper.getWorkerId(this) ?: return
        if (PrefsHelper.getFcmToken(this) == token) return
        serviceScope.launch {
            try {
                val tokenBody = token.toRequestBody("text/plain".toMediaType())
                api.updateFcmToken(workerId, tokenBody)
                PrefsHelper.saveFcmToken(this@MyFirebaseMessagingService, token)
                Timber.i("FCM token updated after refresh for workerId=$workerId")
            } catch (e: Exception) {
                Timber.e(e, "Failed to update refreshed FCM token")
            }
        }
    }

    private fun isAppInForeground(): Boolean {
        val appProcessInfo = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(appProcessInfo)
        return appProcessInfo.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        const val CHANNEL_ID = "EmpowerSWRChannel"
    }
}
