package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.ResetPinDialog
import com.example.ui.settings.SettingsAuthGateDialog
import com.example.ui.settings.SettingsModalBottomSheet
import com.example.ui.theme.CanLockerTheme
import com.example.util.PermissionHelper

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val securityConfig by viewModel.securityConfig.collectAsStateWithLifecycle()
            val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
            val apps by viewModel.filteredApps.collectAsStateWithLifecycle()
            val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
            val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
            val showSystemApps by viewModel.showSystemApps.collectAsStateWithLifecycle()
            val showLockedOnly by viewModel.showLockedOnly.collectAsStateWithLifecycle()
            val isSettingsGateOpen by viewModel.isSettingsGateOpen.collectAsStateWithLifecycle()
            val isSettingsSheetOpen by viewModel.isSettingsSheetOpen.collectAsStateWithLifecycle()
            val pinResetTargetLength by viewModel.pinResetTargetLength.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        (application as CanLockerApp).overlayBridge.notifyMainActivityResumed()
                        viewModel.refreshPermissions()
                        viewModel.loadApps(forceRefresh = false)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            CanLockerTheme(themeMode = securityConfig.themeMode) {
                if (!securityConfig.hasPinSet || !securityConfig.isOnboardingComplete) {
                    OnboardingScreen(
                        initialHasPin = securityConfig.hasPinSet,
                        initialPinLength = securityConfig.pinLength,
                        isBiometricAvailable = viewModel.isBiometricAvailable,
                        permissionStatus = permissionStatus,
                        onSavePin = { pin, length, biometric ->
                            viewModel.saveOnboardingPin(pin, length, biometric)
                        },
                        onOpenUsageAccessSettings = { openUsageAccessSettings() },
                        onOpenOverlaySettings = { openOverlaySettings() },
                        onFinishOnboarding = { viewModel.completeOnboarding() }
                    )
                } else {
                    DashboardScreen(
                        securityConfig = securityConfig,
                        permissionStatus = permissionStatus,
                        apps = apps,
                        isLoadingApps = isLoadingApps,
                        searchQuery = searchQuery,
                        showSystemApps = showSystemApps,
                        showLockedOnly = showLockedOnly,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onToggleSystemApps = viewModel::setShowSystemApps,
                        onToggleLockedOnly = viewModel::setShowLockedOnly,
                        onClearFilters = viewModel::clearFilters,
                        onToggleAppLocked = viewModel::toggleAppLocked,
                        onOpenSettingsClick = viewModel::requestOpenSettings,
                        onGrantUsageAccessClick = { openUsageAccessSettings() },
                        onGrantOverlayClick = { openOverlaySettings() }
                    )
                }

                if (isSettingsGateOpen) {
                    SettingsAuthGateDialog(
                        pinLength = securityConfig.pinLength,
                        biometricEnabled = securityConfig.isBiometricEnabled &&
                            viewModel.isBiometricAvailable,
                        onVerifyPin = viewModel::verifySettingsPin,
                        onTriggerBiometric = { showSettingsBiometricPrompt() },
                        onDismiss = viewModel::dismissSettingsGate
                    )
                }

                if (isSettingsSheetOpen) {
                    SettingsModalBottomSheet(
                        securityConfig = securityConfig,
                        permissionStatus = permissionStatus,
                        isBiometricAvailable = viewModel.isBiometricAvailable,
                        onToggleMasterLock = viewModel::setMasterLockEnabled,
                        onSelectTheme = viewModel::setThemeMode,
                        onStartPinReset = viewModel::startPinResetFlow,
                        onToggleBiometric = viewModel::setBiometricEnabled,
                        onOpenUsageAccessSettings = { openUsageAccessSettings() },
                        onOpenOverlaySettings = { openOverlaySettings() },
                        onDismiss = viewModel::dismissSettingsSheet
                    )
                }

                pinResetTargetLength?.let { targetLen ->
                    ResetPinDialog(
                        targetPinLength = targetLen,
                        onPinUpdated = viewModel::completePinReset,
                        onDismiss = viewModel::dismissPinResetFlow
                    )
                }
            }
        }
    }

    private fun openUsageAccessSettings() {
        runCatching {
            startActivity(PermissionHelper.createUsageAccessSettingsIntent(this))
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            startActivity(PermissionHelper.createOverlaySettingsIntent(this))
        }
    }

    private fun showSettingsBiometricPrompt() {
        if (!PermissionHelper.isBiometricAvailable(this)) return
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    viewModel.onSettingsBiometricVerified()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.settings_gate_subtitle))
            .setNegativeButtonText(getString(R.string.biometric_prompt_negative))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .setConfirmationRequired(false)
            .build()

        runCatching { prompt.authenticate(promptInfo) }
    }
}
