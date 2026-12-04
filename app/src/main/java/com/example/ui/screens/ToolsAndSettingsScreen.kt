package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.engine.AppStorageBreakdown
import com.example.engine.CvbiImportProgress
import com.example.engine.DiskImageInfo
import com.example.engine.DiskImageParser
import com.example.engine.HostSystemSpecs
import com.example.engine.LocalPortProbeResult
import com.example.engine.ManagedVmAssetState
import com.example.engine.OnDemandEngineModuleStatus
import com.example.engine.QemuBinaryProbeResult
import com.example.engine.QemuBundledFileEntry
import com.example.engine.QemuPreFlightStatus
import com.example.engine.VmAssetId
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.LocalSnapVmThemeTokens
import com.example.ui.theme.MacTrafficLightDots
import com.example.ui.theme.OsVisualTheme
import com.example.ui.theme.SnapVmThemeTokens
import com.example.ui.theme.SnapVmWindowHeaderStrip
import com.example.ui.theme.buttonShape
import com.example.ui.theme.nestedPanelShape
import com.example.ui.theme.snapVmCardChrome
import com.example.ui.theme.snapVmPrimaryButtonColors
import com.example.ui.theme.themeTokensFor

@Composable
fun ToolsAndSettingsScreen(
    selectedSection: Int,
    onSelectSection: (Int) -> Unit,
    hostSpecs: HostSystemSpecs,
    preFlightStatus: QemuPreFlightStatus,
    onDemandModules: List<OnDemandEngineModuleStatus>,
    managedAssets: Map<VmAssetId, ManagedVmAssetState>,
    createdLocalDisks: List<DiskImageInfo>,
    qemuFileInventory: List<QemuBundledFileEntry>,
    storageBreakdown: AppStorageBreakdown,
    binaryProbeResults: List<QemuBinaryProbeResult>,
    binaryProbeRunning: Boolean,
    localPortProbes: List<LocalPortProbeResult>,
    qemuImgInfoOutput: String?,
    osTheme: OsVisualTheme,
    showWelcomeOnLaunch: Boolean,
    keepScreenOnWhenVmActive: Boolean,
    sustainedPerformanceMode: Boolean,
    autoFullscreenOnLaunch: Boolean,
    vncTargetFps: Int,
    vncTurboVideoMode: Boolean,
    diskTargetDirectoryName: String,
    onSelectOsTheme: (OsVisualTheme) -> Unit,
    onSetShowWelcomeOnLaunch: (Boolean) -> Unit,
    onReopenWelcomeScreen: () -> Unit,
    onSetKeepScreenOnWhenVmActive: (Boolean) -> Unit,
    onSetSustainedPerformanceMode: (Boolean) -> Unit,
    onSetAutoFullscreenOnLaunch: (Boolean) -> Unit,
    onSetTargetFps: (Int) -> Unit,
    onSetTurboVideo: (Boolean) -> Unit,
    onPickDiskTargetDirectoryClick: () -> Unit,
    onResetDiskTargetDirectoryClick: () -> Unit,
    onRunBinaryProbes: () -> Unit,
    onRunLocalPortScan: () -> Unit,
    onRunQemuImgInfo: (String) -> Unit,
    onReExtractAllQemuFiles: () -> Unit,
    onClearSafCache: () -> Unit,
    onClearTempFiles: () -> Unit,
    onExportFullDiagnostic: (Context) -> Unit,
    onRefreshCheck: () -> Unit,
    onRequestOnDemandModule: (String) -> Unit,
    onUpdateAssetUrlOrHash: (VmAssetId, String, String) -> Unit,
    onDownloadAsset: (VmAssetId) -> Unit,
    onCancelAssetDownload: (VmAssetId) -> Unit,
    onDeleteAsset: (VmAssetId) -> Unit,
    cvbiImportProgress: CvbiImportProgress = CvbiImportProgress(),
    onImportCvbiClick: () -> Unit = {},
    onCreateVmFromAsset: (VmAssetId, Boolean) -> Unit = { _, _ -> },
    onCreateVmClick: () -> Unit = {}
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tools_settings_hub_root")
    ) {
        // Horizontal Category Bar for Tools, Settings, All QEMU Files, Assets, About + Create VM exit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = onCreateVmClick,
                label = { Text("Create VM", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                leadingIcon = {
                    Icon(
                        Icons.Default.AddCircleOutline,
                        contentDescription = "Create Virtual Machine",
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("hub_create_vm_button")
            )
            FilterChip(
                selected = selectedSection == 0,
                onClick = { onSelectSection(0) },
                label = { Text("Tools", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_tools")
            )
            FilterChip(
                selected = selectedSection == 1,
                onClick = { onSelectSection(1) },
                label = { Text("Settings", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_settings")
            )
            FilterChip(
                selected = selectedSection == 2,
                onClick = { onSelectSection(2) },
                label = { Text("QEMU Files (${qemuFileInventory.size})", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_qemu_files")
            )
            FilterChip(
                selected = selectedSection == 3,
                onClick = { onSelectSection(3) },
                label = { Text("Download VMs & Firmware", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_assets")
            )
            FilterChip(
                selected = selectedSection == 5,
                onClick = { onSelectSection(5) },
                label = { Text("Website, GitHub & Source", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_website_source")
            )
            FilterChip(
                selected = selectedSection == 4,
                onClick = { onSelectSection(4) },
                label = { Text("Licenses & About", maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("hub_tab_about")
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

        when (selectedSection) {
            0 -> ToolsSectionContent(
                context = context,
                createdLocalDisks = createdLocalDisks,
                storageBreakdown = storageBreakdown,
                binaryProbeResults = binaryProbeResults,
                binaryProbeRunning = binaryProbeRunning,
                localPortProbes = localPortProbes,
                qemuImgInfoOutput = qemuImgInfoOutput,
                cvbiImportProgress = cvbiImportProgress,
                onImportCvbiClick = onImportCvbiClick,
                onRunBinaryProbes = onRunBinaryProbes,
                onRunLocalPortScan = onRunLocalPortScan,
                onRunQemuImgInfo = onRunQemuImgInfo,
                onClearSafCache = onClearSafCache,
                onClearTempFiles = onClearTempFiles,
                onExportFullDiagnostic = { onExportFullDiagnostic(context) },
                onRefreshCheck = onRefreshCheck,
                onOpenWebsiteAndSource = { onSelectSection(5) }
            )

            1 -> SettingsSectionContent(
                context = context,
                hostSpecs = hostSpecs,
                osTheme = osTheme,
                showWelcomeOnLaunch = showWelcomeOnLaunch,
                keepScreenOnWhenVmActive = keepScreenOnWhenVmActive,
                sustainedPerformanceMode = sustainedPerformanceMode,
                autoFullscreenOnLaunch = autoFullscreenOnLaunch,
                vncTargetFps = vncTargetFps,
                vncTurboVideoMode = vncTurboVideoMode,
                diskTargetDirectoryName = diskTargetDirectoryName,
                onSelectOsTheme = onSelectOsTheme,
                onSetShowWelcomeOnLaunch = onSetShowWelcomeOnLaunch,
                onReopenWelcomeScreen = onReopenWelcomeScreen,
                onSetKeepScreenOnWhenVmActive = onSetKeepScreenOnWhenVmActive,
                onSetSustainedPerformanceMode = onSetSustainedPerformanceMode,
                onSetAutoFullscreenOnLaunch = onSetAutoFullscreenOnLaunch,
                onSetTargetFps = onSetTargetFps,
                onSetTurboVideo = onSetTurboVideo,
                onPickDiskTargetDirectoryClick = onPickDiskTargetDirectoryClick,
                onResetDiskTargetDirectoryClick = onResetDiskTargetDirectoryClick
            )

            2 -> QemuFilesInventorySection(
                preFlightStatus = preFlightStatus,
                qemuFileInventory = qemuFileInventory,
                onReExtractAllQemuFiles = onReExtractAllQemuFiles
            )

            3 -> SetupAndAssetsScreen(
                preFlightStatus = preFlightStatus,
                onDemandModules = onDemandModules,
                managedAssets = managedAssets,
                onRefreshCheck = onRefreshCheck,
                onRequestOnDemandModule = onRequestOnDemandModule,
                onUpdateAssetUrlOrHash = onUpdateAssetUrlOrHash,
                onDownloadAsset = onDownloadAsset,
                onCancelAssetDownload = onCancelAssetDownload,
                onDeleteAsset = onDeleteAsset,
                onCreateVmFromAsset = onCreateVmFromAsset,
                onCreateVmClick = onCreateVmClick,
                initialSection = 0
            )

            5 -> WebsiteAndSourceCodePortalSection()

            else -> SetupAndAssetsScreen(
                preFlightStatus = preFlightStatus,
                onDemandModules = onDemandModules,
                managedAssets = managedAssets,
                onRefreshCheck = onRefreshCheck,
                onRequestOnDemandModule = onRequestOnDemandModule,
                onUpdateAssetUrlOrHash = onUpdateAssetUrlOrHash,
                onDownloadAsset = onDownloadAsset,
                onCancelAssetDownload = onCancelAssetDownload,
                onDeleteAsset = onDeleteAsset,
                onCreateVmFromAsset = onCreateVmFromAsset,
                onCreateVmClick = onCreateVmClick,
                initialSection = 3
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolsSectionContent(
    context: Context,
    createdLocalDisks: List<DiskImageInfo>,
    storageBreakdown: AppStorageBreakdown,
    binaryProbeResults: List<QemuBinaryProbeResult>,
    binaryProbeRunning: Boolean,
    localPortProbes: List<LocalPortProbeResult>,
    qemuImgInfoOutput: String?,
    cvbiImportProgress: CvbiImportProgress,
    onImportCvbiClick: () -> Unit,
    onRunBinaryProbes: () -> Unit,
    onRunLocalPortScan: () -> Unit,
    onRunQemuImgInfo: (String) -> Unit,
    onClearSafCache: () -> Unit,
    onClearTempFiles: () -> Unit,
    onExportFullDiagnostic: () -> Unit,
    onRefreshCheck: () -> Unit,
    onOpenWebsiteAndSource: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tools_section_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0-A. Official Website, Public GitHub & Binary Source Code Portal Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Official Website, Public GitHub & Binary Source Code",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "View the 12 real device screenshots, interactive GitHub Pages website (docs/index.html), Google Search SEO sitemap, and QEMU 11.1.4 + VirGL NDK source code",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOpenWebsiteAndSource,
                            modifier = Modifier.testTag("tool_open_website_source_button")
                        ) {
                            Text("Open Portal", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // 0. Vectras VM (.cvbi) Package Importer
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Vectras VM Importer (.cvbi)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Unpacks Vectras .cvbi archives (rom-data.json + .qcow2/.img/.iso) into a ready-to-boot VM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onImportCvbiClick,
                            enabled = !cvbiImportProgress.isImporting,
                            modifier = Modifier.testTag("tool_import_cvbi_button")
                        ) {
                            if (cvbiImportProgress.isImporting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Import", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    if (!cvbiImportProgress.statusMessage.isNullOrBlank() || !cvbiImportProgress.error.isNullOrBlank()) {
                        Text(
                            text = cvbiImportProgress.error ?: cvbiImportProgress.statusMessage ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cvbiImportProgress.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 1. Live QEMU Binary Prober
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("QEMU Native Binary Prober", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Executes --version against bundled ARM64 ELF binaries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Button(
                            onClick = onRunBinaryProbes,
                            enabled = !binaryProbeRunning,
                            modifier = Modifier.testTag("tool_run_binary_probe_button")
                        ) {
                            if (binaryProbeRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Probe", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    if (binaryProbeResults.isEmpty()) {
                        Text(
                            text = "Tap Probe to execute libqemu-system-aarch64.so, x86_64, i386, user-mode translators, and qemu-img live on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        binaryProbeResults.forEach { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (res.exitCode == 0) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (res.exitCode == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.binaryName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Text(res.versionLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Live qemu-img Info Inspector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("qemu-img Disk Inspector", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Runs real libqemu-img.so info on local virtual disks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    if (createdLocalDisks.isEmpty()) {
                        Text(
                            text = "No local virtual disks created yet. Create a disk in the Disks tab to inspect it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            createdLocalDisks.forEach { disk ->
                                FilledTonalButton(
                                    onClick = { onRunQemuImgInfo(disk.uriOrPath) },
                                    modifier = Modifier.testTag("tool_inspect_disk_${disk.displayName}")
                                ) {
                                    Text(disk.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    if (!qemuImgInfoOutput.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("qemu-img info output", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("qemu-img info", qemuImgInfoOutput))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy qemu-img info", modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(
                                    text = qemuImgInfoOutput,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Loopback VNC Display Port Scanner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Local VNC Port Scanner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Checks live 127.0.0.1:5900–5905 TCP sockets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        FilledTonalButton(
                            onClick = onRunLocalPortScan,
                            modifier = Modifier.testTag("tool_scan_vnc_ports_button")
                        ) {
                            Text("Scan", maxLines = 1, softWrap = false)
                        }
                    }

                    if (localPortProbes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            localPortProbes.forEach { probe ->
                                val bg = if (probe.isListening) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                val fg = if (probe.isListening) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = ":${probe.port} ${if (probe.isListening) "OPEN (${probe.latencyMs}ms)" else "Closed"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = fg,
                                        fontWeight = if (probe.isListening) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Storage Cleaner & Diagnostic Export
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Storage Manager & Cache Cleaner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Total App-Managed Storage: ${DiskImageParser.formatSize(storageBreakdown.totalManagedBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = onRefreshCheck) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh storage stats")
                        }
                    }

                    StorageMetricRow("Virtual Disks (filesDir/disks)", DiskImageParser.formatSize(storageBreakdown.disksBytes))
                    StorageMetricRow("SAF Staged ISO/Disk Cache (${storageBreakdown.safCacheFileCount} files)", DiskImageParser.formatSize(storageBreakdown.safCacheBytes))
                    StorageMetricRow("QEMU Firmware & ROM Pack (${storageBreakdown.qemuShareFileCount} files)", DiskImageParser.formatSize(storageBreakdown.qemuShareBytes))
                    StorageMetricRow("Downloaded UEFI / VirtIO Assets", DiskImageParser.formatSize(storageBreakdown.assetsBytes))
                    StorageMetricRow("Temp Audio Streams & Screenshots", DiskImageParser.formatSize(storageBreakdown.tempAudioAndScreenshotsBytes))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearSafCache,
                            modifier = Modifier.testTag("tool_clear_saf_cache_button")
                        ) {
                            Text("Clear SAF Cache", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onClearTempFiles,
                            modifier = Modifier.testTag("tool_clear_temp_files_button")
                        ) {
                            Text("Clean Audio/Shots", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onExportFullDiagnostic,
                            modifier = Modifier.testTag("tool_export_diagnostic_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Diagnostic", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSectionContent(
    context: Context,
    hostSpecs: HostSystemSpecs,
    osTheme: OsVisualTheme,
    showWelcomeOnLaunch: Boolean,
    keepScreenOnWhenVmActive: Boolean,
    sustainedPerformanceMode: Boolean,
    autoFullscreenOnLaunch: Boolean,
    vncTargetFps: Int,
    vncTurboVideoMode: Boolean,
    diskTargetDirectoryName: String,
    onSelectOsTheme: (OsVisualTheme) -> Unit,
    onSetShowWelcomeOnLaunch: (Boolean) -> Unit,
    onReopenWelcomeScreen: () -> Unit,
    onSetKeepScreenOnWhenVmActive: (Boolean) -> Unit,
    onSetSustainedPerformanceMode: (Boolean) -> Unit,
    onSetAutoFullscreenOnLaunch: (Boolean) -> Unit,
    onSetTargetFps: (Int) -> Unit,
    onSetTurboVideo: (Boolean) -> Unit,
    onPickDiskTargetDirectoryClick: () -> Unit,
    onResetDiskTargetDirectoryClick: () -> Unit
) {
    val requiresNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var notificationGranted by remember {
        mutableStateOf(
            if (requiresNotifPermission) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted
    }

    val tokens = LocalSnapVmThemeTokens.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_section_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. True OS Themes Selector + Live Preview
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .snapVmCardChrome(tokens, isHighlighted = true)
            ) {
                if (tokens.hasHeaderBar) {
                    SnapVmWindowHeaderStrip(
                        title = "True OS Themes • Appearance Studio",
                        subtitle = osTheme.label,
                        tokens = tokens
                    )
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("True OS Themes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Instant full-app shell skin (VM display stays hardware-black)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = osTheme.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // 2-column grid of the 6 True OS Theme presets
                    val truePresets = OsVisualTheme.trueOsPresets
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        truePresets.chunked(2).forEach { rowThemes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowThemes.forEach { preset ->
                                    val presetTokens = remember(preset) { themeTokensFor(preset) }
                                    val isSelected = osTheme == preset
                                    TrueOsThemePresetTile(
                                        preset = preset,
                                        presetTokens = presetTokens,
                                        selected = isSelected,
                                        onClick = { onSelectOsTheme(preset) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowThemes.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Secondary Linux Distro Accents
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Distro Accents:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OsVisualTheme.distroPresets.forEach { theme ->
                            FilterChip(
                                selected = osTheme == theme,
                                onClick = { onSelectOsTheme(theme) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(theme.accentHex))
                                    )
                                },
                                label = { Text(theme.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("settings_theme_${theme.id}")
                            )
                        }
                    }

                    // Live Interactive Preview Window
                    TrueOsThemeLivePreviewCard(tokens = tokens)
                }
            }
        }

        // 2. Display & Performance Settings
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .snapVmCardChrome(tokens)
            ) {
                if (tokens.hasHeaderBar) {
                    SnapVmWindowHeaderStrip(
                        title = "Display & Performance",
                        tokens = tokens
                    )
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Display & Performance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Host Display Supports: ${hostSpecs.supportedRefreshRatesHz.joinToString(" / ")} Hz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Text("Default Screen Refresh Target", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 90, 120, 144).forEach { fps ->
                            FilterChip(
                                selected = vncTargetFps == fps,
                                onClick = { onSetTargetFps(fps) },
                                label = { Text("$fps FPS", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("settings_fps_$fps")
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Turbo 16-bit RGB565 Video",
                        subtitle = "Halves VNC bandwidth for smooth 60–144 FPS guest motion",
                        checked = vncTurboVideoMode,
                        onCheckedChange = onSetTurboVideo,
                        testTag = "settings_toggle_turbo_video"
                    )
                    SettingsToggleRow(
                        title = "Keep Screen On While VM Active",
                        subtitle = "Prevents screen timeout during OS installs and benchmarks",
                        checked = keepScreenOnWhenVmActive,
                        onCheckedChange = onSetKeepScreenOnWhenVmActive,
                        testTag = "settings_toggle_keep_screen_on"
                    )
                    SettingsToggleRow(
                        title = "Android Sustained Performance Mode",
                        subtitle = "Hints Android thermal governor for steady long-run CPU clocks",
                        checked = sustainedPerformanceMode,
                        onCheckedChange = onSetSustainedPerformanceMode,
                        testTag = "settings_toggle_sustained_perf"
                    )
                    SettingsToggleRow(
                        title = "Auto-Fullscreen on VM Launch",
                        subtitle = "Automatically expand display console when booting a VM",
                        checked = autoFullscreenOnLaunch,
                        onCheckedChange = onSetAutoFullscreenOnLaunch,
                        testTag = "settings_toggle_auto_fullscreen"
                    )
                }
            }
        }

        // 3. Startup & Storage Settings
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .snapVmCardChrome(tokens)
            ) {
                if (tokens.hasHeaderBar) {
                    SnapVmWindowHeaderStrip(
                        title = "Startup & Disk Storage",
                        tokens = tokens
                    )
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Startup & Disk Storage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    SettingsToggleRow(
                        title = "Show Welcome Screen on Startup",
                        subtitle = "Display live silicon & QEMU readiness screen before main studio",
                        checked = showWelcomeOnLaunch,
                        onCheckedChange = onSetShowWelcomeOnLaunch,
                        testTag = "settings_toggle_welcome"
                    )

                    OutlinedButton(
                        onClick = onReopenWelcomeScreen,
                        shape = tokens.buttonShape(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_welcome_now_button")
                    ) {
                        Text("Preview Welcome Screen Now", maxLines = 1, softWrap = false)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    Text("Default New Virtual Disk Folder", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = diskTargetDirectoryName,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onPickDiskTargetDirectoryClick,
                            shape = tokens.buttonShape(),
                            modifier = Modifier.weight(1f).testTag("settings_pick_disk_dir")
                        ) {
                            Text("Choose Folder", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onResetDiskTargetDirectoryClick,
                            shape = tokens.buttonShape(),
                            modifier = Modifier.weight(1f).testTag("settings_reset_disk_dir")
                        ) {
                            Text("Use Internal", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // 4. Permissions & System Integration
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .snapVmCardChrome(tokens)
            ) {
                if (tokens.hasHeaderBar) {
                    SnapVmWindowHeaderStrip(
                        title = "App Permissions & System Access",
                        tokens = tokens
                    )
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("App Permissions & System Access", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(tokens.nestedPanelShape())
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (notificationGranted) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (notificationGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Foreground VM Notifications", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (notificationGranted) "POST_NOTIFICATIONS granted" else "Required on Android 13+ to show running VM service",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!notificationGranted && requiresNotifPermission) {
                            Button(
                                onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                colors = snapVmPrimaryButtonColors(tokens),
                                shape = tokens.buttonShape(),
                                modifier = Modifier.testTag("settings_grant_notifications_button")
                            ) {
                                Text("Grant", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Text(
                        text = "Install-time permissions active: INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE, WAKE_LOCK, FOREGROUND_SERVICE, VIBRATE, MODIFY_AUDIO_SETTINGS. Storage uses zero-permission Android SAF (Scoped Storage) for Google Play compliance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            },
                            shape = tokens.buttonShape(),
                            modifier = Modifier.weight(1f).testTag("settings_open_android_app_info")
                        ) {
                            Text("Android App Info", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            shape = tokens.buttonShape(),
                            modifier = Modifier.weight(1f).testTag("settings_open_battery_settings")
                        ) {
                            Text("Battery Settings", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QemuFilesInventorySection(
    preFlightStatus: QemuPreFlightStatus,
    qemuFileInventory: List<QemuBundledFileEntry>,
    onReExtractAllQemuFiles: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }

    val categories = listOf("All", "UEFI/EDK2", "BIOS", "VGA BIOS", "EFI/PXE NIC", "Firmware JSON", "Keymap", "Other ROM", "ARM64 ELF .so")

    val filteredShareFiles = remember(qemuFileInventory, searchQuery, selectedCategory) {
        if (selectedCategory == "ARM64 ELF .so") {
            emptyList()
        } else {
            qemuFileInventory.filter { entry ->
                (selectedCategory == "All" || entry.category == selectedCategory) &&
                    (searchQuery.isBlank() || entry.relativePath.contains(searchQuery, ignoreCase = true) || entry.category.contains(searchQuery, ignoreCase = true))
            }
        }
    }

    val filteredNativeLibs = remember(preFlightStatus.installedNativeSoFiles, searchQuery, selectedCategory) {
        if (selectedCategory != "All" && selectedCategory != "ARM64 ELF .so") {
            emptyList()
        } else {
            preFlightStatus.installedNativeSoFiles.filter { name ->
                searchQuery.isBlank() || name.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val totalShareBytes = remember(qemuFileInventory) { qemuFileInventory.sumOf { it.sizeBytes } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("qemu_files_inventory_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Complete Bundled QEMU 11.1.4 File Pack", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "${qemuFileInventory.size} Firmware/BIOS/UEFI/NVRAM/VGA/NIC/JSON/Keymap files (${DiskImageParser.formatSize(totalShareBytes)}) + ${preFlightStatus.installedNativeSoFiles.size} ARM64 ELF binaries & shared libraries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Share Dir (-L): ${preFlightStatus.qemuShareDir.ifBlank { "filesDir/qemu-share" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = onReExtractAllQemuFiles,
                        modifier = Modifier.fillMaxWidth().testTag("reextract_all_qemu_files_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-Extract & Verify Files", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search BIOS, UEFI, EDK2, VGA, keymap, .so...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("qemu_files_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        if (filteredShareFiles.isNotEmpty()) {
            item {
                Text(
                    text = "Extracted QEMU Share Data Files (${filteredShareFiles.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(filteredShareFiles, key = { "share_${it.relativePath}" }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.relativePath,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = entry.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = DiskImageParser.formatSize(entry.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (filteredNativeLibs.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Native ARM64 ELF Binaries & Shared Libraries (${filteredNativeLibs.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            items(filteredNativeLibs, key = { "lib_$it" }) { libName ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = libName,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ARM64 ELF",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TrueOsThemePresetTile(
    preset: OsVisualTheme,
    presetTokens: SnapVmThemeTokens,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .snapVmCardChrome(
                tokens = presetTokens,
                containerColor = presetTokens.cardContainerColor,
                isHighlighted = selected
            )
            .clickable(onClick = onClick)
            .testTag("settings_theme_${preset.id}")
    ) {
        // Mini OS Header Preview Bar
        when {
            presetTokens.hasHeaderBar && presetTokens.headerGradientColors.size >= 2 && preset == OsVisualTheme.WINDOWS_XP_LUNA -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(Brush.verticalGradient(presetTokens.headerGradientColors))
                )
            }
            preset == OsVisualTheme.WINDOWS_95_CLASSIC -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(presetTokens.headerSolidColor)
                )
            }
            presetTokens.hasTrafficLights -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(presetTokens.elevatedSurfaceColor)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MacTrafficLightDots(dotSize = 6.dp)
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(presetTokens.primaryAccent, presetTokens.secondaryAccent)
                            )
                        )
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(if (presetTokens.hasWin95Bevel) RoundedCornerShape(0.dp) else CircleShape)
                            .background(presetTokens.primaryAccent)
                    )
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = presetTokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected theme",
                        tint = presetTokens.primaryAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = preset.badge,
                style = MaterialTheme.typography.labelSmall,
                color = presetTokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrueOsThemeLivePreviewCard(tokens: SnapVmThemeTokens) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tokens.nestedPanelShape())
            .background(tokens.backgroundColor)
            .border(1.dp, tokens.borderColor.copy(alpha = 0.7f), tokens.nestedPanelShape())
            .padding(10.dp)
            .testTag("settings_theme_live_preview"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "LIVE THEME PREVIEW • ${tokens.theme.label.uppercase()}",
            style = MaterialTheme.typography.labelSmall,
            color = if (tokens.isLightSurface) tokens.textPrimary else tokens.primaryAccent,
            fontWeight = FontWeight.Bold
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .snapVmCardChrome(tokens, isHighlighted = true)
        ) {
            if (tokens.hasHeaderBar) {
                SnapVmWindowHeaderStrip(
                    title = "Windows 11 ARM64 • Workstation VM",
                    subtitle = "${tokens.cardTopCornerRadius.value.toInt()}dp",
                    tokens = tokens
                )
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SnapVM Studio Preview",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "4 vCPU • 4096 MB • TPM 2.0 • VNC 60 FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(tokens.buttonShape())
                            .background(tokens.primaryActionContainer)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Launch",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.primaryActionContent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

