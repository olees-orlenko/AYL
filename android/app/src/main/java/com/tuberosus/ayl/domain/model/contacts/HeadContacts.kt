package com.tuberosus.ayl.domain.model.contacts

import com.tuberosus.ayl.config.CompanyContacts

data class HeadContacts(
    val site: String = CompanyContacts.SITE,
    val email: String = CompanyContacts.EMAIL,
    val phone: String = CompanyContacts.PHONE,
    val telegram: String = CompanyContacts.TELEGRAM,
    val vk: String = CompanyContacts.VK,
    val youtube: String = CompanyContacts.YOUTUBE,
    val directorTitle: String = "Исполнительный директор",
    val directorName: String = "Алёна Коваленко",
)
