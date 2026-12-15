package com.tuberosus.ayl.feature.news.news_admin.model

data class NewsDraft(
    val id: String = "",
    val title: String = "",
    val photoUrl: String = "",
    val sourceUrl: String = "",
    val newsText: String = "",
    val publishedAt: Long? = null,
    val isEvent: Boolean = false,
    val eventDate: Long? = null,
)
