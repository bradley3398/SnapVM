package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.ExperimentalHypervisorItemStatus
import com.example.engine.ExperimentalHypervisorProbe
import com.example.engine.ExternalEngineBinaryLocator
import com.example.engine.HypervisorAvailabilityBadge
import com.example.engine.QemuPreFlightStatus
import com.example.ui.theme.LocalSnapVmThemeTokens
import com.example.ui.theme.buttonShape
import com.example.ui.theme.nestedPanelShape
import com.example.ui.theme.snapVmCardChrome
import com.example.ui.theme.snapVmSunkenPanel
import com.example.ui.theme.snapVmTonalButtonColors

/**
 * Settings section for strictly optional experimental hardware hypervisors:
 * - Android Virtualization Framework (AVF / pKVM / crosvm)
 * - Android 15/16/17 Ferrochrome Linux Terminal (`vm` + `microdroid` + `gfxstream`)
 * - Qualcomm Gunyah Type-1 EL2 Hypervisor (`/dev/gunyah`)
 * - AWS Firecracker MicroVM (`libfirecracker.so` + `/dev/kvm`)
 * - Linux Kernel KVM (`/dev/kvm`)
 * - Samsung Virtualization Framework & Knox EL2 Hypervisor (One UI 8/9, Galaxy S25+ SM-S936U)
 *
 * Probes capabilities via reflection and `PackageManager.hasSystemFeature` (zero hidden `@SystemApi` imports)
 * plus QEMU `-accel help`, displaying live `Available`, `Restricted`, or `Unsupported` badges (plus
 * `Binary Not Bundled` when external `.so` files are absent) while keeping QEMU 11.1.4 TCG as the
 * guaranteed default engine.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExperimentalHypervisorsSettingsSection(
    preFlightStatus: QemuPreFlightStatus,
    onRefreshPreFlight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalSnapVmThemeTokens.current
    var probeTick by remember { mutableIntStateOf(0) }
    var copiedItemTitle by remember { mutableStateOf<String?>(null) }
    var pendingImportEngineId by remember { mutableStateOf<String?>(null) }
    var importFeedbackMessage by remember { mutableStateOf<String?>(null) }

    val binaryImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val targetEngine = pendingImportEngineId
        if (uri != null && targetEngine != null) {
            val result = ExternalEngineBinaryLocator.importEngineBinaryFromUri(context, targetEngine, uri)
            importFeedbackMessage = result.fold(
                onSuccess = { file ->
                    probeTick++
                    onRefreshPreFlight()
                    "Imported ${file.name} (${file.length() / 1024} KB) into ${file.parentFile?.name}/"
                },
                onFailure = { err ->
                    "Binary import failed: ${err.message}"
                }
            )
        }
        pendingImportEngineId = null
    }

    val snapshot = remember(preFlightStatus, probeTick) {
        ExperimentalHypervisorProbe.probe(
            context = context,
            qemuCapabilities = preFlightStatus.capabilities
        )
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedItemTitle = label
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .snapVmCardChrome(tokens, isHighlighted = false)
            .padding(14.dp)
            .testTag("settings_experimental_hypervisors_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = tokens.primaryAccent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Experimental Hypervisors (Root / ADB / Custom Kernel)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Optional AVF, Gunyah, Firecracker & Samsung Knox EL2 probes with automatic QEMU 11.1.4 TCG fallback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(tokens.nestedPanelShape())
                    .background(tokens.primaryAccent.copy(alpha = 0.14f))
                    .border(1.dp, tokens.primaryAccent.copy(alpha = 0.45f), tokens.nestedPanelShape())
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "OPTIONAL",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
            }
        }

        // Guaranteed Default QEMU 11.1.4 TCG + -accel help safety banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .snapVmSunkenPanel(tokens)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Default Engine: QEMU 11.1.4 Multi-Threaded TCG (Zero Root Required)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF10B981)
                )
            }
            Text(
                text = "Probed QEMU `-accel help`: [${snapshot.qemuSupportedAccelerators.sorted().joinToString(", ")}] • Active Safe Accelerator: `-accel ${snapshot.activeSafeQemuAccelerator}`",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = tokens.textPrimary
            )
            Text(
                text = "Safety Guarantee: SnapVM Studio verifies both `qemu-system-* -accel help` and device node readability (`/dev/gunyah`, `/dev/kvm`) before boot. When restricted by SELinux or uncompiled in the binary, VMs automatically fall back to QEMU 11.1.4 TCG without crashing.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Samsung Galaxy S25+ (SM-S936U) / Snapdragon 8 Elite & Knox EL2 Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .snapVmSunkenPanel(tokens)
                .padding(12.dp)
                .testTag("samsung_virtualization_framework_card"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Snapdragon 8 Elite / Samsung Galaxy S25+ (One UI 9) Hypervisor Status",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Device: ${snapshot.deviceModel} (SDK ${snapshot.sdkInt}) • ${snapshot.samsungHypervisorPropertySummary}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.primaryAccent
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(tokens.nestedPanelShape())
                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), tokens.nestedPanelShape())
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("samsung_avf_restricted_badge")
            ) {
                Text(
                    text = "Restricted (Protected VMs Only — Using QEMU 11.1.4 TCG)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF59E0B)
                )
            }

            Text(
                text = "1. Restricted (Protected VMs Only — Using QEMU 11.1.4 TCG): On Snapdragon 8 Elite / Samsung Galaxy S25 devices (SM-S936U), Qualcomm Gunyah + Samsung Knox HDM restrict AVF (`VirtualMachineManager`) exclusively to signed protected VMs (Microdroid) and do not allow unprotected custom Linux/Windows VMs or the native Linux Terminal without root.\n" +
                    "2. Max TCG Performance Default: SnapVM Studio automatically runs QEMU 11.1.4 with `-accel tcg,thread=multi` across Snapdragon 8 Elite Oryon cores with VirtIO disk (`virtio-blk`) and VirtIO net (`virtio-net-pci`) enabled by default.\n" +
                    "3. One UI 9 Child Process Protection: Enable 'Disable child process restrictions' in Developer Options so One UI 9 never throttles or terminates multi-threaded QEMU 11.1.4 TCG or VirGL 3D workers.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    colors = snapVmTonalButtonColors(tokens),
                    shape = tokens.buttonShape(),
                    modifier = Modifier.testTag("samsung_open_developer_options_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open Developer Options (Child Process Toggle)", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = {
                        copyToClipboard(
                            "One UI 9 Phantom Process Unlocker & AVF Info",
                            "adb shell settings put global settings_enable_monitor_phantom_procs false && adb shell /apex/com.android.virt/bin/vm info"
                        )
                    },
                    shape = tokens.buttonShape(),
                    modifier = Modifier.testTag("samsung_copy_oneui_adb_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy ADB Diagnostic Command", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Live Availability Status Cards (Available / Restricted / Unsupported + Binary Not Bundled)
        snapshot.items.forEach { item ->
            ExperimentalHypervisorRowCard(
                item = item,
                onCopyAdbHint = {
                    copyToClipboard(item.title, item.adbOrRootHint)
                },
                onImportBinaryClick = if (item.expectedBinaryName != null) {
                    {
                        pendingImportEngineId = item.id
                        binaryImportLauncher.launch("*/*")
                    }
                } else {
                    null
                }
            )
        }

        if (importFeedbackMessage != null) {
            Text(
                text = importFeedbackMessage!!,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.primaryAccent,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (copiedItemTitle != null) {
            Text(
                text = "Copied ADB / Root test command for: $copiedItemTitle",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF10B981),
                fontWeight = FontWeight.SemiBold
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    probeTick++
                    onRefreshPreFlight()
                },
                shape = tokens.buttonShape(),
                modifier = Modifier.testTag("experimental_hypervisors_reprobe_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Re-Probe Live Hypervisor & -accel help Status", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExperimentalHypervisorRowCard(
    item: ExperimentalHypervisorItemStatus,
    onCopyAdbHint: () -> Unit,
    onImportBinaryClick: (() -> Unit)? = null
) {
    val tokens = LocalSnapVmThemeTokens.current
    val (badgeColor, badgeIcon) = when (item.badge) {
        HypervisorAvailabilityBadge.AVAILABLE -> Color(0xFF10B981) to Icons.Default.CheckCircle
        HypervisorAvailabilityBadge.RESTRICTED -> Color(0xFFF59E0B) to Icons.Default.WarningAmber
        HypervisorAvailabilityBadge.UNSUPPORTED -> Color(0xFF94A3B8) to Icons.Default.Memory
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .snapVmSunkenPanel(tokens)
            .padding(12.dp)
            .testTag("experimental_hypervisor_card_${item.id.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (item.binaryNotBundled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(tokens.nestedPanelShape())
                            .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f), tokens.nestedPanelShape())
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("experimental_hypervisor_unbundled_badge_${item.id.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Binary Not Bundled",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Binary Not Bundled",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(tokens.nestedPanelShape())
                        .background(badgeColor.copy(alpha = 0.15f))
                        .border(1.dp, badgeColor.copy(alpha = 0.5f), tokens.nestedPanelShape())
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("experimental_hypervisor_badge_${item.id.lowercase()}")
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = item.badge.label,
                        tint = badgeColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = item.badge.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                }
            }
        }

        Text(
            text = item.detailSummary,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = tokens.primaryAccent
        )

        Text(
            text = item.fallbackNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.adbOrRootHint,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onImportBinaryClick != null && item.expectedBinaryName != null) {
                    OutlinedButton(
                        onClick = onImportBinaryClick,
                        shape = tokens.buttonShape(),
                        modifier = Modifier.testTag("experimental_hypervisor_import_${item.id.lowercase()}")
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = "Import binary", modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import ${item.expectedBinaryName}", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = onCopyAdbHint,
                    shape = tokens.buttonShape(),
                    modifier = Modifier.testTag("experimental_hypervisor_copy_${item.id.lowercase()}")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy command", modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
