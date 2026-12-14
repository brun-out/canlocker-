package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.PinHasher
import com.example.data.security.SecurityRepository
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Can Locker`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Can Locker", appName)
    }

    @Test
    fun `pin hashing uses unique salts and verifies correctly`() {
        val first = PinHasher.generateSaltAndHash("2580")
        val second = PinHasher.generateSaltAndHash("2580")

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(PinHasher.verifyPin("2580", first.saltBase64, first.hashBase64))
        assertFalse(PinHasher.verifyPin("0000", first.saltBase64, first.hashBase64))
    }

    @Test
    fun `security repository manages 6-digit pin, theme modes, and screen-off relock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("unit_test_security_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SecurityRepository(prefs)
        assertFalse(repo.config.value.hasPinSet)

        repo.saveNewPin("135790", 6)
        assertTrue(repo.config.value.hasPinSet)
        assertEquals(6, repo.config.value.pinLength)
        assertTrue(repo.verifyPin("135790"))
        assertFalse(repo.verifyPin("135791"))

        repo.setThemeMode(ThemeMode.OLED_BLACK)
        assertEquals(ThemeMode.OLED_BLACK, repo.config.value.themeMode)

        repo.setAppLocked("com.example.target", true)
        assertTrue(repo.isPackageLockedAndUnverified("com.example.target"))

        repo.markAppUnlockedForSession("com.example.target")
        assertFalse(repo.isPackageLockedAndUnverified("com.example.target"))

        // Screen-off clears unlocked session and re-arms lock
        repo.clearUnlockedSession()
        assertTrue(repo.isPackageLockedAndUnverified("com.example.target"))

        // Master lock toggle disables protection
        repo.setMasterLockEnabled(false)
        assertFalse(repo.isPackageLockedAndUnverified("com.example.target"))
    }
}
