package com.tuberosus.ayl.feature.participant

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.AylButton
import com.tuberosus.ayl.ui.theme.Blue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ParticipationRecords(
    data: ParticipantData, uid: String, records: List<DocumentSnapshot>?,
    loadFailed: Boolean, onChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable(uid) { mutableStateOf(false) }
    var toDelete by remember(uid) { mutableStateOf<DocumentSnapshot?>(null) }
    var deleting by remember(uid) { mutableStateOf(false) }
    var message by remember(uid) { mutableStateOf("") }
    val dateFormat = remember { SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")) }

    ProfileSectionTitle("Участие в мероприятиях")
    when {
        loadFailed -> {
            Text("Не удалось загрузить участие")
            TextButton(onClick = onChanged) { Text("Повторить") }
        }
        records == null -> CircularProgressIndicator(Modifier.size(24.dp))
        records.isEmpty() -> Text("Пока нет ни одной записи", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (records != null) {
        CertificateControls(uid, records, data) { certificateAction ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                records.forEach { record ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Text("•", color = Blue, modifier = Modifier.padding(top = 4.dp, end = 10.dp))
                        Column(modifier = Modifier.weight(1f).padding(vertical = 2.dp)) {
                            Text(record.getString("eventTitle").orEmpty(), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold)
                            val date = record.getDate("eventDate")?.let { dateFormat.format(it) }
                            val role = participationRoles[record.getString("role").orEmpty()] ?: "Гость"
                            Text(listOfNotNull(date, role).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            certificateAction(record)
                        }
                        IconButton(enabled = !deleting, modifier = Modifier.size(44.dp), onClick = {
                            message = ""
                            toDelete = record
                        }) {
                            Icon(painterResource(R.drawable.ic_cancel), contentDescription = "Удалить запись",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
    AylButton("Добавить участие") {
        message = ""
        adding = true
    }
    if (message.isNotEmpty()) Text(message)

    if (adding) {
        AddParticipationDialog(data, uid, close = { adding = false }, onAdded = {
            onChanged()
            adding = false
            message = "Запись добавлена"
        })
    }

    toDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { if (!deleting) toDelete = null },
            title = { Text("Удалить запись об участии?") },
            text = { Text(record.getString("eventTitle").orEmpty()) },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    scope.launch {
                        try {
                            data.deleteParticipation(uid, record.id)
                            onChanged()
                            message = "Запись удалена"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Не удалось удалить запись об участии"
                        } finally {
                            deleting = false
                            toDelete = null
                        }
                    }
                }) { Text(if (deleting) "Удаляем…" else "Удалить") }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { toDelete = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun AddParticipationDialog(
    data: ParticipantData, uid: String, close: () -> Unit, onAdded: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by rememberSaveable(uid) { mutableStateOf("") }
    var date by rememberSaveable(uid) { mutableLongStateOf(System.currentTimeMillis()) }
    var role by rememberSaveable(uid) { mutableStateOf("unspecified") }
    val id = rememberSaveable(uid) { UUID.randomUUID().toString() }
    var chooseRole by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) close() },
        title = { Text("Участие в мероприятии") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    title, { title = it }, enabled = !saving, singleLine = true,
                    label = { Text("Название мероприятия") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (!saving) EventDatePicker("Дата", date) { date = it }
                Box {
                    TextButton(enabled = !saving, onClick = { chooseRole = true }) {
                        Text("Роль: ${participationRoles.getValue(role)}")
                    }
                    DropdownMenu(expanded = chooseRole, onDismissRequest = { chooseRole = false }) {
                        participationRoles.forEach { (value, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                role = value
                                chooseRole = false
                            })
                        }
                    }
                }
                if (failed) Text("Не удалось добавить запись. Попробуйте ещё раз.")
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && !saving, onClick = {
                saving = true
                failed = false
                scope.launch {
                    try {
                        data.addManualParticipation(uid, id, title, Date(date), role)
                        onAdded()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Сохраняем…" else "Добавить") }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = close) { Text("Отмена") }
        }
    )
}

private val participationRoles = linkedMapOf(
    "unspecified" to "Гость",
    "alpha" to "α — Альфа (делегат)",
    "beta" to "β — Бета (ведущий)",
    "gamma" to "γ — Гамма (программный координатор)",
    "director" to "ИД — Исполнительный директор",
    "eventDirector" to "Директор",
    "adminTeam" to "АК — Административная команда"
)
