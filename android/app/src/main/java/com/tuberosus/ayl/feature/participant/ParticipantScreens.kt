package com.tuberosus.ayl.feature.participant

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.google.firebase.firestore.DocumentSnapshot
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.AylButton
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tuberosus.ayl.ui.theme.Blue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AccountScreen(
    adminUid: String?,
    profileRevision: Int,
    onBack: () -> Unit,
    onRegister: () -> Unit
) {
    val data = remember { ParticipantData() }
    val uriHandler = LocalUriHandler.current
    val uid by data.session.collectAsStateWithLifecycle(initialValue = data.currentUid)
    var showLogin by rememberSaveable(uid) { mutableStateOf(false) }
    key(uid) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.94f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                val accountId = uid
                val scroll = rememberScrollState()
                val admin = accountId != null && accountId == adminUid
                val close by rememberUpdatedState(onBack)
                val dismissDistance = with(LocalDensity.current) { 64.dp.toPx() }
                val dismissScroll = remember(dismissDistance) {
                    object : NestedScrollConnection {
                        private var distance = 0f

                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (source == NestedScrollSource.UserInput) {
                                if (consumed.y != 0f || available.y < 0f) distance = 0f
                                else distance += available.y
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            val shouldDismiss = distance >= dismissDistance
                            distance = 0f
                            if (shouldDismiss) close()
                            return Velocity.Zero
                        }
                    }
                }
                Column(Modifier.fillMaxSize().imePadding()) {
                    if (admin) {
                        var drag by remember { mutableFloatStateOf(0f) }
                        val dragState = rememberDraggableState { delta -> drag += delta }
                        Box(
                            Modifier.fillMaxWidth().draggable(dragState, Orientation.Vertical,
                                onDragStarted = { drag = 0f },
                                onDragStopped = { if (drag >= dismissDistance) close() })
                        ) {
                            Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(34.dp, 4.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
                            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterEnd)
                                .padding(end = 16.dp, top = 4.dp)) { Text("Закрыть") }
                        }
                    }
                    Column(Modifier.fillMaxSize().then(if (admin) Modifier.nestedScroll(dismissScroll) else Modifier)
                        .verticalScroll(scroll)) {
                        if (!admin) {
                            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.End).padding(end = 16.dp, top = 4.dp)) {
                                Text("Закрыть")
                            }
                        }
                        if (accountId == null) {
                            ParticipantBanner(name = "", photoUrl = null)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                TitleWithUnderline("Кабинет")
                                NotificationsSection(null, data)
                                Text(
                                    "Войдите в личный кабинет, чтобы записываться на мероприятия и управлять профилем",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                AylButton("Войти") { showLogin = true }
                                AylButton("Зарегистрироваться", onRegister)
                            }
                        } else {
                            if (admin) AdminAccount(data, accountId)
                            else ParticipantProfile(data, accountId, profileRevision)
                        }
                        TextButton(
                            onClick = { uriHandler.openUri(PERSONAL_DATA_POLICY_URL) },
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)
                        ) {
                            Text("Политика обработки персональных данных")
                        }
                    }
                }
            }
        }
    }
    if (showLogin) ParticipantLogin(data, onClose = { showLogin = false })
}

@Composable
private fun ParticipantLogin(data: ParticipantData, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val emailValid = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Вход в кабинет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Электронная почта") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(enabled = emailValid && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            data.resetPassword(email)
                            message = "Проверьте почту: вам может прийти письмо для сброса пароля."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Не удалось отправить запрос. Попробуйте ещё раз."
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Забыли пароль?") }
                if (message.isNotEmpty()) Text(message)
            }
        },
        confirmButton = {
            TextButton(enabled = emailValid && password.isNotEmpty() && !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        data.login(email, password)
                        onClose()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        message = "Не удалось войти. Проверьте почту, пароль и подключение."
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Войти") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onClose) { Text("Отмена") }
        }
    )
}

@Composable
private fun NotificationsSection(uid: String?, data: ParticipantData) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileSectionTitle("Уведомления")
        EventNotifications(uid, data)
        Text("Рекламные push о новых мероприятиях. Можно отключить в любой момент.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AdminAccount(data: ParticipantData, uid: String) {
    ParticipantBanner(name = "", photoUrl = null, avatarIcon = R.drawable.badge_perfect)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        TitleWithUnderline("Кабинет")
        NotificationsSection(uid, data)
        Text(
            "Вы вошли как администратор",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge
        )
        ParticipantModeration(uid)
        AccountSignOutButton(data::logout)
    }
}

@Composable
private fun ParticipantProfile(data: ParticipantData, uid: String, profileRevision: Int) {
    var deleting by remember(uid) { mutableStateOf(false) }
    var reload by remember(uid, profileRevision) { mutableIntStateOf(0) }
    RemoteContent("$uid/$profileRevision/$reload", "Не удалось загрузить профиль", { data.profile(uid) }) { profile ->
        var name by rememberSaveable(uid) { mutableStateOf(profile.getString("name").orEmpty()) }
        var phone by rememberSaveable(uid) { mutableStateOf(profile.getString("phone").orEmpty()) }
        var role by rememberSaveable(uid) {
            mutableStateOf(profile.getString("role")?.takeIf { it in registrationRoles } ?: "unspecified")
        }
        var historyVersion by remember(uid) { mutableIntStateOf(0) }
        var history by remember(uid) { mutableStateOf<List<DocumentSnapshot>?>(null) }
        var historyFailed by remember(uid) { mutableStateOf(false) }
        var editing by rememberSaveable(uid) { mutableStateOf(false) }
        var showingBlocked by rememberSaveable(uid) { mutableStateOf(false) }
        var unblocked by remember(uid) { mutableStateOf(setOf<String>()) }

        LaunchedEffect(uid, historyVersion) {
            if (!profile.exists()) return@LaunchedEffect
            historyFailed = false
            try {
                history = data.history(uid, "participations")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                historyFailed = true
            }
        }

        if (profile.exists()) ProfilePhoto(uid, profile.getString("photoUrl"), name)
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 25.dp, end = 25.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            TitleWithUnderline("Кабинет")
            NotificationsSection(uid, data)
            if (profile.exists()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(registrationRoles.getValue(role), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                history?.let { ParticipantBadges(uid, it.size) }
                ProfileValue("Телефон", phone)
                ProfileValue("Email", profile.getString("email").orEmpty())
                IncomingContacts(uid, data)
                UpcomingParticipations(data, uid)
                ParticipationRecords(data, uid, history, historyFailed) { historyVersion++ }
                AylButton("Редактировать профиль") { editing = true }
                AylButton("Заблокированные пользователи") { showingBlocked = true }
            } else {
                Text("Не удалось загрузить профиль", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { reload++ }) { Text("Повторить") }
            }
            AccountSignOutButton(data::logout)
            TextButton(onClick = { deleting = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Удалить аккаунт", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (editing) {
            EditParticipantDialog(data, uid, name, phone, role, close = { editing = false }) { newName, newPhone, newRole ->
                name = newName
                phone = newPhone
                role = newRole
                editing = false
            }
        }
        if (showingBlocked) {
            BlockedParticipantsDialog(
                data, uid, profile, unblocked, onUnblocked = { unblocked = unblocked + it },
                onClose = { showingBlocked = false }
            )
        }
    }
    if (deleting) DeleteAccountDialog(data) { deleting = false }
}

@Composable
private fun AccountSignOutButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
            contentColor = MaterialTheme.colorScheme.error
        )
    ) { Text("Выйти", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ProfileValue(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EditParticipantDialog(
    data: ParticipantData, uid: String, initialName: String, initialPhone: String, initialRole: String,
    close: () -> Unit, onSave: (String, String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(uid) { mutableStateOf(initialName) }
    var phone by rememberSaveable(uid) { mutableStateOf(initialPhone) }
    var role by rememberSaveable(uid) { mutableStateOf(initialRole) }
    var showRoles by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Редактировать профиль") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, enabled = !busy, label = { Text("Имя") }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, enabled = !busy, label = { Text("Телефон") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Box {
                    TextButton(enabled = !busy, onClick = { showRoles = true }) {
                        Text("Роль: ${registrationRoles.getValue(role)}")
                    }
                    DropdownMenu(expanded = showRoles, onDismissRequest = { showRoles = false }) {
                        registrationRoles.forEach { (value, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { role = value; showRoles = false })
                        }
                    }
                }
                if (failed) Text("Не удалось сохранить профиль", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                failed = false
                scope.launch {
                    try {
                        data.updateProfile(uid, name, phone, role)
                        onSave(name.trim(), phone.trim(), role)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }) { Text(if (busy) "Сохраняем…" else "Сохранить") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = close) { Text("Отмена") } }
    )
}

@Composable
private fun DeleteAccountDialog(data: ParticipantData, onClose: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var confirmDeletion by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val errorColor = MaterialTheme.colorScheme.error

    Dialog(
        onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.94f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            enabled = !busy,
                            onClick = onClose,
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = Blue
                            )
                        ) { Text("Отмена") }
                        Text(
                            "Удаление аккаунта",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            "Аккаунт и все связанные данные — профиль, история участия, заявки на сертификаты и контакты — будут удалены безвозвратно. Это действие нельзя отменить.",
                            modifier = Modifier.padding(20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Подтверждение",
                            modifier = Modifier.padding(start = 20.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            enabled = !busy,
                            label = { Text("Пароль") },
                            shape = RoundedCornerShape(26.dp),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        enabled = password.isNotEmpty() && !busy,
                        onClick = { confirmDeletion = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = errorColor
                        )
                    ) {
                        Text(if (busy) "Удаляем…" else "Удалить аккаунт",
                            style = MaterialTheme.typography.titleMedium)
                    }
                    if (failed) {
                        Text("Не удалось удалить аккаунт. Проверьте пароль и подключение.", color = errorColor)
                    }
                }
            }
        }
    }
    if (confirmDeletion) {
        AlertDialog(
            onDismissRequest = { confirmDeletion = false },
            text = { Text("Удалить аккаунт без возможности восстановления?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeletion = false
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            data.deleteAccount(password)
                            onClose()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Удалить", color = errorColor) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletion = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
internal fun <T : Any> RemoteContent(
    key: String,
    errorMessage: String,
    load: suspend () -> T,
    content: @Composable (T) -> Unit
) {
    var result by remember(key) { mutableStateOf<T?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(key, attempt) {
        failed = false
        try {
            result = load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val value = result
    when {
        failed -> {
            Text(errorMessage, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { attempt++ }) { Text("Повторить") }
        }
        value != null -> content(value)
        else -> CircularProgressIndicator()
    }
}
