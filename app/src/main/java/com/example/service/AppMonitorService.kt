package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.example.CanLockerApp
import com.example.MainActivity
import com.example.R
import com.example.data.apps.InstalledAppsRepository
import com.example.data.security.SecurityRepository
import com.example.ui.overlay.OverlayLockManager
import com.example.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lightweight lifecycle-aware foreground service monitoring foreground app transitions
 * via UsageStatsManager, clearing unlocked sessions on screen-off, and displaying the
 * WindowManager lock overlay when a protected app opens.
 */
class AppMonitorService : LifecycleService() {

    private lateinit var securityRepository: SecurityRepository
    private lateinit var appsRepository: InstalledAppsRepository
    private lateinit var overlayLockManager: OverlayLockManager
    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var powerManager: PowerManager

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var lastObservedEventTimestamp: Long = 0L

    private lateinit var backgroundLockTracker: BackgroundLockTracker

    private var isScreenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                securityRepository.clearUnlockedSession()
                backgroundLockTracker.resetAll()
                currentForegroundPackage = null
                overlayLockManager.dismissOverlay()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as CanLockerApp
        securityRepository = app.securityRepository
        appsRepository = app.installedAppsRepository
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        backgroundLockTracker = BackgroundLockTracker(
            ownPackageName = packageName,
            launcherPackageName = resolveDefaultLauncherPackage()
        )
        overlayLockManager = OverlayLockManager(
            context = this,
            securityRepository = securityRepository,
            appsRepository = appsRepository,
            overlayBridge = app.overlayBridge
        )

        createNotificationChannel()
        startForegroundWithNotification(securityRepository.config.value.lockedPackages.size)

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenOffReceiver, filter)
        }
        isScreenOffReceiverRegistered = true

        observeConfigAndMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val config = securityRepository.config.value
        if (!config.isMasterLockEnabled || !PermissionHelper.checkPermissions(this).allGranted) {
            stopSelf()
            return START_NOT_STICKY
        }
        updateNotification(config.lockedPackages.size)
        return START_STICKY
    }

    private fun observeConfigAndMonitor() {
        lifecycleScope.launch {
            securityRepository.config.collectLatest { config ->
                updateNotification(config.lockedPackages.size)
                if (!config.isMasterLockEnabled || !config.hasPinSet) {
                    overlayLockManager.dismissOverlay()
                    stopSelf()
                    return@collectLatest
                }
            }
        }

        lifecycleScope.launch {
            securityRepository.unlockedSessionPackages.collectLatest { unlocked ->
                for (pkg in unlocked) {
                    backgroundLockTracker.onAppUnlocked(pkg)
                }
            }
        }

        lifecycleScope.launch(Dispatchers.Default) {
            while (isActive) {
                val config = securityRepository.config.value
                if (!config.isMasterLockEnabled || config.lockedPackages.isEmpty()) {
                    if (overlayLockManager.isShowing) {
                        withContext(Dispatchers.Main.immediate) {
                            overlayLockManager.dismissOverlay()
                        }
                    }
                    delay(IDLE_POLL_INTERVAL_MS)
                    continue
                }

                if (!powerManager.isInteractive) {
                    delay(SCREEN_OFF_POLL_INTERVAL_MS)
                    continue
                }

                if (!PermissionHelper.hasUsageStatsPermission(this@AppMonitorService) ||
                    !PermissionHelper.hasOverlayPermission(this@AppMonitorService)
                ) {
                    withContext(Dispatchers.Main.immediate) {
                        overlayLockManager.dismissOverlay()
                    }
                    delay(IDLE_POLL_INTERVAL_MS)
                    continue
                }

                val evaluation = evaluateRecentUsageEvents()
                if (evaluation != null) {
                    for (relockedPkg in evaluation.packagesToRelock) {
                        securityRepository.lockAppForSession(relockedPkg)
                    }
                    if (evaluation.currentForegroundPackage != null) {
                        currentForegroundPackage = evaluation.currentForegroundPackage
                    }
                }

                val activePkg = currentForegroundPackage

                if (activePkg != null && activePkg != packageName) {
                    when {
                        securityRepository.isPackageLockedAndUnverified(activePkg) -> {
                            withContext(Dispatchers.Main.immediate) {
                                overlayLockManager.showLockOverlay(activePkg)
                            }
                        }

                        else -> {
                            if (overlayLockManager.isShowing &&
                                overlayLockManager.currentTargetPackage != activePkg
                            ) {
                                withContext(Dispatchers.Main.immediate) {
                                    overlayLockManager.dismissOverlay()
                                }
                            }
                        }
                    }
                }

                delay(ACTIVE_POLL_INTERVAL_MS)
            }
        }
    }

    private fun evaluateRecentUsageEvents(): BackgroundEvaluationResult? {
        val now = System.currentTimeMillis()
        val windowStart = maxOf(now - EVENT_LOOKBACK_MS, lastObservedEventTimestamp)
        if (windowStart >= now) return null

        val events = runCatching {
            usageStatsManager.queryEvents(windowStart, now)
        }.getOrNull() ?: return null

        val collected = ArrayList<ObservedUsageEvent>()
        val event = UsageEvents.Event()
        var newestTimestamp = lastObservedEventTimestamp

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName
            if (!pkg.isNullOrEmpty()) {
                collected.add(
                    ObservedUsageEvent(
                        packageName = pkg,
                        className = event.className,
                        eventType = event.eventType,
                        timeStamp = event.timeStamp
                    )
                )
                if (event.timeStamp >= newestTimestamp) {
                    newestTimestamp = event.timeStamp + 1L
                }
            }
        }

        if (collected.isEmpty()) return null
        lastObservedEventTimestamp = newestTimestamp
        return backgroundLockTracker.processEvents(
            events = collected,
            unlockedPackages = securityRepository.unlockedSessionPackages.value
        )
    }

    private fun resolveDefaultLauncherPackage(): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved?.activityInfo?.packageName
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification(lockedCount: Int) {
        val notification = buildNotification(lockedCount)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(lockedCount: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(lockedCount))
    }

    private fun buildNotification(lockedCount: Int): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (lockedCount > 0) {
            getString(R.string.fgs_notif_title, lockedCount)
        } else {
            getString(R.string.fgs_notif_title_idle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_can)
            .setContentTitle(title)
            .setContentText(getString(R.string.fgs_notif_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        if (isScreenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            isScreenOffReceiverRegistered = false
        }
        overlayLockManager.dismissOverlay()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "can_locker_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTIVE_POLL_INTERVAL_MS = 250L
        private const val IDLE_POLL_INTERVAL_MS = 1000L
        private const val SCREEN_OFF_POLL_INTERVAL_MS = 1200L
        private const val EVENT_LOOKBACK_MS = 5_000L
    }
}
