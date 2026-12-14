package com.example.ui.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.R
import com.example.data.apps.InstalledAppsRepository
import com.example.data.security.SecurityRepository
import com.example.ui.components.InteractiveCanLockerLogo
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.TactilePinKeypad
import com.example.ui.theme.CanLockerTheme
import com.example.ui.theme.LocalCanLockerColors
import com.example.util.PermissionHelper

/**
 * Manages the lifecycle-safe WindowManager overlay lock screen rendered via Jetpack Compose,
 * supporting both 4/6-digit PIN entry and AndroidX BiometricPrompt via BiometricAuthActivity.
 */
class OverlayLockManager(
    private val context: Context,
    private val securityRepository: SecurityRepository,
    private val appsRepository: InstalledAppsRepository,
    private val overlayBridge: OverlayBridge
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    @Volatile
    var isShowing: Boolean = false
        private set

    @Volatile
    var currentTargetPackage: String? = null
        private set

    private var rootContainer: FrameLayout? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var lastAutoBiometricPackage: String? = null

    init {
        overlayBridge.registerOverlayDismissHandler {
            dismissOverlay()
        }
    }

    fun showLockOverlay(targetPackage: String) {
        if (!Settings.canDrawOverlays(context)) return
        if (isShowing && currentTargetPackage == targetPackage) return

        // Replace any stale overlay before creating the new one
        if (isShowing) {
            dismissOverlay()
        }

        val config = securityRepository.config.value
        if (!config.hasPinSet || !config.isMasterLockEnabled) return

        val appLabel = appsRepository.getAppLabel(targetPackage)
        val appIcon = appsRepository.getCachedIcon(targetPackage)
        val canBiometric = config.isBiometricEnabled && PermissionHelper.isBiometricAvailable(context)

        val owner = OverlayLifecycleOwner()
        owner.onCreate()

        val container = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    navigateToHomeScreen()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            isFocusableInTouchMode = true
            requestFocus()
        }

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val liveConfig by securityRepository.config.collectAsState()
                CanLockerTheme(
                    themeMode = liveConfig.themeMode,
                    updateSystemBars = false
                ) {
                    LockOverlayScreen(
                        appName = appLabel,
                        appIcon = appIcon,
                        pinLength = liveConfig.pinLength,
                        showBiometric = liveConfig.isBiometricEnabled &&
                            PermissionHelper.isBiometricAvailable(context),
                        onVerifyPin = { candidate ->
                            val matched = securityRepository.verifyPin(candidate)
                            if (matched) {
                                unlockTargetAndDismiss(targetPackage)
                            }
                            matched
                        },
                        onBiometricClick = {
                            launchBiometricPrompt(targetPackage)
                        },
                        onGoHomeClick = {
                            navigateToHomeScreen()
                        }
                    )
                }
            }
        }

        container.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        container.setViewTreeLifecycleOwner(owner)
        container.setViewTreeViewModelStoreOwner(owner)
        container.setViewTreeSavedStateRegistryOwner(owner)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        runCatching {
            windowManager.addView(container, layoutParams)
            owner.onStartResume()
            rootContainer = container
            lifecycleOwner = owner
            currentTargetPackage = targetPackage
            isShowing = true

            if (canBiometric && lastAutoBiometricPackage != targetPackage) {
                lastAutoBiometricPackage = targetPackage
                launchBiometricPrompt(targetPackage)
            }
        }.onFailure {
            owner.onDestroy()
            isShowing = false
            currentTargetPackage = null
            rootContainer = null
            lifecycleOwner = null
        }
    }

    private fun launchBiometricPrompt(targetPackage: String) {
        if (overlayBridge.isBiometricInFlight.value) return
        overlayBridge.beginBiometricSession { succeeded ->
            if (succeeded) {
                unlockTargetAndDismiss(targetPackage)
            }
        }
        val intent = Intent(context, BiometricAuthActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            overlayBridge.cancelBiometricSession()
        }
    }

    private fun unlockTargetAndDismiss(targetPackage: String) {
        securityRepository.markAppUnlockedForSession(targetPackage)
        lastAutoBiometricPackage = null
        dismissOverlay()
    }

    private fun navigateToHomeScreen() {
        lastAutoBiometricPackage = null
        dismissOverlay()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(homeIntent) }
    }

    fun dismissOverlay() {
        val container = rootContainer
        val owner = lifecycleOwner
        rootContainer = null
        lifecycleOwner = null
        isShowing = false
        currentTargetPackage = null

        if (owner != null) {
            runCatching { owner.onDestroy() }
        }
        if (container != null) {
            runCatching {
                if (container.isAttachedToWindow) {
                    windowManager.removeViewImmediate(container)
                }
            }
        }
    }

    private class OverlayLifecycleOwner :
        LifecycleOwner,
        ViewModelStoreOwner,
        SavedStateRegistryOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val viewModelStore: ViewModelStore
            get() = store

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry

        fun onCreate() {
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun onStartResume() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun onDestroy() {
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            }
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED &&
                lifecycleRegistry.currentState != Lifecycle.State.INITIALIZED
            ) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            store.clear()
        }
    }
}

@Composable
private fun LockOverlayScreen(
    appName: String,
    appIcon: ImageBitmap?,
    pinLength: Int,
    showBiometric: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricClick: () -> Unit,
    onGoHomeClick: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    val wrongPinText = stringResource(id = R.string.overlay_wrong_pin)
    val extended = LocalCanLockerColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("lock_overlay_root"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InteractiveCanLockerLogo(size = 54.dp)
                if (appIcon != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = appIcon,
                                contentDescription = appName,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(id = R.string.overlay_locked_title, appName),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(id = R.string.overlay_locked_subtitle, pinLength),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            PinDotsIndicator(
                pinLength = pinLength,
                enteredCount = enteredPin.length,
                errorSignal = errorSignal
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = errorMessage ?: " ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            TactilePinKeypad(
                onDigitClick = { digit ->
                    if (enteredPin.length < pinLength) {
                        errorMessage = null
                        val next = enteredPin + digit
                        if (next.length == pinLength) {
                            if (!onVerifyPin(next)) {
                                errorMessage = wrongPinText
                                errorSignal++
                                enteredPin = ""
                            }
                        } else {
                            enteredPin = next
                        }
                    }
                },
                onBackspaceClick = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                showBiometricButton = showBiometric,
                onBiometricClick = onBiometricClick
            )

            Spacer(modifier = Modifier.height(14.dp))

            TextButton(
                onClick = onGoHomeClick,
                modifier = Modifier.testTag("overlay_go_home_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.overlay_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
