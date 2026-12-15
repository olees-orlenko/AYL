package com.tuberosus.ayl.feature.home.about

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tuberosus.ayl.ui.components.AylButton
import com.tuberosus.ayl.ui.components.AylClickableRow
import com.tuberosus.ayl.ui.components.BulletList
import com.tuberosus.ayl.ui.components.layouts.LogoLayout
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.util.withNoBreakShortWords

@Composable
fun AboutScreenRoot(
    onAdvantagesClick: () -> Unit,
    onDocumentsClick: () -> Unit,
    onPastEventsClick: () -> Unit,
) {
    AboutScreen(
        onAdvantagesClick = onAdvantagesClick,
        onDocumentsClick = onDocumentsClick,
        onPastEventsClick = onPastEventsClick,
    )
}

@Composable
private fun AboutScreen(
    onAdvantagesClick: () -> Unit,
    onDocumentsClick: () -> Unit,
    onPastEventsClick: () -> Unit,
) {
    LogoLayout(
        title = "О нас",
    ) {
        AboutContent()
        AylClickableRow(
            title = "Почему выбирают нас?",
            onClick = onAdvantagesClick
        )
        Spacer(modifier = Modifier.height(10.dp))
        AylClickableRow(title = "Прошедшие мероприятия", onClick = onPastEventsClick)
        DocumentsButtonWithDescription(
            onClick = onDocumentsClick
        )
    }
}

@Composable
private fun AboutContent() {
    Text(
        text = "Мы молодёжная некоммерческая организация",
        style = MaterialTheme.typography.titleMedium.copy(
            lineBreak = LineBreak.Heading,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = "Проводим лидерские тренинги для молодёжи более 30 лет. " +
                "Обучение проходит по авторским программам АЮЛ®",
        style = MaterialTheme.typography.bodyMedium.copy(
            lineBreak = LineBreak.Paragraph,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 17.sp,
        lineHeight = 23.sp
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = "Проводим тренинги в разных форматах:",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    )

    Spacer(modifier = Modifier.height(10.dp))

    BulletList(
        items = listOf(
            "Конференции — пятидневные тренинги",
            "Однодневные тренинги"
        )
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = "Обучение проходит в формате:",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp
    )

    Spacer(modifier = Modifier.height(10.dp))

    BulletList(
        items = listOf(
            "малых групп по 6–12 человек, у каждой из которых есть свой ведущий (человек, который дает материал и проводит малые группы у участников на протяжении всего события со своей группой)",
            "общих сессий — общие лекции-тренинги для всех участников мероприятия"
        )
    )
}

@Composable
fun DocumentsButtonWithDescription(
    onClick: () -> Unit,
) {
    Text(
        text = buildAnnotatedString {
            append(
                "Ознакомиться с краткой информацией об организации и учредительными документами вы можете по "
                    .withNoBreakShortWords()
            )
            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                append("кнопке ниже")
            }
        },
        style = MaterialTheme.typography.bodyMedium.copy(
            lineBreak = LineBreak.Paragraph,
        ),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6F),
        lineHeight = 18.sp
    )
    Spacer(modifier = Modifier.height(10.dp))
    AylButton(
        onClick = onClick,
        title = "Документы"
    )
}

@Preview(showBackground = true)
@Composable
private fun AboutScreenPreview() {
    AYLTheme {
        AboutScreen(
            onAdvantagesClick = {},
            onDocumentsClick = {},
            onPastEventsClick = {}
        )
    }
}
