package com.tuberosus.ayl.feature.news.news_admin

import android.net.Uri
import com.tuberosus.ayl.domain.model.events.EventType
import com.tuberosus.ayl.domain.model.news.News

sealed interface NewsAdminAction {
    data class OnTitleChange(val value: String) : NewsAdminAction
    data class OnPhotoSelected(val uri: Uri) : NewsAdminAction
    data class OnPhotoUrlChange(val value: String) : NewsAdminAction
    data object OnRemovePhoto : NewsAdminAction
    data class OnSourceUrlChange(val value: String) : NewsAdminAction
    data class OnNewsTextChange(val value: String) : NewsAdminAction
    data class OnEventToggle(val value: Boolean) : NewsAdminAction
    data class OnEventDateChange(val value: Long) : NewsAdminAction
    data class OnEventEndDateChange(val value: Long?) : NewsAdminAction
    data class OnEventCityChange(val value: String) : NewsAdminAction
    data class OnEventTypeChange(val value: EventType) : NewsAdminAction
    data object OnSave : NewsAdminAction
    data object OnDismiss : NewsAdminAction
    data class SetNewsForUpdate(val newsForUpdate: News?) : NewsAdminAction
}
