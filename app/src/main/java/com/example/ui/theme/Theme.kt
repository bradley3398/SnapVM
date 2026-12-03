package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SnapVmDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = OnCyanPrimary,
    primaryContainer = CyanPrimaryContainer,
    onPrimaryContainer = CyanPrimary,
    secondary = EmeraldSecondary,
    onSecondary = OnEmeraldSecondary,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldSecondary,
    tertiary = PurpleTertiary,
    onTertiary = HypervisorBackground,
    tertiaryContainer = PurpleContainer,
    onTertiaryContainer = PurpleTertiary,
    background = HypervisorBackground,
    onBackground = TextPrimary,
    surface = HypervisorSurface,
    onSurface = TextPrimary,
    surfaceVariant = HypervisorSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = BorderOutline,
    error = CoralError,
    onError = HypervisorBackground
)

private val UbuntuYaruColorScheme = darkColorScheme(
    primary = UbuntuPrimary,
    onPrimary = Color(0xFF210700),
    primaryContainer = UbuntuPrimaryContainer,
    onPrimaryContainer = UbuntuPrimary,
    secondary = UbuntuSecondary,
    onSecondary = Color(0xFF002107),
    secondaryContainer = UbuntuSecondaryContainer,
    onSecondaryContainer = UbuntuSecondary,
    tertiary = UbuntuTertiary,
    onTertiary = UbuntuBackground,
    tertiaryContainer = UbuntuSurfaceVariant,
    onTertiaryContainer = TextPrimary,
    background = UbuntuBackground,
    onBackground = TextPrimary,
    surface = UbuntuSurface,
    onSurface = TextPrimary,
    surfaceVariant = UbuntuSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = UbuntuOutline,
    error = CoralError,
    onError = UbuntuBackground
)

private val Windows11FluentColorScheme = darkColorScheme(
    primary = Win11Primary,
    onPrimary = Color(0xFF001E33),
    primaryContainer = Win11PrimaryContainer,
    onPrimaryContainer = Win11Primary,
    secondary = Win11Secondary,
    onSecondary = Color(0xFF002116),
    secondaryContainer = Win11SecondaryContainer,
    onSecondaryContainer = Win11Secondary,
    tertiary = Win11Tertiary,
    onTertiary = Win11Background,
    tertiaryContainer = Win11SurfaceVariant,
    onTertiaryContainer = Win11Tertiary,
    background = Win11Background,
    onBackground = TextPrimary,
    surface = Win11Surface,
    onSurface = TextPrimary,
    surfaceVariant = Win11SurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = Win11Outline,
    error = CoralError,
    onError = Win11Background
)

private val MacOsAquaColorScheme = darkColorScheme(
    primary = MacAquaPrimary,
    onPrimary = Color(0xFF001938),
    primaryContainer = MacAquaPrimaryContainer,
    onPrimaryContainer = MacAquaPrimary,
    secondary = MacAquaSecondary,
    onSecondary = Color(0xFF002109),
    secondaryContainer = MacAquaSecondaryContainer,
    onSecondaryContainer = MacAquaSecondary,
    tertiary = MacAquaTertiary,
    onTertiary = MacAquaBackground,
    tertiaryContainer = MacAquaSurfaceVariant,
    onTertiaryContainer = MacAquaTertiary,
    background = MacAquaBackground,
    onBackground = TextPrimary,
    surface = MacAquaSurface,
    onSurface = TextPrimary,
    surfaceVariant = MacAquaSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = MacAquaOutline,
    error = CoralError,
    onError = MacAquaBackground
)

private val KaliMatrixColorScheme = darkColorScheme(
    primary = MatrixPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = MatrixPrimaryContainer,
    onPrimaryContainer = MatrixSecondary,
    secondary = MatrixSecondary,
    onSecondary = Color(0xFF001F24),
    secondaryContainer = MatrixSecondaryContainer,
    onSecondaryContainer = MatrixSecondary,
    tertiary = MatrixTertiary,
    onTertiary = MatrixBackground,
    tertiaryContainer = MatrixSurfaceVariant,
    onTertiaryContainer = MatrixTertiary,
    background = MatrixBackground,
    onBackground = TextPrimary,
    surface = MatrixSurface,
    onSurface = TextPrimary,
    surfaceVariant = MatrixSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = MatrixOutline,
    error = CoralError,
    onError = MatrixBackground
)

val LocalOsVisualTheme = androidx.compose.runtime.staticCompositionLocalOf { OsVisualTheme.SNAPVM_CYBER }

fun colorSchemeForOsTheme(osTheme: OsVisualTheme): ColorScheme {
    return when (osTheme) {
        OsVisualTheme.SNAPVM_CYBER -> SnapVmDarkColorScheme
        OsVisualTheme.UBUNTU_YARU -> UbuntuYaruColorScheme
        OsVisualTheme.WINDOWS_11_FLUENT -> Windows11FluentColorScheme
        OsVisualTheme.MACOS_AQUA -> MacOsAquaColorScheme
        OsVisualTheme.KALI_MATRIX -> KaliMatrixColorScheme
    }
}

@Composable
fun MyApplicationTheme(
    osTheme: OsVisualTheme = OsVisualTheme.SNAPVM_CYBER,
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalOsVisualTheme provides osTheme) {
        MaterialTheme(
            colorScheme = colorSchemeForOsTheme(osTheme),
            typography = Typography,
            content = content
        )
    }
}
