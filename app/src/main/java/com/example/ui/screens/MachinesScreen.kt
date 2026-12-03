package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.engine.SystemToolsRunner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.VirtualMachineEntity
import com.example.engine.CvbiImportProgress
import com.example.engine.DiskImageInfo
import com.example.engine.DiskImageParser
import com.example.engine.HealthFindingSeverity
import com.example.engine.HostSystemSpecs
import com.example.engine.ManagedVmAssetState
import com.example.engine.QemuPreFlightStatus
import com.example.engine.QemuProcessState
import com.example.engine.VmAssetId
import com.example.engine.VmBootHealthAdvisor
import com.example.ui.theme.LocalOsVisualTheme
import com.example.ui.theme.OsVisualTheme
import com.example.viewmodel.PickedSafFile
import com.example.viewmodel.VmPerformanceTier

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MachinesScreen(
    virtualMachines: List<VirtualMachineEntity>,
    preFlightStatus: QemuPreFlightStatus,
    hostSpecs: HostSystemSpecs,
    processState: QemuProcessState,
    activeVmId: Int?,
    activePid: Int?,
    lastError: String?,
    osTheme: OsVisualTheme,
    onSelectOsTheme: (OsVisualTheme) -> Unit,
    createdLocalDisks: List<DiskImageInfo>,
    diskTargetDirectoryName: String,
    onPickDiskTargetDirectoryClick: () -> Unit,
    onResetDiskTargetDirectoryClick: () -> Unit,
    onCreateInlineVirtualDisk: (
        name: String,
        format: String,
        sizeGb: Int,
        clusterSizeKb: Int,
        preallocation: String,
        lazyRefcounts: Boolean
    ) -> Unit,
    onSelectExistingCreatedDisk: (DiskImageInfo) -> Unit,
    pendingPrimaryFile: PickedSafFile?,
    pendingDriverFile: PickedSafFile?,
    pendingBiosFile: PickedSafFile?,
    pendingKernelFile: PickedSafFile?,
    pendingInitrdFile: PickedSafFile?,
    pendingDtbFile: PickedSafFile?,
    pendingSharedFolder: Pair<String, String>?,
    autoLinkedArm64Uefi: PickedSafFile?,
    autoLinkedX86Uefi: PickedSafFile?,
    autoLinkedSeaBios: PickedSafFile?,
    autoLinkedVirtioWinIso: PickedSafFile?,
    onLaunchSafPicker: (SafPickerTarget) -> Unit,
    onLaunchSharedFolderPicker: () -> Unit,
    onClearPendingFiles: () -> Unit,
    onRefreshPreFlight: () -> Unit,
    onOpenSetupAndAssets: () -> Unit,
    onCreateVm: (CreateVmRequest) -> Unit,
    onUpdateVm: (VirtualMachineEntity) -> Unit,
    onCloneVm: (VirtualMachineEntity) -> Unit,
    onNativeSpeedBoost: (VirtualMachineEntity) -> Unit,
    onAutoOptimizeVm: (VirtualMachineEntity) -> Unit = {},
    onApplyPerformanceTier: (VirtualMachineEntity, VmPerformanceTier) -> Unit = { _, _ -> },
    onExportSnapVmConfig: (VirtualMachineEntity) -> Unit = {},
    onImportSnapVmClick: () -> Unit = {},
    onEnableAero3d: (VirtualMachineEntity) -> Unit = {},
    onLaunchVm: (VirtualMachineEntity) -> Unit,
    onPauseVm: () -> Unit,
    onResumeVm: () -> Unit,
    onStopActiveVm: () -> Unit,
    onDeleteVmEntity: (VirtualMachineEntity) -> Unit,
    onBuildCliPreview: (VirtualMachineEntity) -> String,
    onMountIsoForVm: (VirtualMachineEntity) -> Unit,
    onMountDriversIsoForVm: (VirtualMachineEntity) -> Unit = onMountIsoForVm,
    onMountVirtioDriversForVm: (VirtualMachineEntity) -> Unit = {},
    onAttachVirtioDriversIso: () -> Unit = {},
    onEjectIsoForVm: (VirtualMachineEntity) -> Unit,
    onMountDiskForVm: (VirtualMachineEntity) -> Unit,
    onMountLocalDiskForVm: (VirtualMachineEntity, DiskImageInfo) -> Unit,
    cvbiImportProgress: CvbiImportProgress = CvbiImportProgress(),
    onImportCvbiClick: () -> Unit = {},
    onDismissCvbiStatus: () -> Unit = {},
    managedAssets: Map<VmAssetId, ManagedVmAssetState> = emptyMap(),
    onUpdateAssetUrlOrHash: (VmAssetId, String, String) -> Unit = { _, _, _ -> },
    onDownloadAsset: (VmAssetId) -> Unit = {},
    onCancelAssetDownload: (VmAssetId) -> Unit = {},
    onDeleteAsset: (VmAssetId) -> Unit = {},
    onCreateVmFromAsset: (VmAssetId, Boolean) -> Unit = { _, _ -> },
    openCreateVmRequested: Boolean = false,
    onConsumeOpenCreateVmRequest: () -> Unit = {},
    vmRuntimeErrors: Map<Int, List<com.example.engine.ConsoleLogLine>> = emptyMap(),
    onClearVmRuntimeErrors: (Int) -> Unit = {},
    onCopyCrashReport: () -> Unit = {},
    onOpenDisplayTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showCreateSheet by remember { mutableStateOf(false) }
    LaunchedEffect(openCreateVmRequested) {
        if (openCreateVmRequested) {
            onClearPendingFiles()
            showCreateSheet = true
            onConsumeOpenCreateVmRequest()
        }
    }
    var showVmCatalogSheet by remember { mutableStateOf(false) }
    var vmCategoryFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("RECENT") }
    var editingVmId by remember { mutableStateOf<Int?>(null) }
    var viewingErrorsVmId by remember { mutableStateOf<Int?>(null) }
    val editingVm = remember(editingVmId, virtualMachines) {
        editingVmId?.let { id -> virtualMachines.firstOrNull { it.id == id } }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("machines_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PreFlightBanner(
                preFlight = preFlightStatus,
                hostSpecs = hostSpecs,
                isImportingCvbi = cvbiImportProgress.isImporting,
                onRefreshPreFlight = onRefreshPreFlight,
                onOpenSetupAndAssets = onOpenSetupAndAssets,
                onOpenVmCatalogClick = { showVmCatalogSheet = true },
                onImportCvbiClick = onImportCvbiClick,
                onImportSnapVmClick = onImportSnapVmClick,
                onCreateVmClick = {
                    onClearPendingFiles()
                    showCreateSheet = true
                }
            )
        }

        if (cvbiImportProgress.isImporting || cvbiImportProgress.statusMessage != null || cvbiImportProgress.error != null) {
            item {
                val isError = cvbiImportProgress.error != null
                val borderColor = if (isError) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        )
                        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .testTag("cvbi_import_status_card"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.FolderOpen,
                                contentDescription = "Vectras CVBI Import",
                                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    isError -> cvbiImportProgress.error ?: "Import failed"
                                    cvbiImportProgress.isImporting -> cvbiImportProgress.statusMessage ?: "Importing Vectras .cvbi..."
                                    else -> cvbiImportProgress.statusMessage ?: "Vectras .cvbi imported"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (!cvbiImportProgress.isImporting) {
                            IconButton(
                                onClick = onDismissCvbiStatus,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss import status", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (cvbiImportProgress.isImporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "File: ${cvbiImportProgress.currentEntry} • ${cvbiImportProgress.filesExtracted} extracted (${cvbiImportProgress.bytesExtracted / (1024L * 1024L)} MB)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (lastError != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "QEMU Error",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (virtualMachines.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = "No Virtual Machines",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No Virtual Machines Configured",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap 'New VM' to pick an OS Configuration Preset, configure BIOS/UEFI/Direct-Kernel bootloader, Vulkan/OpenGL GPU acceleration, and create a virtual disk image in any folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showVmCatalogSheet = true },
                            modifier = Modifier.testTag("empty_download_vms_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download GUI VMs", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onImportCvbiClick,
                            enabled = !cvbiImportProgress.isImporting,
                            modifier = Modifier.testTag("empty_import_cvbi_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .cvbi", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onImportSnapVmClick,
                            modifier = Modifier.testTag("empty_import_snapvm_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .snapvm", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                onClearPendingFiles()
                                showCreateSheet = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("empty_create_vm_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create VM", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        } else {
            val windowsCount = virtualMachines.count { it.osFamily.equals("Windows", ignoreCase = true) }
            val linuxCount = virtualMachines.count { it.osFamily.equals("Linux", ignoreCase = true) }
            val otherCount = virtualMachines.count { !it.osFamily.equals("Windows", ignoreCase = true) && !it.osFamily.equals("Linux", ignoreCase = true) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Configured Virtual Machines (${virtualMachines.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (windowsCount > 0 && (linuxCount > 0 || otherCount > 0)) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = vmCategoryFilter == "ALL",
                            onClick = { vmCategoryFilter = "ALL" },
                            label = { Text("All (${virtualMachines.size})") },
                            modifier = Modifier.testTag("filter_vms_all")
                        )
                        if (windowsCount > 0) {
                            FilterChip(
                                selected = vmCategoryFilter == "Windows",
                                onClick = { vmCategoryFilter = "Windows" },
                                label = { Text("Windows ($windowsCount)") },
                                leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("filter_vms_windows")
                            )
                        }
                        if (linuxCount > 0) {
                            FilterChip(
                                selected = vmCategoryFilter == "Linux",
                                onClick = { vmCategoryFilter = "Linux" },
                                label = { Text("Linux ($linuxCount)") },
                                leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("filter_vms_linux")
                            )
                        }
                        if (otherCount > 0) {
                            FilterChip(
                                selected = vmCategoryFilter == "Other",
                                onClick = { vmCategoryFilter = "Other" },
                                label = { Text("Other ($otherCount)") },
                                modifier = Modifier.testTag("filter_vms_other")
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search VMs by name, OS, arch, GPU, CPU...") },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search VMs")
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear Search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vm_search_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = sortMode == "RECENT",
                            onClick = { sortMode = "RECENT" },
                            label = { Text("Recent") },
                            modifier = Modifier.testTag("vm_sort_recent")
                        )
                        FilterChip(
                            selected = sortMode == "NAME",
                            onClick = { sortMode = "NAME" },
                            label = { Text("Name") },
                            modifier = Modifier.testTag("vm_sort_name")
                        )
                        FilterChip(
                            selected = sortMode == "RAM",
                            onClick = { sortMode = "RAM" },
                            label = { Text("RAM") },
                            modifier = Modifier.testTag("vm_sort_ram")
                        )
                    }
                }
            }

            val categoryFiltered = when (vmCategoryFilter) {
                "Windows" -> virtualMachines.filter { it.osFamily.equals("Windows", ignoreCase = true) }
                "Linux" -> virtualMachines.filter { it.osFamily.equals("Linux", ignoreCase = true) }
                "Other" -> virtualMachines.filter { !it.osFamily.equals("Windows", ignoreCase = true) && !it.osFamily.equals("Linux", ignoreCase = true) }
                else -> virtualMachines
            }
            val queryTrimmed = searchQuery.trim().lowercase()
            val queryFiltered = if (queryTrimmed.isEmpty()) {
                categoryFiltered
            } else {
                categoryFiltered.filter { vm ->
                    vm.name.lowercase().contains(queryTrimmed) ||
                        vm.osFamily.lowercase().contains(queryTrimmed) ||
                        vm.architecture.lowercase().contains(queryTrimmed) ||
                        vm.vgaCard.lowercase().contains(queryTrimmed) ||
                        vm.cpuModel.lowercase().contains(queryTrimmed)
                }
            }
            val filteredList = when (sortMode) {
                "NAME" -> queryFiltered.sortedBy { it.name.lowercase() }
                "RAM" -> queryFiltered.sortedByDescending { it.ramLimitMb }
                else -> queryFiltered.sortedByDescending { it.id }
            }

            items(filteredList, key = { it.id }) { vm ->
                val isThisActive = activeVmId == vm.id
                val vmState = if (isThisActive) processState else QemuProcessState.STOPPED

                val vmErrCount = vmRuntimeErrors[vm.id]?.size ?: 0
                VmConfigCard(
                    vm = vm,
                    hostSpecs = hostSpecs,
                    preFlightStatus = preFlightStatus,
                    vmState = vmState,
                    activePid = if (isThisActive) activePid else null,
                    errorCount = vmErrCount,
                    cliPreview = onBuildCliPreview(vm),
                    onLaunch = { onLaunchVm(vm) },
                    onPause = onPauseVm,
                    onResume = onResumeVm,
                    onStop = onStopActiveVm,
                    onEdit = { editingVmId = vm.id },
                    onClone = { onCloneVm(vm) },
                    onNativeSpeedBoost = { onNativeSpeedBoost(vm) },
                    onAutoOptimize = { onAutoOptimizeVm(vm) },
                    onApplyPerformanceTier = { tier -> onApplyPerformanceTier(vm, tier) },
                    onExportConfig = { onExportSnapVmConfig(vm) },
                    onEnableAero3d = { onEnableAero3d(vm) },
                    onOpenErrorsWindow = { viewingErrorsVmId = vm.id },
                    onMountIso = { onMountIsoForVm(vm) },
                    onMountDriversIso = { onMountDriversIsoForVm(vm) },
                    onMountVirtioDrivers = { onMountVirtioDriversForVm(vm) },
                    onEjectIso = { onEjectIsoForVm(vm) },
                    onMountDisk = { onMountDiskForVm(vm) },
                    onDelete = { onDeleteVmEntity(vm) }
                )
            }
        }
    }

    if (showCreateSheet) {
        CreateVmBottomSheet(
            hostSpecs = hostSpecs,
            preFlight = preFlightStatus,
            createdLocalDisks = createdLocalDisks,
            diskTargetDirectoryName = diskTargetDirectoryName,
            onPickDiskTargetDirectoryClick = onPickDiskTargetDirectoryClick,
            onResetDiskTargetDirectoryClick = onResetDiskTargetDirectoryClick,
            onCreateInlineVirtualDisk = onCreateInlineVirtualDisk,
            onSelectExistingCreatedDisk = onSelectExistingCreatedDisk,
            onSelectOsTheme = onSelectOsTheme,
            pickedPrimary = pendingPrimaryFile,
            pickedDriver = pendingDriverFile,
            pickedBios = pendingBiosFile,
            pickedKernel = pendingKernelFile,
            pickedInitrd = pendingInitrdFile,
            pickedDtb = pendingDtbFile,
            pickedSharedFolder = pendingSharedFolder,
            autoLinkedArm64Uefi = autoLinkedArm64Uefi,
            autoLinkedX86Uefi = autoLinkedX86Uefi,
            autoLinkedSeaBios = autoLinkedSeaBios,
            autoLinkedVirtioWinIso = autoLinkedVirtioWinIso,
            onPickFile = onLaunchSafPicker,
            onPickSharedFolder = onLaunchSharedFolderPicker,
            onAttachVirtioDriversIso = onAttachVirtioDriversIso,
            onDismiss = { showCreateSheet = false },
            onCreateVm = { req ->
                onCreateVm(req)
                showCreateSheet = false
            }
        )
    }

    editingVm?.let { target ->
        EditVmBottomSheet(
            vm = target,
            hostSpecs = hostSpecs,
            preFlight = preFlightStatus,
            createdLocalDisks = createdLocalDisks,
            onMountIsoClick = onMountIsoForVm,
            onMountDriversIsoClick = onMountDriversIsoForVm,
            onMountVirtioDriversClick = onMountVirtioDriversForVm,
            onEjectIsoClick = onEjectIsoForVm,
            onMountDiskClick = onMountDiskForVm,
            onSelectLocalDiskClick = onMountLocalDiskForVm,
            onDismiss = { editingVmId = null },
            onSave = { updated ->
                onUpdateVm(updated)
                editingVmId = null
            }
        )
    }

    val errorTargetVm = viewingErrorsVmId?.let { id -> virtualMachines.firstOrNull { it.id == id } }
    if (errorTargetVm != null) {
        val isErrVmRunning = activeVmId == errorTargetVm.id &&
            (processState == QemuProcessState.RUNNING || processState == QemuProcessState.STARTING)
        com.example.ui.components.VmErrorsModalDialog(
            vmName = errorTargetVm.name,
            isRunning = isErrVmRunning,
            errors = vmRuntimeErrors[errorTargetVm.id].orEmpty(),
            onClearErrors = { onClearVmRuntimeErrors(errorTargetVm.id) },
            onCopyReport = onCopyCrashReport,
            onOpenLiveDisplay = onOpenDisplayTab,
            onDismiss = { viewingErrorsVmId = null }
        )
    }

    if (showVmCatalogSheet) {
        PreBuiltVmCatalogSheet(
            managedAssets = managedAssets,
            onUpdateUrlOrHash = onUpdateAssetUrlOrHash,
            onDownloadAsset = onDownloadAsset,
            onCancelAssetDownload = onCancelAssetDownload,
            onDeleteAsset = onDeleteAsset,
            onCreateVmFromAsset = onCreateVmFromAsset,
            onDismiss = { showVmCatalogSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OsThemeSelectorBar(
    currentTheme: OsVisualTheme,
    onSelectTheme: (OsVisualTheme) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "OS Visual Theme",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "OS Visual Theme",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentTheme.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OsVisualTheme.entries.forEach { theme ->
                FilterChip(
                    selected = currentTheme == theme,
                    onClick = { onSelectTheme(theme) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(theme.accentHex))
                        )
                    },
                    label = { Text(theme.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("os_theme_chip_${theme.id}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreFlightBanner(
    preFlight: QemuPreFlightStatus,
    hostSpecs: HostSystemSpecs,
    isImportingCvbi: Boolean,
    onRefreshPreFlight: () -> Unit,
    onOpenSetupAndAssets: () -> Unit,
    onOpenVmCatalogClick: () -> Unit,
    onImportCvbiClick: () -> Unit,
    onImportSnapVmClick: () -> Unit,
    onCreateVmClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                    )
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Multi-Engine Native Virtualization Pre-Flight",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${hostSpecs.socLabel} • ${hostSpecs.cpuCoreCount} Cores • ${hostSpecs.totalRamMb} MB RAM • By Lord Bradley Callison",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRefreshPreFlight,
                    modifier = Modifier.testTag("refresh_preflight_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Re-check native engines and /dev/kvm",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val qemuModeLabel = if (preFlight.capabilities.supportsNativeSdl) "FULL SDL2+GL" else "HEADLESS"
            PreFlightStatusRow(
                label = "QEMU 11.1.4 ($qemuModeLabel) + Bundled ROM/BIOS/UEFI Pack",
                ok = preFlight.aarch64BinaryExists && preFlight.x8664BinaryExists && preFlight.bundledRomCount > 0,
                detail = "arm64:${if (preFlight.aarch64BinaryExists) "OK" else "NO"} • x64:${if (preFlight.x8664BinaryExists) "OK" else "NO"} • i386:${if (preFlight.i386BinaryExists) "OK" else "NO"} • ROMs:${preFlight.bundledRomCount} • Disp:${preFlight.capabilities.supportedDisplayBackends.size}"
            )
            PreFlightStatusRow(
                label = "3D Graphics (${hostSpecs.vulkanVersionLabel} / GLES ${hostSpecs.openGlEsVersion})",
                ok = preFlight.virglServerExists || hostSpecs.vulkanSupported,
                detail = if (preFlight.virglServerExists) "VirGL 3D + GL4ES READY" else "GLES ${hostSpecs.openGlEsVersion}"
            )
            PreFlightStatusRow(
                label = "Android AVF / crosvm & /dev/kvm",
                ok = preFlight.kvmAccessible || preFlight.avfSupported,
                detail = if (preFlight.kvmAccessible) "KVM R/W (-accel kvm)" else "Native TCG (${preFlight.recommendedAccel})"
            )

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenVmCatalogClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("download_vms_catalog_button")
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Download VMs (GUI)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onImportCvbiClick,
                    enabled = !isImportingCvbi,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("import_cvbi_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isImportingCvbi) "Importing..." else "Import .cvbi",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onImportSnapVmClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("import_snapvm_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Import .snapvm",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onOpenSetupAndAssets,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("open_setup_assets_button")
                ) {
                    Text(
                        text = "BIOS & Engines",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Button(
                    onClick = onCreateVmClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("create_vm_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create VM", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New VM",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun PreFlightStatusRow(label: String, ok: Boolean, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.secondary else Color(0xFFFFAB00),
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) MaterialTheme.colorScheme.secondary else Color(0xFFFFAB00)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VmConfigCard(
    vm: VirtualMachineEntity,
    hostSpecs: HostSystemSpecs,
    preFlightStatus: QemuPreFlightStatus,
    vmState: QemuProcessState,
    activePid: Int?,
    errorCount: Int = 0,
    cliPreview: String,
    onLaunch: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onEdit: () -> Unit,
    onClone: () -> Unit,
    onNativeSpeedBoost: () -> Unit,
    onAutoOptimize: () -> Unit = {},
    onApplyPerformanceTier: (VmPerformanceTier) -> Unit = {},
    onExportConfig: () -> Unit = {},
    onEnableAero3d: () -> Unit = {},
    onOpenErrorsWindow: () -> Unit = {},
    onMountIso: () -> Unit,
    onMountDriversIso: () -> Unit = onMountIso,
    onMountVirtioDrivers: () -> Unit = {},
    onEjectIso: () -> Unit,
    onMountDisk: () -> Unit,
    onDelete: () -> Unit
) {
    var showCli by remember { mutableStateOf(false) }
    val activeOsTheme = LocalOsVisualTheme.current

    val statusText = when (vmState) {
        QemuProcessState.RUNNING -> "● RUNNING (PID ${activePid ?: "?"})"
        QemuProcessState.PAUSED -> "❚❚ PAUSED (PID ${activePid ?: "?"})"
        QemuProcessState.STARTING -> "◌ STARTING..."
        QemuProcessState.ERROR -> "▲ LAUNCH ERROR"
        QemuProcessState.STOPPED -> "○ STOPPED"
    }
    val statusColor = when (vmState) {
        QemuProcessState.RUNNING -> MaterialTheme.colorScheme.secondary
        QemuProcessState.PAUSED -> Color(0xFFFFAB00)
        QemuProcessState.STARTING -> MaterialTheme.colorScheme.primary
        QemuProcessState.ERROR -> MaterialTheme.colorScheme.error
        QemuProcessState.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val cardCorner = when (activeOsTheme) {
        OsVisualTheme.WINDOWS_11_FLUENT -> 10.dp
        OsVisualTheme.MACOS_AQUA -> 16.dp
        OsVisualTheme.KALI_MATRIX -> 8.dp
        else -> 18.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardCorner))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (vmState == QemuProcessState.RUNNING) MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(cardCorner)
            )
            .testTag("vm_card_${vm.id}")
    ) {
        // Authentic OS Chrome Header Strip per selected theme
        when (activeOsTheme) {
            OsVisualTheme.MACOS_AQUA -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF5F57)))
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFEBC2E)))
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF28C840)))
                    }
                    Text(
                        text = "${vm.name}.app • Aqua VM Window",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OsVisualTheme.WINDOWS_11_FLUENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            OsVisualTheme.UBUNTU_YARU -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Text(
                        text = "GNOME / Yaru Shell Container",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            OsVisualTheme.KALI_MATRIX -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF070A0F))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "┌──(root㉿kali)-[~/vms/${vm.architecture}]",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            OsVisualTheme.SNAPVM_CYBER -> Unit
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = vm.engineType,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = vm.architecture,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${vm.bootloaderMode} • ${vm.gpuAccelMode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = vm.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${vm.osFamily} • ${vm.primaryImageFormat} • ${vm.displayResolution}" +
                        (if (vm.ioThreadEnabled) " • IOThread0" else "") +
                        (if (vm.usbXhciEnabled) " • xHCI" else "") +
                        (if (vm.guestAgentEnabled) " • QGA" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNativeSpeedBoost, modifier = Modifier.testTag("boost_vm_${vm.id}")) {
                        Icon(Icons.Default.Bolt, contentDescription = "Apply Native Speed Boost", tint = MaterialTheme.colorScheme.secondary)
                    }
                    IconButton(onClick = onClone, modifier = Modifier.testTag("clone_vm_${vm.id}")) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Clone VM", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_vm_${vm.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit VM", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_vm_${vm.id}")) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete VM", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecBadge(Icons.Default.DeveloperBoard, "${vm.cpuCores} vCPU • ${vm.cpuModel}")
                SpecBadge(Icons.Default.Memory, "${vm.ramLimitMb} MB • ${vm.storageController.uppercase()}")
                SpecBadge(Icons.Default.Bolt, "${if (vm.nativeSpeedMode) "NATIVE" else "STD"} TB ${vm.tcgTbSizeMb}M / ${vm.diskCacheMode}")
                SpecBadge(Icons.Default.DesktopWindows, "${vm.vgaCard}${if (vm.enable3dAcceleration) " [3D]" else ""} (${vm.displayResolution})")
                SpecBadge(Icons.Default.Lan, if (vm.ethernetEnabled) "${vm.nicModel} (NAT)" else "NIC Off")
                SpecBadge(Icons.Default.VolumeUp, "${vm.audioDevice} • ${vm.usbController}")
            }

            val bootHealth = remember(vm, hostSpecs, preFlightStatus) {
                VmBootHealthAdvisor.auditVm(vm, hostSpecs, preFlightStatus)
            }
            val healthColor = when {
                bootHealth.hasBlockingIssue -> MaterialTheme.colorScheme.error
                bootHealth.score >= 92 && !bootHealth.canAutoOptimize -> MaterialTheme.colorScheme.secondary
                bootHealth.score >= 75 -> MaterialTheme.colorScheme.primary
                else -> Color(0xFFFFAB00)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(healthColor.copy(alpha = 0.08f))
                    .border(1.dp, healthColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (bootHealth.hasBlockingIssue) Icons.Default.Warning else Icons.Default.AutoFixHigh,
                            contentDescription = "Boot Health Advisor",
                            tint = healthColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Boot Health ${bootHealth.score}/100 • ${bootHealth.badgeLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = healthColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (bootHealth.canAutoOptimize) {
                        OutlinedButton(
                            onClick = onAutoOptimize,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("auto_optimize_vm_${vm.id}")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Auto-Optimize", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                bootHealth.findings.take(2).forEach { finding ->
                    val fColor = when (finding.severity) {
                        HealthFindingSeverity.WARNING -> Color(0xFFFFAB00)
                        HealthFindingSeverity.OPTIMIZATION -> MaterialTheme.colorScheme.primary
                        HealthFindingSeverity.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = "• ${finding.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // One-Tap 3-Way Performance Profile Selector (Eco / Balanced / Max Turbo)
            val activePerformanceTier = remember(vm.performancePreset, vm.cpuCores, vm.tcgTbSizeMb) {
                VmPerformanceTier.fromVm(vm)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Performance Profile",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VmPerformanceTier.entries.forEach { tier ->
                        val specHint = when (tier) {
                            VmPerformanceTier.ECO -> "2vCPU • 128M • 30fps"
                            VmPerformanceTier.BALANCED -> "4vCPU • 256M • 60fps"
                            VmPerformanceTier.MAX_TURBO -> "6vCPU • 512M • 144fps"
                        }
                        FilterChip(
                            selected = activePerformanceTier == tier,
                            onClick = { onApplyPerformanceTier(tier) },
                            label = {
                                Text(
                                    text = "${tier.label} ($specHint)",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("vm_profile_${vm.id}_${tier.id.lowercase()}")
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val context = LocalContext.current
                val diskSizeLabel = remember(vm.primaryImageUri, vm.primaryImageSizeBytes) {
                    if (vm.primaryImageFormat.equals("QCOW2", ignoreCase = true)) {
                        val parsed = SystemToolsRunner.inspectDiskSizesWithQemuImgJson(context, vm.primaryImageUri)
                        if (parsed != null) {
                            "${vm.primaryImageName} (Actual: ${DiskImageParser.formatSize(parsed.actualSizeBytes)} • Virtual: ${DiskImageParser.formatSize(parsed.virtualSizeBytes)})"
                        } else {
                            "${vm.primaryImageName} (${DiskImageParser.formatSize(vm.primaryImageSizeBytes)})"
                        }
                    } else {
                        "${vm.primaryImageName} (${DiskImageParser.formatSize(vm.primaryImageSizeBytes)})"
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = diskSizeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!vm.uefiBiosName.isNullOrBlank()) {
                    Text(
                        text = "BIOS/Firmware: ${vm.uefiBiosName} (boot=${vm.bootOrder}, menu=${if (vm.bootMenuEnabled) "on" else "off"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (!vm.kernelName.isNullOrBlank()) {
                    Text(
                        text = "Direct Kernel: ${vm.kernelName}" + (vm.initrdName?.let { " + $it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!vm.driverIsoName.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Album, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Boot / Install ISO: ${vm.driverIsoName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onEjectIso,
                            modifier = Modifier.size(22.dp).testTag("eject_iso_vm_${vm.id}")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Eject ISO", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "No Boot ISO Mounted (tap Mount ISO to install OS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!vm.sharedFolderName.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderShared, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Shared Folder (${vm.sharedFolderMode}): ${vm.sharedFolderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (vm.customCliFlags.isNotBlank()) {
                    Text(
                        text = "Custom Flags: ${vm.customCliFlags}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onMountIso,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mount_iso_vm_${vm.id}")
                    ) {
                        Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            if (vm.driverIsoName.isNullOrBlank()) "Mount ISO" else "Swap ISO",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = onMountDisk,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mount_disk_vm_${vm.id}")
                    ) {
                        Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            "Mount Disk",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onMountDriversIso,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mount_drivers_iso_vm_${vm.id}")
                    ) {
                        Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Drivers",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = onMountVirtioDrivers,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mount_virtio_drivers_vm_${vm.id}")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "VirtIO",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = onEnableAero3d,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("enable_aero_3d_vm_${vm.id}")
                    ) {
                        Icon(Icons.Default.DesktopWindows, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Aero 3D",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showCli) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF06090F))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = cliPreview,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showCli = !showCli },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showCli) "Hide CLI" else "QEMU CLI", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = onExportConfig,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("export_snapvm_${vm.id}")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Export VM Config", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export VM Config", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = onOpenErrorsWindow,
                    shape = RoundedCornerShape(10.dp),
                    border = if (errorCount > 0) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("vm_errors_button_${vm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "VM Runtime Errors",
                        tint = if (errorCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (errorCount > 0) "Errors ($errorCount)" else "Errors",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (errorCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (vmState == QemuProcessState.RUNNING) {
                    OutlinedButton(
                        onClick = onPause,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                } else if (vmState == QemuProcessState.PAUSED) {
                    OutlinedButton(
                        onClick = onResume,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (vmState == QemuProcessState.RUNNING || vmState == QemuProcessState.PAUSED || vmState == QemuProcessState.STARTING) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stop_vm_button_${vm.id}")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop QEMU", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stop Machine", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            } else {
                Button(
                    onClick = onLaunch,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("launch_vm_button_${vm.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Launch VM", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Launch Machine", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun SpecBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
