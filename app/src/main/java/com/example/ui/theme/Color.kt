package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Default: SnapVM Cyber (Deep Carbon & Snapdragon Oryon Blue-Green Hypervisor Palette)
val HypervisorBackground = Color(0xFF0A0E17)
val HypervisorSurface = Color(0xFF121826)
val HypervisorSurfaceVariant = Color(0xFF1A2234)
val HypervisorSurfaceElevated = Color(0xFF212B42)

val CyanPrimary = Color(0xFF00E5FF)
val CyanPrimaryContainer = Color(0xFF003B46)
val OnCyanPrimary = Color(0xFF001F25)

val EmeraldSecondary = Color(0xFF00E676)
val EmeraldContainer = Color(0xFF003D1E)
val OnEmeraldSecondary = Color(0xFF00210E)

val PurpleTertiary = Color(0xFFB388FF)
val PurpleContainer = Color(0xFF2E1A5B)

val AmberWarning = Color(0xFFFFAB00)
val CoralError = Color(0xFFFF5252)

val TextPrimary = Color(0xFFF0F4F8)
val TextSecondary = Color(0xFF94A3B8)
val BorderOutline = Color(0xFF2A364F)

// Ubuntu Linux (True Canonical Aubergine Dark & Yaru Orange)
val UbuntuBackground = Color(0xFF2C001E)
val UbuntuSurface = Color(0xFF380C2A)
val UbuntuSurfaceVariant = Color(0xFF471637)
val UbuntuPrimary = Color(0xFFE95420)
val UbuntuPrimaryContainer = Color(0xFF692007)
val UbuntuSecondary = Color(0xFF38B44A)
val UbuntuSecondaryContainer = Color(0xFF104218)
val UbuntuTertiary = Color(0xFF77216F)
val UbuntuOutline = Color(0xFF632B52)

// Windows 11 ARM Fluent (True Windows 11 Dark Mica & Fluent Sky Blue)
val Win11Background = Color(0xFF1C1C1C)
val Win11Surface = Color(0xFF272727)
val Win11SurfaceVariant = Color(0xFF323232)
val Win11Primary = Color(0xFF60CDFF)
val Win11PrimaryContainer = Color(0xFF00456B)
val Win11Secondary = Color(0xFF6CCB5F)
val Win11SecondaryContainer = Color(0xFF1B4B17)
val Win11Tertiary = Color(0xFFA6A6A6)
val Win11Outline = Color(0xFF454545)

// macOS Darwin Sequoia/Sonoma (True macOS Space Dark Window & Apple Aqua)
val MacAquaBackground = Color(0xFF1E1E1E)
val MacAquaSurface = Color(0xFF28282B)
val MacAquaSurfaceVariant = Color(0xFF343439)
val MacAquaPrimary = Color(0xFF0A84FF)
val MacAquaPrimaryContainer = Color(0xFF003875)
val MacAquaSecondary = Color(0xFF30D158)
val MacAquaSecondaryContainer = Color(0xFF0C471B)
val MacAquaTertiary = Color(0xFFFF9F0A)
val MacAquaOutline = Color(0xFF444449)

// Kali Linux Dragon (Official Kali Midnight Slate, Dragon Blue & Neon Cyan)
val MatrixBackground = Color(0xFF0B0E14)
val MatrixSurface = Color(0xFF131924)
val MatrixSurfaceVariant = Color(0xFF1C2536)
val MatrixPrimary = Color(0xFF367BF0)
val MatrixPrimaryContainer = Color(0xFF0F2D63)
val MatrixSecondary = Color(0xFF00D4FF)
val MatrixSecondaryContainer = Color(0xFF003B4A)
val MatrixTertiary = Color(0xFF00FF66)
val MatrixOutline = Color(0xFF2A364F)

enum class OsVisualTheme(
    val id: String,
    val label: String,
    val badge: String,
    val accentHex: Long
) {
    SNAPVM_CYBER("SNAPVM_CYBER", "SnapVM Cyber", "Carbon & Cyan", 0xFF00E5FF),
    UBUNTU_YARU("UBUNTU_YARU", "Ubuntu 24.04", "Yaru Aubergine", 0xFFE95420),
    WINDOWS_11_FLUENT("WINDOWS_11_FLUENT", "Windows 11", "Mica Fluent Blue", 0xFF60CDFF),
    MACOS_AQUA("MACOS_AQUA", "macOS Sequoia", "Space Dark & Aqua", 0xFF0A84FF),
    KALI_MATRIX("KALI_MATRIX", "Kali Linux", "Dragon Blue & Cyan", 0xFF367BF0);

    companion object {
        fun fromId(id: String?): OsVisualTheme {
            return entries.firstOrNull { it.id == id } ?: SNAPVM_CYBER
        }
    }
}
