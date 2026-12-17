package com.tuberosus.ayl.feature.participant

import androidx.compose.runtime.mutableLongStateOf
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import com.tuberosus.ayl.R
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.google.firebase.Timestamp
import com.tuberosus.ayl.domain.model.events.EventType
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal val eventPeopleFields = linkedMapOf(
    "directorName" to "Директор",
    "executiveDirectorName" to "Исполнительный директор",
    "adminTeamNames" to "Административная команда",
    "gammaNames" to "Гамма",
    "facilitatorNames" to "Ведущие",
    "delegateNames" to "Делегаты"
)

@Composable
internal fun EventDatePicker(label: String, time: Long?, onPicked: (Long) -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val locale = Locale.forLanguageTag("ru-RU")
    val format = remember(locale) { SimpleDateFormat("d MMMM yyyy", locale) }
    TextButton(onClick = {
        val config = Configuration().apply { setLocale(locale) }
        val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert
            else android.R.style.Theme_Material_Light_Dialog_Alert
        val localizedContext = ContextThemeWrapper(context, theme).apply {
            applyOverrideConfiguration(config)
        }
        val current = Calendar.getInstance().apply { if (time != null) timeInMillis = time }
        DatePickerDialog(
            localizedContext,
            { _, year, month, day ->
                onPicked(Calendar.getInstance().apply { clear(); set(year, month, day) }.timeInMillis)
            },
            current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setButton(DatePickerDialog.BUTTON_POSITIVE, "ОК", this)
            setButton(DatePickerDialog.BUTTON_NEGATIVE, "Отмена", this)
        }.show()
    }) {
        Text(if (time == null) label else "$label: ${format.format(Date(time))}")
    }
}

@Composable
internal fun EventEndTimePicker(time: Long, onPicked: (Long) -> Unit) {
    val context = LocalContext.current
    val format = remember { SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru-RU")) }
    TextButton(onClick = {
        val current = Calendar.getInstance().apply { timeInMillis = time }
        TimePickerDialog(
            context,
            { _, hour, minute ->
                current.set(Calendar.HOUR_OF_DAY, hour)
                current.set(Calendar.MINUTE, minute)
                current.set(Calendar.SECOND, 0)
                current.set(Calendar.MILLISECOND, 0)
                onPicked(current.timeInMillis)
            },
            current.get(Calendar.HOUR_OF_DAY), current.get(Calendar.MINUTE), true
        ).show()
    }) {
        Text("Время окончания: ${format.format(Date(time))}")
    }
}

@Composable
internal fun EventEditor(uid: String, event: ArchiveEvent?, onClose: () -> Unit, onSaved: () -> Unit) {
    val key = event?.id
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { FirebaseFirestore.getInstance() }
    val id = rememberSaveable(key) { event?.id ?: db.collection("Events").document().id }
    var title by rememberSaveable(key) { mutableStateOf(event?.title.orEmpty()) }
    var city by rememberSaveable(key) { mutableStateOf(event?.city.orEmpty()) }
    var date by rememberSaveable(key) { mutableLongStateOf(event?.date ?: System.currentTimeMillis()) }
    var type by rememberSaveable(key) { mutableStateOf(event?.type ?: EventType.CONFERENCE) }
    var people by remember(key) { mutableStateOf(eventPeopleFields.mapValues { (field, _) -> event?.people?.get(field).orEmpty() }) }
    var cover by remember(key) { mutableStateOf<Uri?>(null) }
    var photos by remember(key) { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var existingPhotos by remember(key) {
        mutableStateOf(event?.photoUrls.orEmpty())
    }
    var saving by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) cover = it }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { selected ->
        val newPhotos = selected.distinct().filter { uri -> photos.none { it.first == uri } }
        photos = photos + newPhotos.map { it to UUID.randomUUID().toString() }
    }
    BackHandler { if (!saving) onClose() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EventTypeChoices(type, onSelect = { if (it != null) type = it }, enabled = !saving)
        if (!saving) EventDatePicker("Дата", date) { date = it }
        OutlinedTextField(city, { city = it }, enabled = !saving, label = { Text("Город") })
        OutlinedTextField(title, { title = it }, enabled = !saving, label = { Text("Название (необязательно)") })
        val coverModel = cover ?: event?.imageUrl
        if (coverModel != null) {
            AsyncImage(coverModel, "Обложка мероприятия", modifier = Modifier.fillMaxWidth())
        }
        TextButton(enabled = !saving, onClick = { coverPicker.launch("image/*") }) { Text("Выбрать обложку") }
        eventPeopleFields.forEach { (field, label) ->
            OutlinedTextField(people.getValue(field), { people = people + (field to it) },
                enabled = !saving, label = { Text(label) })
        }
        existingPhotos.forEachIndexed { index, url ->
            AsyncImage(url, "Фото мероприятия ${index + 1}", modifier = Modifier.fillMaxWidth())
            TextButton(enabled = !saving, onClick = { existingPhotos = existingPhotos.filterIndexed { i, _ -> i != index } }) {
                Text("Убрать фото")
            }
        }
        photos.forEach { (uri, fileId) ->
            AsyncImage(uri, "Новое фото", modifier = Modifier.fillMaxWidth())
            TextButton(enabled = !saving, onClick = { photos = photos.filterNot { it.second == fileId } }) {
                Text("Убрать фото")
            }
        }
        TextButton(enabled = !saving, onClick = { photoPicker.launch("image/*") }) { Text("Добавить фотографии") }
        Button(enabled = !saving && (event?.sourceNewsId != null || city.isNotBlank()), onClick = {
            saving = true
            failed = false
            scope.launch {
                try {
                    val uploaded = photos.map { (uri, fileId) ->
                        uploadJpeg(context, uri, "event_photos/$id/$fileId.jpg")
                    }
                    val fields = mutableMapOf<String, Any>(
                        "title" to title.trim(),
                        "eventDate" to Timestamp(Date(date)),
                        "photoUrls" to (existingPhotos + uploaded),
                    )
                    fields.putAll(people.mapValues { it.value.trim() })
                    cover?.let { fields["imageUrl"] = uploadJpeg(context, it, "event_covers/$id.jpg") }
                    val sourceNewsId = event?.sourceNewsId
                    if (sourceNewsId != null) {
                        val updates = fields.mapKeys { (field, _) -> "archiveDetails.$field" }.toMutableMap()
                        updates["eventType"] = type.firestoreValue
                        updates["eventCity"] = city.trim().takeIf { it.isNotEmpty() } ?: FieldValue.delete()
                        db.collection("News").document(sourceNewsId).update(updates).await()
                    } else {
                        fields["type"] = type.firestoreValue
                        fields["city"] = city.trim()
                        fields[if (event == null) "createdAt" else "updatedAt"] = FieldValue.serverTimestamp()
                        if (event == null) fields["authorUid"] = uid
                        db.collection("Events").document(id).set(fields, SetOptions.merge()).await()
                    }
                    onSaved()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                } finally {
                    saving = false
                }
            }
        }) { Text(if (saving) "Сохраняем…" else "Сохранить мероприятие") }
        TextButton(enabled = !saving, onClick = onClose) { Text("Отмена") }
        if (failed) Text("Не удалось сохранить мероприятие", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun DeleteEvent(uid: String, event: ArchiveEvent, isAdmin: Boolean, onDeleted: () -> Unit) {
    if (event.sourceNewsId == null && (event.authorUid == uid || isAdmin)) {
        val db = remember { FirebaseFirestore.getInstance() }
        var confirm by remember(event.id) { mutableStateOf(false) }
        var deleting by remember(event.id) { mutableStateOf(false) }
        var failed by remember(event.id) { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        IconButton(enabled = !deleting, onClick = { confirm = true }) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Удалить мероприятие",
                tint = MaterialTheme.colorScheme.error)
        }
        if (failed) {
            AlertDialog(
                onDismissRequest = { failed = false },
                title = { Text("Не удалось удалить мероприятие") },
                confirmButton = { TextButton(onClick = { failed = false }) { Text("Закрыть") } }
            )
        }
        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Удалить мероприятие?") },
                confirmButton = {
                    TextButton(onClick = {
                        confirm = false
                        deleting = true
                        failed = false
                        scope.launch {
                            try {
                                db.collection("Events").document(event.id).delete().await()
                                onDeleted()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                failed = true
                            } finally {
                                deleting = false
                            }
                        }
                    }) { Text("Удалить") }
                },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } }
            )
        }
    }
}
