package com.resqnet.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.resqnet.ResQNetApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class PacketLogViewModel(application: Application) : AndroidViewModel(application) {
    private val app = ResQNetApplication.get(application)

    val logs = app.analyticsRepository.observeLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dropCount = app.analyticsRepository.observeDropCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
}
