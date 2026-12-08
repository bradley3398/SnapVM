package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudioPreferences
import com.example.model.HostTelemetry
import com.example.model.StudioTheme
import com.example.ui.components.MetricBarRow
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioWindowCard
import com.example.ui.theme.LocalStudioChrome
import java.util.Locale

@Composable
fun TelemetryAndThemesScreen(
    telemetry: HostTelemetry,
    studioPrefs: StudioPreferences,
    onSelectTheme: (StudioTheme) -> Unit,
    onToggleDefaultBigLittle: (Boolean) -> Unit,
    onToggleDefaultUfs: (Boolean) -> Unit,
    onToggleDefaultTcg: (Boolean) -> Unit,
    onSelectTargetFps: (Int) -> Unit,
    onToggleTurboRgb565: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleSustainedPerf: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalStudioChrome.current
    val usedRamMb = (telemetry.totalRamMb - telemetry.availableRamMb).coerceAtLeast(0L)
    val usedStorageGb = (telemetry.totalStorageGb - telemetry.availableStorageGb).coerceAtLeast(0f)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioWindowCard(
                title = "Host Silicon & Alignment Telemetry",
                subtitle = "${telemetry.deviceModel} • Android ${telemetry.androidVersion} (API ${telemetry.sdkInt})",
                trailingAction = {
                    StudioBadge(
                        text = "${telemetry.pageSizeBytes / 1024} KB Page",
                        containerColor = if (telemetry.is16KbAligned) chrome.accentSuccess.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (telemetry.is16KbAligned) chrome.accentSuccess else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioBadge(text = telemetry.socName)
                    StudioBadge(text = telemetry.primaryAbi)
                    StudioBadge(text = "${telemetry.logicalCores} Logical Cores")
                }

                Spacer(modifier = Modifier.height(14.dp))

                MetricBarRow(
                    label = "Host RAM Usage",
                    valueText = "$usedRamMb / ${telemetry.totalRamMb} MB",
                    fraction = usedRamMb.toFloat() / telemetry.totalRamMb.coerceAtLeast(1L),
                    barColor = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                MetricBarRow(
                    label = "Internal UFS Storage",
                    valueText = String.format(
                        Locale.US,
                        "%.1f / %.1f GB",
                        usedStorageGb,
                        telemetry.totalStorageGb
                    ),
                    fraction = usedStorageGb / telemetry.totalStorageGb.coerceAtLeast(1f),
                    barColor = MaterialTheme.colorScheme.secondary
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "CPU Cluster & Core Frequency Map",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    telemetry.cores.forEach { core ->
                        val label = "CPU ${core.coreIndex} (${core.cluster})"
                        val freqText = if (core.maxMhz > 0) {
                            "${core.currentMhz} / ${core.maxMhz} MHz"
                        } else {
                            "Active"
                        }
                        val frac = if (core.maxMhz > 0) {
                            core.currentMhz.toFloat() / core.maxMhz.toFloat()
                        } else {
                            0.55f
                        }
                        MetricBarRow(
                            label = label,
                            valueText = freqText,
                            fraction = frac,
                            barColor = when (core.cluster) {
                                "Prime" -> MaterialTheme.colorScheme.tertiary
                                "Performance" -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondary
                            }
                        )
                    }
                }
            }
        }

        item {
            StudioWindowCard(
                title = "Engine Optimization Defaults",
                subtitle = "Applied to new VM profiles"
            ) {
                EngineToggleRow(
                    title = "big.LITTLE Core Pinning",
                    subtitle = "Automatically pin vCPU threads to Performance/Prime silicon cores",
                    checked = studioPrefs.defaultBigLittlePinning,
                    onCheckedChange = onToggleDefaultBigLittle,
                    tag = "pref_big_little"
                )
                EngineToggleRow(
                    title = "UFS 4.1 Direct I/O Write Booster",
                    subtitle = "Default new VMs to unbuffered io_uring storage writes",
                    checked = studioPrefs.defaultUfsDirectIo,
                    onCheckedChange = onToggleDefaultUfs,
                    tag = "pref_ufs_dio"
                )
                    EngineToggleRow(
                    title = "TCG Multi-Threading",
                    subtitle = "Enable parallel JIT translation across guest vCPUs",
                    checked = studioPrefs.defaultTcgMultiThread,
                    onCheckedChange = onToggleDefaultTcg,
                    tag = "pref_tcg_mt"
                )
            }
        }

        item {
            StudioWindowCard(
                title = "Display & Performance",
                subtitle = "Host Display Supports: ${telemetry.supportedRefreshRatesHz.joinToString(" / ")} Hz"
            ) {
                Text(
                    text = "Default Screen Refresh Target",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 60, 90, 120, 144).forEach { fps ->
                        FilterChip(
                            selected = studioPrefs.targetRefreshFps == fps,
                            onClick = { onSelectTargetFps(fps) },
                            label = { Text("$fps FPS") },
                            modifier = Modifier.testTag("fps_chip_$fps")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                EngineToggleRow(
                    title = "Turbo 16-bit RGB565 Video",
                    subtitle = "Halves framebuffer bandwidth for smooth 60-144 FPS guest motion",
                    checked = studioPrefs.turboRgb565,
                    onCheckedChange = onToggleTurboRgb565,
                    tag = "pref_turbo_rgb565"
                )
                EngineToggleRow(
                    title = "Keep Screen On While VM Active",
                    subtitle = "Prevents screen timeout during OS installs and benchmarks",
                    checked = studioPrefs.keepScreenOn,
                    onCheckedChange = onToggleKeepScreenOn,
                    tag = "pref_keep_screen_on"
                )
                EngineToggleRow(
                    title = "Android Sustained Performance Mode",
                    subtitle = "Hints Android thermal governor for steady long-run CPU clocks",
                    checked = studioPrefs.sustainedPerformanceMode,
                    onCheckedChange = onToggleSustainedPerf,
                    tag = "pref_sustained_perf"
                )
            }
        }

        item {
            StudioWindowCard(
                title = "OS Skinning & Studio Themes",
                subtitle = "Persisted via Jetpack DataStore • 6 Authentic Desktop Themes"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioTheme.entries.forEach { themeOption ->
                        val selected = studioPrefs.theme == themeOption
                        val previewColors = themeSwatchColors(themeOption)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(chrome.cornerRadius))
                                .clickable { onSelectTheme(themeOption) }
                                .testTag("theme_option_${themeOption.id}"),
                            shape = RoundedCornerShape(chrome.cornerRadius),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        previewColors.forEach { c ->
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(c)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = themeOption.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = themeOption.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected theme",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

private fun themeSwatchColors(theme: StudioTheme): List<Color> = when (theme) {
    StudioTheme.SNAPVM_DARK -> listOf(Color(0xFF0B1220), Color(0xFF22D3EE), Color(0xFF10B981))
    StudioTheme.WINDOWS_95 -> listOf(Color(0xFF008080), Color(0xFFC0C0C0), Color(0xFF000080))
    StudioTheme.WINDOWS_XP_LUNA -> listOf(Color(0xFF0054E3), Color(0xFF3A9334), Color(0xFFECE9D8))
    StudioTheme.WINDOWS_7_AERO -> listOf(Color(0xFFD6E9F8), Color(0xFF1E78C8), Color(0xFF0E9F6E))
    StudioTheme.WINDOWS_11 -> listOf(Color(0xFF1C1F26), Color(0xFF60CDFF), Color(0xFF6CCB5F))
    StudioTheme.MACOS -> listOf(Color(0xFFF2F3F7), Color(0xFF007AFF), Color(0xFFFF5F56))
}
