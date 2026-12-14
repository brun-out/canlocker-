package com.example.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.InteractiveCanLockerLogo
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.TactilePinKeypad
import com.example.ui.theme.LocalCanLockerColors
import com.example.util.PermissionStatus

private enum class OnboardingPhase {
    PIN_SETUP,
    PERMISSIONS_SETUP
}

@Composable
fun OnboardingScreen(
    initialHasPin: Boolean,
    initialPinLength: Int,
    isBiometricAvailable: Boolean,
    permissionStatus: PermissionStatus,
    onSavePin: (pin: String, pinLength: Int, biometricEnabled: Boolean) -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onFinishOnboarding: () -> Unit
) {
    var phase by remember(initialHasPin) {
        mutableStateOf(if (initialHasPin) OnboardingPhase.PERMISSIONS_SETUP else OnboardingPhase.PIN_SETUP)
    }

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
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            InteractiveCanLockerLogo(
                size = 76.dp,
                modifier = Modifier.testTag("onboarding_logo")
            )
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Text(
                    text = if (phase == OnboardingPhase.PIN_SETUP) {
                        stringResource(id = R.string.onboarding_step_pin)
                    } else {
                        stringResource(id = R.string.onboarding_step_permissions)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = phase,
                label = "onboarding_phase_transition"
            ) { currentPhase ->
                when (currentPhase) {
                    OnboardingPhase.PIN_SETUP -> {
                        PinSetupStep(
                            initialPinLength = initialPinLength,
                            isBiometricAvailable = isBiometricAvailable,
                            onPinConfirmed = { pin, length, biometric ->
                                onSavePin(pin, length, biometric)
                                phase = OnboardingPhase.PERMISSIONS_SETUP
                            }
                        )
                    }

                    OnboardingPhase.PERMISSIONS_SETUP -> {
                        PermissionsSetupStep(
                            permissionStatus = permissionStatus,
                            onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                            onOpenOverlaySettings = onOpenOverlaySettings,
                            onFinish = onFinishOnboarding
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinSetupStep(
    initialPinLength: Int,
    isBiometricAvailable: Boolean,
    onPinConfirmed: (pin: String, length: Int, biometricEnabled: Boolean) -> Unit
) {
    var selectedLength by remember { mutableIntStateOf(if (initialPinLength == 6) 6 else 4) }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var currentInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorSignal by remember { mutableIntStateOf(0) }
    var biometricEnabled by remember { mutableStateOf(isBiometricAvailable) }

    val mismatchText = stringResource(id = R.string.onboarding_pin_mismatch)
    val isConfirming = firstPin != null

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isConfirming) {
                stringResource(id = R.string.onboarding_confirm_pin_title, selectedLength)
            } else {
                stringResource(id = R.string.onboarding_create_pin_title, selectedLength)
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(id = R.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(4, 6).forEachIndexed { index, lengthOption ->
                SegmentedButton(
                    selected = selectedLength == lengthOption,
                    onClick = {
                        selectedLength = lengthOption
                        firstPin = null
                        currentInput = ""
                        errorMessage = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    modifier = Modifier.testTag("onboarding_pin_length_$lengthOption")
                ) {
                    Text(
                        text = if (lengthOption == 4) {
                            stringResource(id = R.string.pin_4_digits)
                        } else {
                            stringResource(id = R.string.pin_6_digits)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        PinDotsIndicator(
            pinLength = selectedLength,
            enteredCount = currentInput.length,
            errorSignal = errorSignal
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = errorMessage ?: " ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        TactilePinKeypad(
            onDigitClick = { digit ->
                if (currentInput.length < selectedLength) {
                    errorMessage = null
                    val next = currentInput + digit
                    if (next.length == selectedLength) {
                        val existingFirst = firstPin
                        if (existingFirst == null) {
                            firstPin = next
                            currentInput = ""
                        } else if (existingFirst == next) {
                            onPinConfirmed(next, selectedLength, biometricEnabled)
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
                    errorMessage = null
                }
            }
        )

        Spacer(modifier = Modifier.height(18.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalCanLockerColors.current.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.onboarding_biometric_opt_in),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isBiometricAvailable) {
                        Text(
                            text = stringResource(id = R.string.onboarding_biometric_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = biometricEnabled && isBiometricAvailable,
                    onCheckedChange = { biometricEnabled = it },
                    enabled = isBiometricAvailable,
                    modifier = Modifier.testTag("onboarding_biometric_switch")
                )
            }
        }
    }
}

@Composable
private fun PermissionsSetupStep(
    permissionStatus: PermissionStatus,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onFinish: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(id = R.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        PermissionGuideCard(
            icon = Icons.Rounded.QueryStats,
            title = stringResource(id = R.string.perm_usage_title),
            description = stringResource(id = R.string.perm_usage_desc),
            isGranted = permissionStatus.hasUsageAccess,
            buttonTag = "grant_usage_access_button",
            onGrantClick = onOpenUsageAccessSettings
        )

        Spacer(modifier = Modifier.height(14.dp))

        PermissionGuideCard(
            icon = Icons.Rounded.Layers,
            title = stringResource(id = R.string.perm_overlay_title),
            description = stringResource(id = R.string.perm_overlay_desc),
            isGranted = permissionStatus.hasOverlayPermission,
            buttonTag = "grant_overlay_button",
            onGrantClick = onOpenOverlaySettings
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onFinish,
            enabled = permissionStatus.allGranted,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("onboarding_finish_button")
        ) {
            Icon(imageVector = Icons.Rounded.Shield, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(id = R.string.onboarding_finish),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (!permissionStatus.allGranted) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onFinish,
                modifier = Modifier.testTag("onboarding_skip_button")
            ) {
                Text(
                    text = stringResource(id = R.string.onboarding_skip_for_now),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PermissionGuideCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    buttonTag: String,
    onGrantClick: () -> Unit
) {
    val extended = LocalCanLockerColors.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.2.dp,
            color = if (isGranted) extended.statusActive else extended.cardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isGranted) {
                    extended.statusActiveContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (isGranted) {
                            extended.statusActive
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = extended.statusActiveContainer
                ) {
                    Text(
                        text = stringResource(id = R.string.perm_granted),
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.statusActive,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onGrantClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag(buttonTag)
                ) {
                    Text(text = stringResource(id = R.string.perm_grant_cta))
                }
            }
        }
    }
}
