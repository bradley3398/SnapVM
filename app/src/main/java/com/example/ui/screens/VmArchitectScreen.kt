package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FirmwareCatalog
import com.example.data.StudioPreferences
import com.example.data.VirtualDiskEntity
import com.example.data.VirtualMachineEntity
import com.example.model.AudioDevice
import com.example.model.DisplayDriver
import com.example.model.GpuRenderer
import com.example.model.GuestOsProfile
import com.example.model.HostTelemetry
import com.example.model.QemuCommandBuilder
import com.example.model.VmArchitecture
import com.example.ui.components.StudioWindowCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioChrome
import org.json.JSONObject
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VmArchitectScreen(
    existingVm: VirtualMachineEntity?,
    disks: List<VirtualDiskEntity>,
    telemetry: HostTelemetry,
    studioPrefs: StudioPreferences,
    onSaveVm: (VirtualMachineEntity) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val chrome = LocalStudioChrome.current

    var name by remember(existingVm) {
        mutableStateOf(existingVm?.name ?: "SnapVM Workstation")
    }
    var guestOs by remember(existingVm) {
        mutableStateOf(GuestOsProfile.fromId(existingVm?.guestOs ?: GuestOsProfile.WINDOWS_11.id))
    }
    var architecture by remember(existingVm) {
        mutableStateOf(VmArchitecture.fromId(existingVm?.architecture ?: VmArchitecture.AARCH64.id))
    }
    var cpuCores by remember(existingVm) {
        mutableFloatStateOf((existingVm?.cpuCores ?: 4).coerceAtMost(telemetry.logicalCores).toFloat())
    }
    val maxRamAllowed = (telemetry.totalRamMb * 0.75f).toInt().coerceIn(1024, 16384)
    var ramMb by remember(existingVm) {
        mutableFloatStateOf((existingVm?.ramMb ?: 4096).coerceAtMost(maxRamAllowed).toFloat())
    }
    var displayDriver by remember(existingVm) {
        mutableStateOf(DisplayDriver.fromId(existingVm?.displayDriver ?: DisplayDriver.VIRTIO_GPU_GL.id))
    }
    var renderer by remember(existingVm) {
        mutableStateOf(GpuRenderer.fromId(existingVm?.renderer ?: GpuRenderer.MESA_TURNIP.id))
    }
    var audioDevice by remember(existingVm) {
        mutableStateOf(AudioDevice.fromId(existingVm?.audioDevice ?: AudioDevice.INTEL_HDA_44100.id))
    }
    var firmwareId by remember(existingVm) {
        mutableStateOf(existingVm?.firmwareId ?: "edk2_aavmf_secboot")
    }
    var attachedDiskId by remember(existingVm) {
        mutableStateOf(existingVm?.attachedDiskId)
    }
    var isoUri by remember(existingVm) {
        mutableStateOf(existingVm?.isoUri)
    }
    var isoDisplayName by remember(existingVm) {
        mutableStateOf(existingVm?.isoDisplayName)
    }
    var pinPerformanceCores by remember(existingVm) {
        mutableStateOf(existingVm?.pinPerformanceCores ?: studioPrefs.defaultBigLittlePinning)
    }
    var ufsDirectIo by remember(existingVm) {
        mutableStateOf(existingVm?.ufsDirectIo ?: studioPrefs.defaultUfsDirectIo)
    }
    var tcgMultiThread by remember(existingVm) {
        mutableStateOf(existingVm?.tcgMultiThread ?: studioPrefs.defaultTcgMultiThread)
    }

    val draftEntity = VirtualMachineEntity(
        id = existingVm?.id ?: 0L,
        name = name.ifBlank { "Unnamed VM" },
        guestOs = guestOs.id,
        architecture = architecture.id,
        machineType = architecture.defaultMachine,
        cpuModel = architecture.defaultCpu,
        cpuCores = cpuCores.roundToInt().coerceIn(1, telemetry.logicalCores),
        ramMb = ((ramMb.roundToInt() / 256) * 256).coerceAtLeast(512),
        displayDriver = displayDriver.id,
        renderer = renderer.id,
        audioDevice = audioDevice.id,
        firmwareId = firmwareId,
        attachedDiskId = attachedDiskId,
        isoUri = isoUri,
        isoDisplayName = isoDisplayName,
        pinPerformanceCores = pinPerformanceCores,
        ufsDirectIo = ufsDirectIo,
        tcgMultiThread = tcgMultiThread,
        bootCount = existingVm?.bootCount ?: 0,
        lastBootedAt = existingVm?.lastBootedAt,
        createdAt = existingVm?.createdAt ?: System.currentTimeMillis()
    )

    val generatedCommand = remember(draftEntity, disks) {
        val disk = disks.find { it.id == draftEntity.attachedDiskId }
        val fw = FirmwareCatalog.findById(draftEntity.firmwareId)
        QemuCommandBuilder.buildCommand(draftEntity, disk, fw)
    }

    val isoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            isoUri = uri.toString()
            var pickedName = uri.lastPathSegment ?: "boot_media.iso"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) pickedName = cursor.getString(idx) ?: pickedName
                }
            }
            isoDisplayName = pickedName
        }
    }

    val scriptExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-shellscript")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                val script = "#!/system/bin/sh\n# Generated by SnapVM Studio\n$generatedCommand\n"
                out.write(script.toByteArray())
            }
        }
    }

    val jsonExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                val json = JSONObject().apply {
                    put("name", draftEntity.name)
                    put("guestOs", draftEntity.guestOs)
                    put("architecture", draftEntity.architecture)
                    put("machineType", draftEntity.machineType)
                    put("cpuModel", draftEntity.cpuModel)
                    put("cpuCores", draftEntity.cpuCores)
                    put("ramMb", draftEntity.ramMb)
                    put("displayDriver", draftEntity.displayDriver)
                    put("renderer", draftEntity.renderer)
                    put("audioDevice", draftEntity.audioDevice)
                    put("firmwareId", draftEntity.firmwareId)
                    put("pinPerformanceCores", draftEntity.pinPerformanceCores)
                    put("ufsDirectIo", draftEntity.ufsDirectIo)
                    put("tcgMultiThread", draftEntity.tcgMultiThread)
                    put("qemuCli", generatedCommand)
                }.toString(2)
                out.write(json.toByteArray())
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (existingVm == null) "VM Architect" else "Edit ${existingVm.name}")
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("architect_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to machines"
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = { onSaveVm(draftEntity) },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("save_vm_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                StudioWindowCard(title = "Identity & Architecture", subtitle = "Target Silicon & Guest OS") {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Virtual Machine Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vm_name_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Guest OS Profile", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuestOsProfile.entries.forEach { profile ->
                            FilterChip(
                                selected = guestOs == profile,
                                onClick = {
                                    guestOs = profile
                                    architecture = profile.defaultArch
                                    firmwareId = profile.recommendedFirmwareId
                                },
                                label = { Text(profile.displayName) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("CPU Architecture", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VmArchitecture.entries.forEach { arch ->
                            FilterChip(
                                selected = architecture == arch,
                                onClick = { architecture = arch },
                                label = { Text(arch.id) },
                                modifier = Modifier.testTag("arch_chip_${arch.id}")
                            )
                        }
                    }
                }
            }

            item {
                StudioWindowCard(title = "Compute & Silicon Tuning", subtitle = "vCPU, Memory & UFS Direct I/O") {
                    Text(
                        text = "SMP vCPU Cores: ${cpuCores.roundToInt()} / ${telemetry.logicalCores} host threads",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = cpuCores,
                        onValueChange = { cpuCores = it },
                        valueRange = 1f..telemetry.logicalCores.toFloat().coerceAtLeast(1f),
                        steps = (telemetry.logicalCores - 2).coerceAtLeast(0),
                        modifier = Modifier.testTag("cpu_cores_slider")
                    )

                    Text(
                        text = "Memory Allocation: ${draftEntity.ramMb} MB (Host total ${telemetry.totalRamMb} MB)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = ramMb,
                        onValueChange = { ramMb = it },
                        valueRange = 512f..maxRamAllowed.toFloat(),
                        modifier = Modifier.testTag("ram_mb_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    ArchitectSwitchRow(
                        title = "big.LITTLE Core Pinning",
                        subtitle = "Pins vCPU worker threads to high-clock Performance/Prime cores",
                        checked = pinPerformanceCores,
                        onCheckedChange = { pinPerformanceCores = it },
                        tag = "switch_big_little"
                    )
                    ArchitectSwitchRow(
                        title = "TCG Multi-Threading",
                        subtitle = "Enables parallel Tiny Code Generator (-accel tcg,thread=multi)",
                        checked = tcgMultiThread,
                        onCheckedChange = { tcgMultiThread = it },
                        tag = "switch_tcg_mt"
                    )
                    ArchitectSwitchRow(
                        title = "UFS 4.1 Direct I/O Write Booster",
                        subtitle = "Bypasses page cache with aio=io_uring & cache=none",
                        checked = ufsDirectIo,
                        onCheckedChange = { ufsDirectIo = it },
                        tag = "switch_ufs_dio"
                    )
                }
            }

            item {
                StudioWindowCard(title = "Graphics, Audio & Firmware", subtitle = "VirGL / Turnip & 14+ Boot Profiles") {
                    Text("Display Adapter", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DisplayDriver.entries.forEach { drv ->
                            FilterChip(
                                selected = displayDriver == drv,
                                onClick = { displayDriver = drv },
                                label = { Text(drv.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("GPU / Backend Renderer", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GpuRenderer.entries.forEach { ren ->
                            FilterChip(
                                selected = renderer == ren,
                                onClick = { renderer = ren },
                                label = { Text(ren.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Guest Audio", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioDevice.entries.forEach { aud ->
                            FilterChip(
                                selected = audioDevice == aud,
                                onClick = { audioDevice = aud },
                                label = { Text(aud.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Bootloader / Firmware ROM", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FirmwareCatalog.firmwareRoms
                            .filter { it.architecture == architecture }
                            .forEach { fw ->
                                FilterChip(
                                    selected = firmwareId == fw.id,
                                    onClick = { firmwareId = fw.id },
                                    label = { Text(fw.name) }
                                )
                            }
                    }
                }
            }

            item {
                StudioWindowCard(title = "Storage & Boot Media", subtitle = "Virtual Disk & SAF ISO Mount") {
                    Text("Attached Virtual Disk", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = attachedDiskId == null,
                            onClick = { attachedDiskId = null },
                            label = { Text("None") }
                        )
                        disks.forEach { disk ->
                            FilterChip(
                                selected = attachedDiskId == disk.id,
                                onClick = { attachedDiskId = disk.id },
                                label = { Text("${disk.name} (${disk.format.uppercase()})") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bootable ISO / Image", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = isoDisplayName ?: "No ISO attached",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { isoPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("pick_iso_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick ISO")
                        }
                    }
                }
            }

            item {
                StudioWindowCard(title = "QEMU 11.1.4 Invocation Preview", subtitle = "Exportable Launch Configuration") {
                    Surface(
                        color = chrome.terminalBackground,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = generatedCommand,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = chrome.terminalText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("QEMU Command", generatedCommand))
                            },
                            modifier = Modifier.testTag("copy_qemu_cmd_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy CLI")
                        }
                        OutlinedButton(
                            onClick = {
                                val safeName = draftEntity.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                scriptExporter.launch("launch_$safeName.sh")
                            },
                            modifier = Modifier.testTag("export_qemu_script_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export .sh")
                        }
                        OutlinedButton(
                            onClick = {
                                val safeName = draftEntity.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                jsonExporter.launch("${safeName}_config.json")
                            },
                            modifier = Modifier.testTag("export_vm_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Config")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchitectSwitchRow(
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
