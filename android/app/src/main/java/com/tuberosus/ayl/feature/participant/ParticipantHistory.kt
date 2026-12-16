package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.theme.Blue
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun UpcomingParticipations(data: ParticipantData, uid: String) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru-RU")) }
    var items by remember(uid) { mutableStateOf(emptyList<DocumentSnapshot>()) }
    var message by remember(uid) { mutableStateOf("") }
    var busy by remember(uid) { mutableStateOf(false) }

    var loadFailed by remember(uid) { mutableStateOf(false) }
    var retry by remember(uid) { mutableIntStateOf(0) }
    LaunchedEffect(uid, retry) {
        loadFailed = false
        try {
            items = data.upcomingSignups(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    if (loadFailed) {
        Text("Не удалось загрузить запланированные мероприятия", color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { retry++ }) { Text("Повторить") }
    }
    if (items.isNotEmpty()) {
        ProfileSectionTitle("Планирую пойти")
        items.forEach { signup ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("•", color = Blue)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(signup.getString("eventTitle").orEmpty(),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    signup.getDate("eventDate")?.let { date ->
                        Text(dateFormat.format(date), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(enabled = !busy, modifier = Modifier.size(44.dp), onClick = {
                    busy = true
                    message = ""
                    scope.launch {
                        try {
                            data.cancelSignup(uid, signup.id)
                            items = items.filterNot { it.id == signup.id }
                            try {
                                EventPhoneCalendar.remove(context, uid, signup.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message = "Не удалось удалить событие из календаря."
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Не удалось отменить запись"
                        } finally {
                            busy = false
                        }
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_cancel), "Отменить запись",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun BlockedParticipantsDialog(data: ParticipantData, uid: String, profile: DocumentSnapshot,
                                      removed: Set<String>, onUnblocked: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember(uid) { mutableStateOf("") }
    var busy by remember(uid) { mutableStateOf(false) }
    val blocked = (profile.get("blockedUsers") as? Map<*, *>).orEmpty().mapNotNull { (id, name) ->
        if (id is String && name is String && id !in removed) id to name else null
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Заблокированные пользователи") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (blocked.isEmpty()) Text("Заблокированных пользователей нет")
                blocked.forEach { (id, name) ->
                    Text(name)
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        message = ""
                        scope.launch {
                            try {
                                data.unblock(uid, id)
                                onUnblocked(id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message = "Не удалось разблокировать пользователя"
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text("Разблокировать") }
                }
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Закрыть") } }
    )
}
