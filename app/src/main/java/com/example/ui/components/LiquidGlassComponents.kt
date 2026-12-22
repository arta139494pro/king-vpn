package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.VpnConnectionState
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.ConnectingAmber
import com.example.ui.theme.DisconnectingSlate
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens

@Composable
fun LiquidBackground(
    connectionState: VpnConnectionState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val pulse by rememberInfiniteTransition(label = "bg_pulse").animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val ambientColor by animateColorAsState(
        targetValue = when (connectionState) {
            VpnConnectionState.CONNECTED -> ConnectedEmerald.copy(alpha = 0.16f)
            VpnConnectionState.CONNECTING -> ConnectingAmber.copy(alpha = 0.14f)
            VpnConnectionState.ERROR -> ErrorCrimson.copy(alpha = 0.16f)
            VpnConnectionState.DISCONNECTING -> DisconnectingSlate.copy(alpha = 0.12f)
            VpnConnectionState.DISCONNECTED -> tokens.secondaryGlow.copy(alpha = 0.14f)
        },
        animationSpec = tween(550),
        label = "ambient_color"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tokens.backgroundTop, tokens.backgroundBottom)
                )
            )
    ) {
        if (tokens.showWallpaper) {
            Image(
                painter = painterResource(id = R.drawable.img_liquid_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.56f,
                modifier = Modifier.fillMaxSize()
            )
            // Theme-reactive color veil so all 8 palettes dramatically transform the glass canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                tokens.wallpaperTint,
                                tokens.backgroundBottom.copy(alpha = 0.52f)
                            )
                        )
                    )
            )
        }

        // Dynamic radial glass aura responding to real tunnel state
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.72f * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ambientColor, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.34f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(size.width * 0.5f, size.height * 0.34f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.accentGlow.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.85f),
                    radius = size.minDimension * 0.55f
                ),
                radius = size.minDimension * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.85f)
            )
        }

        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    borderHighlight: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            borderHighlight ?: tokens.borderTop,
            tokens.borderBottom,
            (borderHighlight ?: tokens.accentGlow).copy(alpha = 0.16f)
        )
    )
    val fillBrush = Brush.linearGradient(
        colors = listOf(
            tokens.cardTop,
            tokens.cardBottom
        )
    )

    val interactiveMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = tokens.accentGlow),
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = tokens.secondaryGlow.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(fillBrush)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(interactiveMod)
    ) {
        // Subtle specular top glass reflection line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.28f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun RoyalCrownLogo(
    modifier: Modifier = Modifier,
    showSubtitle: Boolean = true,
    isPersian: Boolean = true
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = tokens.accentGlow,
                    spotColor = tokens.secondaryGlow
                )
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(tokens.accentGlow.copy(alpha = 0.7f), tokens.secondaryGlow.copy(alpha = 0.2f))
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_king_vpn_logo),
                contentDescription = "KING VPN Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = "KING VPN",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (showSubtitle) {
                Text(
                    text = if (isPersian) "اتصال امن و رمزنگاری‌شده" else "Encrypted Tunnel Client",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accentGlow.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
fun ProtocolBadge(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.secondary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

data class NavBarItemData(
    val route: String,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector,
    val testTag: String
)

@Composable
fun GlassBottomBar(
    items: List<NavBarItemData>,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = tokens.secondaryGlow.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.7f)
                )
                .clip(RoundedCornerShape(28.dp))
                .background(tokens.navBarSurface)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            tokens.borderTop,
                            Color.White.copy(alpha = 0.08f),
                            tokens.borderBottom
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                val bgColor by animateColorAsState(
                    targetValue = if (selected) tokens.secondaryGlow.copy(alpha = 0.26f) else Color.Transparent,
                    animationSpec = spring(stiffness = 500f),
                    label = "nav_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) tokens.accentGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "nav_fg"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(bgColor)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) tokens.accentGlow.copy(alpha = 0.42f) else Color.Transparent,
                            shape = RoundedCornerShape(22.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = tokens.accentGlow),
                            onClick = { onSelect(item.route) }
                        )
                        .testTag(item.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) item.iconSelected else item.iconUnselected,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .shadow(6.dp, CircleShape, ambientColor = color, spotColor = color)
            .clip(CircleShape)
            .background(color)
    )
}
