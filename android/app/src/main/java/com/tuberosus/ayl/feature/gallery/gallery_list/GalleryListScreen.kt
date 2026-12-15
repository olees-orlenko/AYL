package com.tuberosus.ayl.feature.gallery.gallery_list

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.tuberosus.ayl.domain.model.gallery.GalleryPhoto
import com.tuberosus.ayl.feature.admin.AdminMenuBottomSheet
import com.tuberosus.ayl.ui.components.PlaceholderImage
import com.tuberosus.ayl.ui.components.TitleWithUnderline
import com.tuberosus.ayl.ui.components.layouts.ErrorView
import com.tuberosus.ayl.ui.components.layouts.FullScreenImageGallery
import com.tuberosus.ayl.ui.components.layouts.FullScreenProgressBar
import com.tuberosus.ayl.ui.theme.AYLTheme
import com.tuberosus.ayl.ui.util.ObserveAsEvents
import org.koin.androidx.compose.koinViewModel

@Composable
fun GalleryListScreenRoot(
    isLoggedIn: Boolean,
    viewModel: GalleryListViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is GalleryListEvent.InfoMessage -> {
                Toast.makeText(
                    context,
                    event.message,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    GalleryListScreen(
        state = state,
        onAction = viewModel::onAction
    )

    if (state.isFullScreenPhotoOpen) {
        state.photos?.let { photos ->
            FullScreenImageGallery(
                images = photos,
                startIndex = state.startIndex,
                onDismiss = {
                    viewModel.onAction(
                        GalleryListAction.OnFullScreenGalleryCloseClick
                    )
                }
            )
        }
    }

    if (state.isEditMenuOpen && isLoggedIn) {
        AdminMenuBottomSheet(
            onDeleteClick = {
                viewModel.onAction(
                    GalleryListAction.OnDeleteClick
                )
            },
            onDismiss = {
                viewModel.onAction(
                    GalleryListAction.OnDismissClick
                )
            }
        )
    }
}

@Composable
private fun GalleryListScreen(
    state: GalleryListState,
    onAction: (GalleryListAction) -> Unit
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
        TitleWithUnderline("Галерея")
        Spacer(modifier = Modifier.height(4.dp))
        when {
            state.isLoading ->
                FullScreenProgressBar()

            state.error != null ->
                ErrorView(
                    error = state.error,
                )

            state.groupedPhotos != null ->
                ImageGrid(
                    groupedPhotos = state.groupedPhotos,
                    onClick = {
                        onAction(
                            GalleryListAction.OnPhotoClick(it)
                        )
                    },
                    onLongClick = {
                        onAction(
                            GalleryListAction.OnPhotoLongClick(it)
                        )
                    }
                )
        }
    }
}

@Composable
private fun ImageGrid(
    groupedPhotos: Map<String, List<GalleryPhoto>>,
    onClick: (String) -> Unit,
    onLongClick: (GalleryPhoto) -> Unit,
) {
    LazyVerticalGrid(
        modifier = Modifier
            .fillMaxSize(),
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp),
    ) {
        groupedPhotos.forEach { (title, photos) ->
            item(
                span = { GridItemSpan(maxLineSpan) }
            ) {
                SectionTitle(title)
            }
            items(photos) { photo ->
                GridPhoto(
                    imageUrl = photo.imageName,
                    onClick = { onClick(photo.id) },
                    onLongClick = { onLongClick(photo) }
                )
            }
        }
        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        modifier = Modifier
            .padding(bottom = 8.dp),
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontSize = 20.sp,
    )
}

@Composable
fun GridPhoto(
    imageUrl: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(180.dp)
            .clip(RoundedCornerShape(15.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
    ) {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { GalleryPhotoPlaceholder() },
            error = { GalleryPhotoPlaceholder() }
        )
    }
}

@Composable
private fun GalleryPhotoPlaceholder() {
    val background = if (MaterialTheme.colorScheme.background == Color.Black) {
        Color(0xFF34343B)
    } else {
        Color(0xFFE5E5EA)
    }
    Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) {
        PlaceholderImage(Modifier.size(112.dp))
    }
}

@Preview(showBackground = true)
@Composable
private fun GalleryListScreenPreview() {
    AYLTheme {
        GalleryListScreen(
            state = GalleryListState(
                isLoading = false
            ),
            onAction = {},
        )
    }
}
