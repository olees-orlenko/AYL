package com.tuberosus.ayl.feature.contacts

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tuberosus.ayl.domain.model.contacts.HeadContacts
import com.tuberosus.ayl.domain.model.contacts.Region
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun Context.openContact(action: String, value: String) {
    val uri = value.trim().toUri()
    val valid = when (action) {
        Intent.ACTION_SENDTO -> uri.scheme == "mailto" && !uri.schemeSpecificPart.isNullOrBlank()
        Intent.ACTION_DIAL -> uri.scheme == "tel" && !uri.schemeSpecificPart.isNullOrBlank()
        else -> isWebLink(value)
    }
    if (!valid) {
        Toast.makeText(this, "Контакт недоступен", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        startActivity(Intent(action, uri))
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, "Нет приложения для открытия контакта", Toast.LENGTH_SHORT).show()
    }
}

private fun isWebLink(value: String): Boolean {
    val uri = value.trim().toUri()
    return uri.scheme?.lowercase() in listOf("http", "https") && !uri.host.isNullOrBlank()
}

internal fun HeadContacts.editorValues() = linkedMapOf(
    "website" to site, "email" to email, "phone" to phone, "telegram" to telegram,
    "vk" to vk, "youtube" to youtube, "directorTitle" to directorTitle, "directorName" to directorName
)

internal fun Region.editorValues() = linkedMapOf(
    "name" to name, "telegramLink" to contacts.telegram.orEmpty(),
    "vkLink" to contacts.vk.orEmpty(), "websiteLink" to contacts.site.orEmpty()
)

private val fieldLabels = mapOf(
    "website" to "Сайт", "email" to "Электронная почта", "phone" to "Телефон",
    "telegram" to "Telegram", "vk" to "ВКонтакте", "youtube" to "YouTube",
    "directorTitle" to "Должность руководителя", "directorName" to "Имя руководителя",
    "name" to "Название региона", "telegramLink" to "Telegram", "vkLink" to "ВКонтакте",
    "websiteLink" to "Сайт"
)
private val linkFields = setOf("website", "telegram", "vk", "youtube", "telegramLink", "vkLink", "websiteLink")

@Composable
internal fun ContactsEditor(
    title: String,
    initial: Map<String, String>,
    onClose: () -> Unit,
    save: suspend (Map<String, String>) -> Unit
) {
    val scope = rememberCoroutineScope()
    var values by rememberSaveable { mutableStateOf<List<String>>(ArrayList(initial.values)) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var saving by androidx.compose.runtime.remember { mutableStateOf(false) }
    val current = initial.keys.zip(values.map(String::trim)).toMap()
    val invalidLinks = current.any { (key, value) -> key in linkFields && value.isNotBlank() && !isWebLink(value) }
    val email = current["email"].orEmpty()
    val invalidEmail = email.isNotBlank() && !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()
    val invalidName = "name" in current && current["name"].isNullOrBlank()

    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                initial.keys.forEachIndexed { index, key ->
                    OutlinedTextField(
                        value = values[index],
                        onValueChange = { text -> values = ArrayList(values).apply { set(index, text) } },
                        enabled = !saving,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(fieldLabels.getValue(key)) },
                        isError = when (key) {
                            "email" -> invalidEmail
                            in linkFields -> values[index].isNotBlank() && !isWebLink(values[index])
                            else -> false
                        }
                    )
                }
                if (invalidLinks) Text("Используйте ссылки с https:// или http://")
                if (invalidEmail) Text("Проверьте адрес электронной почты")
                if (failed) Text("Не удалось сохранить изменения", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && !invalidLinks && !invalidEmail && !invalidName, onClick = {
                saving = true
                failed = false
                scope.launch {
                    try {
                        save(current)
                        onClose()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Сохраняем…" else "Сохранить") }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onClose) { Text("Отмена") }
        }
    )
}
