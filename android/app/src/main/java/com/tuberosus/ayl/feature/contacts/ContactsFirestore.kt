package com.tuberosus.ayl.feature.contacts

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.tuberosus.ayl.domain.model.contacts.HeadContacts
import com.tuberosus.ayl.domain.model.contacts.Region
import com.tuberosus.ayl.domain.model.contacts.RegionContact
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

internal class ContactsFirestore(db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private val settings = db.collection("Settings").document("contacts")
    private val regions = db.collection("Regions")

    fun observeContacts() = contactsRevision.map {
        readContacts { settings.get().await().toHeadContacts() }
    }

    fun observeRegions() = regionsRevision.map {
        readContacts {
            val collator = Collator.getInstance(Locale.forLanguageTag("ru-RU"))
            regions.get().await().documents.map { doc ->
                Region(
                    id = doc.id,
                    name = doc.getString("name").orEmpty(),
                    contacts = RegionContact(
                        telegram = doc.getString("telegramLink")?.takeIf(String::isNotBlank),
                        vk = doc.getString("vkLink")?.takeIf(String::isNotBlank),
                        site = doc.getString("websiteLink")?.takeIf(String::isNotBlank)
                    )
                )
            }.sortedWith { first, second -> collator.compare(first.name, second.name) }
        }
    }

    private suspend fun <T> readContacts(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun saveContacts(values: Map<String, String>) {
        settings.set(values, SetOptions.merge()).await()
        contactsRevision.update { it + 1 }
    }

    suspend fun saveRegion(id: String, values: Map<String, String>) {
        if (id.isBlank()) regions.add(values).await()
        else regions.document(id).update(values).await()
        regionsRevision.update { it + 1 }
    }

    suspend fun deleteRegion(id: String) {
        require(id.isNotBlank())
        regions.document(id).delete().await()
        regionsRevision.update { it + 1 }
    }

    private companion object {
        val contactsRevision = MutableStateFlow(0)
        val regionsRevision = MutableStateFlow(0)
    }
}

private fun DocumentSnapshot.toHeadContacts(): HeadContacts {
    val defaults = HeadContacts()
    return HeadContacts(
        site = getString("website") ?: defaults.site,
        email = getString("email") ?: defaults.email,
        phone = getString("phone") ?: defaults.phone,
        telegram = getString("telegram") ?: defaults.telegram,
        vk = getString("vk") ?: defaults.vk,
        youtube = getString("youtube") ?: defaults.youtube,
        directorTitle = getString("directorTitle") ?: defaults.directorTitle,
        directorName = getString("directorName") ?: defaults.directorName
    )
}
