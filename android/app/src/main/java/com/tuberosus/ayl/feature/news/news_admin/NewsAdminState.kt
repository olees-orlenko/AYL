package com.tuberosus.ayl.feature.news.news_admin

import com.tuberosus.ayl.feature.news.news_admin.model.NewsDraft

data class NewsAdminState(
    val newsDraft: NewsDraft = NewsDraft(),
    val isSaving: Boolean = false,
) {
    val canSave: Boolean
        get() {
            val start = newsDraft.eventDate
            val end = newsDraft.eventEndDate
            return !isSaving && newsDraft.title.isNotBlank() && newsDraft.newsText.isNotBlank() &&
                (!newsDraft.isEvent || start != null && (end == null || end >= start))
        }
}
