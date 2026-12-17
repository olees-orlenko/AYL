package com.tuberosus.ayl.feature.news.news_admin.model

import android.net.Uri
import com.tuberosus.ayl.domain.model.events.EventType

data class NewsDraft(
    val id: String = "",
    val title: String = "",
    val photoUrl: String = "",
    val sourceUrl: String = "",
    val newsText: String = "",
    val publishedAt: Long? = null,
    val isEvent: Boolean = false,
    val eventDate: Long? = null,
    val eventEndDate: Long? = null,
    val eventCity: String = "",
    val eventType: EventType = EventType.CONFERENCE,
    val selectedPhoto: NewsPhotoSelection? = null,
)

data class NewsPhotoSelection(
    val uri: Uri,
    val storageId: String,
    val uploadedUrl: String? = null,
)
