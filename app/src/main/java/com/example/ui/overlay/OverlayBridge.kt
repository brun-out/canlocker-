package com.example.ui.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates biometric prompt requests launched from the WindowManager overlay
 * through the transparent BiometricAuthActivity host, and exposes a dismissal hook
 * when MainActivity comes to the foreground.
 */
class OverlayBridge {

    private val _isBiometricInFlight = MutableStateFlow(false)
    val isBiometricInFlight: StateFlow<Boolean> = _isBiometricInFlight.asStateFlow()

    @Volatile
    private var activeCallback: ((Boolean) -> Unit)? = null

    @Volatile
    private var dismissOverlayHandler: (() -> Unit)? = null

    fun registerOverlayDismissHandler(handler: (() -> Unit)?) {
        dismissOverlayHandler = handler
    }

    fun notifyMainActivityResumed() {
        dismissOverlayHandler?.invoke()
    }

    fun beginBiometricSession(onResult: (Boolean) -> Unit) {
        activeCallback = onResult
        _isBiometricInFlight.value = true
    }

    fun completeBiometricSession(succeeded: Boolean) {
        val callback = activeCallback
        activeCallback = null
        _isBiometricInFlight.value = false
        callback?.invoke(succeeded)
    }

    fun cancelBiometricSession() {
        activeCallback = null
        _isBiometricInFlight.value = false
    }
}
