package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.tuberosus.ayl.domain.model.events.EventType
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.PlaceholderImage
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import com.tuberosus.ayl.ui.components.layouts.FullScreenImageGallery
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.tuberosus.ayl.ui.theme.Pink
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun EventArchiveList(
    events: List<ArchiveEvent>, city: String, type: EventType?, from: Long?, to: Long?,
    newsLoadFailed: Boolean, onRetry: () -> Unit,
    onBack: () -> Unit, onFilters: () -> Unit, onAdd: () -> Unit, onSelected: (String) -> Unit
) {
    val endExclusive = to?.let { end ->
        Calendar.getInstance().apply { timeInMillis = end; add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
    }
    val matching = events.filter { it.matches(city, type, from, endExclusive) }
    val hasFilters = city.isNotBlank() || type != null || from != null || to != null

    Column(Modifier.fillMaxSize()) {
        ArchiveToolbar(onBack = onBack) {
            IconButton(onClick = onFilters) {
                Icon(painterResource(R.drawable.ic_event_filter), contentDescription = "Фильтры",
                    tint = if (hasFilters) Green else Blue)
            }
            IconButton(onClick = onAdd) {
                Icon(painterResource(R.drawable.ic_add_circle), contentDescription = "Добавить мероприятие", tint = Blue)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 25.dp, end = 25.dp, top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            item { TitleWithUnderline("Прошедшие мероприятия") }
            if (newsLoadFailed) {
                item {
                    Text("Не удалось загрузить мероприятия из новостей", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) { Text("Повторить") }
                }
            }
            if (matching.isEmpty() && !newsLoadFailed) {
                item { Text("Мероприятий по заданным условиям не найдено") }
            }
            for ((eventType, heading) in listOf(EventType.CONFERENCE to "Конференции", EventType.TRAINING to "Тренинги")) {
                val group = matching.filter { it.type == eventType }
                if (group.isEmpty()) continue
                item(key = "heading/${eventType.firestoreValue}") {
                    Text(heading, color = Pink, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineSmall)
                }
                items(group, key = { it.id }) { event ->
                    ArchiveEventCard(event) { onSelected(event.id) }
                }
            }
        }
    }
}

@Composable
internal fun EventArchiveFilters(
    city: String, onCity: (String) -> Unit,
    type: EventType?, onType: (EventType?) -> Unit,
    from: Long?, onFrom: (Long) -> Unit, to: Long?, onTo: (Long) -> Unit,
    onReset: () -> Unit, onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Фильтры") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventTypeChoices(type, onType, includeAll = true)
                OutlinedTextField(city, onCity, label = { Text("Город") }, singleLine = true)
                EventDatePicker("Дата с", from, onFrom)
                EventDatePicker("Дата по", to, onTo)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onReset) { Text("Сбросить") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EventTypeChoices(
    selected: EventType?,
    onSelect: (EventType?) -> Unit,
    includeAll: Boolean = false,
    enabled: Boolean = true,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (includeAll) {
            FilterChip(selected = selected == null, onClick = { onSelect(null) },
                enabled = enabled, label = { Text("Все") })
        }
        for (type in EventType.entries) {
            val label = if (!includeAll) type.displayName else when (type) {
                EventType.CONFERENCE -> "Конференции"
                EventType.TRAINING -> "Тренинги"
            }
            FilterChip(selected = type == selected, onClick = { onSelect(type) },
                enabled = enabled, label = { Text(label) })
        }
    }
}

private fun eventDate(event: ArchiveEvent): String = event.date?.let {
    SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")).format(Date(it))
}.orEmpty()

@Composable
private fun ArchiveEventCard(event: ArchiveEvent, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp), color = colors.surface, shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            EventCover(event.imageUrl, Modifier.fillMaxWidth().height(200.dp)
                .clip(RoundedCornerShape(15.dp)))
            Text(event.displayTitle.uppercase(Locale.forLanguageTag("ru-RU")),
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (event.city.isNotBlank()) Text(event.city, color = colors.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(eventDate(event), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Icon(painterResource(R.drawable.ic_arrow_forward_ios), contentDescription = null,
                    tint = Pink, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
internal fun EventArchiveDetail(
    event: ArchiveEvent, onBack: () -> Unit, onEdit: () -> Unit, canEdit: Boolean, canDelete: Boolean,
    deleteControl: @Composable () -> Unit, participation: @Composable () -> Unit
) {
    val cover = event.imageUrl?.takeIf { it.isNotBlank() }
    val gallery = event.photoUrls.filter { it.isNotBlank() }
    val photos = (listOfNotNull(cover) + gallery).distinct()
    var activePhoto by rememberSaveable(event.id) { mutableStateOf<String?>(null) }
    val index = activePhoto?.let(photos::indexOf) ?: -1
    if (index >= 0) FullScreenImageGallery(photos, index, onDismiss = { activePhoto = null })

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            EventCover(cover, Modifier.fillMaxWidth().height(252.dp).then(
                if (cover != null) Modifier.clickable { activePhoto = cover } else Modifier
            ), description = "Обложка мероприятия")
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                TitleWithUnderline(event.displayTitle.uppercase(Locale.forLanguageTag("ru-RU")))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArchiveMetadata(R.drawable.ic_calendar, eventDate(event))
                    ArchiveMetadata(R.drawable.ic_distance, event.city)
                    ArchiveMetadata(R.drawable.ic_event_tag, event.type.displayName)
                }
                participation()
                val participants = eventPeopleFields.mapNotNull { (field, label) ->
                    event.people[field]?.takeIf { it.isNotBlank() }?.let { label to it }
                }
                if (participants.isNotEmpty()) {
                    ProfileSectionTitle("Участники")
                    participants.forEach { (label, value) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(label, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (gallery.isNotEmpty()) {
                    ProfileSectionTitle("Фотографии")
                    gallery.forEachIndexed { position, url ->
                        EventCover(url, Modifier.fillMaxWidth().height(180.dp)
                            .clip(RoundedCornerShape(15.dp)).clickable { activePhoto = url },
                            description = "Открыть фото ${position + 1}")
                    }
                }
            }
        }
        ArchiveToolbar(onBack = onBack) {
            if (canEdit) {
                IconButton(onClick = onEdit) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = "Редактировать мероприятие", tint = Blue)
                }
            }
            if (canDelete) deleteControl()
        }
    }
}

@Composable
private fun ArchiveToolbar(onBack: () -> Unit, actions: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = surface, shadowElevation = 2.dp) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back_ios), contentDescription = "Назад",
                    modifier = Modifier.size(22.dp))
            }
        }
        Surface(shape = CircleShape, color = surface, shadowElevation = 2.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

@Composable
private fun ArchiveMetadata(icon: Int, text: String) {
    if (text.isBlank()) return
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(text, color = color)
    }
}

@Composable
internal fun ArchiveMarkedParticipation() {
    Row(
        modifier = Modifier.fillMaxWidth().background(Green.copy(alpha = 0.14f), RoundedCornerShape(15.dp))
            .padding(vertical = 15.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(painterResource(R.drawable.ic_event_check), contentDescription = null, tint = Green,
            modifier = Modifier.size(18.dp))
        Text("Отмечено в профиле", color = Green, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EventCover(url: String?, modifier: Modifier, description: String? = null) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (url.isNullOrBlank()) {
            PlaceholderImage(Modifier.size(144.dp))
        } else {
            SubcomposeAsyncImage(
                url, contentDescription = description, modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                loading = { PlaceholderImage(Modifier.size(120.dp)) },
                error = { PlaceholderImage(Modifier.size(120.dp)) }
            )
        }
    }
}
