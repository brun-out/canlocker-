package com.example.ui.overlay

import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.CanLockerApp
import com.example.R

/**
 * Lightweight translucent FragmentActivity solely responsible for hosting
 * AndroidX BiometricPrompt when triggered from the WindowManager overlay service.
 */
class BiometricAuthActivity : FragmentActivity() {

    private var completed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as CanLockerApp
        if (!app.overlayBridge.isBiometricInFlight.value) {
            finish()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    completed = true
                    app.overlayBridge.completeBiometricSession(true)
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    completed = true
                    app.overlayBridge.completeBiometricSession(false)
                    finish()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(getString(R.string.biometric_prompt_negative))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .setConfirmationRequired(false)
            .build()

        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure {
            completed = true
            app.overlayBridge.completeBiometricSession(false)
            finish()
        }
    }

    override fun onDestroy() {
        if (!completed && isFinishing) {
            (application as? CanLockerApp)?.overlayBridge?.completeBiometricSession(false)
        }
        super.onDestroy()
    }
}
