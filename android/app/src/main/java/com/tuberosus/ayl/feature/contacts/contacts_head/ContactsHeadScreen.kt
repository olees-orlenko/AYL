package com.tuberosus.ayl.feature.contacts.contacts_head

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tuberosus.ayl.R
import com.tuberosus.ayl.feature.contacts.ContactsEditor
import com.tuberosus.ayl.feature.contacts.ContactsFirestore
import com.tuberosus.ayl.feature.contacts.editorValues
import com.tuberosus.ayl.feature.contacts.openContact
import com.tuberosus.ayl.ui.components.AylLogo
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.theme.Pink
import com.tuberosus.ayl.ui.util.ObserveAsEvents
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactsHeadScreenRoot(
    isAdmin: Boolean,
    onRegionsContactsClick: () -> Unit,
    viewModel: ContactsHeadViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ContactsHeadEvents.OnSiteClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_VIEW,
                    uriString = event.site
                )
            }

            is ContactsHeadEvents.OnEmailClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_SENDTO,
                    uriString = "mailto:${event.email}"
                )
            }

            is ContactsHeadEvents.OnPhoneClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_DIAL,
                    uriString = "tel:${event.phone}"
                )
            }

            is ContactsHeadEvents.OnTelegramClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_VIEW,
                    uriString = event.link
                )
            }

            is ContactsHeadEvents.OnYoutubeClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_VIEW,
                    uriString = event.link
                )
            }

            is ContactsHeadEvents.OnVkClick -> {
                startActivityIntent(
                    context = context,
                    action = Intent.ACTION_VIEW,
                    uriString = event.link
                )
            }
        }
    }

    ContactsHeadScreen(
        state = state,
        isAdmin = isAdmin,
        onAction = { action ->
            when (action) {
                is ContactsHeadAction.OnRegionsContactsClick ->
                    onRegionsContactsClick()

                else -> Unit
            }
            viewModel.onAction(action)
        }
    )
}

private fun startActivityIntent(
    context: Context,
    action: String,
    uriString: String
) {
    context.openContact(action, uriString)
}

@Composable
private fun ContactsHeadScreen(
    state: ContactsHeadState,
    onAction: (ContactsHeadAction) -> Unit,
    isAdmin: Boolean = false
) {
    var editing by rememberSaveable(isAdmin) { mutableStateOf(false) }
    if (isAdmin && editing && state.loaded) {
        val store = remember { ContactsFirestore() }
        ContactsEditor("Редактировать контакты", state.contacts.editorValues(), { editing = false }, store::saveContacts)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        val leadingSpace = (viewportHeight * 0.13f).coerceIn(16.dp, 92.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(start = 25.dp, end = 25.dp, top = leadingSpace, bottom = 26.dp),
            verticalArrangement = Arrangement.Center
        ) {
            AylLogo()
            TitleWithUnderline("Контакты")
            if (state.loadFailed) Text("Не удалось обновить контакты")
            if (isAdmin && state.loaded && !state.loadFailed) {
                TextButton(onClick = { editing = true }) { Text("Редактировать контакты") }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                val website = state.contacts.site
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .trim('/')
                ContactItem("Сайт", website) { onAction(ContactsHeadAction.OnSiteClick) }
                ContactItem("Электронная почта", state.contacts.email) { onAction(ContactsHeadAction.OnEmailClick) }
                ContactItem("Телефон", state.contacts.phone) { onAction(ContactsHeadAction.OnPhoneClick) }
                Text(
                    text = listOf(state.contacts.directorTitle, state.contacts.directorName).joinToString("\n"),
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 17.sp,
                    lineHeight = 22.sp
                )
            }
            SocialMediaRow(onAction = onAction)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clickable(role = Role.Button) { onAction(ContactsHeadAction.OnRegionsContactsClick) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "АЮЛ в регионах",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Pink
                )
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward_ios),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Pink
                )
            }
        }
    }
}

@Composable
private fun ContactItem(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "$title:",
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF70B2F2)
        )
    }
}

@Composable
private fun SocialMediaRow(
    onAction: (ContactsHeadAction) -> Unit
) {
    Row(
        modifier = Modifier.padding(top = 25.dp).offset(x = (-4).dp),
        horizontalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        SocialMediaButton(R.drawable.ic_telegram, "Telegram") { onAction(ContactsHeadAction.OnTelegramClick) }
        SocialMediaButton(R.drawable.ic_youtube, "YouTube") { onAction(ContactsHeadAction.OnYoutubeClick) }
        SocialMediaButton(R.drawable.ic_vk, "ВКонтакте") { onAction(ContactsHeadAction.OnVkClick) }
    }
}

@Composable
private fun SocialMediaButton(icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            modifier = Modifier.size(40.dp),
            tint = Color.Unspecified
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ContactsHeadScreenPreview() {
    AYLTheme {
        ContactsHeadScreen(
            state = ContactsHeadState(),
            onAction = {}
        )
    }
}
