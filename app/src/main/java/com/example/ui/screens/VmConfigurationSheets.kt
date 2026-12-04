package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.DiskImageInfo
import com.example.engine.DiskImageParser
import com.example.engine.HostSystemSpecs
import com.example.engine.IsoOsDetectionResult
import com.example.engine.QemuCommandBuilder
import com.example.engine.QemuPreFlightStatus
import com.example.engine.VirtualizationEngineType
import com.example.ui.theme.OsVisualTheme
import com.example.viewmodel.PickedSafFile
import kotlin.math.roundToInt

enum class SafPickerTarget {
    PRIMARY_IMAGE,
    DRIVER_ISO,
    UEFI_BIOS,
    HOTSWAP_ISO,
    KERNEL_FILE,
    INITRD_FILE,
    DTB_FILE,
    MOUNT_VM_ISO,
    MOUNT_VM_DRIVERS_ISO,
    MOUNT_VM_DISK,
    IMPORT_VECTRAS_CVBI,
    IMPORT_SNAPVM
}

data class CreateVmRequest(
    val name: String,
    val osFamily: String,
    val engineType: String,
    val architecture: String,
    val cores: Int,
    val ramMb: Int,
    val primaryImage: PickedSafFile,
    val driverIso: PickedSafFile?,
    val uefiBios: PickedSafFile?,
    val useKvm: Boolean,
    val displayBackend: String,
    val displayPort: Int,
    val virglOpenGlEs: Boolean,
    val turnipZinkEnabled: Boolean,
    val vGpuEnabled: Boolean,
    val gpuAccelMode: String,
    val vulkanIcdMode: String,
    val displayResolution: String,
    val audioBackend: String,
    val audioDevice: String,
    val ethernetEnabled: Boolean,
    val portForwardRules: String,
    val sharedFolderUri: String?,
    val sharedFolderName: String?,
    val sharedFolderMode: String,
    val bootloaderMode: String,
    val bootOrder: String,
    val bootMenuEnabled: Boolean,
    val biosFirmwareOption: String,
    val kernelFile: PickedSafFile?,
    val initrdFile: PickedSafFile?,
    val dtbFile: PickedSafFile?,
    val kernelCmdline: String,
    val performancePreset: String,
    val tcgTbSizeMb: Int,
    val diskCacheMode: String,
    val diskAioMode: String,
    val ioThreadEnabled: Boolean,
    val virtioMultiQueue: Boolean,
    val virtioRngEnabled: Boolean,
    val virtioBalloonEnabled: Boolean,
    val usbXhciEnabled: Boolean,
    val guestAgentEnabled: Boolean,
    val virtioInputEnabled: Boolean,
    val gicVersion: Int,
    val rtcHostClock: Boolean,
    val pinPerformanceCores: Boolean,
    val fastTrimDiscard: Boolean,
    val ramPreallocEnabled: Boolean,
    val noHpetOnX86: Boolean,
    val hyperVEnlightenments: Boolean,
    val cpuExtraFlags: String,
    val vgaCard: String,
    val enable3dAcceleration: Boolean,
    val nicModel: String,
    val storageController: String,
    val usbController: String,
    val hidDeviceMode: String,
    val cpuModel: String,
    val nativeSpeedMode: Boolean,
    val tpm2Enabled: Boolean,
    val customCliFlags: String,
    val launchNow: Boolean
)

private data class VmCreateCategory(
    val title: String,
    val icon: ImageVector,
    val tag: String
)

private val VM_CREATE_CATEGORIES = listOf(
    VmCreateCategory("1. Basics", Icons.Default.Speed, "vm_cat_basics"),
    VmCreateCategory("2. Storage", Icons.Default.Storage, "vm_cat_storage"),
    VmCreateCategory("3. CPU & Speed", Icons.Default.Memory, "vm_cat_cpu"),
    VmCreateCategory("4. Display & Audio", Icons.Default.DisplaySettings, "vm_cat_display"),
    VmCreateCategory("5. BIOS & Net", Icons.Default.Lan, "vm_cat_bios_net"),
    VmCreateCategory("6. QEMU Parameters", Icons.Default.Tune, "vm_cat_qemu_parameters")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateVmBottomSheet(
    hostSpecs: HostSystemSpecs,
    preFlight: QemuPreFlightStatus,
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
    onSelectOsTheme: (OsVisualTheme) -> Unit,
    pickedPrimary: PickedSafFile?,
    pickedDriver: PickedSafFile?,
    pickedBios: PickedSafFile?,
    pickedKernel: PickedSafFile?,
    pickedInitrd: PickedSafFile?,
    pickedDtb: PickedSafFile?,
    pickedSharedFolder: Pair<String, String>?,
    autoLinkedArm64Uefi: PickedSafFile?,
    autoLinkedX86Uefi: PickedSafFile?,
    autoLinkedSeaBios: PickedSafFile?,
    autoLinkedVirtioWinIso: PickedSafFile?,
    onPickFile: (SafPickerTarget) -> Unit,
    onPickSharedFolder: () -> Unit,
    onAttachVirtioDriversIso: () -> Unit = {},
    onDismiss: () -> Unit,
    onCreateVm: (CreateVmRequest) -> Unit
) {
    val maxCores = hostSpecs.cpuCoreCount.coerceAtLeast(2)
    val maxRamMb = (hostSpecs.totalRamMb * 0.75f).toInt().coerceIn(512, 16384)
    val defaultBigCores = if (preFlight.kvmAccessible) {
        (maxCores - 1).coerceIn(2, 6)
    } else {
        com.example.engine.ProcTelemetryReader.recommendedTcgCores().coerceIn(2, maxCores)
    }

    var activeCategory by remember { mutableIntStateOf(0) }

    var selectedPresetId by remember { mutableStateOf("WIN11_ARM64_TURBO") }
    var name by remember { mutableStateOf("Windows 11 ARM64 X2 Elite") }
    var osFamily by remember { mutableStateOf("Windows") }
    var engineType by remember { mutableStateOf(VirtualizationEngineType.QEMU) }
    var architecture by remember { mutableStateOf(QemuCommandBuilder.ARCH_AARCH64) }
    var coresSlider by remember { mutableFloatStateOf(defaultBigCores.toFloat()) }
    var ramSliderMb by remember { mutableFloatStateOf(3072f.coerceAtMost(maxRamMb.toFloat())) }

    var useKvm by remember { mutableStateOf(preFlight.kvmAccessible) }
    var displayBackend by remember { mutableStateOf(QemuCommandBuilder.DISPLAY_VNC) }
    var displayPortText by remember { mutableStateOf("5900") }
    var gpuAccelMode by remember { mutableStateOf("VIRGL_OPENGL_ES") }
    var vulkanIcdMode by remember { mutableStateOf("AUTO") }
    var displayResolution by remember { mutableStateOf("1280x720") }
    var virglOpenGlEs by remember { mutableStateOf(true) }
    var turnipZinkEnabled by remember { mutableStateOf(true) }
    var vGpuEnabled by remember { mutableStateOf(true) }

    var cpuModel by remember { mutableStateOf("SNAPDRAGON_X2_ELITE") }
    var nativeSpeedMode by remember { mutableStateOf(true) }
    var vgaCard by remember { mutableStateOf("ramfb") }
    var enable3dAcceleration by remember { mutableStateOf(true) }
    var nicModel by remember { mutableStateOf("e1000e") }
    var storageController by remember { mutableStateOf("nvme") }
    var usbController by remember { mutableStateOf("qemu-xhci") }
    var hidDeviceMode by remember { mutableStateOf("USB_TABLET_KBD") }
    var tpm2Enabled by remember { mutableStateOf(false) }

    var bootloaderMode by remember { mutableStateOf("UEFI_EDK2") }
    var biosFirmwareOption by remember { mutableStateOf("AUTO") }
    var bootOrder by remember { mutableStateOf("dc") }
    var bootMenuEnabled by remember { mutableStateOf(true) }
    var kernelCmdline by remember { mutableStateOf("console=ttyAMA0 root=/dev/vda1 rw") }

    var performancePreset by remember { mutableStateOf("TURBO_MAX") }
    var tcgTbSizeMb by remember { mutableIntStateOf(512) }
    var diskCacheMode by remember { mutableStateOf("unsafe") }
    var diskAioMode by remember { mutableStateOf("threads") }
    var ioThreadEnabled by remember { mutableStateOf(true) }
    var virtioMultiQueue by remember { mutableStateOf(true) }
    var virtioRngEnabled by remember { mutableStateOf(true) }
    var virtioBalloonEnabled by remember { mutableStateOf(true) }
    var usbXhciEnabled by remember { mutableStateOf(true) }
    var guestAgentEnabled by remember { mutableStateOf(true) }
    var virtioInputEnabled by remember { mutableStateOf(true) }
    var gicVersion by remember { mutableIntStateOf(3) }
    var rtcHostClock by remember { mutableStateOf(true) }
    var pinPerformanceCores by remember { mutableStateOf(true) }
    var fastTrimDiscard by remember { mutableStateOf(true) }
    var ramPreallocEnabled by remember { mutableStateOf(false) }
    var noHpetOnX86 by remember { mutableStateOf(true) }
    var hyperVEnlightenments by remember { mutableStateOf(true) }
    var cpuExtraFlags by remember { mutableStateOf("pmu=off") }

    var showInlineDiskCreator by remember { mutableStateOf(true) }
    var inlineDiskName by remember { mutableStateOf("win11_arm64_root") }
    var inlineDiskFormat by remember { mutableStateOf("qcow2") }
    var inlineDiskSizeGb by remember { mutableFloatStateOf(64f) }
    var inlineClusterKb by remember { mutableIntStateOf(128) }
    var inlinePrealloc by remember { mutableStateOf("off") }
    var inlineLazyRefcounts by remember { mutableStateOf(true) }

    var audioBackend by remember { mutableStateOf("android_live") }
    var audioDevice by remember { mutableStateOf("intel-hda") }

    var ethernetEnabled by remember { mutableStateOf(true) }
    var portForwardRules by remember { mutableStateOf("tcp::2222-:22,tcp::8080-:80") }
    var sharedFolderMode by remember { mutableStateOf("virtio-9p") }
    var customCliFlags by remember { mutableStateOf("") }
    var userEditedName by remember { mutableStateOf(false) }
    var lastAutoAppliedIsoUri by remember { mutableStateOf<String?>(null) }

    val activeDetectedPair: Pair<String, IsoOsDetectionResult>? = remember(pickedPrimary, pickedDriver) {
        when {
            pickedPrimary?.detectedOs != null && !pickedPrimary.detectedOs.isDriverOrUtilityIso ->
                pickedPrimary.uriString to pickedPrimary.detectedOs
            pickedDriver?.detectedOs != null && !pickedDriver.detectedOs.isDriverOrUtilityIso ->
                pickedDriver.uriString to pickedDriver.detectedOs
            else -> null
        }
    }
    val activeDetectedOs: IsoOsDetectionResult? = activeDetectedPair?.second

    LaunchedEffect(activeDetectedPair?.first) {
        val (isoUri, detected) = activeDetectedPair ?: return@LaunchedEffect
        if (isoUri == lastAutoAppliedIsoUri) return@LaunchedEffect
        lastAutoAppliedIsoUri = isoUri
        selectedPresetId = "ISO_AUTO_${detected.osId}"
        osFamily = detected.osFamily
        engineType = VirtualizationEngineType.QEMU
        architecture = detected.architecture
        coresSlider = detected.recommendedCores.coerceIn(1, maxCores).toFloat()
        ramSliderMb = detected.recommendedRamMb.coerceIn(256, maxRamMb).toFloat()
        bootloaderMode = detected.bootloaderMode
        biosFirmwareOption = "AUTO"
        bootOrder = "dc"
        cpuModel = detected.cpuModel
        vgaCard = detected.vgaCard
        enable3dAcceleration = detected.enable3dAcceleration
        virglOpenGlEs = detected.enable3dAcceleration
        vGpuEnabled = true
        gpuAccelMode = detected.gpuAccelMode
        storageController = detected.storageController
        nicModel = detected.nicModel
        audioDevice = detected.audioDevice
        usbController = detected.usbController
        usbXhciEnabled = detected.usbController != "none"
        hidDeviceMode = detected.hidDeviceMode
        hyperVEnlightenments = detected.hyperVEnlightenments
        noHpetOnX86 = detected.noHpetOnX86
        virtioRngEnabled = detected.virtioRngEnabled
        virtioBalloonEnabled = detected.virtioBalloonEnabled
        tpm2Enabled = detected.tpm2Enabled
        displayResolution = detected.displayResolution
        cpuExtraFlags = if (detected.architecture == QemuCommandBuilder.ARCH_AARCH64) "pmu=off" else ""
        inlineDiskName = detected.inlineDiskNameHint
        inlineDiskSizeGb = detected.recommendedDiskSizeGb.toFloat()
        kernelCmdline = if (detected.architecture == QemuCommandBuilder.ARCH_AARCH64) {
            "console=ttyAMA0 root=/dev/vda1 rw"
        } else {
            "console=ttyS0 root=/dev/vda1 rw"
        }
        if (!userEditedName) {
            name = detected.recommendedVmName
        }
        onSelectOsTheme(detected.recommendedTheme)
    }

    val effectiveBios: PickedSafFile? = when (biosFirmwareOption) {
        "NONE" -> null
        "CUSTOM_SAF" -> pickedBios
        else -> pickedBios ?: when {
            bootloaderMode.startsWith("SEABIOS_") || architecture == QemuCommandBuilder.ARCH_I386 -> autoLinkedSeaBios
            architecture == QemuCommandBuilder.ARCH_AARCH64 -> autoLinkedArm64Uefi
            architecture == QemuCommandBuilder.ARCH_X86_64 -> autoLinkedX86Uefi
            else -> null
        }
    }
    val effectiveDriverIso: PickedSafFile? = pickedDriver ?: if (
        osFamily.equals("Windows", ignoreCase = true) && activeDetectedOs?.osId != "WIN98_X86"
    ) {
        autoLinkedVirtioWinIso
    } else {
        null
    }
    val parsedPort = displayPortText.toIntOrNull()?.coerceIn(5900, 65535) ?: 5900

    fun buildRequest(launchNow: Boolean, primary: PickedSafFile) = CreateVmRequest(
        name = name,
        osFamily = osFamily,
        engineType = engineType,
        architecture = architecture,
        cores = coresSlider.roundToInt(),
        ramMb = ramSliderMb.roundToInt(),
        primaryImage = primary,
        driverIso = effectiveDriverIso,
        uefiBios = effectiveBios,
        useKvm = useKvm,
        displayBackend = displayBackend,
        displayPort = parsedPort,
        virglOpenGlEs = virglOpenGlEs,
        turnipZinkEnabled = turnipZinkEnabled,
        vGpuEnabled = vGpuEnabled,
        gpuAccelMode = gpuAccelMode,
        vulkanIcdMode = vulkanIcdMode,
        displayResolution = displayResolution,
        audioBackend = audioBackend,
        audioDevice = audioDevice,
        ethernetEnabled = ethernetEnabled,
        portForwardRules = portForwardRules,
        sharedFolderUri = pickedSharedFolder?.first,
        sharedFolderName = pickedSharedFolder?.second,
        sharedFolderMode = sharedFolderMode,
        bootloaderMode = bootloaderMode,
        bootOrder = bootOrder,
        bootMenuEnabled = bootMenuEnabled,
        biosFirmwareOption = biosFirmwareOption,
        kernelFile = pickedKernel,
        initrdFile = pickedInitrd,
        dtbFile = pickedDtb,
        kernelCmdline = kernelCmdline,
        performancePreset = performancePreset,
        tcgTbSizeMb = tcgTbSizeMb,
        diskCacheMode = diskCacheMode,
        diskAioMode = diskAioMode,
        ioThreadEnabled = ioThreadEnabled,
        virtioMultiQueue = virtioMultiQueue,
        virtioRngEnabled = virtioRngEnabled,
        virtioBalloonEnabled = virtioBalloonEnabled,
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
        vgaCard = vgaCard,
        enable3dAcceleration = enable3dAcceleration,
        nicModel = nicModel,
        storageController = storageController,
        usbController = usbController,
        hidDeviceMode = hidDeviceMode,
        cpuModel = cpuModel,
        nativeSpeedMode = nativeSpeedMode,
        tpm2Enabled = tpm2Enabled,
        customCliFlags = customCliFlags,
        launchNow = launchNow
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
                    .testTag("create_vm_dialog_surface"),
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
                    // Sticky Header + Top Launch/Disk Button + Explicit Close Button + Live Config Summary Strip
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create Virtual Machine",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$engineType • $architecture • ${coresSlider.roundToInt()} vCPU • ${ramSliderMb.roundToInt()}MB • $bootloaderMode • ${if (pickedPrimary != null) "Disk Ready" else "Needs Disk"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (pickedPrimary != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (pickedPrimary != null) {
                                Button(
                                    onClick = {
                                        onCreateVm(buildRequest(launchNow = true, primary = pickedPrimary))
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("create_vm_top_launch_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Launch", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        onCreateInlineVirtualDisk(
                                            inlineDiskName,
                                            inlineDiskFormat,
                                            inlineDiskSizeGb.roundToInt(),
                                            inlineClusterKb,
                                            inlinePrealloc,
                                            inlineLazyRefcounts
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("create_vm_top_quick_disk_button")
                                ) {
                                    Text("+ ${inlineDiskSizeGb.roundToInt()}G Disk", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("close_create_vm_sheet_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close create VM dialog"
                                )
                            }
                        }

                        // Friendly 3-Step Readiness Strip
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SetupStepPill(
                                label = "1. OS Preset",
                                done = true
                            )
                            SetupStepPill(
                                label = if (pickedPrimary != null) "2. Disk Ready" else "2. Pick or Create Disk",
                                done = pickedPrimary != null
                            )
                            SetupStepPill(
                                label = if (pickedPrimary != null) "3. Ready to Launch" else "3. Launch",
                                done = pickedPrimary != null
                            )
                        }

                // Clean Categorized Tabs
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(VM_CREATE_CATEGORIES) { idx, cat ->
                        FilterChip(
                            selected = activeCategory == idx,
                            onClick = { activeCategory = idx },
                            leadingIcon = {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = cat.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag(cat.tag)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Scrollable Category Body (weight 1f with fill=false guarantees header & launch bar never clip)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeCategory) {
                    0 -> {
                        // CATEGORY 1: BASICS & PRESETS
                        CategorySectionCard(
                            title = "Step 1: Pick an OS Preset",
                            icon = Icons.Default.Speed
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                QemuCommandBuilder.VM_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = selectedPresetId == preset.id,
                                        onClick = {
                                            userEditedName = false
                                            selectedPresetId = preset.id
                                            name = preset.defaultVmName
                                            osFamily = preset.osFamily
                                            engineType = preset.engineType
                                            architecture = preset.architecture
                                            coresSlider = preset.recommendedCores.coerceIn(1, maxCores).toFloat()
                                            ramSliderMb = preset.recommendedRamMb.coerceIn(256, maxRamMb).toFloat()
                                            displayBackend = preset.displayBackend
                                            virglOpenGlEs = preset.virglOpenGlEs
                                            turnipZinkEnabled = preset.turnipZinkEnabled
                                            vGpuEnabled = preset.vGpuEnabled
                                            gpuAccelMode = preset.gpuAccelMode
                                            bootloaderMode = preset.bootloaderMode
                                            performancePreset = preset.performancePreset
                                            tcgTbSizeMb = preset.tcgTbSizeMb
                                            diskCacheMode = preset.diskCacheMode
                                            diskAioMode = preset.diskAioMode
                                            ioThreadEnabled = preset.ioThreadEnabled
                                            virtioMultiQueue = preset.virtioMultiQueue
                                            virtioRngEnabled = preset.virtioRngEnabled
                                            virtioBalloonEnabled = preset.virtioBalloonEnabled
                                            cpuExtraFlags = preset.cpuExtraFlags
                                            customCliFlags = preset.customCliFlags
                                            vgaCard = preset.vgaCard
                                            enable3dAcceleration = preset.enable3dAcceleration
                                            nicModel = preset.nicModel
                                            storageController = preset.storageController
                                            usbController = preset.usbController
                                            hidDeviceMode = preset.hidDeviceMode
                                            cpuModel = preset.cpuModel
                                            audioDevice = preset.audioDevice
                                            audioBackend = preset.audioBackend
                                            displayResolution = preset.displayResolution
                                            hyperVEnlightenments = preset.osFamily.equals("Windows", ignoreCase = true) &&
                                                !preset.id.startsWith("WINXP") &&
                                                !preset.id.contains("WIN98")
                                            nativeSpeedMode = true
                                            inlineDiskName = preset.id.lowercase() + "_disk"
                                            inlineDiskSizeGb = preset.recommendedDiskSizeGb.toFloat()
                                            kernelCmdline = if (preset.architecture == QemuCommandBuilder.ARCH_AARCH64) {
                                                "console=ttyAMA0 root=/dev/vda1 rw"
                                            } else {
                                                "console=ttyS0 root=/dev/vda1 rw"
                                            }
                                            onSelectOsTheme(preset.recommendedOsTheme)
                                        },
                                        label = { Text(preset.title, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("vm_preset_chip_${preset.id}")
                                    )
                                }
                            }
                            QemuCommandBuilder.VM_PRESETS.firstOrNull { it.id == selectedPresetId }?.let { activePreset ->
                                Text(
                                    text = activePreset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        CategorySectionCard(
                            title = "Step 2: Machine Name & Engine",
                            icon = Icons.Default.Tune
                        ) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    userEditedName = true
                                    name = it
                                },
                                label = { Text("VM Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_vm_name")
                            )

                            Text("Guest OS Family", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Windows", "Linux", "macOS", "Other").forEach { os ->
                                    FilterChip(
                                        selected = osFamily == os,
                                        onClick = { osFamily = os },
                                        label = { Text(os, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Text("Virtualization Engine", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    VirtualizationEngineType.QEMU to "QEMU 11.1.4 (Full System)",
                                    VirtualizationEngineType.BOX64_FEX to "x86 -> ARM64 Translator",
                                    VirtualizationEngineType.AVF_CROSVM to "AVF / pKVM (Host KVM)"
                                ).forEach { (engId, label) ->
                                    FilterChip(
                                        selected = engineType == engId,
                                        onClick = {
                                            engineType = engId
                                            when (engId) {
                                                VirtualizationEngineType.AVF_CROSVM -> architecture = QemuCommandBuilder.ARCH_AARCH64
                                                VirtualizationEngineType.BOX64_FEX -> architecture = QemuCommandBuilder.ARCH_X86_64
                                            }
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("engine_toggle_$engId")
                                    )
                                }
                            }

                            Text("Target Architecture", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    QemuCommandBuilder.ARCH_AARCH64 to "aarch64 (ARM64)",
                                    QemuCommandBuilder.ARCH_X86_64 to "x86_64 (AMD64)",
                                    QemuCommandBuilder.ARCH_I386 to "i386 (32-bit)",
                                    "riscv64" to "riscv64"
                                ).forEach { (archCode, label) ->
                                    FilterChip(
                                        selected = architecture == archCode,
                                        onClick = {
                                            architecture = archCode
                                            cpuExtraFlags = if (archCode == QemuCommandBuilder.ARCH_AARCH64) "pmu=off" else "+topoext,+invtsc"
                                            bootloaderMode = QemuCommandBuilder.coerceOptionForArch(bootloaderMode, QemuCommandBuilder.bootloaderOptionsForArch(archCode))
                                            cpuModel = QemuCommandBuilder.coerceOptionForArch(cpuModel, QemuCommandBuilder.cpuModelOptionsForArch(archCode))
                                            vgaCard = QemuCommandBuilder.coerceOptionForArch(vgaCard, QemuCommandBuilder.vgaCardOptionsForArch(archCode))
                                            audioDevice = QemuCommandBuilder.coerceOptionForArch(audioDevice, QemuCommandBuilder.soundCardOptionsForArch(archCode))
                                            storageController = QemuCommandBuilder.coerceOptionForArch(storageController, QemuCommandBuilder.storageControllerOptionsForArch(archCode))
                                            nicModel = QemuCommandBuilder.coerceOptionForArch(nicModel, QemuCommandBuilder.nicModelOptionsForArch(archCode))
                                            usbController = QemuCommandBuilder.coerceOptionForArch(usbController, QemuCommandBuilder.usbControllerOptionsForArch(archCode))
                                            hidDeviceMode = QemuCommandBuilder.coerceOptionForArch(hidDeviceMode, QemuCommandBuilder.hidDeviceModeOptionsForArch(archCode))
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("arch_toggle_$archCode")
                                    )
                                }
                            }
                        }

                        CategorySectionCard(
                            title = "Step 3: Disk, Installer ISO & Launch",
                            icon = Icons.Default.Storage,
                            accentSecondary = true
                        ) {
                            if (activeDetectedOs != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                        .testTag("iso_auto_detected_card"),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Detected OS",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Detected: ${activeDetectedOs.displayTitle}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Text(
                                        text = activeDetectedOs.detectionSource,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = "Hardware: ${activeDetectedOs.hardwareSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            SafPickerRow(
                                title = "Primary Disk or Boot ISO (.qcow2, .iso, .img) *",
                                pickedFile = pickedPrimary,
                                buttonLabel = "Pick File",
                                testTag = "pick_primary_image_button",
                                onPickClick = { onPickFile(SafPickerTarget.PRIMARY_IMAGE) }
                            )
                            SafPickerRow(
                                title = "Installer / VirtIO Driver ISO (cdrom0)",
                                pickedFile = effectiveDriverIso,
                                isAutoLinked = pickedDriver == null && effectiveDriverIso != null,
                                buttonLabel = "Pick ISO",
                                testTag = "pick_driver_iso_button",
                                onPickClick = { onPickFile(SafPickerTarget.DRIVER_ISO) }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onPickFile(SafPickerTarget.DRIVER_ISO) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("pick_device_drivers_iso_button")
                                ) {
                                    Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Drivers ISO",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = onAttachVirtioDriversIso,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("attach_virtio_drivers_iso_button")
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (autoLinkedVirtioWinIso != null) "VirtIO ISO Ready" else "VirtIO ISO",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false
                                    )
                                }
                            }
                            if (createdLocalDisks.isNotEmpty()) {
                                Text(
                                    text = "Or tap a local virtual disk to attach:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    createdLocalDisks.take(4).forEach { diskInfo ->
                                        FilterChip(
                                            selected = pickedPrimary?.uriString == diskInfo.uriOrPath,
                                            onClick = { onSelectExistingCreatedDisk(diskInfo) },
                                            label = {
                                                Text(
                                                    "${diskInfo.displayName} (${diskInfo.detectedFormat})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            if (pickedPrimary == null) {
                                FilledTonalButton(
                                    onClick = {
                                        onCreateInlineVirtualDisk(
                                            inlineDiskName,
                                            inlineDiskFormat,
                                            inlineDiskSizeGb.roundToInt(),
                                            inlineClusterKb,
                                            inlinePrealloc,
                                            inlineLazyRefcounts
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("basics_quick_create_disk_button")
                                ) {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "1-Tap Create & Attach ${inlineDiskSizeGb.roundToInt()} GB .$inlineDiskFormat Disk",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onCreateVm(buildRequest(launchNow = true, primary = pickedPrimary))
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("basics_launch_vm_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Launch Machine", modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Ready! Launch Machine Now",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { activeCategory = 1 },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Customize Disk Size & Controller in Storage Tab")
                            }
                        }
                    }

                    1 -> {
                        // CATEGORY 2: STORAGE & DISKS
                        CategorySectionCard(
                            title = "Built-In Virtual Disk Creator",
                            icon = Icons.Default.Storage,
                            accentSecondary = true
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Target: $diskTargetDirectoryName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { showInlineDiskCreator = !showInlineDiskCreator },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("toggle_inline_disk_creator_button")
                                ) {
                                    Text(if (showInlineDiskCreator) "Hide" else "Open", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            AnimatedVisibility(visible = showInlineDiskCreator) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = onPickDiskTargetDirectoryClick,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.testTag("vm_sheet_pick_disk_dir_button")
                                        ) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pick Folder", style = MaterialTheme.typography.labelSmall)
                                        }
                                        OutlinedButton(
                                            onClick = onResetDiskTargetDirectoryClick,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Internal", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }

                                    OutlinedTextField(
                                        value = inlineDiskName,
                                        onValueChange = { inlineDiskName = it },
                                        label = { Text("New Disk Filename") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("inline_disk_name_input")
                                    )

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("qcow2", "raw", "vmdk", "vhdx").forEach { fmt ->
                                            FilterChip(
                                                selected = inlineDiskFormat == fmt,
                                                onClick = { inlineDiskFormat = fmt },
                                                label = { Text(".$fmt", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                        if (inlineDiskFormat == "qcow2") {
                                            listOf(64 to "64K", 128 to "128K", 1024 to "1M").forEach { (kb, lbl) ->
                                                FilterChip(
                                                    selected = inlineClusterKb == kb,
                                                    onClick = { inlineClusterKb = kb },
                                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Virtual Capacity", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            "${inlineDiskSizeGb.roundToInt()} GB",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Slider(
                                        value = inlineDiskSizeGb,
                                        onValueChange = { inlineDiskSizeGb = it },
                                        valueRange = 2f..256f
                                    )

                                    Button(
                                        onClick = {
                                            onCreateInlineVirtualDisk(
                                                inlineDiskName,
                                                inlineDiskFormat,
                                                inlineDiskSizeGb.roundToInt(),
                                                inlineClusterKb,
                                                inlinePrealloc,
                                                inlineLazyRefcounts
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("inline_create_and_attach_disk_button")
                                    ) {
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "Create & Attach .$inlineDiskFormat (${inlineDiskSizeGb.roundToInt()} GB)",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (createdLocalDisks.isNotEmpty()) {
                                Text("Attach Existing Local Disk:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    createdLocalDisks.take(6).forEach { diskInfo ->
                                        FilterChip(
                                            selected = pickedPrimary?.uriString == diskInfo.uriOrPath,
                                            onClick = { onSelectExistingCreatedDisk(diskInfo) },
                                            label = {
                                                Text(
                                                    "${diskInfo.displayName} (${diskInfo.detectedFormat})",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        CategorySectionCard(
                            title = "Storage Controller, Caching & Shared Folder",
                            icon = Icons.Default.FolderOpen
                        ) {
                            Text(
                                "Disk Controller Type (SATA / NVMe / SCSI / IDE):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Older OSes: pick IDE (DOS/Win95/98/XP), LSI Classic SCSI (NT/2000/XP/7), or SATA AHCI (Win7/Vista). Modern OSes: NVMe or VirtIO.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.storageControllerOptionsForArch(architecture).forEach { (ctrlId, ctrlLabel) ->
                                    FilterChip(
                                        selected = storageController == ctrlId,
                                        onClick = { storageController = ctrlId },
                                        label = { Text(ctrlLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("storage_ctrl_chip_$ctrlId")
                                    )
                                }
                            }

                            Text("Disk Cache & Async I/O:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("unsafe" to "unsafe (Fastest)", "writeback" to "writeback", "none" to "none").forEach { (cMode, lbl) ->
                                    FilterChip(
                                        selected = diskCacheMode == cMode,
                                        onClick = { diskCacheMode = cMode },
                                        label = { Text("cache=$lbl", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("cache_mode_chip_$cMode")
                                    )
                                }
                                listOf("threads", "io_uring", "native").forEach { aio ->
                                    FilterChip(
                                        selected = diskAioMode == aio,
                                        onClick = { diskAioMode = aio },
                                        label = { Text("aio=$aio", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Host Shared Folder", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = pickedSharedFolder?.second ?: "None selected",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                OutlinedButton(
                                    onClick = onPickSharedFolder,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("pick_shared_folder_button")
                                ) {
                                    Text("Pick Folder", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("virtio-9p", "smb").forEach { mode ->
                                    FilterChip(
                                        selected = sharedFolderMode == mode,
                                        onClick = { sharedFolderMode = mode },
                                        label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        // CATEGORY 3: CPU, RAM & TURBO SPEED
                        CategorySectionCard(
                            title = "Compute Resources (vCPU & RAM)",
                            icon = Icons.Default.Memory
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("vCPU Cores (-smp)", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${coresSlider.roundToInt()} / $maxCores",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Slider(
                                value = coresSlider,
                                onValueChange = { coresSlider = it },
                                valueRange = 1f..maxCores.toFloat(),
                                steps = (maxCores - 2).coerceAtLeast(0),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Guest Memory (-m)", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${ramSliderMb.roundToInt()} MB",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Slider(
                                value = ramSliderMb,
                                onValueChange = { ramSliderMb = (it / 256f).roundToInt() * 256f },
                                valueRange = 256f..maxRamMb.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary
                                )
                            )

                            Text("Compatible CPU Profiles ($architecture):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.cpuModelOptionsForArch(architecture).forEach { (cpuId, cpuLabel) ->
                                    FilterChip(
                                        selected = cpuModel == cpuId,
                                        onClick = { cpuModel = cpuId },
                                        label = { Text(cpuLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("cpu_model_chip_$cpuId")
                                    )
                                }
                            }
                        }

                        CategorySectionCard(
                            title = "Turbo Hypervisor & JIT Acceleration",
                            icon = Icons.Default.Bolt,
                            accentSecondary = true
                        ) {
                            ToggleRow("Native Speed Engine (pauth-impdef + OOM Governor)", nativeSpeedMode) { nativeSpeedMode = it }
                            ToggleRow("Use KVM if /dev/kvm accessible (${preFlight.kvmAccessible})", useKvm) { useKvm = it }

                            Text("MTTCG JIT Translation Cache (tb-size):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(128, 256, 512, 1024, 2048).forEach { tbMb ->
                                    FilterChip(
                                        selected = tcgTbSizeMb == tbMb,
                                        onClick = { tcgTbSizeMb = tbMb },
                                        label = { Text("$tbMb MB", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("tb_size_chip_$tbMb")
                                    )
                                }
                            }

                            ToggleRow("Dedicated Async IOThread (-object iothread)", ioThreadEnabled) { ioThreadEnabled = it }
                            ToggleRow("VirtIO Multi-Queue Block/SCSI", virtioMultiQueue) { virtioMultiQueue = it }
                            ToggleRow("VirtIO-RNG Entropy Accelerator", virtioRngEnabled) { virtioRngEnabled = it }
                            ToggleRow("VirtIO Dynamic Memory Balloon", virtioBalloonEnabled) { virtioBalloonEnabled = it }
                            ToggleRow("Pin QEMU to Big/Prime CPU Cores", pinPerformanceCores) { pinPerformanceCores = it }
                            ToggleRow("Sparse TRIM / Zero-Detect (discard=unmap)", fastTrimDiscard) { fastTrimDiscard = it }
                            ToggleRow("Host-Synchronized RTC Clock", rtcHostClock) { rtcHostClock = it }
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
                                label = { Text("Extra CPU Flags (e.g. pmu=off)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    3 -> {
                        // CATEGORY 4: DISPLAY, GPU & AUDIO
                        CategorySectionCard(
                            title = "Windows 7 / Vista Display Accelerator (No Code 43)",
                            icon = Icons.Default.Bolt,
                            accentSecondary = true
                        ) {
                            Text(
                                text = "Use QXL 128MB (qxldod/qxl on VirtIO ISO) or VirtIO-VGA for Windows 7 WDDM without Code 43. Note: QEMU's vmware-svga is 2D XPDM only—VMware Tools' WDDM 'SVGA 3D' driver causes Code 43 in QEMU.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        vGpuEnabled = true
                                        enable3dAcceleration = true
                                        virglOpenGlEs = false
                                        turnipZinkEnabled = false
                                        vgaCard = if (architecture == QemuCommandBuilder.ARCH_AARCH64) "virtio-gpu-pci" else "qxl-vga"
                                        gpuAccelMode = "AERO_WDDM_3D"
                                        onAttachVirtioDriversIso()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("create_vm_enable_aero_3d_svga_button")
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Win7 QXL 128MB", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        vGpuEnabled = true
                                        enable3dAcceleration = true
                                        virglOpenGlEs = true
                                        turnipZinkEnabled = true
                                        vgaCard = if (architecture == QemuCommandBuilder.ARCH_AARCH64) "virtio-gpu-pci" else "virtio-vga"
                                        gpuAccelMode = "VIRGL_OPENGL_ES"
                                        onAttachVirtioDriversIso()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("create_vm_enable_aero_3d_virtio_button")
                                ) {
                                    Icon(Icons.Default.DisplaySettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Aero 3D (VirtIO)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                                }
                            }
                        }

                        CategorySectionCard(
                            title = "Graphics, 3D Acceleration & Resolution",
                            icon = Icons.Default.DisplaySettings
                        ) {
                            Text(
                                text = "Host GPU: ${hostSpecs.vulkanVersionLabel} • OpenGL ES ${hostSpecs.openGlEsVersion} • Turnip: ${if (hostSpecs.adrenoTurnipDetected) "DETECTED" else "System"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            ToggleRow("VirtIO GPU Enabled", vGpuEnabled) { vGpuEnabled = it }
                            ToggleRow("Enable 3D Acceleration (VirGL / GL4ES / Turnip / Aero WDDM)", enable3dAcceleration) {
                                enable3dAcceleration = it
                                virglOpenGlEs = it
                                if (it && gpuAccelMode == "VIRTIO_2D") gpuAccelMode = "VIRGL_OPENGL_ES"
                            }

                            Text("Virtual GPU Pipeline:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.GPU_ACCEL_MODES.forEach { (gpuId, gpuLabel) ->
                                    FilterChip(
                                        selected = gpuAccelMode == gpuId,
                                        onClick = {
                                            gpuAccelMode = gpuId
                                            vGpuEnabled = true
                                            virglOpenGlEs = gpuId != "VIRTIO_2D"
                                            if (gpuId == "ZINK_TURNIP") turnipZinkEnabled = true
                                        },
                                        label = { Text(gpuLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("gpu_mode_chip_$gpuId")
                                    )
                                }
                            }

                            Text("Compatible Graphics Cards ($architecture):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.vgaCardOptionsForArch(architecture).forEach { (cardId, cardLabel) ->
                                    FilterChip(
                                        selected = vgaCard == cardId,
                                        onClick = { vgaCard = cardId },
                                        label = { Text(cardLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("vga_card_chip_$cardId")
                                    )
                                }
                            }

                            Text("Guest Display Resolution:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("640x360", "800x600", "960x540", "1024x768", "1280x720", "1920x1080").forEach { res ->
                                    FilterChip(
                                        selected = displayResolution == res,
                                        onClick = { displayResolution = res },
                                        label = { Text(res, style = MaterialTheme.typography.labelSmall) }
                                    )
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                QemuCommandBuilder.availableDisplayBackendOptions(preFlight.capabilities.supportsNativeSdl).forEach { (backend, label) ->
                                    FilterChip(
                                        selected = displayBackend.equals(backend, ignoreCase = true),
                                        onClick = { displayBackend = backend },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("display_backend_$backend")
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = displayPortText,
                                onValueChange = { displayPortText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Display Port") },
                                singleLine = true,
                                modifier = Modifier.width(128.dp)
                            )
                        }

                        CategorySectionCard(
                            title = "Guest Audio Engine (Win7 / Win11 / Linux)",
                            icon = Icons.Default.Tune,
                            accentSecondary = true
                        ) {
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
                                    QemuCommandBuilder.soundCardOptionsForArch(architecture).filter { it.first != "none" }.forEach { (devId, devLabel) ->
                                        FilterChip(
                                            selected = audioDevice == devId,
                                            onClick = { audioDevice = devId },
                                            label = { Text(devLabel, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("sound_card_chip_$devId")
                                        )
                                    }
                                }
                                Text("Audio Output Driver (-audiodev):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QemuCommandBuilder.AUDIO_BACKEND_OPTIONS.forEach { (backend, label) ->
                                        FilterChip(
                                            selected = audioBackend == backend,
                                            onClick = { audioBackend = backend },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("audio_backend_chip_$backend")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        // CATEGORY 5: BIOS, FIRMWARE, NETWORK & INPUT
                        CategorySectionCard(
                            title = "BIOS, UEFI & Bootloader",
                            icon = Icons.Default.Memory
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.bootloaderOptionsForArch(architecture).forEach { (modeId, modeLabel) ->
                                    FilterChip(
                                        selected = bootloaderMode == modeId,
                                        onClick = { bootloaderMode = modeId },
                                        label = { Text(modeLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("bootloader_chip_$modeId")
                                    )
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("AUTO" to "Auto-Link BIOS", "CUSTOM_SAF" to "Custom SAF BIOS", "NONE" to "Built-in Default").forEach { (opt, lbl) ->
                                    FilterChip(
                                        selected = biosFirmwareOption == opt,
                                        onClick = { biosFirmwareOption = opt },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("bios_option_chip_$opt")
                                    )
                                }
                            }

                            if (biosFirmwareOption != "NONE") {
                                SafPickerRow(
                                    title = "BIOS / UEFI Firmware File (-bios)",
                                    pickedFile = effectiveBios,
                                    isAutoLinked = pickedBios == null && effectiveBios != null,
                                    buttonLabel = "Pick BIOS",
                                    testTag = "pick_bios_button",
                                    onPickClick = { onPickFile(SafPickerTarget.UEFI_BIOS) }
                                )
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("dc" to "ISO -> Disk", "cd" to "Disk -> ISO", "c" to "Disk Only", "d" to "ISO Only", "ncd" to "PXE Net First").forEach { (orderCode, lbl) ->
                                    FilterChip(
                                        selected = bootOrder == orderCode,
                                        onClick = { bootOrder = orderCode },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            ToggleRow("Enable BIOS/UEFI Boot Menu (-boot menu=on)", bootMenuEnabled) { bootMenuEnabled = it }

                            AnimatedVisibility(visible = bootloaderMode == "DIRECT_LINUX_KERNEL" || pickedKernel != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SafPickerRow("Linux Kernel (-kernel)", pickedKernel, buttonLabel = "Pick", testTag = "pick_kernel_button") { onPickFile(SafPickerTarget.KERNEL_FILE) }
                                    SafPickerRow("Initrd (-initrd)", pickedInitrd, buttonLabel = "Pick", testTag = "pick_initrd_button") { onPickFile(SafPickerTarget.INITRD_FILE) }
                                    SafPickerRow("Device Tree (-dtb)", pickedDtb, buttonLabel = "Pick", testTag = "pick_dtb_button") { onPickFile(SafPickerTarget.DTB_FILE) }
                                    OutlinedTextField(
                                        value = kernelCmdline,
                                        onValueChange = { kernelCmdline = it },
                                        label = { Text("Kernel Cmdline (-append)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_kernel_cmdline")
                                    )
                                }
                            }
                        }

                        CategorySectionCard(
                            title = "Network, USB, HID & Custom Flags ($architecture)",
                            icon = Icons.Default.Lan,
                            accentSecondary = true
                        ) {
                            ToggleRow("Guest Internet & Ethernet (-netdev user)", ethernetEnabled) { ethernetEnabled = it }
                            if (ethernetEnabled) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QemuCommandBuilder.nicModelOptionsForArch(architecture).forEach { (nicId, nicLabel) ->
                                        FilterChip(
                                            selected = nicModel == nicId,
                                            onClick = { nicModel = nicId },
                                            label = { Text(nicLabel, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("nic_model_chip_$nicId")
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = portForwardRules,
                                    onValueChange = { portForwardRules = it },
                                    label = { Text("Port Forwarding (hostfwd)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_port_forward_rules")
                                )
                            }

                            Text("USB Host Controller ($architecture):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.usbControllerOptionsForArch(architecture).forEach { (usbId, usbLabel) ->
                                    FilterChip(
                                        selected = usbController == usbId,
                                        onClick = { usbController = usbId; usbXhciEnabled = usbId != "none" },
                                        label = { Text(usbLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("usb_ctrl_chip_$usbId")
                                    )
                                }
                            }

                            Text("HID Input Mode ($architecture):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                QemuCommandBuilder.hidDeviceModeOptionsForArch(architecture).forEach { (hidId, hidLabel) ->
                                    FilterChip(
                                        selected = hidDeviceMode == hidId,
                                        onClick = { hidDeviceMode = hidId },
                                        label = { Text(hidLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("hid_mode_chip_$hidId")
                                    )
                                }
                            }

                            ToggleRow("QEMU Guest Agent (org.qemu.guest_agent.0)", guestAgentEnabled) { guestAgentEnabled = it }
                            ToggleRow("Virtual TPM 2.0 Module", tpm2Enabled) { tpm2Enabled = it }

                            OutlinedTextField(
                                value = customCliFlags,
                                onValueChange = { customCliFlags = it },
                                label = { Text("Custom QEMU CLI Flags (optional)") },
                                placeholder = { Text("e.g. -no-reboot -snapshot") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("input_custom_cli_flags")
                            )
                        }
                    }

                    5 -> {
                        CategorySectionCard(
                            title = "QEMU Parameters & CLI Command Line",
                            icon = Icons.Default.Tune,
                            accentSecondary = true
                        ) {
                            Text(
                                text = "Live QEMU 11.1.4 arguments generated from your configured VM selections:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val previewVm = remember(
                                name, osFamily, architecture, coresSlider, ramSliderMb,
                                pickedPrimary, effectiveDriverIso, effectiveBios,
                                vgaCard, virglOpenGlEs, displayBackend, displayPortText,
                                storageController, nicModel, usbController, hidDeviceMode,
                                performancePreset, tcgTbSizeMb, diskCacheMode, diskAioMode,
                                bootloaderMode, cpuModel, customCliFlags, ethernetEnabled
                            ) {
                                com.example.data.VirtualMachineEntity(
                                    name = name.ifBlank { "New VM" },
                                    osFamily = osFamily,
                                    engineType = engineType,
                                    architecture = architecture,
                                    cpuCores = coresSlider.roundToInt(),
                                    ramLimitMb = ramSliderMb.roundToInt(),
                                    primaryImageUri = pickedPrimary?.uriString ?: "primary_disk.qcow2",
                                    primaryImageName = pickedPrimary?.displayName ?: "primary_disk.qcow2",
                                    primaryImageFormat = pickedPrimary?.format ?: "qcow2",
                                    primaryImageSizeBytes = pickedPrimary?.sizeBytes ?: (inlineDiskSizeGb * 1024L * 1024L * 1024L).toLong(),
                                    driverIsoUri = effectiveDriverIso?.uriString,
                                    driverIsoName = effectiveDriverIso?.displayName,
                                    uefiBiosUri = effectiveBios?.uriString,
                                    uefiBiosName = effectiveBios?.displayName,
                                    vgaCard = vgaCard,
                                    virglOpenGlEs = virglOpenGlEs,
                                    enable3dAcceleration = enable3dAcceleration,
                                    displayBackend = displayBackend,
                                    displayPort = parsedPort,
                                    storageController = storageController,
                                    nicModel = nicModel,
                                    usbController = usbController,
                                    hidDeviceMode = hidDeviceMode,
                                    performancePreset = performancePreset,
                                    tcgTbSizeMb = tcgTbSizeMb,
                                    diskCacheMode = diskCacheMode,
                                    diskAioMode = diskAioMode,
                                    bootloaderMode = bootloaderMode,
                                    cpuModel = cpuModel,
                                    ethernetEnabled = ethernetEnabled,
                                    customCliFlags = customCliFlags
                                )
                            }
                            val cliString = remember(previewVm, preFlight.capabilities) {
                                QemuCommandBuilder.generateCliPreview(
                                    vm = previewVm,
                                    primaryPath = pickedPrimary?.displayName ?: "primary_disk.qcow2",
                                    driverIsoPath = effectiveDriverIso?.displayName,
                                    uefiBiosPath = effectiveBios?.displayName,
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
                                modifier = Modifier.fillMaxWidth().testTag("copy_qemu_parameters_button")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Configured QEMU Parameters")
                            }

                            OutlinedTextField(
                                value = customCliFlags,
                                onValueChange = { customCliFlags = it },
                                label = { Text("QEMU Parameters Field (Custom Flags)") },
                                placeholder = { Text("e.g. -no-reboot -snapshot") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("input_custom_cli_flags_tab6")
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Sticky Bottom Action Bar (always pinned above nav bar & IME)
            if (pickedPrimary == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Need a disk to boot:",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFAB00),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onCreateInlineVirtualDisk(
                                inlineDiskName,
                                inlineDiskFormat,
                                inlineDiskSizeGb.roundToInt(),
                                inlineClusterKb,
                                inlinePrealloc,
                                inlineLazyRefcounts
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("footer_quick_disk_button")
                    ) {
                        Text("Quick ${inlineDiskSizeGb.roundToInt()}G Disk", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onPickFile(SafPickerTarget.PRIMARY_IMAGE) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("footer_pick_file_button")
                    ) {
                        Text("Pick File", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = pickedPrimary != null,
                    onClick = {
                        pickedPrimary?.let { primary ->
                            onCreateVm(buildRequest(launchNow = false, primary = primary))
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_vm_button")
                ) {
                    Text("Save VM", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                }

                Button(
                    enabled = pickedPrimary != null,
                    onClick = {
                        pickedPrimary?.let { primary ->
                            onCreateVm(buildRequest(launchNow = true, primary = primary))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("save_and_launch_vm_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Launch", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                }
            }
                }
            }
        }
    }
}

@Composable
private fun SetupStepPill(
    label: String,
    done: Boolean
) {
    val bgColor = if (done) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
    }
    val fgColor = if (done) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (done) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun CategorySectionCard(
    title: String,
    icon: ImageVector,
    accentSecondary: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val accentColor = if (accentSecondary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
        }
        content()
    }
}

@Composable
fun SafPickerRow(
    title: String,
    pickedFile: PickedSafFile?,
    isAutoLinked: Boolean = false,
    buttonLabel: String,
    testTag: String,
    onPickClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (pickedFile != null) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                text = if (pickedFile != null) {
                    val autoBadge = if (isAutoLinked) "[Auto-Linked] " else ""
                    "$autoBadge${pickedFile.displayName} (${pickedFile.format} • ${DiskImageParser.formatSize(pickedFile.sizeBytes)})"
                } else {
                    "None selected — tap $buttonLabel"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isAutoLinked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onPickClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag(testTag)
        ) {
            Text(buttonLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
        )
    }
}
