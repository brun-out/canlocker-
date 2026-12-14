package com.example.ui

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.CanLockerApp
import com.example.data.apps.InstalledAppItem
import com.example.data.security.SecurityConfig
import com.example.ui.theme.ThemeMode
import com.example.util.PermissionHelper
import com.example.util.PermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardAppRow(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val icon: ImageBitmap?,
    val isLocked: Boolean
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CanLockerApp
    private val securityRepo = app.securityRepository
    private val appsRepo = app.installedAppsRepository

    val securityConfig: StateFlow<SecurityConfig> = securityRepo.config

    private val _permissionStatus = MutableStateFlow(PermissionHelper.checkPermissions(app))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    val isBiometricAvailable: Boolean
        get() = PermissionHelper.isBiometricAvailable(app)

    private val _rawApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    private val _isLoadingApps = MutableStateFlow(true)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showSystemApps = MutableStateFlow(false)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    private val _showLockedOnly = MutableStateFlow(false)
    val showLockedOnly: StateFlow<Boolean> = _showLockedOnly.asStateFlow()

    private val _isSettingsGateOpen = MutableStateFlow(false)
    val isSettingsGateOpen: StateFlow<Boolean> = _isSettingsGateOpen.asStateFlow()

    private val _isSettingsSheetOpen = MutableStateFlow(false)
    val isSettingsSheetOpen: StateFlow<Boolean> = _isSettingsSheetOpen.asStateFlow()

    private val _pinResetTargetLength = MutableStateFlow<Int?>(null)
    val pinResetTargetLength: StateFlow<Int?> = _pinResetTargetLength.asStateFlow()

    val filteredApps: StateFlow<List<DashboardAppRow>> = combine(
        _rawApps,
        securityConfig,
        _searchQuery,
        _showSystemApps,
        _showLockedOnly
    ) { apps, config, query, includeSystem, lockedOnly ->
        val trimmed = query.trim()
        val lockedSet = config.lockedPackages
        apps.asSequence()
            .filter { item ->
                (includeSystem || !item.isSystemApp) &&
                    (!lockedOnly || item.packageName in lockedSet) &&
                    (trimmed.isEmpty() ||
                        item.appName.contains(trimmed, ignoreCase = true) ||
                        item.packageName.contains(trimmed, ignoreCase = true))
            }
            .map { item ->
                DashboardAppRow(
                    packageName = item.packageName,
                    appName = item.appName,
                    isSystemApp = item.isSystemApp,
                    icon = item.icon,
                    isLocked = item.packageName in lockedSet
                )
            }
            .toList()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    init {
        loadApps(forceRefresh = false)
        app.syncMonitorServiceState()
    }

    fun refreshPermissions() {
        _permissionStatus.value = PermissionHelper.checkPermissions(app)
        app.syncMonitorServiceState()
    }

    fun loadApps(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isLoadingApps.value = _rawApps.value.isEmpty()
            _rawApps.value = appsRepo.getLaunchableApps(forceRefresh)
            _isLoadingApps.value = false
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowSystemApps(show: Boolean) {
        _showSystemApps.value = show
    }

    fun setShowLockedOnly(lockedOnly: Boolean) {
        _showLockedOnly.value = lockedOnly
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _showLockedOnly.value = false
    }

    fun toggleAppLocked(packageName: String, locked: Boolean) {
        securityRepo.setAppLocked(packageName, locked)
        app.syncMonitorServiceState()
    }

    fun saveOnboardingPin(pin: String, pinLength: Int, biometricEnabled: Boolean) {
        securityRepo.saveNewPin(pin, pinLength)
        securityRepo.setBiometricEnabled(biometricEnabled && isBiometricAvailable)
    }

    fun completeOnboarding() {
        securityRepo.setOnboardingComplete(true)
        app.syncMonitorServiceState()
    }

    fun requestOpenSettings() {
        _isSettingsGateOpen.value = true
    }

    fun dismissSettingsGate() {
        _isSettingsGateOpen.value = false
    }

    fun verifySettingsPin(candidatePin: String): Boolean {
        val valid = securityRepo.verifyPin(candidatePin)
        if (valid) {
            _isSettingsGateOpen.value = false
            _isSettingsSheetOpen.value = true
        }
        return valid
    }

    fun onSettingsBiometricVerified() {
        _isSettingsGateOpen.value = false
        _isSettingsSheetOpen.value = true
    }

    fun dismissSettingsSheet() {
        _isSettingsSheetOpen.value = false
    }

    fun setMasterLockEnabled(enabled: Boolean) {
        securityRepo.setMasterLockEnabled(enabled)
        app.syncMonitorServiceState()
    }

    fun setThemeMode(mode: ThemeMode) {
        securityRepo.setThemeMode(mode)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        securityRepo.setBiometricEnabled(enabled && isBiometricAvailable)
    }

    fun startPinResetFlow(targetLength: Int) {
        _pinResetTargetLength.value = targetLength
    }

    fun dismissPinResetFlow() {
        _pinResetTargetLength.value = null
    }

    fun completePinReset(newPin: String, targetLength: Int) {
        securityRepo.saveNewPin(newPin, targetLength)
        _pinResetTargetLength.value = null
    }
}
