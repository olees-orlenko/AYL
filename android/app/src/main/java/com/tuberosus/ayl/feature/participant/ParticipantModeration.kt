package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.AylButton
import com.tuberosus.ayl.ui.theme.Blue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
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
    val scope = rememberCoroutineScope()
    var version by remember(section) { mutableIntStateOf(0) }
    var busy by remember(section) { mutableStateOf(false) }
    var failed by remember(section) { mutableStateOf(false) }
    var confirm by remember(section) { mutableStateOf<ModerationAction?>(null) }
    var editor by remember(section) { mutableStateOf<QuizEditor?>(null) }

    fun execute(operation: suspend () -> Unit) {
        busy = true
        failed = false
        scope.launch {
            try {
                operation()
                version++
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    val renderRow: @Composable (DocumentSnapshot) -> Unit = { doc ->
        when (section) {
            ModerationSection.Certificates -> {
                Text(doc.getString("participantName").orEmpty())
                Text(doc.getString("eventTitle").orEmpty())
                for ((status, label) in listOf("approved" to "Одобрить", "declined" to "Отклонить")) {
                    TextButton(enabled = !busy, onClick = {
                        confirm = ModerationAction("$label запрос?") {
                            db.runTransaction { transaction ->
                                if (transaction.get(doc.reference).getString("status") == "pending") {
                                    transaction.update(doc.reference, "status", status)
                                }
                            }.await()
                        }
                    }) { Text(label) }
                }
            }
            ModerationSection.Reports -> {
                Text(doc.getString("commentText").orEmpty())
                TextButton(enabled = !busy, onClick = {
                    confirm = ModerationAction("Отклонить жалобу?") { doc.reference.delete().await() }
                }) { Text("Отклонить жалобу") }
                val newsId = doc.getString("newsId").orEmpty()
                val commentId = doc.getString("commentId").orEmpty()
                val author = doc.getString("commentAuthorUid").orEmpty()
                if (newsId.isNotBlank() && '/' !in newsId && commentId.isNotBlank() && '/' !in commentId) {
                    val comment = db.collection("News").document(newsId).collection("comments").document(commentId)
                    TextButton(enabled = !busy, onClick = {
                        confirm = ModerationAction("Удалить комментарий?") {
                            db.batch().delete(comment).delete(doc.reference).commit().await()
                        }
                    }) { Text("Удалить комментарий") }
                    if (author.isNotBlank() && author != uid) {
                        TextButton(enabled = !busy, onClick = {
                            confirm = ModerationAction("Удалить комментарий и заблокировать автора?") {
                                // Use the author's UID from the actual comment, not the client-supplied report.
                                check(comment.get().await().getString("authorUid") == author)
                                FirebaseFunctions.getInstance().getHttpsCallable("banParticipant")
                                    .call(mapOf("uid" to author)).await()
                                db.batch().delete(comment).delete(doc.reference).commit().await()
                            }
                        }) { Text("Удалить и заблокировать автора") }
                    }
                }
            }
            ModerationSection.Bans -> {
                Text(doc.getString("name").orEmpty())
                TextButton(enabled = !busy, onClick = {
                    confirm = ModerationAction("Разблокировать аккаунт?") {
                        FirebaseFunctions.getInstance().getHttpsCallable("unbanParticipant")
                            .call(mapOf("uid" to doc.id)).await()
                    }
                }) { Text("Разблокировать") }
            }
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
    val dismiss = { if (!busy) onClose() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QuizPanel(
            fullHeight = false,
            wallpaper = false,
            heading = section.title,
            onClose = dismiss,
            background = if (groupRows) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.background,
            trailingAction = if (isQuiz) ({
                IconButton(enabled = !busy, onClick = { editor = QuizEditor() }) {
                    Icon(painterResource(R.drawable.ic_add_circle), "Добавить вопрос", tint = Blue)
                }
            }) else null
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (failed) Text("Не удалось выполнить действие", color = MaterialTheme.colorScheme.error)
                RemoteContent("$uid/$section/$version", "Не удалось загрузить список", {
                    when (section) {
                        ModerationSection.Certificates -> db.collection("CertificateRequests").whereEqualTo("status", "pending")
                        ModerationSection.Reports -> db.collection("CommentReports")
                        ModerationSection.Bans -> db.collection("participants").whereEqualTo("isBanned", true).whereEqualTo("bannedBy", uid)
                        ModerationSection.Quiz -> db.collection("QuizQuestions").orderBy("createdAt")
                    }.get().await().documents
                }) { docs ->
                    ModerationList(docs, section.empty, groupRows, renderRow)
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
private fun ModerationList(
    docs: List<DocumentSnapshot>,
    emptyMessage: String,
    groupRows: Boolean,
    row: @Composable (DocumentSnapshot) -> Unit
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
            itemsIndexed(docs, key = { _, doc -> doc.id }) { index, doc ->
                Column(Modifier.padding(vertical = 12.dp)) { row(doc) }
                if (index < docs.lastIndex) HorizontalDivider()
            }
        }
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
