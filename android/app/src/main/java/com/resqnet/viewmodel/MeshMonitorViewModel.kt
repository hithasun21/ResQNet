package com.resqnet.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.resqnet.ResQNetApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MeshMonitorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = ResQNetApplication.get(application)

    val nodes = app.meshRepository.observeNodes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val connectionState = app.meshRepository.connectionState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000),
            com.resqnet.models.ConnectionState())

    fun refreshDiscovery() {
        viewModelScope.launch {
            app.meshRepository.wifiDirectManager.discoverPeers()
        }
    }
}
