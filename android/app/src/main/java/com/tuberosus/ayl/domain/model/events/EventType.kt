package com.tuberosus.ayl.domain.model.events

enum class EventType(val firestoreValue: String) {
    CONFERENCE("conference"),
    TRAINING("training");

    companion object {
        fun fromFirestore(value: String?): EventType? = entries.firstOrNull { it.firestoreValue == value }
    }
}
