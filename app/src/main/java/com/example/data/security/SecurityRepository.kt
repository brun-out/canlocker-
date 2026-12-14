package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SecurityConfig(
    val hasPinSet: Boolean = false,
    val isOnboardingComplete: Boolean = false,
    val isMasterLockEnabled: Boolean = true,
    val pinLength: Int = 4,
    val isBiometricEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val lockedPackages: Set<String> = emptySet()
)

/**
 * Persists Can Locker security credentials, settings, and locked package lists inside
 * AndroidX EncryptedSharedPreferences, and manages the in-memory unlocked session cache
 * that automatically resets when the device screen turns off.
 */
class SecurityRepository(
    private val prefs: SharedPreferences
) {
    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<SecurityConfig> = _config.asStateFlow()

    // Packages temporarily unlocked during the current screen-on session.
    // Cleared on Intent.ACTION_SCREEN_OFF or when Master Lock is disabled.
    private val _unlockedSessionPackages = MutableStateFlow<Set<String>>(emptySet())
    val unlockedSessionPackages: StateFlow<Set<String>> = _unlockedSessionPackages.asStateFlow()

    private fun loadConfig(): SecurityConfig {
        val pinHash = prefs.getString(KEY_PIN_HASH, null).orEmpty()
        val pinSalt = prefs.getString(KEY_PIN_SALT, null).orEmpty()
        val storedLength = prefs.getInt(KEY_PIN_LENGTH, DEFAULT_PIN_LENGTH)
        val normalizedLength = if (storedLength == 6) 6 else 4
        val lockedSet = prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

        return SecurityConfig(
            hasPinSet = pinHash.isNotEmpty() && pinSalt.isNotEmpty(),
            isOnboardingComplete = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false),
            isMasterLockEnabled = prefs.getBoolean(KEY_MASTER_LOCK_ENABLED, true),
            pinLength = normalizedLength,
            isBiometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.LIGHT.storageKey)),
            lockedPackages = lockedSet
        )
    }

    fun saveNewPin(pin: String, pinLength: Int) {
        val validLength = if (pinLength == 6) 6 else 4
        require(pin.length == validLength && pin.all { it.isDigit() }) {
            "PIN must contain exactly $validLength digits"
        }
        val salted = PinHasher.generateSaltAndHash(pin)
        prefs.edit()
            .putString(KEY_PIN_SALT, salted.saltBase64)
            .putString(KEY_PIN_HASH, salted.hashBase64)
            .putInt(KEY_PIN_LENGTH, validLength)
            .apply()

        _config.update {
            it.copy(
                hasPinSet = true,
                pinLength = validLength
            )
        }
    }

    fun verifyPin(candidatePin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return PinHasher.verifyPin(candidatePin, salt, hash)
    }

    fun setOnboardingComplete(complete: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, complete).apply()
        _config.update { it.copy(isOnboardingComplete = complete) }
    }

    fun setMasterLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_LOCK_ENABLED, enabled).apply()
        _config.update { it.copy(isMasterLockEnabled = enabled) }
        if (!enabled) {
            clearUnlockedSession()
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _config.update { it.copy(isBiometricEnabled = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageKey).apply()
        _config.update { it.copy(themeMode = mode) }
    }

    fun setAppLocked(packageName: String, locked: Boolean) {
        val updated = _config.value.lockedPackages.toMutableSet()
        if (locked) {
            updated.add(packageName)
        } else {
            updated.remove(packageName)
        }
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, updated.toSet()).apply()
        _config.update { it.copy(lockedPackages = updated.toSet()) }
        if (!locked) {
            _unlockedSessionPackages.update { it - packageName }
        }
    }

    fun markAppUnlockedForSession(packageName: String) {
        _unlockedSessionPackages.update { it + packageName }
    }

    fun lockAppForSession(packageName: String) {
        _unlockedSessionPackages.update { it - packageName }
    }

    fun clearUnlockedSession() {
        _unlockedSessionPackages.value = emptySet()
    }

    fun isPackageLockedAndUnverified(packageName: String): Boolean {
        val current = _config.value
        if (!current.hasPinSet || !current.isMasterLockEnabled) return false
        if (packageName !in current.lockedPackages) return false
        return packageName !in _unlockedSessionPackages.value
    }

    companion object {
        private const val PREFS_FILE_NAME = "can_locker_secure_vault"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
        private const val KEY_MASTER_LOCK_ENABLED = "master_lock_enabled"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LOCKED_PACKAGES = "locked_packages"
        private const val DEFAULT_PIN_LENGTH = 4

        fun createEncryptedPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context.applicationContext,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
