package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.StudioTheme

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

@Immutable
data class StudioChromeStyle(
    val theme: StudioTheme,
    val titleBarStart: Color,
    val titleBarEnd: Color,
    val titleBarText: Color,
    val windowBorder: Color,
    val windowBorderWidth: Dp,
    val cornerRadius: Dp,
    val isRetroBevel: Boolean,
    val isMacTrafficLights: Boolean,
    val isGlassEffect: Boolean,
    val accentSuccess: Color,
    val accentWarning: Color,
    val terminalBackground: Color,
    val terminalText: Color
)

val LocalStudioChrome = staticCompositionLocalOf {
    StudioChromeStyle(
        theme = StudioTheme.SNAPVM_DARK,
        titleBarStart = Color(0xFF0F172A),
        titleBarEnd = Color(0xFF134E4A),
        titleBarText = Color(0xFFF8FAFC),
        windowBorder = Color(0xFF22D3EE).copy(alpha = 0.25f),
        windowBorderWidth = 1.dp,
        cornerRadius = 16.dp,
        isRetroBevel = false,
        isMacTrafficLights = false,
        isGlassEffect = false,
        accentSuccess = Color(0xFF10B981),
        accentWarning = Color(0xFFF59E0B),
        terminalBackground = Color(0xFF070B12),
        terminalText = Color(0xFF34D399)
    )
}

private val SnapVmDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF0E3A4A),
    onPrimaryContainer = Color(0xFFCFFAFE),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFF818CF8),
    onTertiary = Color(0xFF1E1B4B),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111A2E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF19243B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2B3B58),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519)
)

private val Windows95Colors: ColorScheme = lightColorScheme(
    primary = Color(0xFF000080),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1084D0),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF008080),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4D0C8),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFF800080),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFF008080),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFFC0C0C0),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFD4D0C8),
    onSurfaceVariant = Color(0xFF2B2B2B),
    outline = Color(0xFF808080),
    error = Color(0xFFAA0000),
    onError = Color(0xFFFFFFFF)
)

private val WindowsXpLunaColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF0054E3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E4FF),
    onPrimaryContainer = Color(0xFF002776),
    secondary = Color(0xFF3A9334),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8F3D4),
    onSecondaryContainer = Color(0xFF134410),
    tertiary = Color(0xFFE68A00),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFF5A7EDC),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFFECE9D8),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFE2DEC9),
    onSurfaceVariant = Color(0xFF42423D),
    outline = Color(0xFF7F9DB9),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF)
)

private val Windows7AeroColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF1E78C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE9FF),
    onPrimaryContainer = Color(0xFF0A325A),
    secondary = Color(0xFF0E9F6E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6F7EA),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFF4381C1),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFD6E9F8),
    onBackground = Color(0xFF0E1D2F),
    surface = Color(0xFFF0F7FD),
    onSurface = Color(0xFF0E1D2F),
    surfaceVariant = Color(0xFFE1EFFA),
    onSurfaceVariant = Color(0xFF334E68),
    outline = Color(0xFF8CBCE4),
    error = Color(0xFFD32F2F),
    onError = Color(0xFFFFFFFF)
)

private val Windows11Colors: ColorScheme = darkColorScheme(
    primary = Color(0xFF60CDFF),
    onPrimary = Color(0xFF003547),
    primaryContainer = Color(0xFF004C69),
    onPrimaryContainer = Color(0xFFC9EEFF),
    secondary = Color(0xFF6CCB5F),
    onSecondary = Color(0xFF0B3806),
    secondaryContainer = Color(0xFF1C5117),
    onSecondaryContainer = Color(0xFFD1F9CB),
    tertiary = Color(0xFFA890FE),
    onTertiary = Color(0xFF28195E),
    background = Color(0xFF1C1F26),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF252A34),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF2E3440),
    onSurfaceVariant = Color(0xFFBCC2CD),
    outline = Color(0xFF434C5E),
    error = Color(0xFFFF7A85),
    onError = Color(0xFF4F050B)
)

private val MacOsColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF002A5C),
    secondary = Color(0xFF34C759),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8F7E0),
    onSecondaryContainer = Color(0xFF0B4E1E),
    tertiary = Color(0xFF5856D6),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F3F7),
    onBackground = Color(0xFF1D1D1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFE7E9EF),
    onSurfaceVariant = Color(0xFF515154),
    outline = Color(0xFFC7C7CC),
    error = Color(0xFFFF3B30),
    onError = Color(0xFFFFFFFF)
)

private fun buildTypography(): Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

private fun chromeForTheme(theme: StudioTheme): StudioChromeStyle = when (theme) {
    StudioTheme.SNAPVM_DARK -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFF0F172A),
        titleBarEnd = Color(0xFF113A47),
        titleBarText = Color(0xFFF8FAFC),
        windowBorder = Color(0xFF22D3EE).copy(alpha = 0.30f),
        windowBorderWidth = 1.dp,
        cornerRadius = 16.dp,
        isRetroBevel = false,
        isMacTrafficLights = false,
        isGlassEffect = false,
        accentSuccess = Color(0xFF10B981),
        accentWarning = Color(0xFFF59E0B),
        terminalBackground = Color(0xFF060A12),
        terminalText = Color(0xFF34D399)
    )
    StudioTheme.WINDOWS_95 -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFF000080),
        titleBarEnd = Color(0xFF1084D0),
        titleBarText = Color(0xFFFFFFFF),
        windowBorder = Color(0xFF404040),
        windowBorderWidth = 2.dp,
        cornerRadius = 0.dp,
        isRetroBevel = true,
        isMacTrafficLights = false,
        isGlassEffect = false,
        accentSuccess = Color(0xFF008000),
        accentWarning = Color(0xFF808000),
        terminalBackground = Color(0xFF000000),
        terminalText = Color(0xFFC0C0C0)
    )
    StudioTheme.WINDOWS_XP_LUNA -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFF0058EE),
        titleBarEnd = Color(0xFF3593FF),
        titleBarText = Color(0xFFFFFFFF),
        windowBorder = Color(0xFF003DDC),
        windowBorderWidth = 2.dp,
        cornerRadius = 8.dp,
        isRetroBevel = false,
        isMacTrafficLights = false,
        isGlassEffect = false,
        accentSuccess = Color(0xFF3A9334),
        accentWarning = Color(0xFFE68A00),
        terminalBackground = Color(0xFF012456),
        terminalText = Color(0xFFEEEDF0)
    )
    StudioTheme.WINDOWS_7_AERO -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFFD5EAF9),
        titleBarEnd = Color(0xFFAAD2F0),
        titleBarText = Color(0xFF0E1D2F),
        windowBorder = Color(0xFF6BA6D6),
        windowBorderWidth = 1.5.dp,
        cornerRadius = 10.dp,
        isRetroBevel = false,
        isMacTrafficLights = false,
        isGlassEffect = true,
        accentSuccess = Color(0xFF0E9F6E),
        accentWarning = Color(0xFFD97706),
        terminalBackground = Color(0xFF0B1E36),
        terminalText = Color(0xFF7DD3FC)
    )
    StudioTheme.WINDOWS_11 -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFF252A34),
        titleBarEnd = Color(0xFF2B3240),
        titleBarText = Color(0xFFF3F4F6),
        windowBorder = Color(0xFF60CDFF).copy(alpha = 0.25f),
        windowBorderWidth = 1.dp,
        cornerRadius = 14.dp,
        isRetroBevel = false,
        isMacTrafficLights = false,
        isGlassEffect = true,
        accentSuccess = Color(0xFF6CCB5F),
        accentWarning = Color(0xFFFCE100),
        terminalBackground = Color(0xFF0C0C0C),
        terminalText = Color(0xFFCCCCCC)
    )
    StudioTheme.MACOS -> StudioChromeStyle(
        theme = theme,
        titleBarStart = Color(0xFFF5F5F7),
        titleBarEnd = Color(0xFFE9EAEE),
        titleBarText = Color(0xFF1D1D1F),
        windowBorder = Color(0xFFD1D1D6),
        windowBorderWidth = 1.dp,
        cornerRadius = 14.dp,
        isRetroBevel = false,
        isMacTrafficLights = true,
        isGlassEffect = true,
        accentSuccess = Color(0xFF34C759),
        accentWarning = Color(0xFFFF9F0A),
        terminalBackground = Color(0xFF161618),
        terminalText = Color(0xFF30D158)
    )
}

@Composable
fun SnapVmTheme(
    studioTheme: StudioTheme = StudioTheme.SNAPVM_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (studioTheme) {
        StudioTheme.SNAPVM_DARK -> SnapVmDarkColors
        StudioTheme.WINDOWS_95 -> Windows95Colors
        StudioTheme.WINDOWS_XP_LUNA -> WindowsXpLunaColors
        StudioTheme.WINDOWS_7_AERO -> Windows7AeroColors
        StudioTheme.WINDOWS_11 -> Windows11Colors
        StudioTheme.MACOS -> MacOsColors
    }

    val chrome = chromeForTheme(studioTheme)
    val radius = chrome.cornerRadius
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((radius / 3).coerceAtLeast(0.dp)),
        small = RoundedCornerShape((radius / 2).coerceAtLeast(0.dp)),
        medium = RoundedCornerShape(radius),
        large = RoundedCornerShape((radius + 4.dp).takeIf { radius > 0.dp } ?: 0.dp),
        extraLarge = RoundedCornerShape((radius + 8.dp).takeIf { radius > 0.dp } ?: 0.dp)
    )

    CompositionLocalProvider(LocalStudioChrome provides chrome) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(),
            shapes = shapes,
            content = content
        )
    }
}
