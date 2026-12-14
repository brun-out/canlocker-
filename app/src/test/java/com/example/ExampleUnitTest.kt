package com.example

import com.example.data.security.PinHasher
import com.example.service.BackgroundLockTracker
import com.example.service.BackgroundLockTracker.Companion.EVENT_ACTIVITY_DESTROYED
import com.example.service.BackgroundLockTracker.Companion.EVENT_ACTIVITY_PAUSED
import com.example.service.BackgroundLockTracker.Companion.EVENT_ACTIVITY_RESUMED
import com.example.service.BackgroundLockTracker.Companion.EVENT_USER_INTERACTION
import com.example.service.ObservedUsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `pin hashing uses unique random salts and verifies accurately`() {
        val first = PinHasher.generateSaltAndHash("2580")
        val second = PinHasher.generateSaltAndHash("2580")

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertEquals(32, first.saltBase64.length)
        assertEquals(64, first.hashBase64.length)

        assertTrue(PinHasher.verifyPin("2580", first.saltBase64, first.hashBase64))
        assertFalse(PinHasher.verifyPin("0000", first.saltBase64, first.hashBase64))
        assertFalse(PinHasher.verifyPin("", first.saltBase64, first.hashBase64))
    }

    @Test
    fun `six digit pin hashing and constant time verification works`() {
        val digest = PinHasher.generateSaltAndHash("904127")
        assertTrue(PinHasher.verifyPin("904127", digest.saltBase64, digest.hashBase64))
        assertFalse(PinHasher.verifyPin("904128", digest.saltBase64, digest.hashBase64))
        assertFalse(PinHasher.verifyPin("9041", digest.saltBase64, digest.hashBase64))
    }

    @Test
    fun `unlocked app stays unlocked while running in background`() {
        val tracker = BackgroundLockTracker(
            ownPackageName = "com.aistudio.canlocker",
            launcherPackageName = "com.android.launcher3"
        )
        val unlocked = setOf("com.target.chat")

        // User opens chat app, unlocks it, then presses Home and opens browser
        val result = tracker.processEvents(
            events = listOf(
                ObservedUsageEvent("com.target.chat", "MainActivity", EVENT_ACTIVITY_RESUMED, 1000L),
                ObservedUsageEvent("com.target.chat", "MainActivity", EVENT_ACTIVITY_PAUSED, 2000L),
                ObservedUsageEvent("com.android.launcher3", "Launcher", EVENT_ACTIVITY_RESUMED, 2020L),
                ObservedUsageEvent("com.android.chrome", "ChromeActivity", EVENT_ACTIVITY_RESUMED, 4000L)
            ),
            unlockedPackages = unlocked
        )

        assertEquals("com.android.chrome", result.currentForegroundPackage)
        assertTrue(result.packagesToRelock.isEmpty())
    }

    @Test
    fun `unlocked app stays unlocked on immediate back-button exit`() {
        val tracker = BackgroundLockTracker(
            ownPackageName = "com.aistudio.canlocker",
            launcherPackageName = "com.android.launcher3"
        )
        val unlocked = setOf("com.target.notes")

        // User backs out of root activity directly to Home within grace window without Recents interaction
        val result = tracker.processEvents(
            events = listOf(
                ObservedUsageEvent("com.target.notes", "MainActivity", EVENT_ACTIVITY_RESUMED, 1000L),
                ObservedUsageEvent("com.target.notes", "MainActivity", EVENT_ACTIVITY_PAUSED, 2000L),
                ObservedUsageEvent("com.android.launcher3", "Launcher", EVENT_ACTIVITY_RESUMED, 2030L),
                ObservedUsageEvent("com.target.notes", "MainActivity", EVENT_ACTIVITY_DESTROYED, 2300L)
            ),
            unlockedPackages = unlocked
        )

        assertEquals("com.android.launcher3", result.currentForegroundPackage)
        assertTrue(result.packagesToRelock.isEmpty())
    }

    @Test
    fun `multi-activity back navigation inside unlocked app does not relock`() {
        val tracker = BackgroundLockTracker(
            ownPackageName = "com.aistudio.canlocker",
            launcherPackageName = "com.android.launcher3"
        )
        val unlocked = setOf("com.target.bank")

        val result = tracker.processEvents(
            events = listOf(
                ObservedUsageEvent("com.target.bank", "MainActivity", EVENT_ACTIVITY_RESUMED, 1000L),
                ObservedUsageEvent("com.target.bank", "DetailActivity", EVENT_ACTIVITY_RESUMED, 2000L),
                ObservedUsageEvent("com.target.bank", "MainActivity", EVENT_ACTIVITY_RESUMED, 3000L),
                ObservedUsageEvent("com.target.bank", "DetailActivity", EVENT_ACTIVITY_DESTROYED, 3200L)
            ),
            unlockedPackages = unlocked
        )

        assertEquals("com.target.bank", result.currentForegroundPackage)
        assertTrue(result.packagesToRelock.isEmpty())
    }

    @Test
    fun `swiping app away from recents resets its lock`() {
        val tracker = BackgroundLockTracker(
            ownPackageName = "com.aistudio.canlocker",
            launcherPackageName = "com.android.launcher3"
        )
        val unlocked = setOf("com.target.gallery")

        // App paused, user touches Recents/Launcher (USER_INTERACTION) and swipes gallery away
        val result = tracker.processEvents(
            events = listOf(
                ObservedUsageEvent("com.target.gallery", "GalleryActivity", EVENT_ACTIVITY_RESUMED, 1000L),
                ObservedUsageEvent("com.target.gallery", "GalleryActivity", EVENT_ACTIVITY_PAUSED, 2000L),
                ObservedUsageEvent("com.android.launcher3", "Launcher", EVENT_ACTIVITY_RESUMED, 2040L),
                ObservedUsageEvent("com.android.launcher3", "Launcher", EVENT_USER_INTERACTION, 2300L),
                ObservedUsageEvent("com.target.gallery", "GalleryActivity", EVENT_ACTIVITY_DESTROYED, 2400L)
            ),
            unlockedPackages = unlocked
        )

        assertEquals(setOf("com.target.gallery"), result.packagesToRelock)
    }

    @Test
    fun `background process killed after switching to another app resets its lock`() {
        val tracker = BackgroundLockTracker(
            ownPackageName = "com.aistudio.canlocker",
            launcherPackageName = "com.android.launcher3"
        )
        val unlocked = setOf("com.target.social")

        // User switched from social app to another app, then social app is killed/removed in background
        val result = tracker.processEvents(
            events = listOf(
                ObservedUsageEvent("com.target.social", "FeedActivity", EVENT_ACTIVITY_RESUMED, 1000L),
                ObservedUsageEvent("com.target.social", "FeedActivity", EVENT_ACTIVITY_PAUSED, 2000L),
                ObservedUsageEvent("com.other.browser", "BrowserActivity", EVENT_ACTIVITY_RESUMED, 2100L),
                ObservedUsageEvent("com.target.social", "FeedActivity", EVENT_ACTIVITY_DESTROYED, 2450L)
            ),
            unlockedPackages = unlocked
        )

        assertEquals(setOf("com.target.social"), result.packagesToRelock)
    }
}
