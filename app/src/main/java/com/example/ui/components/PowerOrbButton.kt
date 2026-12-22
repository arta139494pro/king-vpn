package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.VpnConnectionState
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.ConnectingAmber
import com.example.ui.theme.DisconnectingSlate
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalGlassTokens

@Composable
fun PowerOrbButton(
    state: VpnConnectionState,
    isPersian: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "orb_press"
    )

    val primaryAccent by animateColorAsState(
        targetValue = when (state) {
            VpnConnectionState.CONNECTED -> ConnectedEmerald
            VpnConnectionState.CONNECTING -> ConnectingAmber
            VpnConnectionState.DISCONNECTING -> DisconnectingSlate
            VpnConnectionState.ERROR -> ErrorCrimson
            VpnConnectionState.DISCONNECTED -> tokens.secondaryGlow
        },
        animationSpec = tween(420),
        label = "orb_accent"
    )

    val secondaryAccent by animateColorAsState(
        targetValue = when (state) {
            VpnConnectionState.CONNECTED -> tokens.accentGlow
            VpnConnectionState.CONNECTING -> tokens.accentGlow
            VpnConnectionState.DISCONNECTING -> tokens.secondaryGlow
            VpnConnectionState.ERROR -> Color(0xFFFF8A80)
            VpnConnectionState.DISCONNECTED -> tokens.accentGlow
        },
        animationSpec = tween(420),
        label = "orb_accent_secondary"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_anim")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == VpnConnectionState.CONNECTING || state == VpnConnectionState.DISCONNECTING) 1400 else 8000,
                easing = LinearEasing
            )
        ),
        label = "spin"
    )
    val breatheScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val statusLabel = state.label(isPersian)
    val actionHint = if (isPersian) {
        when (state) {
            VpnConnectionState.DISCONNECTED, VpnConnectionState.ERROR -> "برای اتصال لمس کنید"
            VpnConnectionState.CONNECTED -> "برای قطع اتصال لمس کنید"
            VpnConnectionState.CONNECTING -> "لطفاً صبر کنید..."
            VpnConnectionState.DISCONNECTING -> "در حال بستن تونل..."
        }
    } else {
        when (state) {
            VpnConnectionState.DISCONNECTED, VpnConnectionState.ERROR -> "Tap to connect"
            VpnConnectionState.CONNECTED -> "Tap to disconnect"
            VpnConnectionState.CONNECTING -> "Please wait..."
            VpnConnectionState.DISCONNECTING -> "Closing tunnel..."
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(226.dp)
                .scale(pressScale),
            contentAlignment = Alignment.Center
        ) {
            // Outer atmospheric glowing halo + animated orbital rings
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                // Outer bloom
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryAccent.copy(alpha = if (state == VpnConnectionState.CONNECTED) 0.34f else 0.22f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR * breatheScale
                    ),
                    radius = maxR * breatheScale,
                    center = center
                )

                // Outer subtle glass track
                drawCircle(
                    color = primaryAccent.copy(alpha = 0.20f),
                    radius = maxR * 0.87f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Animated orbital sweep arc
                rotate(degrees = spinAngle, pivot = center) {
                    val arcRadius = maxR * 0.87f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                secondaryAccent.copy(alpha = 0.85f),
                                primaryAccent,
                                Color.Transparent
                            ),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = if (state == VpnConnectionState.CONNECTING || state == VpnConnectionState.DISCONNECTING) 140f else 95f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Counter-rotating inner shimmer arc
                rotate(degrees = -spinAngle * 0.65f, pivot = center) {
                    val innerR = maxR * 0.77f
                    drawArc(
                        color = secondaryAccent.copy(alpha = 0.32f),
                        startAngle = 180f,
                        sweepAngle = 70f,
                        useCenter = false,
                        topLeft = Offset(center.x - innerR, center.y - innerR),
                        size = Size(innerR * 2f, innerR * 2f),
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Inner Liquid Glass tactile button sphere
            Box(
                modifier = Modifier
                    .size(158.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = CircleShape,
                        ambientColor = primaryAccent.copy(alpha = 0.55f),
                        spotColor = primaryAccent.copy(alpha = 0.55f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                primaryAccent.copy(alpha = 0.40f),
                                tokens.cardTop.copy(alpha = 0.94f),
                                tokens.backgroundBottom.copy(alpha = 0.98f)
                            ),
                            center = Offset(110f, 95f),
                            radius = 290f
                        )
                    )
                    .border(
                        width = 1.8.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.55f),
                                secondaryAccent.copy(alpha = 0.7f),
                                primaryAccent.copy(alpha = 0.35f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .semantics { contentDescription = "$statusLabel — $actionHint" }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = Color.White, bounded = true),
                        onClick = onClick
                    )
                    .testTag("power_connect_button"),
                contentAlignment = Alignment.Center
            ) {
                // Specular glass crescent at top of sphere
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.45f
                        ),
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.5f, size.height * 0.27f)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = when (state) {
                            VpnConnectionState.CONNECTED -> Icons.Rounded.VerifiedUser
                            VpnConnectionState.ERROR -> Icons.Rounded.WarningAmber
                            else -> Icons.Rounded.PowerSettingsNew
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = actionHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
