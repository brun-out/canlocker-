package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalCanLockerColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Renders the 30-degree tilted Can Locker emblem with a smooth coroutine-driven
 * physics spring/shake animation whenever tapped.
 */
@Composable
fun InteractiveCanLockerLogo(
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    onLogoTapped: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val rotation = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val shakeX = remember { Animatable(0f) }
    val activeAnimJob = remember { mutableListOf<Job>() }

    Box(
        modifier = modifier
            .size(size)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                rotationZ = rotation.value
                scaleX = scale.value
                scaleY = scale.value
                translationX = shakeX.value
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                activeAnimJob.forEach { it.cancel() }
                activeAnimJob.clear()
                activeAnimJob += scope.launch {
                    launch {
                        scale.snapTo(0.88f)
                        scale.animateTo(
                            targetValue = 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    launch {
                        rotation.snapTo(-16f)
                        rotation.animateTo(
                            targetValue = 12f,
                            animationSpec = tween(durationMillis = 75)
                        )
                        rotation.animateTo(
                            targetValue = -8f,
                            animationSpec = tween(durationMillis = 70)
                        )
                        rotation.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    launch {
                        shakeX.snapTo(-6f)
                        shakeX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.25f,
                                stiffness = Spring.StiffnessHigh
                            )
                        )
                    }
                }
                onLogoTapped?.invoke()
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_can_locker_logo),
            contentDescription = stringResource(id = R.string.logo_content_description),
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun PinDotsIndicator(
    pinLength: Int,
    enteredCount: Int,
    errorSignal: Int,
    modifier: Modifier = Modifier
) {
    val shakeOffset = remember { Animatable(0f) }
    val extended = LocalCanLockerColors.current

    LaunchedEffect(errorSignal) {
        if (errorSignal > 0) {
            val sequence = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
            for (target in sequence) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 38))
            }
        }
    }

    Row(
        modifier = modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pinLength) { index ->
            val filled = index < enteredCount
            val dotScale by animateFloatAsState(
                targetValue = if (filled) 1.18f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "pin_dot_scale"
            )
            val fillColor by animateColorAsState(
                targetValue = if (filled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                animationSpec = tween(durationMillis = 140),
                label = "pin_dot_color"
            )
            Box(
                modifier = Modifier
                    .size(if (pinLength == 6) 16.dp else 18.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(
                        width = 1.5.dp,
                        color = if (filled) MaterialTheme.colorScheme.onBackground else extended.cardBorder,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
fun TactilePinKeypad(
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    showBiometricButton: Boolean = false,
    onBiometricClick: (() -> Unit)? = null,
    secondaryTextActionLabel: String? = null,
    onSecondaryTextAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9")
    )

    Column(
        modifier = modifier.widthIn(max = 310.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { rowDigits ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowDigits.forEach { digit ->
                    PinDigitKey(
                        digit = digit,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigitClick(digit)
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(68.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    showBiometricButton && onBiometricClick != null -> {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onBiometricClick()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, LocalCanLockerColors.current.cardBorder),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("pin_biometric_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = stringResource(id = R.string.overlay_use_biometrics),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    secondaryTextActionLabel != null && onSecondaryTextAction != null -> {
                        Surface(
                            onClick = onSecondaryTextAction,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("pin_secondary_action_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = secondaryTextActionLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            PinDigitKey(
                digit = "0",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigitClick("0")
                }
            )

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackspaceClick()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("pin_backspace_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = stringResource(id = R.string.overlay_backspace),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PinDigitKey(
    digit: String,
    onClick: () -> Unit
) {
    val extended = LocalCanLockerColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, extended.cardBorder),
        tonalElevation = 1.dp,
        modifier = Modifier
            .size(68.dp)
            .testTag("pin_digit_$digit")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
