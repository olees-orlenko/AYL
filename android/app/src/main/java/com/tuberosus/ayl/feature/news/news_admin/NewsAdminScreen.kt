package com.tuberosus.ayl.feature.news.news_admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import com.tuberosus.ayl.feature.participant.EventDatePicker
import com.tuberosus.ayl.feature.participant.EventEndTimePicker
import com.tuberosus.ayl.feature.participant.EventTypeChoices
import java.util.Calendar
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.tuberosus.ayl.ui.components.PlaceholderImage
import com.tuberosus.ayl.domain.model.news.News
import com.tuberosus.ayl.ui.components.layouts.AdminLayout
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.util.ObserveAsEvents
import org.koin.androidx.compose.koinViewModel

@Composable
fun NewsAdminScreenRoot(
    onDismiss: () -> Unit,
    newsForUpdate: News?,
    viewModel: NewsAdminViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onAction(NewsAdminAction.OnPhotoSelected(uri))
    }

    LaunchedEffect(newsForUpdate) {
        viewModel.onAction(
            NewsAdminAction.SetNewsForUpdate(newsForUpdate)
        )
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is NewsAdminEvent.SuccessSave -> {
                onDismiss()
            }

            is NewsAdminEvent.SaveErrorMessage -> {
                Toast.makeText(
                    context,
                    event.message,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    NewsAdminScreen(
        state = state,
        isEditMode = newsForUpdate != null,
        onAction = viewModel::onAction,
        onPickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDismiss = onDismiss,
    )
}

@Composable
fun NewsAdminScreen(
    state: NewsAdminState,
    isEditMode: Boolean,
    onAction: (NewsAdminAction) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editingPhotoLink by rememberSaveable { mutableStateOf(false) }
    AdminLayout(
        canAction = state.canSave,
        isAction = state.isSaving,
        canDismiss = !state.isSaving,
        onDismiss = {
            onDismiss()
            onAction(NewsAdminAction.OnDismiss)
        },
        onAction = {
            onAction(NewsAdminAction.OnSave)
        },
    ) {
        Text(
            text = if (isEditMode) {
                "Редактирование новости"
            } else {
                "Добавить новость"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Text(
            text = "Основная информация",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        OutlinedTextField(
            value = state.newsDraft.title,
            enabled = !state.isSaving,
            onValueChange = { onAction(NewsAdminAction.OnTitleChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    text = "Заголовок новости",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            placeholder = { Text("Введите название...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(8.dp))
        val selectedPhoto = state.newsDraft.selectedPhoto
        val photoModel = selectedPhoto?.uri ?: state.newsDraft.photoUrl.takeIf { it.isNotBlank() }
        if (photoModel != null && (!editingPhotoLink || selectedPhoto != null)) {
            SubcomposeAsyncImage(
                model = photoModel,
                contentDescription = "Предпросмотр фото новости",
                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop,
                loading = { PlaceholderImage() },
                error = { PlaceholderImage() },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickPhoto, enabled = !state.isSaving) {
                Text(if (photoModel == null) "Выбрать фото" else "Заменить фото")
            }
            if (photoModel != null) {
                TextButton(
                    onClick = { onAction(NewsAdminAction.OnRemovePhoto) },
                    enabled = !state.isSaving,
                ) {
                    Text(if (selectedPhoto == null) "Убрать фото" else "Снять выбор")
                }
            }
        }
        if (selectedPhoto == null) {
            if (editingPhotoLink) {
                OutlinedTextField(
                    value = state.newsDraft.photoUrl,
                    onValueChange = { onAction(NewsAdminAction.OnPhotoUrlChange(it)) },
                    label = { Text("Ссылка на изображение") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { editingPhotoLink = false }, enabled = !state.isSaving) {
                    Text("Готово")
                }
            } else {
                TextButton(onClick = { editingPhotoLink = true }, enabled = !state.isSaving) {
                    Text("Указать ссылку на фото")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.newsDraft.sourceUrl,
            enabled = !state.isSaving,
            onValueChange = { onAction(NewsAdminAction.OnSourceUrlChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    text = "Ссылка на источник (подробнее)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            placeholder = { Text("https://...") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Push-уведомления",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Это конференция/тренинг", modifier = Modifier.weight(1f))
            Switch(
                checked = state.newsDraft.isEvent,
                enabled = !state.isSaving,
                onCheckedChange = { onAction(NewsAdminAction.OnEventToggle(it)) }
            )
        }
        if (state.newsDraft.isEvent) {
            EventTypeChoices(
                selected = state.newsDraft.eventType,
                onSelect = { if (it != null) onAction(NewsAdminAction.OnEventTypeChange(it)) },
                enabled = !state.isSaving,
            )
            OutlinedTextField(
                value = state.newsDraft.eventCity,
                onValueChange = { onAction(NewsAdminAction.OnEventCityChange(it)) },
                label = { Text("Город (необязательно)") },
                singleLine = true,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!state.isSaving) {
                val start = state.newsDraft.eventDate
                val end = state.newsDraft.eventEndDate
                EventDatePicker("Дата начала", start) {
                    onAction(NewsAdminAction.OnEventDateChange(it))
                }
                EventDatePicker("Дата окончания (необязательно)", end) { selectedDate ->
                    val endOfDay = Calendar.getInstance().apply {
                        timeInMillis = selectedDate
                        add(Calendar.DAY_OF_MONTH, 1)
                    }.timeInMillis - 1
                    onAction(NewsAdminAction.OnEventEndDateChange(endOfDay))
                }
                if (end != null) {
                    EventEndTimePicker(end) {
                        onAction(NewsAdminAction.OnEventEndDateChange(it))
                    }
                    TextButton(onClick = { onAction(NewsAdminAction.OnEventEndDateChange(null)) }) {
                        Text("Очистить дату окончания")
                    }
                    if (start != null && end < start) {
                        Text("Окончание должно быть после начала", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        Text(
            text = if (state.newsDraft.isEvent) {
                "Подписчикам сразу придёт push о новом мероприятии и ещё один — за день до выбранной даты."
            } else {
                "Обычная новость: push не отправляется автоматически."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Текст новости",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        OutlinedTextField(
            value = state.newsDraft.newsText,
            enabled = !state.isSaving,
            onValueChange = { onAction(NewsAdminAction.OnNewsTextChange(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            label = {
                Text(
                    text = "Основное содержание",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            shape = RoundedCornerShape(14.dp),
            maxLines = 8
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NewsAdminScreenPreview() {
    AYLTheme {
        NewsAdminScreen(
            state = NewsAdminState(),
            isEditMode = true,
            onAction = {},
            onPickPhoto = {},
            onDismiss = {}
        )
    }
}
