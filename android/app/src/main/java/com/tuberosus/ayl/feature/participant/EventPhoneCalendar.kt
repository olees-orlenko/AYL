package com.tuberosus.ayl.feature.participant

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object EventPhoneCalendar {
    val permissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    private val lock = Mutex()

    fun canAccess(context: Context): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun contains(context: Context, uid: String, newsId: String): Boolean = withContext(Dispatchers.IO) {
        if (!canAccess(context)) return@withContext false
        runCatching { findEvents(context, uid, newsId).isNotEmpty() }.getOrDefault(false)
    }

    suspend fun add(context: Context, uid: String, newsId: String, title: String, date: Long): Boolean =
        withContext(Dispatchers.IO) {
            if (!canAccess(context)) return@withContext false
            lock.withLock {
                if (findEvents(context, uid, newsId).isNotEmpty()) return@withLock true
                val calendar = writableCalendar(context) ?: return@withLock false
                val values = ContentValues().apply {
                    put(Events.CALENDAR_ID, calendar)
                    put(Events.TITLE, title)
                    put(Events.DTSTART, date)
                    put(Events.DTEND, date + 60 * 60 * 1_000L)
                    put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    put(Events.CUSTOM_APP_PACKAGE, context.packageName)
                    put(Events.CUSTOM_APP_URI, marker(uid, newsId))
                }
                context.contentResolver.insert(Events.CONTENT_URI, values) != null
            }
        }

    suspend fun remove(context: Context, uid: String, newsId: String) = withContext(Dispatchers.IO) {
        if (!canAccess(context)) return@withContext
        lock.withLock {
            for (id in findEvents(context, uid, newsId)) {
                context.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
            }
        }
    }

    private fun writableCalendar(context: Context): Long? = context.contentResolver.query(
        Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.IS_PRIMARY),
        "${Calendars.VISIBLE} = 1 AND ${Calendars.SYNC_EVENTS} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
        arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null
    )?.use { cursor ->
        var first: Long? = null
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            if (cursor.getInt(1) == 1) return@use id
            if (first == null) first = id
        }
        first
    }

    private fun findEvents(context: Context, uid: String, newsId: String): List<Long> =
        context.contentResolver.query(
            Events.CONTENT_URI, arrayOf(Events._ID),
            "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.CUSTOM_APP_URI} = ? AND ${Events.DELETED} = 0",
            arrayOf(context.packageName, marker(uid, newsId)), null
        )?.use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) } }.orEmpty()

    private fun marker(uid: String, newsId: String): String {
        val encoded = MessageDigest.getInstance("SHA-256").digest("$uid/$newsId".toByteArray())
        return "ayl://event-signup/" + encoded.joinToString("") { "%02x".format(it) }
    }
}
