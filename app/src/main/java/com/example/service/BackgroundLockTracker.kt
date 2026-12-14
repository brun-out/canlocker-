package com.example.service

data class ObservedUsageEvent(
    val packageName: String,
    val className: String?,
    val eventType: Int,
    val timeStamp: Long
)

data class BackgroundEvaluationResult(
    val currentForegroundPackage: String?,
    val packagesToRelock: Set<String>
)

/**
 * Pure state machine analyzing chronological UsageEvents batches so unlocked apps
 * remain accessible while running in the background or after Back-button exits,
 * and re-lock when removed/swiped away from the background or killed.
 */
class BackgroundLockTracker(
    private val ownPackageName: String,
    private val launcherPackageName: String? = null,
    private val backExitGraceWindowMs: Long = DEFAULT_BACK_EXIT_GRACE_MS
) {
    private var currentForegroundPackage: String? = null
    private val aliveActivitiesByPackage = HashMap<String, MutableSet<String>>()
    private val pausedTimestampByPackage = HashMap<String, Long>()
    private val backgroundInteractionObserved = HashSet<String>()

    fun processEvents(
        events: List<ObservedUsageEvent>,
        unlockedPackages: Set<String>
    ): BackgroundEvaluationResult {
        val packagesToRelock = HashSet<String>()

        for (event in events) {
            val pkg = event.packageName
            if (pkg.isEmpty()) continue
            val activityKey = event.className?.takeIf { it.isNotEmpty() } ?: DEFAULT_ACTIVITY_KEY

            when (event.eventType) {
                EVENT_ACTIVITY_RESUMED -> {
                    val previousForeground = currentForegroundPackage
                    currentForegroundPackage = pkg

                    val activities = aliveActivitiesByPackage.getOrPut(pkg) { HashSet() }
                    activities.add(activityKey)
                    pausedTimestampByPackage.remove(pkg)
                    backgroundInteractionObserved.remove(pkg)

                    if (previousForeground != null && previousForeground != pkg) {
                        for (unlockedPkg in unlockedPackages) {
                            if (unlockedPkg != pkg &&
                                pausedTimestampByPackage.containsKey(unlockedPkg) &&
                                pkg != ownPackageName &&
                                !isLikelyLauncherOrSystemUi(pkg)
                            ) {
                                backgroundInteractionObserved.add(unlockedPkg)
                            }
                        }
                    }
                }

                EVENT_ACTIVITY_PAUSED -> {
                    if (pkg in unlockedPackages) {
                        pausedTimestampByPackage[pkg] = event.timeStamp
                    }
                }

                EVENT_USER_INTERACTION -> {
                    for (pausedPkg in pausedTimestampByPackage.keys) {
                        if (pausedPkg != pkg && pausedPkg in unlockedPackages) {
                            backgroundInteractionObserved.add(pausedPkg)
                        }
                    }
                }

                EVENT_ACTIVITY_DESTROYED -> {
                    val activities = aliveActivitiesByPackage[pkg]
                    if (activities != null) {
                        activities.remove(activityKey)
                        if (activities.isEmpty()) {
                            aliveActivitiesByPackage.remove(pkg)
                        }
                    }

                    val hasRemainingActivities = aliveActivitiesByPackage[pkg]?.isNotEmpty() == true
                    val isCurrentlyForeground = currentForegroundPackage == pkg

                    if (pkg in unlockedPackages && !hasRemainingActivities && !isCurrentlyForeground) {
                        val pausedAt = pausedTimestampByPackage[pkg]
                        val elapsedSincePause = if (pausedAt != null) {
                            event.timeStamp - pausedAt
                        } else {
                            Long.MAX_VALUE
                        }
                        val sawBackgroundInteraction = pkg in backgroundInteractionObserved
                        val isImmediateBackExit = !sawBackgroundInteraction &&
                            pausedAt != null &&
                            elapsedSincePause in 0L..backExitGraceWindowMs

                        if (!isImmediateBackExit) {
                            packagesToRelock.add(pkg)
                        }
                        pausedTimestampByPackage.remove(pkg)
                        backgroundInteractionObserved.remove(pkg)
                    }
                }
            }
        }

        return BackgroundEvaluationResult(
            currentForegroundPackage = currentForegroundPackage,
            packagesToRelock = packagesToRelock
        )
    }

    fun onAppUnlocked(packageName: String) {
        val activities = aliveActivitiesByPackage.getOrPut(packageName) { HashSet() }
        if (activities.isEmpty()) {
            activities.add(DEFAULT_ACTIVITY_KEY)
        }
        pausedTimestampByPackage.remove(packageName)
        backgroundInteractionObserved.remove(packageName)
    }

    fun resetAll() {
        currentForegroundPackage = null
        aliveActivitiesByPackage.clear()
        pausedTimestampByPackage.clear()
        backgroundInteractionObserved.clear()
    }

    private fun isLikelyLauncherOrSystemUi(packageName: String): Boolean {
        return packageName == launcherPackageName ||
            packageName == "com.android.systemui" ||
            packageName.contains("launcher", ignoreCase = true)
    }

    companion object {
        private const val DEFAULT_ACTIVITY_KEY = "__default_activity__"
        private const val DEFAULT_BACK_EXIT_GRACE_MS = 700L

        // Standard Android UsageEvents.Event numeric constants (SDK-independent for pure JVM testing)
        const val EVENT_ACTIVITY_RESUMED = 1
        const val EVENT_ACTIVITY_PAUSED = 2
        const val EVENT_USER_INTERACTION = 7
        const val EVENT_ACTIVITY_DESTROYED = 24
    }
}
