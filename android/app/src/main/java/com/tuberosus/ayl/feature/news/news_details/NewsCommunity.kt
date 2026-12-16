package com.tuberosus.ayl.feature.news.news_details

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.tuberosus.ayl.ui.theme.Pink
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import com.tuberosus.ayl.R
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.tuberosus.ayl.domain.model.news.News
import com.tuberosus.ayl.feature.participant.PublicParticipantDialog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.tuberosus.ayl.feature.participant.ParticipantData
import com.tuberosus.ayl.feature.participant.RemoteContent
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewsCommunity(post: News, isAdmin: Boolean) {
    val newsId = post.id
    val data = remember { ParticipantData() }
    val db = remember { FirebaseFirestore.getInstance() }
    val session = remember(data) { data.session }
    val uid by session.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val profileLock = remember(uid) { Mutex() }
    var profileSnapshot by remember(uid) { mutableStateOf<DocumentSnapshot?>(null) }
    var removedComments by remember(newsId, uid) { mutableStateOf(setOf<String>()) }
    var blockedAuthors by remember(newsId, uid) { mutableStateOf(setOf<String>()) }
    var reactionEdits by remember(newsId, uid) { mutableStateOf(mapOf<String, String?>()) }
    var posted by remember(newsId, uid) { mutableStateOf(listOf<CommentEntry>()) }
    var showComments by rememberSaveable(newsId) { mutableStateOf(false) }
    var selectedAuthor by remember(newsId, uid) { mutableStateOf<Pair<String, String>?>(null) }
    val account = uid
    suspend fun profile(accountId: String): DocumentSnapshot = profileLock.withLock {
        profileSnapshot ?: data.profile(accountId).also { profileSnapshot = it }
    }
    var busy by remember(newsId, uid) { mutableStateOf(false) }
    var message by remember(newsId, uid) { mutableStateOf("") }
    var draft by rememberSaveable(newsId, uid) { mutableStateOf("") }
    var confirmation by remember(newsId, uid) { mutableStateOf<(() -> Unit)?>(null) }

    fun submit(success: String = "", operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try {
                operation()
                message = success
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Не удалось выполнить действие. Попробуйте ещё раз."
            } finally {
                busy = false
            }
        }
    }

    val news = db.collection("News").document(newsId)
    val comments = news.collection("comments")
    if (account != null) selectedAuthor?.let { (authorId, name) ->
        PublicParticipantDialog(account, authorId, name, data, onClose = { selectedAuthor = null })
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (message.isNotEmpty()) Text(message)
        val date = post.eventDate
        if (account != null && post.isEvent && date != null && date > System.currentTimeMillis()) {
            val signup = db.collection("participants").document(account).collection("eventSignups").document(newsId)
            RemoteContent("signup/$newsId/$account", "Не удалось загрузить запись", {
                signup.get().await().exists()
            }) { initial ->
                var signedUp by remember(newsId, account) { mutableStateOf(initial) }
                Button(enabled = !busy, onClick = {
                    val wasSignedUp = signedUp
                    submit(if (wasSignedUp) "Запись отменена" else "Вы записались") {
                        if (wasSignedUp) {
                            signup.delete().await()
                        } else {
                            val role = profile(account).getString("role") ?: "unspecified"
                            signup.set(mapOf(
                                "newsId" to newsId, "eventTitle" to post.title,
                                "eventDate" to Timestamp(Date(date)), "role" to role,
                                "signedUpAt" to FieldValue.serverTimestamp()
                            )).await()
                        }
                        signedUp = !wasSignedUp
                    }
                }) { Text(if (signedUp) "Отменить запись" else "Планирую пойти") }
            }
        }

        Row(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showComments = true }
                .padding(vertical = 10.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(R.drawable.ic_chat_bubble), contentDescription = null,
                tint = Pink, modifier = Modifier.size(20.dp))
            Text("Комментарии", style = MaterialTheme.typography.titleMedium, color = Pink,
                fontWeight = FontWeight.SemiBold)
        }
    }

    if (showComments) {
        val close = {
            selectedAuthor = null
            confirmation = null
            showComments = false
        }
        val colors = MaterialTheme.colorScheme
        val dark = colors.background == Color.Black
        val wallpaper = if (dark) R.drawable.comment_wallpaper_dark else R.drawable.comment_wallpaper_light
        val bubbleColor = if (dark) Color(0xFF242429) else Color(0xFFF0EFF3)
        val dateFormat = remember { SimpleDateFormat("d MMM yyyy 'г.,' HH:mm", Locale.forLanguageTag("ru-RU")) }
        ModalBottomSheet(
            onDismissRequest = close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = colors.background,
            dragHandle = null
        ) {
            Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
                Image(
                    painter = painterResource(wallpaper), contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.FillBounds
                )
                Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().imePadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(shape = CircleShape, color = Pink.copy(alpha = if (dark) 0.23f else 0.33f)) {
                            TextButton(onClick = close) {
                                Text("Закрыть", color = Blue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text("Комментарии", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                    }
                    if (message.isNotEmpty()) {
                        Text(message, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteContent("comments/$newsId", "Не удалось загрузить комментарии", {
                            comments.orderBy("createdAt", Query.Direction.DESCENDING)
                                .limit(COMMENTS_PAGE_SIZE).get().await().documents
                        }) { firstPage ->
                            var records by remember(firstPage) { mutableStateOf<List<DocumentSnapshot>>(firstPage) }
                            var hasMore by remember(firstPage) { mutableStateOf(firstPage.size.toLong() == COMMENTS_PAGE_SIZE) }
                            var loadingMore by remember(firstPage) { mutableStateOf(false) }
                            var olderError by remember(firstPage) { mutableStateOf(false) }
                            LaunchedEffect(account) {
                                if (account != null) {
                                    try {
                                        val blocked = profile(account).get("blockedUsers") as? Map<*, *>
                                        blockedAuthors = blocked.orEmpty().keys.filterIsInstance<String>().toSet()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        message = "Не удалось загрузить список заблокированных пользователей"
                                    }
                                }
                            }
                            fun loadEarlier() {
                                if (!hasMore || loadingMore || busy) return
                                val cursor = records.lastOrNull() ?: return
                                loadingMore = true
                                olderError = false
                                scope.launch {
                                    try {
                                        val page = comments.orderBy("createdAt", Query.Direction.DESCENDING)
                                            .startAfter(cursor).limit(COMMENTS_PAGE_SIZE).get().await().documents
                                        records = (records + page).distinctBy { it.id }
                                        hasMore = page.size.toLong() == COMMENTS_PAGE_SIZE &&
                                            page.lastOrNull()?.id != cursor.id
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        olderError = true
                                    } finally {
                                        loadingMore = false
                                    }
                                }
                            }

                            val visible = (posted.asReversed() + records.map(::commentEntry))
                                .distinctBy { it.id }.filterNot { it.id in removedComments || it.author in blockedAuthors }
                            if (visible.isEmpty() && !hasMore) Text("Комментариев пока нет")
                            for (comment in visible) {
                                key(comment.id) {
                                    val author = comment.author
                                    val authorName = comment.authorName
                                    val body = comment.text
                                    val original = comment.reactions
                                    val reactions = if (account != null && reactionEdits.containsKey(comment.id)) {
                                        val edit = reactionEdits[comment.id]
                                        if (edit == null) original - account else original + (account to edit)
                                    } else original
                                    var picking by rememberSaveable(comment.id) { mutableStateOf(false) }
                                    var menuOpen by remember(comment.id) { mutableStateOf(false) }
                                    val pick: (String) -> Unit = { id ->
                                        val actor = account
                                        picking = false
                                        if (actor != null) submit {
                                            val next = if (reactions[actor]?.let(::canonicalReaction) == id) null else id
                                            comments.document(comment.id)
                                                .update(FieldPath.of("reactions", actor), next ?: FieldValue.delete()).await()
                                            reactionEdits = reactionEdits + (comment.id to next)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp), color = bubbleColor, shadowElevation = 2.dp
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = authorName,
                                                    color = Green,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).then(
                                                        if (account != null && author.isNotBlank()) Modifier.clickable {
                                                            selectedAuthor = author to authorName
                                                        } else Modifier
                                                    )
                                                )
                                                comment.createdAt?.let { date ->
                                                    Text(dateFormat.format(date), style = MaterialTheme.typography.labelSmall,
                                                        color = colors.onSurfaceVariant)
                                                }
                                                if (account != null) {
                                                    Box {
                                                        IconButton(
                                                            enabled = !busy, onClick = { menuOpen = true },
                                                            modifier = Modifier.size(36.dp)
                                                        ) {
                                                            Icon(painterResource(R.drawable.ic_comment_more),
                                                                contentDescription = "Действия с комментарием",
                                                                modifier = Modifier.size(18.dp))
                                                        }
                                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                            DropdownMenuItem(text = { Text("Добавить реакцию") }, onClick = {
                                                                menuOpen = false
                                                                picking = true
                                                            })
                                                            if (author == account || isAdmin) {
                                                                DropdownMenuItem(text = { Text("Удалить комментарий") }, onClick = {
                                                                    menuOpen = false
                                                                    confirmation = { submit {
                                                                        comments.document(comment.id).delete().await()
                                                                        removedComments = removedComments + comment.id
                                                                    } }
                                                                })
                                                            }
                                                            if (author.isNotBlank() && author != account) {
                                                                DropdownMenuItem(text = { Text("Пожаловаться") }, onClick = {
                                                                    menuOpen = false
                                                                    confirmation = {
                                                                        submit("Жалоба отправлена") {
                                                                            db.collection("CommentReports").add(mapOf(
                                                                                "newsId" to newsId, "commentId" to comment.id,
                                                                                "commentText" to body, "commentAuthorUid" to author,
                                                                                "reportedByUid" to account, "createdAt" to FieldValue.serverTimestamp()
                                                                            )).await()
                                                                        }
                                                                    }
                                                                })
                                                                DropdownMenuItem(text = { Text("Заблокировать пользователя") }, onClick = {
                                                                    menuOpen = false
                                                                    confirmation = {
                                                                        submit("Пользователь заблокирован") {
                                                                            db.collection("participants").document(account)
                                                                                .update(FieldPath.of("blockedUsers", author), authorName).await()
                                                                            blockedAuthors = blockedAuthors + author
                                                                        }
                                                                    }
                                                                })
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            Text(body, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge,
                                                modifier = if (account != null) Modifier.clickable(enabled = !busy) { picking = true }
                                                else Modifier)
                                            val counts = reactions.values.groupingBy { canonicalReaction(it) }.eachCount()
                                            val selected = account?.let { reactions[it] }?.let(::canonicalReaction)
                                            reactionIcons.filterKeys { it in counts }.entries.chunked(4).forEach { group ->
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    group.forEach { (id, icon) ->
                                                        ReactionBadge(icon, counts[id], selected == id,
                                                            if (account != null && !busy) ({ pick(id) }) else null)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (picking && account != null) {
                                        AlertDialog(
                                            onDismissRequest = { picking = false },
                                            title = { Text("Реакция") },
                                            text = {
                                                Column {
                                                    reactionIcons.entries.filter { it.key != "👍" }.chunked(3).forEach { group ->
                                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                            group.forEach { (id, icon) ->
                                                                TextButton(onClick = { pick(id) }) { ReactionBadge(icon) }
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            confirmButton = { TextButton(onClick = { picking = false }) { Text("Закрыть") } }
                                        )
                                    }
                                }
                            }

                            if (hasMore) {
                                if (loadingMore) {
                                    Text("Загружаем более ранние комментарии…")
                                } else if (olderError) {
                                    Text("Не удалось загрузить более ранние комментарии")
                                    TextButton(enabled = !busy, onClick = ::loadEarlier) { Text("Повторить") }
                                } else if (visible.isEmpty()) {
                                    // Avoid silently reading multiple pages when every comment is hidden.
                                    TextButton(enabled = !busy, onClick = ::loadEarlier) { Text("Показать более ранние комментарии") }
                                } else {
                                    val cursorId = records.lastOrNull()?.id
                                    key(cursorId) {
                                        var atEnd by remember { mutableStateOf(false) }
                                        Box(
                                            modifier = Modifier.fillMaxWidth().height(24.dp).onGloballyPositioned { coords ->
                                                val bounds = coords.boundsInWindow()
                                                atEnd = bounds.width > 0f && bounds.height > 0f
                                            }
                                        ) {}
                                        LaunchedEffect(atEnd, busy) {
                                            if (atEnd && !busy) loadEarlier()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (account != null) {
                        CommentInputBar(
                            draft = draft,
                            onDraftChange = { if (it.length <= 1000) draft = it },
                            enabled = draft.isNotBlank() && !busy
                        ) {
                            val text = draft.trim()
                            submit {
                                val name = profile(account).getString("name")
                                    ?.takeIf { it.isNotBlank() } ?: "Участник"
                                val ref = comments.add(mapOf(
                                    "authorUid" to account, "authorName" to name, "text" to text,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )).await()
                                posted = posted + CommentEntry(ref.id, account, name, text, emptyMap(), Date())
                                if (draft.trim() == text) draft = ""
                            }
                        }
                    } else {
                        Text(
                            "Войдите в личный кабинет, чтобы оставить комментарий",
                            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    confirmation?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text("Подтвердить действие?") },
            confirmButton = {
                TextButton(onClick = { confirmation = null; action() }) { Text("Подтвердить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text("Отмена") }
            }
        )
    }
}

private const val COMMENTS_PAGE_SIZE = 20L

private data class CommentEntry(
    val id: String, val author: String, val authorName: String, val text: String,
    val reactions: Map<String, String>, val createdAt: Date?
)

private fun commentEntry(doc: DocumentSnapshot) = CommentEntry(
    doc.id, doc.getString("authorUid").orEmpty(), doc.getString("authorName").orEmpty(),
    doc.getString("text").orEmpty(),
    (doc.get("reactions") as? Map<*, *>).orEmpty().entries.mapNotNull { (key, value) ->
        if (key is String && value is String) key to value else null
    }.toMap(),
    doc.getDate("createdAt")
)

private data class ReactionIcon(val resource: Int?, val label: String)

@Composable
private fun CommentInputBar(draft: String, onDraftChange: (String) -> Unit, enabled: Boolean, send: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.surface.copy(alpha = 0.7f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = draft, onValueChange = onDraftChange, maxLines = 4,
            placeholder = { Text("Ваш комментарий…") },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier.weight(1f)
        )
        IconButton(
            enabled = enabled, onClick = send,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(if (enabled) Green else colors.onSurfaceVariant.copy(alpha = 0.28f))
        ) {
            Icon(painterResource(R.drawable.ic_comment_send), contentDescription = "Отправить", tint = Color.White)
        }
    }
}

@Composable
private fun ReactionBadge(
    icon: ReactionIcon,
    count: Int? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val chip = if (count == null) Modifier else Modifier.clip(CircleShape)
        .background(Green.copy(alpha = if (selected) 1f else 0.28f))
        .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
        .padding(horizontal = 8.dp, vertical = 4.dp)
    Row(modifier = chip, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val image = icon.resource
        if (image != null) {
            Image(painterResource(image), contentDescription = icon.label, modifier = Modifier.size(18.dp))
        } else {
            Text(icon.label)
        }
        if (count != null) Text(
            count.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val reactionIcons = linkedMapOf(
    "reaction_fire" to ReactionIcon(R.drawable.reaction_fire, "Огонь"),
    "reaction_heart" to ReactionIcon(R.drawable.reaction_heart, "Сердце"),
    "reaction_hug" to ReactionIcon(R.drawable.reaction_hug, "Объятие"),
    "reaction_laugh" to ReactionIcon(R.drawable.reaction_laugh, "Смех"),
    "reaction_sparkle" to ReactionIcon(R.drawable.reaction_sparkle, "Искры"),
    "reaction_cry" to ReactionIcon(R.drawable.reaction_cry, "Слёзы"),
    "👍" to ReactionIcon(null, "👍")
)

private fun canonicalReaction(value: String): String = when (value) {
    "🔥" -> "reaction_fire"
    "❤️", "❤" -> "reaction_heart"
    else -> value
}
