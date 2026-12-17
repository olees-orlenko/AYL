package com.tuberosus.ayl.feature.participant

import com.tuberosus.ayl.domain.model.events.EventType
import java.util.Calendar
import java.util.TimeZone

internal data class ArchiveEvent(
    val id: String,
    val type: EventType,
    val title: String,
    val city: String,
    val date: Long?,
    val imageUrl: String?,
    val people: Map<String, String>,
    val photoUrls: List<String>,
    val authorUid: String? = null,
    val sourceNewsId: String? = null,
) {
    val displayTitle: String
        get() = title.ifBlank {
            if (sourceNewsId == null && city.isNotBlank()) "${type.displayName} — $city" else type.displayName
        }

    fun matches(cityFilter: String, typeFilter: EventType?, from: Long?, endExclusive: Long?): Boolean {
        val eventDate = date
        return (typeFilter == null || type == typeFilter) &&
            city.contains(cityFilter.trim(), ignoreCase = true) &&
            (from == null || eventDate != null && eventDate >= from) &&
            (endExclusive == null || eventDate != null && eventDate < endExclusive)
    }
}

internal val EventType.displayName: String
    get() = when (this) {
        EventType.CONFERENCE -> "Конференция"
        EventType.TRAINING -> "Тренинг"
    }

internal fun archiveEndDate(start: Long, end: Long?): Long {
    if (end != null && end >= start) return end
    return Calendar.getInstance(TimeZone.getTimeZone("Europe/Moscow")).apply {
        timeInMillis = start
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
}

internal data class EventArchive(
    val events: List<ArchiveEvent>,
    val newsLoadFailed: Boolean,
)
