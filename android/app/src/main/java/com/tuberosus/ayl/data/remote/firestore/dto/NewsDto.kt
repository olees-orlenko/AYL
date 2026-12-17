package com.tuberosus.ayl.data.remote.firestore.dto

import com.google.firebase.Timestamp
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@IgnoreExtraProperties
class NewsDto(
    @get:Exclude
    override var id: String = "",
    val title: String = "",
    val content: String = "",
    val imageUrl: String = "",
    val date: Timestamp? = null,
    val linkUrl: String = "",
    @get:PropertyName("isEvent")
    @set:PropertyName("isEvent")
    var isEvent: Boolean = false,
    val eventDate: Timestamp? = null,
    val eventEndDate: Timestamp? = null,
    val eventCity: String? = null,
    val eventType: String? = null,
) : FirestoreDocument
