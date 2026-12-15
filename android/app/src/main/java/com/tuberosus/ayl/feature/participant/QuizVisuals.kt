package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.tuberosus.ayl.ui.theme.Pink

@Composable
internal fun QuizPanel(
    fullHeight: Boolean, wallpaper: Boolean, heading: String?,
    onClose: () -> Unit,
    background: Color = MaterialTheme.colorScheme.background,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(if (fullHeight) 1f else 0.94f),
            shape = if (fullHeight) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = background
        ) {
            Box(Modifier.fillMaxSize()) {
                if (wallpaper) {
                    val resource = if (colors.background == Color.Black) {
                        R.drawable.comment_wallpaper_dark
                    } else R.drawable.comment_wallpaper_light
                    Image(painterResource(resource), contentDescription = null,
                        modifier = Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                }
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuizCloseButton(onClose, tinted = wallpaper)
                        heading?.let {
                            Text(it, modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        trailingAction?.invoke()
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), content = content)
                }
            }
        }
    }
}

@Composable
internal fun QuizCloseButton(onClose: () -> Unit, tinted: Boolean = false) {
    Surface(shape = CircleShape,
        color = if (tinted) Pink.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (tinted) 0.dp else 2.dp) {
        TextButton(onClick = onClose) { Text("Закрыть", color = Blue, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
internal fun QuizLanding(
    guest: (@Composable () -> Unit)? = null,
    onPlay: () -> Unit = {},
    onRanking: () -> Unit = {},
    onManageQuestions: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(aylProfileGradient()), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.logo_tight_optimized), contentDescription = "АЮЛ",
                modifier = Modifier.size(132.dp), alpha = 0.8f)
        }
        Column(Modifier.fillMaxWidth().padding(25.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TitleWithUnderline("Квиз")
            if (guest != null) {
                guest()
            } else {
                QuizMenuCard("Пройти квиз", "Проверь себя и попади в рейтинг", R.drawable.badge_quiz, Green, onPlay)
                QuizMenuCard("Рейтинг участников", "Лучшие результаты всех участников", R.drawable.ic_quiz_rank, Pink, onRanking)
                if (onManageQuestions != null) {
                    QuizMenuCard(
                        "Управление вопросами",
                        "Добавить, изменить или удалить вопрос",
                        R.drawable.ic_quiz_manage, Blue, onManageQuestions
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizMenuCard(title: String, subtitle: String, icon: Int, tint: Color, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = open, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = quizCardColor(), shadowElevation = 3.dp
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            QuizCircleIcon(icon, tint, 52)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_arrow_forward_ios), contentDescription = null,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

private data class QuizRank(val place: Int, val row: DocumentSnapshot)

@Composable
internal fun QuizLeaderboard(rows: List<DocumentSnapshot>, onOpen: (DocumentSnapshot) -> Unit) {
    if (rows.isEmpty()) {
        Text("В рейтинге пока нет участников", modifier = Modifier.padding(20.dp))
        return
    }
    val ranking = remember(rows) {
        var last: Long? = null
        var place = 0
        rows.map { row ->
            val score = row.getLong("quizBestScore") ?: 0
            if (last != score) {
                place++
                last = score
            }
            QuizRank(place, row)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(ranking, key = { it.row.id }) { rank -> QuizRankCard(rank) { onOpen(rank.row) } }
    }
}

@Composable
private fun QuizRankCard(rank: QuizRank, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val medal = when (rank.place) {
        1 -> Color(0xFFD3A536)
        2 -> Color(0xFF9EA4AB)
        3 -> Color(0xFFAF7846)
        else -> null
    }
    Surface(
        onClick = open, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp),
        color = medal?.copy(alpha = 0.13f) ?: quizCardColor(),
        border = medal?.let { androidx.compose.foundation.BorderStroke(1.5.dp, it) }
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (medal != null) QuizCircleIcon(R.drawable.badge_top, medal, 32)
            else Box(Modifier.size(32.dp).background(colors.onSurfaceVariant.copy(alpha = 0.13f), CircleShape),
                contentAlignment = Alignment.Center) { Text(rank.place.toString(), fontWeight = FontWeight.SemiBold) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(rank.row.getString("name").orEmpty(), fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium)
                Text(quizRole(rank.row.getString("role")), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("${rank.row.getLong("quizBestScore") ?: 0}/${rank.row.getLong("quizBestTotal") ?: 0}",
                color = Green, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun QuizQuestionLayout(
    question: QuizQuestion, index: Int, total: Int, selected: Int?, onChoose: (Int) -> Unit, onNext: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 25.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(17.dp)) {
            val progress = (index.toFloat() / total).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f))) {
                Box(Modifier.fillMaxWidth(progress).height(8.dp).background(Green, CircleShape)) {}
            }
            Text("Вопрос ${index + 1} из $total", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(question.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            question.options.forEachIndexed { option, text ->
                val active = selected == option
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .selectable(active, role = Role.RadioButton, onClick = { onChoose(option) }),
                    shape = RoundedCornerShape(16.dp),
                    color = if (active) Green.copy(alpha = 0.14f) else quizCardColor(),
                    shadowElevation = if (active) 0.dp else 2.dp
                ) {
                    Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (active) QuizCircleIcon(R.drawable.ic_quiz_tick, Green, 34)
                        else Box(Modifier.size(34.dp).background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.13f), CircleShape
                        ), contentAlignment = Alignment.Center) {
                            Text("АБВГДЕ".getOrNull(option)?.toString() ?: (option + 1).toString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        }
                        Text(text, color = if (active) Green else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        QuizAction(if (index == total - 1) "Завершить" else "Дальше", selected != null, onNext)
    }
}

@Composable
internal fun QuizResult(score: Int, total: Int, saved: Boolean, failed: Boolean, onDone: () -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 25.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(Modifier.size(120.dp).background(aylProfileGradient(), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_quiz_result), contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(55.dp))
                }
                Text("$score из $total", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(
                    when { saved -> "Результат сохранён"; failed -> "Не удалось сохранить результат"; else -> "Сохраняем результат…" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                )
            }
        }
        QuizAction(if (failed) "Повторить" else "Готово", saved || failed, if (failed) onRetry else onDone)
    }
}

@Composable
private fun QuizAction(label: String, enabled: Boolean, action: () -> Unit) {
    Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)) {
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuizCircleIcon(icon: Int, tint: Color, size: Int) {
    Box(Modifier.size(size.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = Color.White,
            modifier = Modifier.size((size * 0.58f).dp))
    }
}

@Composable
private fun quizCardColor(): Color =
    if (MaterialTheme.colorScheme.background == Color.Black) Color(0xFF242429) else Color(0xFFF0EFF4)

internal fun quizRole(role: String?): String = when (role) {
    "alpha" -> "α — Альфа (делегат)"
    "beta" -> "β — Бета (ведущий)"
    "gamma" -> "γ — Гамма (программный координатор)"
    "director" -> "ИД — Исполнительный директор"
    else -> registrationRoles[role.orEmpty()] ?: "Гость"
}
