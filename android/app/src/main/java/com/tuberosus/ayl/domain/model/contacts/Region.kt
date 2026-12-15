package com.tuberosus.ayl.domain.model.contacts

data class Region(
    val name: String,
    val contacts: RegionContact,
    val id: String = ""
)
