package com.tuberosus.ayl.feature.participant

import androidx.core.content.edit
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.tuberosus.ayl.ui.theme.Green
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.tuberosus.ayl.app.EVENT_TOPIC
import com.tuberosus.ayl.app.PushTokenRegistration
import com.tuberosus.ayl.app.eventNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
internal fun EventNotifications(uid: String?, data: ParticipantData) {
    val context = LocalContext.current
    val preferences = remember(context) { context.eventNotifications() }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(preferences.getBoolean("enabled", false)) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember(uid) { mutableStateOf("") }
    val pendingKey = uid?.let { "pending_consent_$it" }
    var pending by remember(uid) {
        mutableStateOf(pendingKey != null && preferences.contains(pendingKey))
    }

    suspend fun syncConsent() {
        val account = uid ?: return
        val key = pendingKey ?: return
        if (!preferences.contains(key)) return
        data.saveEventNotificationConsent(account, preferences.getBoolean(key, false))
        preferences.edit { remove(key) }
        pending = false
    }

    fun update(subscribe: Boolean) {
        busy = true
        problem = ""
        scope.launch {
            try {
                val messaging = FirebaseMessaging.getInstance()
                if (subscribe) messaging.subscribeToTopic(EVENT_TOPIC).await()
                else messaging.unsubscribeFromTopic(EVENT_TOPIC).await()
                preferences.edit {
                    putBoolean("enabled", subscribe)
                    if (pendingKey != null) putBoolean(pendingKey, subscribe)
                }
                enabled = subscribe
                pending = pendingKey != null
                syncConsent()
                if (subscribe) PushTokenRegistration.sync(context.applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = if (pending) "Не удалось сохранить согласие в профиле"
                    else "Не удалось изменить подписку. Попробуйте ещё раз."
            } finally {
                busy = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) update(true)
        else problem = "Разрешите уведомления АЮЛ в настройках Android"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Анонсы мероприятий", modifier = Modifier.weight(1f))
        Switch(
            checked = enabled, enabled = !busy,
            colors = SwitchDefaults.colors(checkedTrackColor = Green),
            onCheckedChange = { subscribe ->
                if (subscribe && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    update(subscribe)
                }
            }
        )
    }
    if (problem.isNotBlank()) Text(problem)
    if (pending) {
        TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    syncConsent()
                    problem = ""
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    problem = "Не удалось сохранить согласие в профиле"
                } finally {
                    busy = false
                }
            }
        }) { Text("Повторить сохранение согласия") }
    }
}
