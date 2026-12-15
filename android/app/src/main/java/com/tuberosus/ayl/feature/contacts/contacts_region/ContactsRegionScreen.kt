package com.tuberosus.ayl.feature.contacts.contacts_region

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.tuberosus.ayl.domain.model.contacts.RegionContact
import com.tuberosus.ayl.feature.contacts.ContactsEditor
import com.tuberosus.ayl.feature.contacts.ContactsFirestore
import com.tuberosus.ayl.feature.contacts.editorValues
import com.tuberosus.ayl.feature.contacts.openContact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tuberosus.ayl.R
import com.tuberosus.ayl.domain.model.contacts.Region
import com.tuberosus.ayl.ui.components.layouts.TopBarWithBackLayout
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.theme.Pink
import com.tuberosus.ayl.ui.util.ObserveAsEvents
import com.tuberosus.ayl.ui.util.withNoBreakShortWords
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactsRegionScreenRoot(
    isAdmin: Boolean,
    onBackClick: () -> Unit,
    viewModel: ContactsRegionViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ContactsRegionEvent.OnSocialMedialClick -> {
                context.openContact(Intent.ACTION_VIEW, event.link)
            }
        }
    }

    ContactsRegionScreen(
        state = state,
        isAdmin = isAdmin,
        onAction = { action ->
            when (action) {
                is ContactsRegionAction.OnBackClick ->
                    onBackClick()
                else -> Unit
            }
            viewModel.onAction(action)
        }
    )
}

@Composable
private fun ContactsRegionScreen(
    state: ContactsRegionState,
    onAction: (ContactsRegionAction) -> Unit,
    isAdmin: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val canEdit = isAdmin && state.loaded && !state.loadFailed
    var editing by remember(isAdmin) { mutableStateOf<Region?>(null) }
    var deleting by remember(isAdmin) { mutableStateOf<Region?>(null) }
    var busy by remember(isAdmin) { mutableStateOf(false) }
    var deleteFailed by remember(isAdmin) { mutableStateOf(false) }

    if (isAdmin) {
        val store = remember { ContactsFirestore() }
        editing?.let { region ->
            ContactsEditor(
                title = if (region.id.isBlank()) "Добавить регион" else "Редактировать регион",
                initial = region.editorValues(),
                onClose = { editing = null },
                save = { values -> store.saveRegion(region.id, values) }
            )
        }
        deleting?.let { region ->
            AlertDialog(
                onDismissRequest = { if (!busy) deleting = null },
                title = { Text("Удалить регион?") },
                text = { Text(region.name) },
                confirmButton = {
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        deleteFailed = false
                        scope.launch {
                            try {
                                store.deleteRegion(region.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                deleteFailed = true
                            } finally {
                                busy = false
                                deleting = null
                            }
                        }
                    }) { Text(if (busy) "Удаляем…" else "Удалить") }
                },
                dismissButton = {
                    TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Отмена") }
                }
            )
        }
    }
    TopBarWithBackLayout(
        title = "АЮЛ в регионах",
        onBackClick = { onAction(ContactsRegionAction.OnBackClick) }
    ) {
        Text(
            text = "Наша ассоциация проводит мероприятия по всей России. Узнать о событиях в регионах вы можете в социальных сетях!"
                .withNoBreakShortWords(),
            style = MaterialTheme.typography.bodyLarge,
        )

        if (state.loadFailed) Text("Не удалось обновить список регионов")
        if (canEdit) {
            TextButton(onClick = { editing = Region(name = "", contacts = RegionContact()) }) {
                Text("Добавить регион")
            }
        }
        if (deleteFailed) Text("Не удалось удалить регион", color = MaterialTheme.colorScheme.error)
        if (state.loaded && state.regions.isEmpty()) Text("Список регионов пока пуст")

        state.regions.forEach { region ->
            Spacer(modifier = Modifier.height(24.dp))
            RegionContactItem(
                region = region,
                onSocialClick = { onAction(ContactsRegionAction.OnSocialMedialClick(it)) }
            )
            if (canEdit && region.id.isNotBlank()) {
                Row {
                    TextButton(onClick = { editing = region }) { Text("Редактировать") }
                    TextButton(onClick = { deleteFailed = false; deleting = region }) { Text("Удалить") }
                }
            }
        }
    }
}

@Composable
private fun RegionContactItem(
    region: Region,
    onSocialClick: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            modifier = Modifier
                .size(24.dp),
            painter = painterResource(R.drawable.logo),
            contentDescription = null
        )
        Column {
            Text(
                text = region.name
            )
            region.contacts.telegram?.let {
                Spacer(modifier = Modifier.height(4.dp))
                TextLink(
                    onClick = { onSocialClick(it) },
                    text = "Телеграм-канал"
                )
            }
            region.contacts.site?.let {
                Spacer(modifier = Modifier.height(4.dp))
                TextLink(
                    onClick = { onSocialClick(it) },
                    text = "Сайт"
                )
            }
            region.contacts.vk?.let {
                Spacer(modifier = Modifier.height(4.dp))
                TextLink(
                    onClick = { onSocialClick(it) },
                    text = "Вконтакте"
                )
            }
        }
    }
}

@Composable
private fun TextLink(
    onClick: () -> Unit,
    text: String
) {
    Text(
        modifier = Modifier
            .clickable(
                onClick = onClick,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ),
        text = text,
        color = Pink
    )
}

@Preview(showBackground = true)
@Composable
private fun ContactsRegionScreenPreview() {
    AYLTheme {
        ContactsRegionScreen(
            state = ContactsRegionState(),
            onAction = {}
        )
    }
}