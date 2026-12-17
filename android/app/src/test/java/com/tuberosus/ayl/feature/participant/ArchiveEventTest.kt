package com.tuberosus.ayl.feature.participant

import com.tuberosus.ayl.domain.model.events.EventType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveEventTest {
    private val start = Instant.parse("2027-01-05T21:00:00Z").toEpochMilli()
    private val followingMoscowMidnight = Instant.parse("2027-01-06T21:00:00Z").toEpochMilli()

    @Test
    fun usesExplicitEndForMultiDayEvents() {
        val end = Instant.parse("2027-01-09T15:00:00Z").toEpochMilli()

        assertEquals(end, archiveEndDate(start, end))
    }

    @Test
    fun legacyEventsEnterTheArchiveAtTheNextMoscowMidnight() {
        assertEquals(followingMoscowMidnight, archiveEndDate(start, null))
        assertEquals(followingMoscowMidnight, archiveEndDate(start, start - 1))
    }

    @Test
    fun combinesCityDateAndTypeFiltersEvenAfterRenaming() {
        val event = archiveEvent(city = "Москва", title = "Конференция")

        assertTrue(event.matches(" мос ", EventType.TRAINING, start, start + 1))
        assertFalse(event.matches("Москва", EventType.CONFERENCE, start, start + 1))
        assertFalse(event.matches("Анапа", EventType.TRAINING, start, start + 1))
        assertFalse(event.matches("Москва", EventType.TRAINING, start, start))
        assertEquals("Конференция", event.displayTitle)
    }

    @Test
    fun eventsWithoutACityAreVisibleWhenCityFilterIsBlank() {
        val event = archiveEvent(city = "", title = "")

        assertTrue(event.matches("", null, null, null))
        assertFalse(event.matches("Москва", null, null, null))
        assertEquals("Тренинг", event.displayTitle)
    }

    private fun archiveEvent(city: String, title: String) = ArchiveEvent(
        id = "news-one",
        type = EventType.TRAINING,
        title = title,
        city = city,
        date = start,
        imageUrl = null,
        people = emptyMap(),
        photoUrls = emptyList(),
        sourceNewsId = "one",
    )
}
