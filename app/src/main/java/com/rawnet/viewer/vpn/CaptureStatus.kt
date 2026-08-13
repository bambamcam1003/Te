package com.rawnet.viewer.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Lets the UI observe capture state without binding to CaptureVpnService. */
object CaptureStatus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun setError(message: String?) {
        _lastError.value = message
    }
}
