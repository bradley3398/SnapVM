package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.VirtualMachineEntity
import com.example.engine.DiskImageInfo
import com.example.engine.DiskImageParser
import com.example.engine.HostSystemSpecs
import com.example.engine.QemuCommandBuilder
import com.example.engine.QemuPreFlightStatus
import com.example.engine.VirtualizationEngineType
import kotlin.math.roundToInt

private val EDIT_VM_CATEGORIES = listOf(
    "Media & Boot" to Icons.Default.Album,
    "CPU & Speed" to Icons.Default.Bolt,
    "Display & Audio" to Icons.Default.DisplaySettings,
    "Devices & Net" to Icons.Default.Lan,
    "QEMU Parameters" to Icons.Default.Tune
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditVmBottomSheet(
    vm: VirtualMachineEntity,
    hostSpecs: HostSystemSpecs,
    preFlight: QemuPreFlightStatus,
    createdLocalDisks: List<DiskImageInfo>,
    onMountIsoClick: (VirtualMachineEntity) -> Unit,
    onMountDriversIsoClick: (VirtualMachineEntity) -> Unit = onMountIsoClick,
    onMountVirtioDriversClick: (VirtualMachineEntity) -> Unit = {},
    onEjectIsoClick: (VirtualMachineEntity) -> Unit,
    onMountDiskClick: (VirtualMachineEntity) -> Unit,
    onSelectLocalDiskClick: (VirtualMachineEntity, DiskImageInfo) -> Unit,
    onDismiss: () -> Unit,
    onSave: (VirtualMachineEntity) -> Unit
) {
    val maxCores = hostSpecs.cpuCoreCount.coerceAtLeast(2)
    val maxRamMb = (hostSpecs.totalRamMb * 0.75f).toInt().coerceIn(512, 16384)

    var activeCategory by remember { mutableIntStateOf(0) }
    var engineType by remember(vm.id) { mutableStateOf(vm.engineType) }
    var architecture by remember(vm.id) { mutableStateOf(vm.architecture) }
    var displayBackend by remember(vm.id) { mutableStateOf(vm.displayBackend) }
    var gpuAccelMode by remember(vm.id) { mutableStateOf(vm.gpuAccelMode) }
    var vulkanIcdMode by remember(vm.id) { mutableStateOf(vm.vulkanIcdMode) }
    var displayResolution by remember(vm.id) { mutableStateOf(vm.displayResolution) }
    var virgl by remember(vm.id) { mutableStateOf(vm.virglOpenGlEs) }
    var turnipZink by remember(vm.id) { mutableStateOf(vm.turnipZinkEnabled) }
    var cores by remember(vm.id) { mutableFloatStateOf(vm.cpuCores.toFloat().coerceIn(1f, maxCores.toFloat())) }
    var ramMb by remember(vm.id) { mutableFloatStateOf(vm.ramLimitMb.toFloat().coerceIn(256f, maxRamMb.toFloat())) }
    var useKvm by remember(vm.id) { mutableStateOf(vm.useKvmIfAvailable) }
    var vGpu by remember(vm.id) { mutableStateOf(vm.vGpuEnabled) }
    var bootloaderMode by remember(vm.id) { mutableStateOf(vm.bootloaderMode) }
    var bootOrder by remember(vm.id, vm.bootOrder) { mutableStateOf(vm.bootOrder) }
    var bootMenuEnabled by remember(vm.id) { mutableStateOf(vm.bootMenuEnabled) }
    var audioBackend by remember(vm.id) {
        mutableStateOf(
            if (vm.audioBackend.lowercase() in QemuCommandBuilder.SUPPORTED_QEMU_AUDIO_BACKENDS) vm.audioBackend else "android_live"
        )
    }
    var audioDevice by remember(vm.id) { mutableStateOf(vm.audioDevice) }
    var vgaCard by remember(vm.id) { mutableStateOf(vm.vgaCard) }
    var enable3dAcceleration by remember(vm.id) { mutableStateOf(vm.enable3dAcceleration) }
    var nicModel by remember(vm.id) { mutableStateOf(vm.nicModel) }
    var storageController by remember(vm.id) { mutableStateOf(vm.storageController) }
    var usbController by remember(vm.id) { mutableStateOf(vm.usbController) }
    var hidDeviceMode by remember(vm.id) { mutableStateOf(vm.hidDeviceMode) }
    var cpuModel by remember(vm.id) { mutableStateOf(vm.cpuModel) }
    var nativeSpeedMode by remember(vm.id) { mutableStateOf(vm.nativeSpeedMode) }
    var tpm2Enabled by remember(vm.id) { mutableStateOf(vm.tpm2Enabled) }
    var ethernet by remember(vm.id) { mutableStateOf(vm.ethernetEnabled) }
    var portForwards by remember(vm.id) { mutableStateOf(vm.portForwardRules) }
    var tcgTbSizeMb by remember(vm.id) { mutableIntStateOf(vm.tcgTbSizeMb) }
    var diskCacheMode by remember(vm.id) { mutableStateOf(vm.diskCacheMode) }
    var ioThreadEnabled by remember(vm.id) { mutableStateOf(vm.ioThreadEnabled) }
    var virtioMultiQueue by remember(vm.id) { mutableStateOf(vm.virtioMultiQueue) }
    var virtioRngEnabled by remember(vm.id) { mutableStateOf(vm.virtioRngEnabled) }
    var usbXhciEnabled by remember(vm.id) { mutableStateOf(vm.usbXhciEnabled) }
    var guestAgentEnabled by remember(vm.id) { mutableStateOf(vm.guestAgentEnabled) }
    var virtioInputEnabled by remember(vm.id) { mutableStateOf(vm.virtioInputEnabled) }
    var gicVersion by remember(vm.id) { mutableIntStateOf(vm.gicVersion) }
    var rtcHostClock by remember(vm.id) { mutableStateOf(vm.rtcHostClock) }
    var pinPerformanceCores by remember(vm.id) { mutableStateOf(vm.pinPerformanceCores) }
    var fastTrimDiscard by remember(vm.id) { mutableStateOf(vm.fastTrimDiscard) }
    var ramPreallocEnabled by remember(vm.id) { mutableStateOf(vm.ramPreallocEnabled) }
    var noHpetOnX86 by remember(vm.id) { mutableStateOf(vm.noHpetOnX86) }
    var hyperVEnlightenments by remember(vm.id) { mutableStateOf(vm.hyperVEnlightenments) }
    var cpuExtraFlags by remember(vm.id) { mutableStateOf(vm.cpuExtraFlags) }
    var customFlags by remember(vm.id) { mutableStateOf(vm.customCliFlags) }

    LaunchedEffect(
        vm.driverIsoUri,
        vm.primaryImageUri,
        vm.architecture,
        vm.bootloaderMode,
        vm.storageController,
        vm.cpuModel,
        vm.vgaCard,
        vm.nicModel,
        vm.audioDevice,
        vm.usbController,
        vm.ramLimitMb,
        vm.cpuCores,
        vm.hyperVEnlightenments
    ) {
        engineType = vm.engineType
        architecture = vm.architecture
        displayBackend = vm.displayBackend
        gpuAccelMode = vm.gpuAccelMode
        vulkanIcdMode = vm.vulkanIcdMode
        displayResolution = vm.displayResolution
        virgl = vm.virglOpenGlEs
        turnipZink = vm.turnipZinkEnabled
        cores = vm.cpuCores.toFloat().coerceIn(1f, maxCores.toFloat())
        ramMb = vm.ramLimitMb.toFloat().coerceIn(256f, maxRamMb.toFloat())
        useKvm = vm.useKvmIfAvailable
        vGpu = vm.vGpuEnabled
        bootloaderMode = vm.bootloaderMode
        bootOrder = vm.bootOrder
        bootMenuEnabled = vm.bootMenuEnabled
        audioBackend = if (vm.audioBackend.lowercase() in QemuCommandBuilder.SUPPORTED_QEMU_AUDIO_BACKENDS) vm.audioBackend else "android_live"
        audioDevice = vm.audioDevice
        vgaCard = vm.vgaCard
        enable3dAcceleration = vm.enable3dAcceleration
        nicModel = vm.nicModel
        storageController = vm.storageController
        usbController = vm.usbController
        hidDeviceMode = vm.hidDeviceMode
        cpuModel = vm.cpuModel
        nativeSpeedMode = vm.nativeSpeedMode
        tpm2Enabled = vm.tpm2Enabled
        tcgTbSizeMb = vm.tcgTbSizeMb
        diskCacheMode = vm.diskCacheMode
        ioThreadEnabled = vm.ioThreadEnabled
        virtioMultiQueue = vm.virtioMultiQueue
        virtioRngEnabled = vm.virtioRngEnabled
        usbXhciEnabled = vm.usbXhciEnabled
        guestAgentEnabled = vm.guestAgentEnabled
        virtioInputEnabled = vm.virtioInputEnabled
        gicVersion = vm.gicVersion
        rtcHostClock = vm.rtcHostClock
        pinPerformanceCores = vm.pinPerformanceCores
        fastTrimDiscard = vm.fastTrimDiscard
        ramPreallocEnabled = vm.ramPreallocEnabled
        noHpetOnX86 = vm.noHpetOnX86
        hyperVEnlightenments = vm.hyperVEnlightenments
        cpuExtraFlags = vm.cpuExtraFlags
        customFlags = vm.customCliFlags
    }

    fun buildUpdatedVm(): VirtualMachineEntity = vm.copy(
        engineType = engineType,
        architecture = architecture,
        displayBackend = displayBackend,
        gpuAccelMode = gpuAccelMode,
        vulkanIcdMode = vulkanIcdMode,
        displayResolution = displayResolution,
        virglOpenGlEs = virgl,
        turnipZinkEnabled = turnipZink,
        cpuCores = cores.roundToInt(),
        ramLimitMb = ramMb.roundToInt(),
        useKvmIfAvailable = useKvm,
        vGpuEnabled = vGpu,
        bootloaderMode = bootloaderMode,
        bootOrder = bootOrder,
        bootMenuEnabled = bootMenuEnabled,
        audioBackend = audioBackend,
        audioDevice = audioDevice,
        vgaCard = vgaCard,
        enable3dAcceleration = enable3dAcceleration,
        nicModel = nicModel,
        storageController = storageController,
        usbController = usbController,
        hidDeviceMode = hidDeviceMode,
        cpuModel = cpuModel,
        nativeSpeedMode = nativeSpeedMode,
        tpm2Enabled = tpm2Enabled,
        ethernetEnabled = ethernet,
        portForwardRules = portForwards,
        tcgTbSizeMb = tcgTbSizeMb,
        diskCacheMode = diskCacheMode,
        ioThreadEnabled = ioThreadEnabled,
        virtioMultiQueue = virtioMultiQueue,
        virtioRngEnabled = virtioRngEnabled,
        usbXhciEnabled = usbXhciEnabled,
        guestAgentEnabled = guestAgentEnabled,
        virtioInputEnabled = virtioInputEnabled,
        gicVersion = gicVersion,
        rtcHostClock = rtcHostClock,
        pinPerformanceCores = pinPerformanceCores,
        fastTrimDiscard = fastTrimDiscard,
        ramPreallocEnabled = ramPreallocEnabled,
        noHpetOnX86 = noHpetOnX86,
        hyperVEnlightenments = hyperVEnlightenments,
        cpuExtraFlags = cpuExtraFlags,
        customCliFlags = customFlags
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxSheetHeight = (maxHeight - 32.dp).coerceAtMost(maxHeight * 0.85f).coerceAtLeast(300.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .heightIn(max = maxSheetHeight)
                    .testTag("edit_vm_dialog_surface"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Edit ${vm.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSave(buildUpdatedVm()) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("edit_vm_top_save_button")
                        ) {
                            Text("Save", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_edit_vm_sheet_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close edit VM dialog"
                            )
                        }
                    }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(EDIT_VM_CATEGORIES) { idx, (label, icon) ->
                    FilterChip(
                        selected = activeCategory == idx,
                        onClick = { activeCategory = idx },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeCategory) {
                    0 -> {
                        // Mounted Disk & Boot ISO Controls
                        CategorySectionCard("Mounted Boot ISO & Disk Images", Icons.Default.Storage, accentSecondary = true) {
                            // 1. Boot / Install ISO Drive (CD-ROM cdrom0)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Boot / Install ISO (CD-ROM cdrom0)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = vm.driverIsoName?.ifBlank { null } ?: "No ISO mounted — pick a Windows/Linux .iso to boot installer",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (!vm.driverIsoName.isNullOrBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!vm.driverIsoName.isNullOrBlank()) {
                                    Text(
                                        text = "Hardware: $architecture • $cpuModel • $bootloaderMode • $storageController • $vgaCard • $nicModel • ${cores.roundToInt()}c/${ramMb.roundToInt()}MB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.testTag("edit_vm_iso_hardware_summary")
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { onMountIsoClick(vm) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).testTag("edit_vm_mount_iso_button")
                                    ) {
                                        Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (vm.driverIsoName.isNullOrBlank()) "Mount ISO" else "Change ISO",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            softWrap = false
                                        )
                                    }
                                    if (!vm.driverIsoName.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = { onEjectIsoClick(vm) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier.testTag("edit_vm_eject_iso_button")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Eject ISO", modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Eject", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { onMountDriversIsoClick(vm) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).testTag("edit_vm_mount_drivers_iso_button")
                                    ) {
                                        Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            "Drivers ISO",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            softWrap = false
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onMountVirtioDriversClick(vm) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).testTag("edit_vm_virtio_drivers_button")
                                    ) {
                                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            "VirtIO ISO",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            // 2. Primary Disk Image (.qcow2 / .img / .raw / .vmdk / .vhdx / .vhd / .vdi / .iso)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Primary Disk / Boot Drive (${vm.primaryImageFormat})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (vm.primaryImageName.isNotBlank()) {
                                        "${vm.primaryImageName} (${DiskImageParser.formatSize(vm.primaryImageSizeBytes)})"
                                    } else {
                                        "No disk image attached"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FilledTonalButton(
                                    onClick = { onMountDiskClick(vm) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("edit_vm_mount_disk_button")
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Pick Disk / ISO File",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false
                                    )
                                }

                                if (createdLocalDisks.isNotEmpty()) {
                                    Text(
                                        text = "Or attach a created local virtual disk:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        createdLocalDisks.forEach { disk ->
                                            FilterChip(
                                                selected = vm.primaryImageUri == disk.uriOrPath,
                                                onClick = { onSelectLocalDiskClick(vm, disk) },
                                                label = {
                                                    Text(
                                                        "${disk.displayName} (${disk.detectedFormat})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        CategorySectionCard("Engine & Architecture", Icons.Default.Memory) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    VirtualizationEngineType.QEMU,
                                    VirtualizationEngineType.BOX64_FEX,
                                    VirtualizationEngineType.AVF_CROSVM
                                ).forEach { eng ->
                                    FilterChip(selected = engineType == eng, onClick = { engineType = eng }, label = { Text(eng) })
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(QemuCommandBuilder.ARCH_AARCH64, QemuCommandBuilder.ARCH_X86_64, QemuCommandBuilder.ARCH_I386).forEach { arch ->
                                    FilterChip(
                                        selected = architecture == arch,
                                        onClick = {
                                            architecture = arch
                                            bootloaderMode = QemuCommandBuilder.coerceOptionForArch(bootloaderMode, QemuCommandBuilder.bootloaderOptionsForArch(arch))
                                            cpuModel = QemuCommandBuilder.coerceOptionForArch(cpuModel, QemuCommandBuilder.cpuModelOptionsForArch(arch))
                                            vgaCard = QemuCommandBuilder.coerceOptionForArch(vgaCard, QemuCommandBuilder.vgaCardOptionsForArch(arch))
                                            audioDevice = QemuCommandBuilder.coerceOptionForArch(audioDevice, QemuCommandBuilder.soundCardOptionsForArch(arch))
                                            storageController = QemuCommandBuilder.coerceOptionForArch(storageController, QemuCommandBuilder.storageControllerOptionsForArch(arch))
                                            nicModel = QemuCommandBuilder.coerceOptionForArch(nicModel, QemuCommandBuilder.nicModelOptionsForArch(arch))
                                            usbController = QemuCommandBuilder.coerceOptionForArch(usbController, QemuCommandBuilder.usbControllerOptionsForArch(arch))
                                            hidDeviceMode = QemuCommandBuilder.coerceOptionForArch(hidDeviceMode, QemuCommandBuilder.hidDeviceModeOptionsForArch(arch))
                                        },
                                        label = { Text(arch) }
                                    )
                                }
                            }
                        }

                        CategorySectionCard("BIOS / UEFI & Boot Order ($architecture)", Icons.Default.Memory, accentSecondary = true) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.bootloaderOptionsForArch(architecture).forEach { (modeId, lbl) ->
                                    FilterChip(
                                        selected = bootloaderMode == modeId,
                                        onClick = { bootloaderMode = modeId },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            val bootLabels = listOf(
                                "dc" to "ISO First (dc)",
                                "cd" to "Disk First (cd)",
                                "c" to "Disk Only (c)",
                                "d" to "ISO Only (d)",
                                "ncd" to "PXE Net First (ncd)"
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                bootLabels.forEach { (order, lbl) ->
                                    FilterChip(
                                        selected = bootOrder == order,
                                        onClick = { bootOrder = order },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            ToggleRow("Enable BIOS/UEFI Boot Menu (-boot menu=on)", bootMenuEnabled) { bootMenuEnabled = it }
                        }
                    }

                    1 -> {
                        CategorySectionCard("CPU, RAM & Silicon Profile", Icons.Default.Bolt) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("-smp vCPU Cores", style = MaterialTheme.typography.labelMedium)
                                Text("${cores.roundToInt()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(value = cores, onValueChange = { cores = it }, valueRange = 1f..maxCores.toFloat(), steps = (maxCores - 2).coerceAtLeast(0))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("-m Memory (MB)", style = MaterialTheme.typography.labelMedium)
                                Text("${ramMb.roundToInt()}M", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                            Slider(value = ramMb, onValueChange = { ramMb = (it / 256f).roundToInt() * 256f }, valueRange = 256f..maxRamMb.toFloat())

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.cpuModelOptionsForArch(architecture).forEach { (cpuId, lbl) ->
                                    FilterChip(selected = cpuModel == cpuId, onClick = { cpuModel = cpuId }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            ToggleRow("Native Speed Engine (pauth-impdef + OOM Governor)", nativeSpeedMode) { nativeSpeedMode = it }
                        }

                        CategorySectionCard("JIT Cache & Hypervisor Acceleration", Icons.Default.Bolt, accentSecondary = true) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(128, 256, 512, 1024, 2048).forEach { tb ->
                                    FilterChip(selected = tcgTbSizeMb == tb, onClick = { tcgTbSizeMb = tb }, label = { Text("${tb}MB") })
                                }
                                listOf("unsafe", "writeback", "none").forEach { cm ->
                                    FilterChip(selected = diskCacheMode == cm, onClick = { diskCacheMode = cm }, label = { Text("cache=$cm") })
                                }
                            }
                            ToggleRow("Use KVM (/dev/kvm: ${preFlight.kvmAccessible})", useKvm) { useKvm = it }
                            ToggleRow("Dedicated IOThread (-object iothread,id=iothread0)", ioThreadEnabled) { ioThreadEnabled = it }
                            ToggleRow("VirtIO Multi-Queue Block/SCSI", virtioMultiQueue) { virtioMultiQueue = it }
                            ToggleRow("VirtIO-RNG Entropy Accelerator", virtioRngEnabled) { virtioRngEnabled = it }
                            ToggleRow("Host-Synchronized RTC Clock", rtcHostClock) { rtcHostClock = it }
                            ToggleRow("Pin QEMU to Big/Prime CPU Cores", pinPerformanceCores) { pinPerformanceCores = it }
                            ToggleRow("VirtIO Sparse TRIM (discard=unmap)", fastTrimDiscard) { fastTrimDiscard = it }
                            ToggleRow("Preallocate Guest RAM (-mem-prealloc)", ramPreallocEnabled) { ramPreallocEnabled = it }
                            if (architecture == QemuCommandBuilder.ARCH_AARCH64) {
                                ToggleRow("ARM64 GICv3 Interrupt Controller", gicVersion == 3) { gicVersion = if (it) 3 else 2 }
                            } else {
                                ToggleRow("Disable Legacy HPET Timer (hpet=off)", noHpetOnX86) { noHpetOnX86 = it }
                                ToggleRow("Windows Hyper-V Enlightenments (hv-time/hv-vapic)", hyperVEnlightenments) { hyperVEnlightenments = it }
                            }
                            OutlinedTextField(
                                value = cpuExtraFlags,
                                onValueChange = { cpuExtraFlags = it },
                                label = { Text("CPU Flags (e.g. pmu=off)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    2 -> {
                        CategorySectionCard("Windows 7 / Vista Display Accelerator (No Code 43)", Icons.Default.Bolt, accentSecondary = true) {
                            Text(
                                text = "Use QXL 128MB (qxldod/qxl on VirtIO ISO) or VirtIO-VGA for crisp Windows 7 WDDM acceleration without Code 43. Note: QEMU's vmware-svga only emulates 2D XPDM—VMware Tools' WDDM 'SVGA 3D' driver causes Code 43 in QEMU.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        vGpu = true
                                        enable3dAcceleration = true
                                        virgl = false
                                        turnipZink = false
                                        vgaCard = if (architecture == QemuCommandBuilder.ARCH_AARCH64) "virtio-gpu-pci" else "qxl-vga"
                                        gpuAccelMode = "AERO_WDDM_3D"
                                        onMountVirtioDriversClick(vm)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_vm_enable_aero_3d_svga_button")
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Win7 QXL 128MB", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        vGpu = true
                                        enable3dAcceleration = true
                                        virgl = true
                                        turnipZink = true
                                        vgaCard = if (architecture == QemuCommandBuilder.ARCH_AARCH64) "virtio-gpu-pci" else "virtio-vga"
                                        gpuAccelMode = "VIRGL_OPENGL_ES"
                                        onMountVirtioDriversClick(vm)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_vm_enable_aero_3d_virtio_button")
                                ) {
                                    Icon(Icons.Default.DisplaySettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Aero 3D (VirtIO)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                                }
                            }
                        }

                        CategorySectionCard("Graphics, 3D Acceleration & Display", Icons.Default.DisplaySettings) {
                            ToggleRow("VirtIO GPU Enabled", vGpu) { vGpu = it }
                            ToggleRow("Enable 3D Acceleration (VirGL / GL4ES / Turnip / Aero WDDM)", enable3dAcceleration) {
                                enable3dAcceleration = it
                                virgl = it
                            }
                            ToggleRow("Mesa Turnip Vulkan + Zink", turnipZink) { turnipZink = it }
                            Text("Compatible GPUs for $architecture:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.vgaCardOptionsForArch(architecture).forEach { (cardId, lbl) ->
                                    FilterChip(selected = vgaCard == cardId, onClick = { vgaCard = cardId }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.GPU_ACCEL_MODES.forEach { (gpuId, lbl) ->
                                    FilterChip(
                                        selected = gpuAccelMode == gpuId,
                                        onClick = {
                                            gpuAccelMode = gpuId
                                            vGpu = true
                                            virgl = gpuId != "VIRTIO_2D"
                                            enable3dAcceleration = gpuId != "VIRTIO_2D"
                                        },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("640x360", "800x600", "960x540", "1024x768", "1280x720", "1920x1080").forEach { res ->
                                    FilterChip(selected = displayResolution == res, onClick = { displayResolution = res }, label = { Text(res, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            Text(
                                text = if (preFlight.capabilities.supportsNativeSdl) {
                                    "Display Backend (Full QEMU SDL2 + GL Unlocked):"
                                } else {
                                    "Display Backend (Headless QEMU — SDL auto-hidden):"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.availableDisplayBackendOptions(preFlight.capabilities.supportsNativeSdl).forEach { (backend, label) ->
                                    FilterChip(
                                        selected = displayBackend.equals(backend, ignoreCase = true),
                                        onClick = { displayBackend = backend },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        CategorySectionCard("Guest Audio Engine (Win7 / Win11 / Linux)", Icons.Default.DisplaySettings, accentSecondary = true) {
                            val audioEnabled = !audioDevice.equals("none", ignoreCase = true)
                            ToggleRow(
                                label = "Audio Output (ich9-intel-hda + hda-duplex)",
                                checked = audioEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        audioDevice = "ich9-intel-hda"
                                        if (audioBackend == "none") {
                                            audioBackend = if (displayBackend.equals(QemuCommandBuilder.DISPLAY_SPICE, ignoreCase = true)) {
                                                "spice"
                                            } else {
                                                "android_live"
                                            }
                                        }
                                    } else {
                                        audioDevice = "none"
                                    }
                                }
                            )
                            if (audioEnabled) {
                                Text("Compatible Sound Cards ($architecture):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QemuCommandBuilder.soundCardOptionsForArch(architecture).filter { it.first != "none" }.forEach { (id, lbl) ->
                                        FilterChip(selected = audioDevice == id, onClick = { audioDevice = id }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                                Text("Host Audio Driver (-audiodev):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QemuCommandBuilder.AUDIO_BACKEND_OPTIONS.forEach { (ab, lbl) ->
                                        FilterChip(
                                            selected = audioBackend == ab,
                                            onClick = { audioBackend = ab },
                                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        CategorySectionCard("Storage Bus, NIC, USB & HID", Icons.Default.Lan) {
                            Text(
                                "Disk Controller Type (SATA / NVMe / SCSI / IDE):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.storageControllerOptionsForArch(architecture).forEach { (id, lbl) ->
                                    FilterChip(
                                        selected = storageController == id,
                                        onClick = { storageController = id },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("edit_storage_ctrl_chip_$id")
                                    )
                                }
                            }
                            ToggleRow("VirtIO Net (-netdev user,id=net0)", ethernet) { ethernet = it }
                            if (ethernet) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QemuCommandBuilder.nicModelOptionsForArch(architecture).forEach { (id, lbl) ->
                                        FilterChip(selected = nicModel == id, onClick = { nicModel = id }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                                OutlinedTextField(
                                    value = portForwards,
                                    onValueChange = { portForwards = it },
                                    label = { Text("Host Port Forwarding (hostfwd)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.usbControllerOptionsForArch(architecture).forEach { (id, lbl) ->
                                    FilterChip(
                                        selected = usbController == id,
                                        onClick = { usbController = id; usbXhciEnabled = id != "none" },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.hidDeviceModeOptionsForArch(architecture).forEach { (id, lbl) ->
                                    FilterChip(selected = hidDeviceMode == id, onClick = { hidDeviceMode = id }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            ToggleRow("QEMU Guest Agent (org.qemu.guest_agent.0)", guestAgentEnabled) { guestAgentEnabled = it }
                            ToggleRow("VirtIO HID Keyboard/Tablet PCI", virtioInputEnabled) { virtioInputEnabled = it }
                            OutlinedTextField(
                                value = customFlags,
                                onValueChange = { customFlags = it },
                                label = { Text("Advanced Custom CLI Flags") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    4 -> {
                        CategorySectionCard("QEMU Parameters & CLI Command Line", Icons.Default.Tune, accentSecondary = true) {
                            Text(
                                text = "Live QEMU 11.1.4 arguments generated from your configured VM selections:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val updatedVm = buildUpdatedVm()
                            val cliString = remember(updatedVm, preFlight.capabilities) {
                                QemuCommandBuilder.generateCliPreview(
                                    vm = updatedVm,
                                    primaryPath = updatedVm.primaryImageName,
                                    driverIsoPath = updatedVm.driverIsoName,
                                    uefiBiosPath = updatedVm.uefiBiosName,
                                    qemuCapabilities = preFlight.capabilities
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF070B14))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = cliString,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFF80D8FF)
                                )
                            }

                            val context = androidx.compose.ui.platform.LocalContext.current
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            OutlinedButton(
                                onClick = {
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("QEMU CLI Parameters", cliString))
                                },
                                modifier = Modifier.fillMaxWidth().testTag("edit_copy_qemu_parameters_button")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Configured QEMU Parameters")
                            }

                            OutlinedTextField(
                                value = customFlags,
                                onValueChange = { customFlags = it },
                                label = { Text("QEMU Parameters Field (Custom Flags)") },
                                placeholder = { Text("e.g. -no-reboot -snapshot") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("edit_input_custom_cli_flags")
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Button(
                onClick = { onSave(buildUpdatedVm()) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("edit_vm_bottom_save_button")
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }
                }
            }
        }
    }
}
