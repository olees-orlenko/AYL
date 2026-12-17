package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.AylButton
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private enum class ModerationSection(val title: String, val empty: String) {
    Certificates("Запросы на сертификаты", "Нет заявок на сертификаты"),
    Reports("Жалобы на комментарии", "Жалоб нет"),
    Bans("Заблокированные вами", "Вы пока никого не заблокировали"),
    Quiz("Вопросы квиза", "Вопросов пока нет")
}

@Composable
internal fun ParticipantModeration(uid: String) {
    var section by remember(uid) { mutableStateOf<ModerationSection?>(null) }
    AylButton(ModerationSection.Certificates.title) { section = ModerationSection.Certificates }
    AylButton(ModerationSection.Reports.title) { section = ModerationSection.Reports }
    AylButton(ModerationSection.Bans.title) { section = ModerationSection.Bans }
    section?.let { selected -> ModerationDialog(uid, selected, onClose = { section = null }) }
}

@Composable
internal fun QuizQuestionsAdminDialog(uid: String, onClose: () -> Unit) {
    ModerationDialog(uid, ModerationSection.Quiz, onClose)
}

@Composable
private fun ModerationDialog(uid: String, section: ModerationSection, onClose: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val participantData = remember { ParticipantData() }
    val scope = rememberCoroutineScope()
    var version by remember(section) { mutableIntStateOf(0) }
    var busy by remember(section) { mutableStateOf(false) }
    var actionError by remember(section) { mutableStateOf<String?>(null) }
    var confirm by remember(section) { mutableStateOf<ModerationAction?>(null) }
    var editor by remember(section) { mutableStateOf<QuizEditor?>(null) }

    fun execute(operation: suspend () -> Unit) {
        busy = true
        actionError = null
        scope.launch {
            try {
                operation()
                version++
            } catch (e: CancellationException) {
                throw e
            } catch (e: BannedAuthorCleanupException) {
                actionError = e.message
            } catch (_: Exception) {
                actionError = "Не удалось выполнить действие"
            } finally {
                busy = false
            }
        }
    }

    val renderRow: @Composable (DocumentSnapshot) -> Unit = { doc ->
        when (section) {
            ModerationSection.Certificates -> {
                val colors = MaterialTheme.colorScheme
                val dateFormat = remember { SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")) }
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(doc.getString("participantName").orEmpty(), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(doc.getString("eventTitle").orEmpty(), color = colors.onSurfaceVariant)
                    doc.getDate("eventDate")?.let { date ->
                        Text(dateFormat.format(date), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for ((status, label) in listOf("approved" to "Одобрить", "declined" to "Отклонить")) {
                            val approve = status == "approved"
                            Button(
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (approve) Green else colors.surfaceVariant,
                                    contentColor = if (approve) Color.White else colors.onSurfaceVariant
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                onClick = {
                                    confirm = ModerationAction("$label запрос?") {
                                        db.runTransaction { transaction ->
                                            if (transaction.get(doc.reference).getString("status") == "pending") {
                                                transaction.update(doc.reference, "status", status)
                                            }
                                        }.await()
                                    }
                                }
                            ) { Text(label, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
            ModerationSection.Reports -> {
                val newsId = doc.getString("newsId").orEmpty()
                val commentId = doc.getString("commentId").orEmpty()
                val author = doc.getString("commentAuthorUid").orEmpty()
                val comment = if (newsId.isNotBlank() && '/' !in newsId && commentId.isNotBlank() && '/' !in commentId) {
                    db.collection("News").document(newsId).collection("comments").document(commentId)
                } else null
                val reportedText = doc.getString("commentText").orEmpty()
                val delete = comment?.let { ref ->
                    ModerationAction("Удалить комментарий?") {
                        db.runTransaction { transaction ->
                            val original = transaction.get(ref)
                            check(original.getString("authorUid") == author && original.getString("text") == reportedText)
                            transaction.delete(ref)
                            transaction.delete(doc.reference)
                        }.await()
                    }
                }
                val ban = if (comment != null && author.isNotBlank() && author != uid) {
                    ModerationAction("Заблокировать автора и удалить все его комментарии?") {
                        val original = comment.get(Source.SERVER).await()
                        check(original.getString("authorUid") == author && original.getString("text") == reportedText)
                        participantData.banAuthorAndDeleteComments(author)
                    }
                } else null
                CommentReportRow(
                    text = reportedText,
                    date = doc.getDate("createdAt"),
                    enabled = !busy,
                    onDelete = delete?.let { action -> { confirm = action } },
                    onBan = ban?.let { action -> { confirm = action } },
                    onKeep = {
                        confirm = ModerationAction("Оставить комментарий и закрыть жалобу?") {
                            doc.reference.delete().await()
                        }
                    }
                )
            }
            ModerationSection.Bans -> Unit
            ModerationSection.Quiz -> QuizQuestionRow(
                doc = doc,
                enabled = !busy,
                onEdit = { editor = QuizEditor(doc) },
                onDelete = {
                    confirm = ModerationAction("Удалить вопрос?") { doc.reference.delete().await() }
                }
            )
        }
    }
    val isQuiz = section == ModerationSection.Quiz
    val groupRows = isQuiz || section == ModerationSection.Certificates
    val isReports = section == ModerationSection.Reports
    val dismiss = { if (!busy) onClose() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QuizPanel(
            fullHeight = false,
            wallpaper = false,
            heading = section.title,
            onClose = dismiss,
            background = if (groupRows || isReports) MaterialTheme.colorScheme.surfaceContainer
            else MaterialTheme.colorScheme.background,
            trailingAction = if (isQuiz) ({
                IconButton(enabled = !busy, onClick = { editor = QuizEditor() }) {
                    Icon(painterResource(R.drawable.ic_add_circle), "Добавить вопрос", tint = Blue)
                }
            }) else null
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                RemoteContent("$uid/$section/$version", "Не удалось загрузить список", {
                    val documents = when (section) {
                        ModerationSection.Certificates -> db.collection("CertificateRequests").whereEqualTo("status", "pending")
                        ModerationSection.Reports -> db.collection("CommentReports")
                        ModerationSection.Bans -> db.collection("participants").whereEqualTo("isBanned", true).whereEqualTo("bannedBy", uid)
                        ModerationSection.Quiz -> db.collection("QuizQuestions").orderBy("createdAt")
                    }.get().await().documents
                    val commentBlocks = if (section == ModerationSection.Bans) {
                        val profile = participantData.profile(uid)
                        (profile.get("blockedUsers") as? Map<*, *>).orEmpty().mapNotNull { (id, name) ->
                            if (id is String && name is String) AdminBlock(id, name, accountBan = false) else null
                        }
                    } else emptyList()
                    documents to commentBlocks
                }) { (docs, commentBlocks) ->
                    if (section == ModerationSection.Bans) {
                        val rows = docs.map { AdminBlock(it.id, it.getString("name").orEmpty(), accountBan = true) } + commentBlocks
                        ModerationList(rows, section.empty, false, { "${it.accountBan}/${it.uid}" }) { block ->
                            Text(block.name.ifBlank { "Пользователь" })
                            Text(if (block.accountBan) "Аккаунт заблокирован" else "Автор скрыт из комментариев",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                            TextButton(enabled = !busy, onClick = {
                                confirm = if (block.accountBan) {
                                    ModerationAction("Разблокировать аккаунт?") {
                                        FirebaseFunctions.getInstance().getHttpsCallable("unbanParticipant")
                                            .call(mapOf("uid" to block.uid)).await()
                                    }
                                } else {
                                    ModerationAction("Снова показывать комментарии автора?") {
                                        participantData.unblock(uid, block.uid)
                                    }
                                }
                            }) { Text("Разблокировать") }
                            if (block.accountBan) {
                                TextButton(enabled = !busy, onClick = {
                                    confirm = ModerationAction("Удалить все комментарии этого автора?") {
                                        participantData.deleteBannedAuthorComments(block.uid)
                                    }
                                }) {
                                    Text("Удалить все комментарии", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    } else {
                        val rows = if (isReports) docs.sortedByDescending { it.getDate("createdAt")?.time } else docs
                        ModerationList(rows, section.empty, groupRows, { it.id }, renderRow)
                    }
                }
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(action.title) },
            confirmButton = {
                TextButton(onClick = { confirm = null; execute(action.operation) }) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Отмена") } }
        )
    }
    editor?.let { question ->
        QuizEditorDialog(question, close = { editor = null }) { text, options, correctIndex ->
            editor = null
            execute {
                val fields = mapOf("text" to text, "options" to options, "correctIndex" to correctIndex)
                val ref = question.doc?.reference
                if (ref == null) {
                    db.collection("QuizQuestions").add(fields + ("createdAt" to FieldValue.serverTimestamp())).await()
                } else {
                    ref.update(fields).await()
                }
            }
        }
    }
}

@Composable
private fun <T> ModerationList(
    docs: List<T>,
    emptyMessage: String,
    groupRows: Boolean,
    key: (T) -> String,
    row: @Composable (T) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    if (docs.isEmpty() && !groupRows) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyMessage, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.background
    ) {
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp)) {
            if (docs.isEmpty()) {
                item {
                    Text(emptyMessage, modifier = Modifier.padding(vertical = 16.dp), color = colors.onSurfaceVariant)
                }
            }
            itemsIndexed(docs, key = { _, doc -> key(doc) }) { index, doc ->
                Column(Modifier.padding(vertical = 12.dp)) { row(doc) }
                if (index < docs.lastIndex) HorizontalDivider()
            }
        }
    }
}

@Composable
private fun CommentReportRow(
    text: String, date: Date?, enabled: Boolean,
    onDelete: (() -> Unit)?, onBan: (() -> Unit)?, onKeep: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru-RU")) }
    Text(text, style = MaterialTheme.typography.bodyLarge)
    date?.let {
        Text(dateFormat.format(it), modifier = Modifier.padding(top = 5.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }

    val actions = buildList {
        onDelete?.let { add(Triple("Удалить комментарий", colors.error, it)) }
        onBan?.let { add(Triple("Удалить и заблокировать автора", colors.error, it)) }
        add(Triple("Оставить, закрыть жалобу", Blue, onKeep))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        val actionColumnWidth = 88.dp * LocalDensity.current.fontScale
        if (maxWidth >= actionColumnWidth * actions.size) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                actions.forEach { (label, color, action) ->
                    ReportAction(label, color, enabled, action, Modifier.weight(1f))
                }
            }
        } else {
            Column {
                actions.forEach { (label, color, action) ->
                    ReportAction(label, color, enabled, action, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ReportAction(
    label: String, color: Color, enabled: Boolean,
    action: () -> Unit, modifier: Modifier
) {
    TextButton(onClick = action, enabled = enabled, modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)) {
        Text(label, color = if (enabled) color else color.copy(alpha = 0.38f),
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun QuizQuestionRow(doc: DocumentSnapshot, enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val choices = doc.get("options") as? List<*>
    val correct = doc.getLong("correctIndex")?.toInt()?.let { choices?.getOrNull(it) as? String }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.weight(1f).clickable(enabled = enabled, role = Role.Button, onClick = onEdit),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(doc.getString("text").orEmpty(), fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyLarge)
            if (!correct.isNullOrBlank()) {
                Text("Правильный: $correct", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        IconButton(enabled = enabled, onClick = onDelete) {
            Icon(painterResource(R.drawable.ic_delete), "Удалить вопрос", tint = MaterialTheme.colorScheme.error)
        }
    }
}

private data class AdminBlock(val uid: String, val name: String, val accountBan: Boolean)

private data class ModerationAction(val title: String, val operation: suspend () -> Unit)
private data class QuizEditor(val doc: DocumentSnapshot? = null)

@Composable
private fun QuizEditorDialog(
    question: QuizEditor, close: () -> Unit,
    save: (String, List<String>, Int) -> Unit
) {
    var text by remember(question) { mutableStateOf(question.doc?.getString("text").orEmpty()) }
    var choices by remember(question) {
        mutableStateOf((question.doc?.get("options") as? List<*>)?.filterIsInstance<String>()?.joinToString("\n").orEmpty())
    }
    var correct by remember(question) { mutableStateOf(((question.doc?.getLong("correctIndex") ?: 0) + 1).toString()) }
    val options = choices.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val index = correct.toIntOrNull()?.minus(1)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Вопрос квиза") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, label = { Text("Вопрос") })
                OutlinedTextField(choices, { choices = it }, label = { Text("Варианты, каждый с новой строки") })
                OutlinedTextField(correct, { correct = it }, label = { Text("Номер правильного ответа") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank() && options.size >= 2 && index != null && index in options.indices,
                onClick = { if (index != null) save(text.trim(), options, index) }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } }
    )
}
