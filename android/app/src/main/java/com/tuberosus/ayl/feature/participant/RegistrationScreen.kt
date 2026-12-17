package com.tuberosus.ayl.feature.participant

import androidx.compose.runtime.mutableLongStateOf
import android.app.DatePickerDialog
import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tuberosus.ayl.ui.components.layouts.TopBarWithBackLayout
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal const val PERSONAL_DATA_POLICY_URL = "https://olees-orlenko.github.io/ayl-app-site/pdn.html"

@Composable
internal fun RegistrationScreen(onBack: () -> Unit, onRegistered: () -> Unit) {
    val data = remember { ParticipantData() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var birthMillis by rememberSaveable {
        mutableLongStateOf(Calendar.getInstance().apply { add(Calendar.YEAR, -18) }.timeInMillis)
    }
    var terms by rememberSaveable { mutableStateOf(false) }
    var policy by rememberSaveable { mutableStateOf(false) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var showTerms by rememberSaveable { mutableStateOf(false) }
    var role by rememberSaveable { mutableStateOf("unspecified") }
    var chooseRole by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val needsConsent = birthMillis > Calendar.getInstance().apply { add(Calendar.YEAR, -14) }.timeInMillis

    TopBarWithBackLayout(onBackClick = onBack, title = "Регистрация") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, label = { Text("Телефон") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            TextButton(onClick = {
                val date = Calendar.getInstance().apply { timeInMillis = birthMillis }
                DatePickerDialog(context, { _, year, month, day ->
                    birthMillis = Calendar.getInstance().apply {
                        clear()
                        set(year, month, day)
                    }.timeInMillis
                    consent = false
                }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                    datePicker.minDate = Calendar.getInstance().apply { add(Calendar.YEAR, -100) }.timeInMillis
                }.show()
            }) { Text("Дата рождения: ${DateFormat.getDateInstance().format(Date(birthMillis))}") }
            TextButton(onClick = { chooseRole = true }) { Text("Роль: ${registrationRoles.getValue(role)}") }
            OutlinedTextField(email, { email = it }, label = { Text("Электронная почта") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = terms, onCheckedChange = { terms = it })
                TextButton(onClick = { showTerms = true }) { Text("Принимаю условия использования") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = policy, onCheckedChange = { policy = it })
                TextButton(onClick = {
                    uri.openUri(PERSONAL_DATA_POLICY_URL)
                }) { Text("Согласен на обработку персональных данных") }
            }
            if (needsConsent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = consent, onCheckedChange = { consent = it })
                    Text("Законный представитель подтверждает регистрацию ребёнка и даёт согласие на обработку его персональных данных")
                }
            }
            Button(
                enabled = !busy && name.isNotBlank() &&
                    Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() && password.length >= 6 &&
                    terms && policy && (!needsConsent || consent),
                onClick = {
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            data.register(name, phone, email, password, Date(birthMillis), role, needsConsent && consent)
                            onRegistered()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
            ) { Text(if (busy) "Регистрируем…" else "Зарегистрироваться") }
            if (failed) Text("Не удалось завершить регистрацию", color = MaterialTheme.colorScheme.error)
        }
    }
    if (chooseRole) {
        AlertDialog(
            onDismissRequest = { chooseRole = false },
            title = { Text("Роль") },
            text = {
                Column {
                    registrationRoles.forEach { (id, label) ->
                        TextButton(onClick = { role = id; chooseRole = false }) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseRole = false }) { Text("Отмена") } }
        )
    }
    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text("Условия использования АЮЛ") },
            text = { Text(registrationTerms, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showTerms = false }) { Text("Закрыть") } }
        )
    }
}

internal val registrationRoles = mapOf(
    "unspecified" to "Гость", "alpha" to "Альфа (делегат)", "beta" to "Бета (ведущий)",
    "gamma" to "Гамма (программный координатор)", "director" to "Исполнительный директор",
    "graduate" to "Выпускник"
)

private val registrationTerms = """
    1. Комментарии и общение
    Приложение позволяет оставлять комментарии к новостям и обмениваться контактами с другими участниками. Мы не терпим оскорбительный, агрессивный, дискриминационный или иной неприемлемый контент и поведение по отношению к другим пользователям.

    2. Модерация
    Каждый пользователь может пожаловаться на комментарий, нарушающий правила, а также заблокировать другого пользователя, скрыв его комментарии. Администрация рассматривает жалобы и удаляет нарушающий контент, а при необходимости блокирует нарушителя — как правило, в течение 24 часов с момента поступления жалобы.

    3. Ваши данные
    Вы можете в любой момент удалить свой аккаунт и все связанные с ним данные в разделе «Кабинет» → «Удалить аккаунт». Подробнее — в Политике конфиденциальности.

    4. Ответственность
    Нарушение этих условий может привести к удалению вашего контента и блокировке аккаунта без предупреждения.

""".trimIndent()
