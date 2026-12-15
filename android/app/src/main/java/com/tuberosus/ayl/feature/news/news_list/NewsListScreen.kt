package com.tuberosus.ayl.feature.news.news_list

import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.tuberosus.ayl.R
import com.tuberosus.ayl.domain.model.news.News
import com.tuberosus.ayl.feature.admin.AdminMenuBottomSheet
import com.tuberosus.ayl.ui.components.PlaceholderImage
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import com.tuberosus.ayl.ui.components.layouts.ErrorView
import com.tuberosus.ayl.ui.components.layouts.FullScreenProgressBar
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.theme.Pink
import com.tuberosus.ayl.ui.util.ObserveAsEvents
import com.tuberosus.ayl.ui.util.formatDate
import org.koin.androidx.compose.koinViewModel

@Composable
fun NewsListScreenRoot(
    isLoggedIn: Boolean,
    onNewsClick: (String) -> Unit,
    onNewsEdit: (News?) -> Unit,
    viewModel: NewsListViewModel = koinViewModel()
) {
    LaunchedEffect(viewModel) { viewModel.refreshIfStale() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is NewsListEvent.InfoMessage -> {
                Toast.makeText(
                    context,
                    event.message,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    NewsListScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is NewsListAction.OnNewsClick -> {
                    onNewsClick(action.newsId)
                }

                else -> Unit
            }
            viewModel.onAction(action)
        }
    )

    if (state.isEditMenuOpen && isLoggedIn) {
        AdminMenuBottomSheet(
            onDeleteClick = {
                viewModel.onAction(
                    NewsListAction.OnDeleteClick
                )
            },
            onEditClick = {
                viewModel.onAction(
                    NewsListAction.OnDismissClick
                )
                onNewsEdit(state.selectedNews)
            },
            onDismiss = {
                viewModel.onAction(
                    NewsListAction.OnDismissClick
                )
            }
        )
    }
}

@Composable
private fun NewsListScreen(
    state: NewsListState,
    onAction: (NewsListAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = 24.dp,
                start = 25.dp,
                end = 25.dp,
            )
    ) {
        TitleWithUnderline("Новости")
        Spacer(modifier = Modifier.height(4.dp))

        when {
            state.isLoading ->
                FullScreenProgressBar()

            state.error != null ->
                ErrorView(state.error)

            state.news != null ->
                NewsColumn(
                    news = state.news,
                    onAction = onAction,
                )
        }
    }
}

@Composable
private fun NewsColumn(
    news: List<News>,
    onAction: (NewsListAction) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp)) {
        items(
            items = news,
            key = { it.id }
        ) { item ->
            NewsCard(
                newsItem = item,
                onLongNewsClick = {
                    onAction(
                        NewsListAction.OnNewsLongClick(it)
                    )
                },
                onNewsClick = {
                    onAction(
                        NewsListAction.OnNewsClick(it)
                    )
                }
            )
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun NewsCard(
    newsItem: News,
    onLongNewsClick: (news: News) -> Unit,
    onNewsClick: (id: String) -> Unit
) {
    Surface(
        modifier = Modifier
            .combinedClickable(
                onLongClick = { onLongNewsClick(newsItem) },
                onClick = { onNewsClick(newsItem.id) },
            ),
        shape = RoundedCornerShape(20.dp),
        color = if (MaterialTheme.colorScheme.background == Color.Black) {
            MaterialTheme.colorScheme.surface
        } else Color.White,
        shadowElevation = 7.dp
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
        ) {
            SubcomposeAsyncImage(
                modifier = Modifier
                    .height(200.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(15.dp)),
                model = newsItem.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                loading = {
                    PlaceholderImage()
                },
                error = {
                    PlaceholderImage()
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = newsItem.title,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = newsItem.content,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 20.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = 0.6f
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier
                        .weight(1f),
                    text = formatDate(newsItem.date),
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward_ios),
                    contentDescription = null,
                    tint = Pink
                )
            }
        }
    }
}

@Preview
@Composable
private fun NewsListScreenPreview() {
    AYLTheme(darkTheme = true) {
        NewsListScreen(
            onAction = {},
            state = NewsListState(
                isLoading = false,
                news = listOf(
                    News(
                        id = "1",
                        title = "Запуск нового спутника",
                        content = "Компания успешно вывела на орбиту спутник связи нового поколения. вывела на орбиту спутник связи нового поколения.",
                        imageUrl = "https://example.com/images/satellite.jpg",
                        date = 1704067200000, // 1 января 2024 г.
                        linkUrl = "123"
                    ),
                    News(
                        id = "1",
                        title = "Открытие фестиваля AI",
                        content = "В Москве стартовал международный фестиваль искусственного интеллекта.",
                        imageUrl = "https://example.com/images/ai_fest.jpg",
                        date = 1706745600000, // 1 февраля 2024 г.
                        linkUrl = "123"
                    ),
                    News(
                        id = "1",
                        title = "Новый рекорд скорости",
                        content = "Электромобиль разогнался до 500 км/ч на испытательном треке.",
                        imageUrl = "https://example.com/images/speed_record.jpg",
                        date = 1709251200000, // 1 марта 2024 г.
                        linkUrl = "123"
                    )
                )
            )
        )
    }
}
