package com.tuberosus.ayl.feature.contacts.contacts_region

import androidx.lifecycle.ViewModel
import com.tuberosus.ayl.feature.contacts.ContactsFirestore
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.launchIn
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class ContactsRegionViewModel : ViewModel() {
    private var _state = MutableStateFlow(ContactsRegionState())
    val state = _state.asStateFlow()

    init {
        ContactsFirestore().observeRegions().onEach { result ->
            _state.update {
                if (result == null) it.copy(loadFailed = true)
                else it.copy(regions = result, loaded = true, loadFailed = false)
            }
        }.launchIn(viewModelScope)
    }

    private val eventChannel = Channel<ContactsRegionEvent>()
    val events = eventChannel.receiveAsFlow()

    fun onAction(action: ContactsRegionAction) {
        when (action) {
            is ContactsRegionAction.OnSocialMedialClick ->
                sendEvent(ContactsRegionEvent.OnSocialMedialClick(action.link))
            else -> Unit
        }
    }

    private fun sendEvent(event: ContactsRegionEvent) {
        viewModelScope.launch {
            eventChannel.send(event)
        }
    }
}
