package com.rawnet.viewer.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rawnet.viewer.RawNetApp
import com.rawnet.viewer.data.PacketEntity
import com.rawnet.viewer.vpn.CaptureStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as RawNetApp).repository

    val packets: StateFlow<List<PacketEntity>> = repository.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val packetCount: StateFlow<Int> = repository.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val isCapturing: StateFlow<Boolean> = CaptureStatus.isRunning
    val lastError: StateFlow<String?> = CaptureStatus.lastError

    fun clearCapturedPackets() {
        viewModelScope.launch { repository.clear() }
    }

    fun exportPcap(uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        repository.exportPcap(out)
                    }
                    true
                } catch (e: Exception) {
                    false
                }
            }
            onResult(success)
        }
    }
}
