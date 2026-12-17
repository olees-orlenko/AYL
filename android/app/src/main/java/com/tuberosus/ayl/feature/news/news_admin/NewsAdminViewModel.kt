package com.tuberosus.ayl.feature.news.news_admin

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tuberosus.ayl.data.remote.storage.uploadResizedJpeg
import com.tuberosus.ayl.domain.model.events.EventType
import com.tuberosus.ayl.domain.model.news.News
import com.tuberosus.ayl.domain.usecase.SaveNewsUseCase
import com.tuberosus.ayl.domain.util.onFailure
import com.tuberosus.ayl.domain.util.onSuccess
import com.tuberosus.ayl.feature.news.news_admin.model.NewsDraft
import com.tuberosus.ayl.feature.news.news_admin.model.NewsPhotoSelection
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NewsAdminViewModel(
    private val saveNewsUseCase: SaveNewsUseCase,
    application: Application,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(NewsAdminState())
    val state = _state.asStateFlow()

    private val eventChannel = Channel<NewsAdminEvent>()
    val events = eventChannel.receiveAsFlow()

    fun onAction(action: NewsAdminAction) {
        if (_state.value.isSaving) return
        when (action) {
            is NewsAdminAction.OnNewsTextChange -> onNewsTextChange(action.value)
            is NewsAdminAction.OnPhotoSelected -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(
                    selectedPhoto = NewsPhotoSelection(action.uri, UUID.randomUUID().toString())
                ))
            }
            is NewsAdminAction.OnPhotoUrlChange -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(photoUrl = action.value))
            }
            NewsAdminAction.OnRemovePhoto -> _state.update {
                val draft = it.newsDraft
                it.copy(newsDraft = if (draft.selectedPhoto != null) {
                    draft.copy(selectedPhoto = null)
                } else {
                    draft.copy(photoUrl = "")
                })
            }
            is NewsAdminAction.OnSourceUrlChange -> onSourceUrlChange(action.value)
            is NewsAdminAction.OnTitleChange -> onTitleChange(action.value)
            is NewsAdminAction.OnEventToggle -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(isEvent = action.value))
            }
            is NewsAdminAction.OnEventDateChange -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(eventDate = action.value))
            }
            is NewsAdminAction.OnEventEndDateChange -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(eventEndDate = action.value))
            }
            is NewsAdminAction.OnEventCityChange -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(eventCity = action.value))
            }
            is NewsAdminAction.OnEventTypeChange -> _state.update {
                it.copy(newsDraft = it.newsDraft.copy(eventType = action.value))
            }
            NewsAdminAction.OnSave -> saveNews()
            NewsAdminAction.OnDismiss -> clearState()
            is NewsAdminAction.SetNewsForUpdate -> setNewsForUpdate(action.newsForUpdate)
        }
    }

    private fun saveNews() {
        val state = _state.value
        if (!state.canSave) return

        val draft = state.newsDraft.copy(
            id = state.newsDraft.id.ifBlank { UUID.randomUUID().toString() },
            publishedAt = state.newsDraft.publishedAt ?: System.currentTimeMillis(),
        )
        _state.value = state.copy(newsDraft = draft, isSaving = true)

        viewModelScope.launch {
            val selectedPhoto = draft.selectedPhoto
            val imageUrl = try {
                if (selectedPhoto == null) {
                    draft.photoUrl.trim()
                } else {
                    selectedPhoto.uploadedUrl ?: uploadResizedJpeg(
                        getApplication<Application>(),
                        selectedPhoto.uri,
                        "news_photos/${selectedPhoto.storageId}.jpg"
                    ).also { url ->
                        _state.update {
                            it.copy(newsDraft = it.newsDraft.copy(selectedPhoto = selectedPhoto.copy(uploadedUrl = url)))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NewsAdmin", "Unable to upload the news photo", e)
                _state.update { it.copy(isSaving = false) }
                eventChannel.send(NewsAdminEvent.SaveErrorMessage("Не удалось загрузить фото. Попробуйте ещё раз."))
                return@launch
            }

            val news = News(
                id = draft.id,
                title = draft.title,
                content = draft.newsText,
                imageUrl = imageUrl,
                linkUrl = draft.sourceUrl,
                date = requireNotNull(draft.publishedAt),
                isEvent = draft.isEvent,
                eventDate = draft.eventDate.takeIf { draft.isEvent },
                eventEndDate = draft.eventEndDate.takeIf { draft.isEvent },
                eventCity = draft.eventCity.trim().takeIf { draft.isEvent && it.isNotEmpty() },
                eventType = draft.eventType.firestoreValue.takeIf { draft.isEvent },
            )

            saveNewsUseCase(news)
                .onSuccess {
                    _state.value = NewsAdminState()
                    eventChannel.send(NewsAdminEvent.SuccessSave)
                }
                .onFailure {
                    _state.update { it.copy(isSaving = false) }
                    eventChannel.send(NewsAdminEvent.SaveErrorMessage("Ошибка при сохранении. Попробуйте позже."))
                }
        }
    }

    private fun onTitleChange(value: String) {
        _state.update { currentState ->
            currentState.copy(
                newsDraft = currentState.newsDraft.copy(
                    title = value
                )
            )
        }
    }

    private fun onSourceUrlChange(value: String) {
        _state.update { currentState ->
            currentState.copy(
                newsDraft = currentState.newsDraft.copy(
                    sourceUrl = value
                )
            )
        }
    }

    private fun onNewsTextChange(value: String) {
        _state.update { currentState ->
            currentState.copy(
                newsDraft = currentState.newsDraft.copy(
                    newsText = value
                ),
            )
        }
    }

    private fun clearState() {
        _state.update { NewsAdminState() }
    }

    private fun setNewsForUpdate(news: News?) {
        _state.update { currentState ->
            currentState.copy(
                newsDraft = NewsDraft(
                    id = news?.id ?: "",
                    title = news?.title ?: "",
                    photoUrl = news?.imageUrl ?: "",
                    sourceUrl = news?.linkUrl ?: "",
                    newsText = news?.content ?: "",
                    publishedAt = news?.date,
                    isEvent = news?.isEvent ?: false,
                    eventDate = news?.eventDate,
                    eventEndDate = news?.eventEndDate,
                    eventCity = news?.eventCity.orEmpty(),
                    eventType = EventType.fromFirestore(news?.eventType) ?: EventType.CONFERENCE,
                )
            )
        }
    }
}
