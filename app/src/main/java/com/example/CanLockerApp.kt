package com.example

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.apps.InstalledAppsRepository
import com.example.data.security.SecurityRepository
import com.example.service.AppMonitorService
import com.example.ui.overlay.OverlayBridge
import com.example.util.PermissionHelper

/**
 * Application entry point holding app-scoped singletons to prevent context leaks
 * and keep MainActivity, AppMonitorService, and BiometricAuthActivity synchronized.
 */
class CanLockerApp : Application() {

    lateinit var securityRepository: SecurityRepository
        private set

    lateinit var installedAppsRepository: InstalledAppsRepository
        private set

    val overlayBridge: OverlayBridge = OverlayBridge()

    override fun onCreate() {
        super.onCreate()
        val prefs = if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            getSharedPreferences("can_locker_robolectric_prefs", MODE_PRIVATE)
        } else {
            SecurityRepository.createEncryptedPrefs(this)
        }
        securityRepository = SecurityRepository(prefs)
        installedAppsRepository = InstalledAppsRepository(this)
    }

    fun syncMonitorServiceState() {
        val config = securityRepository.config.value
        val perms = PermissionHelper.checkPermissions(this)
        val shouldRun = config.hasPinSet &&
            config.isOnboardingComplete &&
            config.isMasterLockEnabled &&
            perms.allGranted

        val serviceIntent = Intent(this, AppMonitorService::class.java)
        if (shouldRun) {
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            stopService(serviceIntent)
        }
    }
}
