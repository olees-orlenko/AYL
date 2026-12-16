package com.tuberosus.ayl.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal const val EVENT_NEWS_ID = "newsId"
internal const val EVENT_TOPIC = "news_all"
private const val EVENT_CHANNEL = "ayl_events"

internal fun Context.eventNotifications() = getSharedPreferences("event_notifications", Context.MODE_PRIVATE)

internal fun Context.createEventChannel() {
    if (Build.VERSION.SDK_INT >= 26) {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(EVENT_CHANNEL, "Мероприятия АЮЛ", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}

class EventMessagingService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun onNewToken(token: String) {
        if (eventNotifications().getBoolean("enabled", false)) {
            FirebaseMessaging.getInstance().subscribeToTopic(EVENT_TOPIC)
        }
        scope.launch {
            try {
                PushTokenRegistration.sync(applicationContext, token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AYL", "Unable to register notification token", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (!eventNotifications().getBoolean("enabled", false)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val newsId = message.data[EVENT_NEWS_ID]?.takeIf { it.isNotBlank() && '/' !in it } ?: return
        val alert = message.notification ?: return
        createEventChannel()
        val id = newsId.hashCode()
        val launch = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EVENT_NEWS_ID, newsId)
        val pending = PendingIntent.getActivity(this, id, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(this, EVENT_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(alert.title ?: "АЮЛ")
            .setContentText(alert.body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) manager.notify(id, notification)
    }
}
