package com.tuberosus.ayl.feature.participant

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import com.tuberosus.ayl.ui.components.layouts.TopBarWithBackLayout
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PastEventsScreen(isAdmin: Boolean, onBack: () -> Unit, onAccount: () -> Unit) {
    val data = remember { ParticipantData() }
    val uid by data.session.collectAsState(initial = null)
    var selectedId by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(uid) { mutableStateOf(false) }
    var filtersOpen by rememberSaveable(uid) { mutableStateOf(false) }
    var city by rememberSaveable(uid) { mutableStateOf("") }
    var from by rememberSaveable(uid) { mutableStateOf<Long?>(null) }
    var to by rememberSaveable(uid) { mutableStateOf<Long?>(null) }
    var version by remember(uid) { mutableIntStateOf(0) }
    BackHandler(enabled = selectedId != null && !editing) { selectedId = null }
    val accountId = uid
    if (accountId == null) {
        TopBarWithBackLayout(onBackClick = onBack, title = "Прошедшие мероприятия") {
            SignInPrompt(onAccount, "Войдите в личный кабинет, чтобы увидеть прошедшие мероприятия")
        }
        return
    }
    RemoteContent("$accountId/$version", "Не удалось загрузить мероприятия", data::events) { docs ->
        val selected = docs.firstOrNull { it.id == selectedId }
        when {
            editing && (selectedId == null || selected != null) -> {
                TopBarWithBackLayout(
                    onBackClick = { editing = false },
                    title = if (selected == null) "Добавить мероприятие" else "Редактировать мероприятие",
                ) {
                    EventEditor(accountId, selected, onClose = { editing = false }, onSaved = {
                        editing = false
                        version++
                    })
                }
            }
            selected == null -> EventArchiveList(
                events = docs, city = city, from = from, to = to, onBack = onBack,
                onFilters = { filtersOpen = true }, onAdd = { selectedId = null; editing = true },
                onSelected = { selectedId = it }
            )
            else -> EventArchiveDetail(
                event = selected, onBack = { selectedId = null }, onEdit = { editing = true },
                canDelete = selected.getString("authorUid") == accountId || isAdmin,
                deleteControl = { DeleteEvent(accountId, selected, isAdmin) { selectedId = null; version++ } },
                participation = { MarkParticipation(data, accountId, selected) }
            )
        }
    }
    if (filtersOpen) EventArchiveFilters(
        city = city, onCity = { city = it }, from = from, onFrom = { from = it }, to = to, onTo = { to = it },
        onReset = { city = ""; from = null; to = null }, onClose = { filtersOpen = false }
    )
}

internal fun eventTitle(event: DocumentSnapshot): String =
    event.getString("title")?.takeIf { it.isNotBlank() } ?: run {
        val type = if (event.getString("type") == "conference") "Конференция" else "Тренинг"
        "$type — ${event.getString("city").orEmpty()}"
    }

internal fun eventDate(event: DocumentSnapshot): String = event.getDate("eventDate")?.let {
    SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")).format(it)
}.orEmpty()

@Composable
internal fun QuizScreen(isAdmin: Boolean, onBack: () -> Unit, onAccount: () -> Unit) {
    val data = remember { ParticipantData() }
    val uid by data.session.collectAsState(initial = null)
    var section by rememberSaveable(uid) { mutableStateOf("") }
    var publicProfileId by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    var showQuestionAdmin by rememberSaveable(uid) { mutableStateOf(false) }

    fun back() {
        when {
            publicProfileId != null -> publicProfileId = null
            section.isNotEmpty() -> section = ""
            else -> onBack()
        }
    }

    BackHandler(enabled = section.isNotEmpty()) { back() }
    val accountId = uid
    QuizPanel(
        fullHeight = section == "play",
        wallpaper = section.isNotEmpty(),
        heading = if (section == "leaderboard") "Рейтинг участников" else null,
        onClose = ::back
    ) {
        if (accountId == null) {
            QuizLanding(guest = { SignInPrompt(onAccount, "Войдите в личный кабинет, чтобы пройти квиз и увидеть рейтинг") })
        } else {
            when (section) {
                "play" -> RemoteContent(accountId, "Не удалось загрузить вопросы", data::questions) {
                    QuizPlay(it, data, accountId) { section = "" }
                }
                "leaderboard" -> RemoteContent(accountId, "Не удалось загрузить рейтинг", data::leaderboard) { rows ->
                    QuizLeaderboard(rows) { publicProfileId = it.id }
                    rows.firstOrNull { it.id == publicProfileId }?.let { profile ->
                        PublicParticipantDialog(
                            uid = accountId, targetId = profile.id, authorName = profile.getString("name").orEmpty(),
                            data = data, snapshot = profile, knownTopThree = rows.take(3).any { it.id == profile.id },
                            onClose = { publicProfileId = null }
                        )
                    }
                }
                else -> QuizLanding(
                    onPlay = { section = "play" },
                    onRanking = { section = "leaderboard" },
                    onManageQuestions = if (isAdmin) ({ showQuestionAdmin = true }) else null
                )
            }
        }
    }
    if (accountId != null && isAdmin && showQuestionAdmin) {
        QuizQuestionsAdminDialog(accountId, onClose = { showQuestionAdmin = false })
    }
}

@Composable
private fun QuizPlay(questions: List<QuizQuestion>, data: ParticipantData, uid: String, onDone: () -> Unit) {
    if (questions.isEmpty()) {
        Text("В квизе пока нет вопросов")
        return
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var choice by rememberSaveable { mutableStateOf<Int?>(null) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    val question = questions.getOrNull(index)
    val finished = question == null

    LaunchedEffect(uid, finished, attempt) {
        if (!finished || saved) return@LaunchedEffect
        failed = false
        try {
            data.submitQuiz(uid, score, questions.size)
            saved = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (question == null) {
        QuizResult(score, questions.size, saved, failed, onDone, onRetry = { failed = false; attempt++ })
    } else {
        QuizQuestionLayout(question, index, questions.size, choice, onChoose = { choice = it }) {
            val answer = choice ?: return@QuizQuestionLayout
            if (answer == question.correctIndex) score++
            choice = null
            index++
        }
    }
}

@Composable
private fun SignInPrompt(onAccount: () -> Unit, message: String) {
    Text(message)
    Button(onClick = onAccount) { Text("Открыть кабинет") }
}

@Composable
private fun MarkParticipation(data: ParticipantData, uid: String, event: DocumentSnapshot) {
    val scope = rememberCoroutineScope()
    var chooseRole by remember(event.id) { mutableStateOf(false) }
    var busy by remember(event.id) { mutableStateOf(false) }
    var saved by remember(event.id) { mutableStateOf(false) }
    var failed by remember(event.id) { mutableStateOf(false) }
    RemoteContent(event.id, "Не удалось проверить участие", { data.hasParticipation(uid, event.id) }) { exists ->
        if (exists || saved) {
            ArchiveMarkedParticipation()
        } else {
            Button(
                enabled = !busy, onClick = { chooseRole = true }, modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = com.tuberosus.ayl.ui.theme.Green,
                    contentColor = androidx.compose.ui.graphics.Color.White
                )
            ) { Text("Я участвовал в мероприятии") }
        }
        if (failed) Text("Не удалось сохранить участие")
    }
    if (chooseRole) {
        AlertDialog(
            onDismissRequest = { chooseRole = false },
            title = { Text("Роль на мероприятии") },
            text = {
                Column {
                    eventRoles.forEach { (role, title) ->
                        TextButton(onClick = {
                            chooseRole = false
                            busy = true
                            failed = false
                            scope.launch {
                                try {
                                    data.markParticipation(uid, event, eventTitle(event), role)
                                    saved = true
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    failed = true
                                } finally {
                                    busy = false
                                }
                            }
                        }) { Text(title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseRole = false }) { Text("Отмена") } }
        )
    }
}

private val eventRoles = mapOf(
    "alpha" to "Альфа", "beta" to "Бета", "gamma" to "Гамма",
    "director" to "Исполнительный директор", "eventDirector" to "Директор",
    "adminTeam" to "Административная команда"
)
