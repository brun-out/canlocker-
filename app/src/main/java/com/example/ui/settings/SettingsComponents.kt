package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.security.SecurityConfig
import com.example.ui.components.InteractiveCanLockerLogo
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.TactilePinKeypad
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.LemonElectric
import com.example.ui.theme.LemonGold
import com.example.ui.theme.LocalCanLockerColors
import com.example.ui.theme.MintMist
import com.example.ui.theme.PureBlack
import com.example.ui.theme.ThemeMode
import com.example.util.PermissionStatus

/**
 * Passcode/Biometric verification gate shown before opening the Settings ModalBottomSheet.
 */
@Composable
fun SettingsAuthGateDialog(
    pinLength: Int,
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onTriggerBiometric: () -> Unit,
    onDismiss: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    val wrongPinText = stringResource(id = R.string.overlay_wrong_pin)

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) {
            onTriggerBiometric()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, LocalCanLockerColors.current.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("settings_auth_gate_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                InteractiveCanLockerLogo(size = 54.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(id = R.string.settings_gate_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(id = R.string.settings_gate_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))

                PinDotsIndicator(
                    pinLength = pinLength,
                    enteredCount = enteredPin.length,
                    errorSignal = errorSignal
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(10.dp))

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
                    showBiometricButton = biometricEnabled,
                    onBiometricClick = onTriggerBiometric,
                    secondaryTextActionLabel = "Cancel",
                    onSecondaryTextAction = onDismiss
                )
            }
        }
    }
}

/**
 * Passcode-protected ModalBottomSheet containing Master App Lock, 3-way Theme Switcher,
 * PIN length selector (4/6 digits), PIN reset, and Biometric unlock toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsModalBottomSheet(
    securityConfig: SecurityConfig,
    permissionStatus: PermissionStatus,
    isBiometricAvailable: Boolean,
    onToggleMasterLock: (Boolean) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onStartPinReset: (targetLength: Int) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = LocalCanLockerColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("settings_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                InteractiveCanLockerLogo(size = 42.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(id = R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Master App Lock Toggle
            SettingsToggleCard(
                icon = Icons.Rounded.Shield,
                title = stringResource(id = R.string.settings_master_lock),
                subtitle = stringResource(id = R.string.settings_master_lock_desc),
                checked = securityConfig.isMasterLockEnabled,
                enabled = true,
                switchTag = "settings_master_lock_switch",
                onCheckedChange = onToggleMasterLock
            )

            // Theme Switcher: Light, Dark, OLED Black
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(id = R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val themeOptions = listOf(
                        Triple(ThemeMode.LIGHT, R.string.theme_light, MintMist to LemonGold),
                        Triple(ThemeMode.DARK, R.string.theme_dark, InkCharcoal to LemonElectric),
                        Triple(ThemeMode.OLED_BLACK, R.string.theme_oled, PureBlack to LemonElectric)
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themeOptions.forEachIndexed { index, (mode, labelRes, swatch) ->
                            SegmentedButton(
                                selected = securityConfig.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = themeOptions.size
                                ),
                                icon = {
                                    ThemeSwatchDot(bg = swatch.first, accent = swatch.second)
                                },
                                modifier = Modifier.testTag("theme_option_${mode.storageKey}")
                            ) {
                                Text(
                                    text = stringResource(id = labelRes),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // PIN Length Selector (4-digit or 6-digit) + PIN Reset
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(id = R.string.settings_pin_length),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(4, 6).forEachIndexed { index, len ->
                            SegmentedButton(
                                selected = securityConfig.pinLength == len,
                                onClick = {
                                    if (securityConfig.pinLength != len) {
                                        onStartPinReset(len)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                modifier = Modifier.testTag("settings_pin_length_$len")
                            ) {
                                Text(
                                    text = if (len == 4) {
                                        stringResource(id = R.string.pin_4_digits)
                                    } else {
                                        stringResource(id = R.string.pin_6_digits)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onStartPinReset(securityConfig.pinLength) }
                            .testTag("settings_reset_pin_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.settings_reset_pin),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = stringResource(
                                        id = R.string.settings_reset_pin_desc,
                                        securityConfig.pinLength
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Biometric Unlock Toggle
            SettingsToggleCard(
                icon = Icons.Rounded.Fingerprint,
                title = stringResource(id = R.string.settings_biometric),
                subtitle = if (isBiometricAvailable) {
                    stringResource(id = R.string.settings_biometric_desc)
                } else {
                    stringResource(id = R.string.onboarding_biometric_unavailable)
                },
                checked = securityConfig.isBiometricEnabled && isBiometricAvailable,
                enabled = isBiometricAvailable,
                switchTag = "settings_biometric_switch",
                onCheckedChange = onToggleBiometric
            )

            // Minimal Permissions Shortcuts
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.settings_permissions_shortcut),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    PermissionShortcutRow(
                        icon = Icons.Rounded.QueryStats,
                        label = stringResource(id = R.string.perm_usage_title),
                        granted = permissionStatus.hasUsageAccess,
                        onClick = onOpenUsageAccessSettings
                    )
                    PermissionShortcutRow(
                        icon = Icons.Rounded.Layers,
                        label = stringResource(id = R.string.perm_overlay_title),
                        granted = permissionStatus.hasOverlayPermission,
                        onClick = onOpenOverlaySettings
                    )
                }
            }
        }
    }
}

/**
 * Dialog for changing PIN length (4/6 digits) or resetting the user's PIN.
 */
@Composable
fun ResetPinDialog(
    targetPinLength: Int,
    onPinUpdated: (newPin: String, targetLength: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var firstPin by remember(targetPinLength) { mutableStateOf<String?>(null) }
    var currentInput by remember(targetPinLength) { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    val mismatchText = stringResource(id = R.string.onboarding_pin_mismatch)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, LocalCanLockerColors.current.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("reset_pin_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (firstPin == null) {
                        stringResource(id = R.string.onboarding_create_pin_title, targetPinLength)
                    } else {
                        stringResource(id = R.string.onboarding_confirm_pin_title, targetPinLength)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                PinDotsIndicator(
                    pinLength = targetPinLength,
                    enteredCount = currentInput.length,
                    errorSignal = errorSignal
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(10.dp))

                TactilePinKeypad(
                    onDigitClick = { digit ->
                        if (currentInput.length < targetPinLength) {
                            errorMessage = null
                            val next = currentInput + digit
                            if (next.length == targetPinLength) {
                                val first = firstPin
                                if (first == null) {
                                    firstPin = next
                                    currentInput = ""
                                } else if (first == next) {
                                    onPinUpdated(next, targetPinLength)
                                } else {
                                    errorMessage = mismatchText
                                    errorSignal++
                                    currentInput = ""
                                }
                            } else {
                                currentInput = next
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (currentInput.isNotEmpty()) {
                            currentInput = currentInput.dropLast(1)
                        } else if (firstPin != null) {
                            firstPin = null
                        }
                    },
                    secondaryTextActionLabel = "Cancel",
                    onSecondaryTextAction = onDismiss
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    switchTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val extended = LocalCanLockerColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.testTag(switchTag)
            )
        }
    }
}

@Composable
private fun PermissionShortcutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val extended = LocalCanLockerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                id = if (granted) R.string.perm_granted else R.string.perm_required
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) extended.statusActive else extended.statusWarning
        )
        TextButton(onClick = onClick) {
            Text(text = stringResource(id = R.string.perm_grant_cta))
        }
    }
}

@Composable
private fun ThemeSwatchDot(bg: Color, accent: Color) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}
