package com.omniplay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val KEY_GLASS_INTENSITY = "glass_intensity"

val GlassPink = Color(0xFFFA2D48)
val GlassPurple = Color(0xFF7C4DFF)
val GlassCyan = Color(0xFF00D4FF)
val GlassDeepBg = Color(0xFF06060C)

/**
 * iOS Liquid Glass Card / Panel Modifier
 * intensity: 0.0f (subtle dark) -> 1.0f (full glowing frosted liquid glass)
 */
fun Modifier.liquidGlass(
    intensity: Float,
    cornerRadius: Dp = 24.dp,
    tint: Color = Color.White
): Modifier {
    val g = intensity.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(cornerRadius)
    val topAlpha = 0.05f + (0.19f * g)
    val midAlpha = 0.03f + (0.09f * g)
    val botAlpha = 0.06f + (0.12f * g)
    val borderTop = 0.14f + (0.48f * g)
    val borderBot = 0.05f + (0.18f * g)

    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    tint.copy(alpha = topAlpha),
                    Color(0xFF161626).copy(alpha = 0.72f - (0.32f * g)),
                    tint.copy(alpha = botAlpha)
                )
            )
        )
        .background(
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = midAlpha),
                    Color.Transparent,
                    GlassCyan.copy(alpha = midAlpha * 0.5f)
                )
            )
        )
        .border(
            width = (0.8f + (0.7f * g)).dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = borderTop),
                    GlassCyan.copy(alpha = borderBot),
                    GlassPink.copy(alpha = borderBot * 0.8f)
                )
            ),
            shape = shape
        )
}

/**
 * Ambient Liquid Orbs Background (glows behind frosted glass panels)
 */
@Composable
fun LiquidBackdrop(
    intensity: Float,
    modifier: Modifier = Modifier
) {
    val g = intensity.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(GlassDeepBg)
    ) {
        val w = size.width
        val h = size.height
        val orbAlpha = 0.14f + (0.28f * g)

        // Top-left Apple Pink liquid orb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(GlassPink.copy(alpha = orbAlpha), Color.Transparent),
                center = Offset(w * 0.15f, h * 0.12f),
                radius = w * 0.75f
            ),
            radius = w * 0.75f,
            center = Offset(w * 0.15f, h * 0.12f)
        )

        // Mid-right Violet liquid orb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(GlassPurple.copy(alpha = orbAlpha * 0.9f), Color.Transparent),
                center = Offset(w * 0.9f, h * 0.48f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.9f, h * 0.48f)
        )

        // Bottom-left Cyan refraction orb (lights up the floating glass dock)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(GlassCyan.copy(alpha = orbAlpha * 0.75f), Color.Transparent),
                center = Offset(w * 0.25f, h * 0.92f),
                radius = w * 0.7f
            ),
            radius = w * 0.7f,
            center = Offset(w * 0.25f, h * 0.92f)
        )
    }
}

data class GlassNavItem(val label: String, val icon: ImageVector)

/**
 * Floating iOS-style Liquid Glass Bottom Tab Dock
 */
@Composable
fun LiquidGlassTabBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    intensity: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val g = intensity.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(intensity = (g + 0.15f).coerceAtMost(1f), cornerRadius = 32.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = selectedIndex == index
                val pillModifier = if (selected) {
                    Modifier
                        .weight(1f)
                        .liquidGlass(
                            intensity = (g + 0.2f).coerceAtMost(1f),
                            cornerRadius = 26.dp,
                            tint = GlassPink
                        )
                } else {
                    Modifier.weight(1f)
                }

                Column(
                    modifier = pillModifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (selected) Color.White else Color(0xFFB0B0C8),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        color = if (selected) Color.White else Color(0xFFA0A0B8),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
