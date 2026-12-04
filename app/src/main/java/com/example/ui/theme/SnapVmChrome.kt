package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun SnapVmThemeTokens.cardShape(): RoundedCornerShape = RoundedCornerShape(
    topStart = cardTopCornerRadius,
    topEnd = cardTopCornerRadius,
    bottomStart = cardBottomCornerRadius,
    bottomEnd = cardBottomCornerRadius
)

fun SnapVmThemeTokens.nestedPanelShape(): RoundedCornerShape {
    val radius = when {
        hasWin95Bevel -> 0.dp
        cardTopCornerRadius <= 6.dp -> 4.dp
        else -> (cardTopCornerRadius - 4.dp).coerceAtLeast(4.dp)
    }
    return RoundedCornerShape(radius)
}

fun SnapVmThemeTokens.buttonShape(): RoundedCornerShape = RoundedCornerShape(buttonCornerRadius)

/**
 * Applies authentic True OS card surface chrome:
 * - Windows 95 Classic: 0.dp corners, #C0C0C0 surface, classic 3D beveled borders (white top/left, #808080/#404040 bottom/right).
 * - Windows XP Luna: 6.dp top / 0.dp bottom corners, #ECE9D8 warm beige surface, crisp Luna blue frame.
 * - Windows 7 Aero Glass: 8.dp translucent frosted glass card, 1.dp white specular inner border, #38BDF8 cyan glass glow.
 * - Windows 11 Fluent (Mica Dark): #2C2C2C elevated card with 1.dp hairline border and 8.dp corners.
 * - macOS Dark: #1E1E1E graphite surface with 10.dp corners.
 * - SnapVM Studio: Deep #101720 surface with subtle cyan/emerald glowing border.
 */
fun Modifier.snapVmCardChrome(
    tokens: SnapVmThemeTokens,
    containerColor: Color = tokens.cardContainerColor,
    isHighlighted: Boolean = false,
    isError: Boolean = false
): Modifier {
    val shape = tokens.cardShape()
    val primaryBorderColor = when {
        isError -> Color(0xFFFF5252)
        isHighlighted -> tokens.secondaryAccent.copy(alpha = 0.85f)
        else -> tokens.borderColor
    }
    val glowAlpha = if (isHighlighted) 0.45f else 0.24f

    return this
        .clip(shape)
        .background(containerColor)
        .then(
            if (tokens.hasWin95Bevel) {
                Modifier.drawWithContent {
                    drawContent()
                    val strokePx = 1.5.dp.toPx()
                    val insetPx = strokePx
                    // Outer highlight (top & left = white)
                    drawLine(
                        color = tokens.bevelLightColor,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = strokePx
                    )
                    drawLine(
                        color = tokens.bevelLightColor,
                        start = Offset(0f, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = strokePx
                    )
                    // Outer dark shadow (bottom & right = #404040)
                    drawLine(
                        color = tokens.bevelDarkShadowColor,
                        start = Offset(0f, size.height - strokePx / 2f),
                        end = Offset(size.width, size.height - strokePx / 2f),
                        strokeWidth = strokePx
                    )
                    drawLine(
                        color = tokens.bevelDarkShadowColor,
                        start = Offset(size.width - strokePx / 2f, 0f),
                        end = Offset(size.width - strokePx / 2f, size.height),
                        strokeWidth = strokePx
                    )
                    // Inner medium shadow (bottom & right = #808080)
                    drawLine(
                        color = tokens.bevelShadowColor,
                        start = Offset(insetPx, size.height - insetPx - strokePx / 2f),
                        end = Offset(size.width - insetPx, size.height - insetPx - strokePx / 2f),
                        strokeWidth = strokePx
                    )
                    drawLine(
                        color = tokens.bevelShadowColor,
                        start = Offset(size.width - insetPx - strokePx / 2f, insetPx),
                        end = Offset(size.width - insetPx - strokePx / 2f, size.height - insetPx),
                        strokeWidth = strokePx
                    )
                    if (isHighlighted || isError) {
                        drawRect(
                            color = primaryBorderColor,
                            topLeft = Offset(insetPx * 1.5f, insetPx * 1.5f),
                            size = Size(size.width - insetPx * 3f, size.height - insetPx * 3f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            } else if (tokens.isAeroGlass) {
                Modifier
                    .border(width = 1.dp, color = primaryBorderColor, shape = shape)
                    .drawWithContent {
                        drawContent()
                        val cornerPx = tokens.cardTopCornerRadius.toPx()
                        val inset = 1.2.dp.toPx()
                        // Subtle 1.dp white specular inner border
                        drawRoundRect(
                            color = tokens.specularInnerBorderColor,
                            topLeft = Offset(inset, inset),
                            size = Size((size.width - inset * 2f).coerceAtLeast(1f), (size.height - inset * 2f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius((cornerPx - inset).coerceAtLeast(0f)),
                            style = Stroke(width = 1.dp.toPx())
                        )
                        // Subtle cyan glass glow rim
                        drawRoundRect(
                            color = tokens.glowBorderColor.copy(alpha = glowAlpha),
                            topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                            size = Size((size.width - 1.dp.toPx()).coerceAtLeast(1f), (size.height - 1.dp.toPx()).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(cornerPx),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
            } else if (tokens.theme == OsVisualTheme.SNAPVM_CYBER) {
                Modifier
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                if (isError) Color(0xFFFF5252) else tokens.primaryAccent.copy(alpha = 0.65f),
                                if (isHighlighted) tokens.secondaryAccent.copy(alpha = 0.85f) else tokens.secondaryAccent.copy(alpha = 0.4f)
                            )
                        ),
                        shape = shape
                    )
                    .drawWithContent {
                        drawContent()
                        val cornerPx = tokens.cardTopCornerRadius.toPx()
                        drawRoundRect(
                            color = tokens.glowBorderColor.copy(alpha = glowAlpha),
                            cornerRadius = CornerRadius(cornerPx),
                            style = Stroke(width = 2.2.dp.toPx())
                        )
                    }
            } else {
                Modifier.border(width = tokens.borderWidth, color = primaryBorderColor, shape = shape)
            }
        )
}

@Composable
fun SnapVmWindowHeaderStrip(
    title: String,
    tokens: SnapVmThemeTokens,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    when (tokens.theme) {
        OsVisualTheme.WINDOWS_95_CLASSIC -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(tokens.headerGradientColors))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.onHeaderText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Win95CaptionButton("_")
                    Win95CaptionButton("□")
                    Win95CaptionButton("×")
                }
            }
        }

        OsVisualTheme.WINDOWS_XP_LUNA -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(tokens.headerGradientColors))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.onHeaderText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        OsVisualTheme.WINDOWS_7_AERO -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(tokens.headerGradientColors))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onHeaderText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primaryAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        OsVisualTheme.WINDOWS_11_FLUENT -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(tokens.primaryAccent)
            )
        }

        OsVisualTheme.MACOS_AQUA -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(tokens.elevatedSurfaceColor)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MacTrafficLightDots()
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = subtitle ?: title,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OsVisualTheme.UBUNTU_YARU -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(tokens.headerSolidColor)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(tokens.primaryAccent))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primaryAccent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OsVisualTheme.KALI_MATRIX -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .background(tokens.headerSolidColor)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = tokens.secondaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OsVisualTheme.SNAPVM_CYBER -> Unit
    }
}

@Composable
fun MacTrafficLightDots(
    dotSize: Dp = 9.dp,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(modifier = Modifier.size(dotSize).clip(CircleShape).background(Color(0xFFFF5F57)))
        Box(modifier = Modifier.size(dotSize).clip(CircleShape).background(Color(0xFFFEBC2E)))
        Box(modifier = Modifier.size(dotSize).clip(CircleShape).background(Color(0xFF28C840)))
    }
}

@Composable
private fun Win95CaptionButton(glyph: String) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .background(Win95Surface)
            .border(1.dp, Win95DarkShadow),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.labelSmall,
            color = Win95TextBlack,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun snapVmPrimaryButtonColors(tokens: SnapVmThemeTokens): ButtonColors {
    return ButtonDefaults.buttonColors(
        containerColor = tokens.primaryActionContainer,
        contentColor = tokens.primaryActionContent
    )
}

fun snapVmButtonContentPadding(): PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
