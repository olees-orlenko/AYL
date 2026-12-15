package com.tuberosus.ayl.feature.participant

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun UpcomingParticipations(data: ParticipantData, uid: String) {
    val scope = rememberCoroutineScope()
    var items by remember(uid) { mutableStateOf(emptyList<DocumentSnapshot>()) }
    var message by remember(uid) { mutableStateOf("") }
    var busy by remember(uid) { mutableStateOf(false) }

    LaunchedEffect(uid) {
        try {
            items = data.history(uid, "eventSignups")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("UpcomingParticipations", "Could not load event signups", e)
        }
    }

    if (items.isNotEmpty()) {
        ProfileSectionTitle("Планирую пойти")
        items.forEach { signup ->
            Text(signup.getString("eventTitle").orEmpty())
            TextButton(enabled = !busy, onClick = {
                busy = true
                message = ""
                scope.launch {
                    try {
                        data.cancelSignup(uid, signup.id)
                        items = items.filterNot { it.id == signup.id }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        message = "Не удалось отменить запись"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Отменить запись") }
        }
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
    }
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
