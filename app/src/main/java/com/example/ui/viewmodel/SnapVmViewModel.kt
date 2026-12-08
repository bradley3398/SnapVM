package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SnapVmApplication
import com.example.data.FirmwareCatalog
import com.example.data.StudioPreferences
import com.example.data.VirtualDiskEntity
import com.example.data.VirtualMachineEntity
import com.example.data.VmSnapshotEntity
import com.example.model.AudioDevice
import com.example.model.DiskFormat
import com.example.model.DisplayDriver
import com.example.model.GpuRenderer
import com.example.model.HostTelemetry
import com.example.model.QemuCommandBuilder
import com.example.model.StudioTheme
import com.example.model.VmArchitecture
import com.example.model.VmPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class ConsolePowerState {
    OFF, BOOTING, RUNNING, PAUSED
}

data class ConsoleSessionState(
    val activeVm: VirtualMachineEntity? = null,
    val powerState: ConsolePowerState = ConsolePowerState.OFF,
    val audioMuted: Boolean = false,
    val pointerCapture: Boolean = false,
    val terminalLines: List<String> = emptyList(),
    val generatedQemuCommand: String = "",
    val simulatedCpuLoadPct: Int = 0,
    val simulatedRamUsedMb: Int = 0,
    val uptimeSeconds: Long = 0L
)

class SnapVmViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SnapVmApplication
    private val repository = app.repository
    private val themeRepository = app.themeRepository
    private val telemetryReader = app.telemetryReader

    val machines: StateFlow<List<VirtualMachineEntity>> = repository.machinesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val disks: StateFlow<List<VirtualDiskEntity>> = repository.disksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val snapshots: StateFlow<List<VmSnapshotEntity>> = repository.snapshotsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val studioPrefs: StateFlow<StudioPreferences> = themeRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioPreferences())

    private val _hostTelemetry = MutableStateFlow(telemetryReader.readTelemetry())
    val hostTelemetry: StateFlow<HostTelemetry> = _hostTelemetry.asStateFlow()

    private val _consoleState = MutableStateFlow(ConsoleSessionState())
    val consoleState: StateFlow<ConsoleSessionState> = _consoleState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var consoleTickerJob: Job? = null

    init {
        viewModelScope.launch {
            while (true) {
                delay(2500L)
                _hostTelemetry.value = telemetryReader.readTelemetry()
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun setTheme(theme: StudioTheme) {
        viewModelScope.launch {
            themeRepository.setTheme(theme)
        }
    }

    fun setDefaultBigLittlePinning(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setDefaultBigLittlePinning(enabled)
        }
    }

    fun setDefaultUfsDirectIo(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setDefaultUfsDirectIo(enabled)
        }
    }

    fun setDefaultTcgMultiThread(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setDefaultTcgMultiThread(enabled)
        }
    }

    fun setTargetRefreshFps(fps: Int) {
        viewModelScope.launch {
            themeRepository.setTargetRefreshFps(fps)
        }
    }

    fun setTurboRgb565(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setTurboRgb565(enabled)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setKeepScreenOn(enabled)
        }
    }

    fun setSustainedPerformanceMode(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setSustainedPerformanceMode(enabled)
        }
    }

    fun createFromPreset(preset: VmPreset, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val prefs = studioPrefs.value
            val vmId = repository.createVmFromPreset(
                preset = preset,
                pinPerformanceCores = prefs.defaultBigLittlePinning && preset.pinPerformanceCores,
                ufsDirectIo = prefs.defaultUfsDirectIo && preset.ufsDirectIo,
                tcgMultiThread = prefs.defaultTcgMultiThread && preset.tcgMultiThread
            )
            _statusBanner.value = "Created ${preset.name}"
            onCreated(vmId)
        }
    }

    fun saveVm(vm: VirtualMachineEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.saveVm(vm)
            _statusBanner.value = "Saved ${vm.name}"
            onSaved(id)
        }
    }

    fun cloneVm(vm: VirtualMachineEntity) {
        viewModelScope.launch {
            repository.cloneVm(vm)
            _statusBanner.value = "Cloned ${vm.name}"
        }
    }

    fun deleteVm(vm: VirtualMachineEntity) {
        viewModelScope.launch {
            if (_consoleState.value.activeVm?.id == vm.id) {
                powerOffConsole()
            }
            repository.deleteVm(vm)
            _statusBanner.value = "Removed ${vm.name}"
        }
    }

    fun createDisk(
        name: String,
        format: DiskFormat,
        sizeGb: Int,
        encryptLuks: Boolean,
        passphrase: String?
    ) {
        viewModelScope.launch {
            repository.createDisk(name, format, sizeGb, encryptLuks, passphrase)
            _statusBanner.value = "Created ${format.ext.uppercase()} disk (${sizeGb} GB)"
        }
    }

    fun importDocumentAsDisk(uri: Uri) {
        viewModelScope.launch {
            val resolver = app.contentResolver
            var displayName = "imported_image.img"
            var byteSize = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) byteSize = cursor.getLong(sizeIdx)
                }
            }
            val ext = displayName.substringAfterLast('.', "raw").lowercase()
            val format = DiskFormat.entries.find { it.ext == ext } ?: DiskFormat.RAW
            val sizeGb = ((byteSize / (1024L * 1024L * 1024L)).toInt()).coerceAtLeast(1)
            repository.importExternalDisk(
                displayName = displayName,
                format = format,
                sizeGb = sizeGb,
                actualBytes = byteSize,
                uriString = uri.toString()
            )
            _statusBanner.value = "Registered $displayName"
        }
    }

    fun resizeDisk(disk: VirtualDiskEntity, newSizeGb: Int) {
        viewModelScope.launch {
            repository.resizeDisk(disk, newSizeGb)
            _statusBanner.value = "Resized ${disk.name} to ${newSizeGb} GB"
        }
    }

    fun convertDisk(disk: VirtualDiskEntity, targetFormat: DiskFormat) {
        viewModelScope.launch {
            repository.convertDisk(disk, targetFormat)
            _statusBanner.value = "Converted ${disk.name} to ${targetFormat.ext.uppercase()}"
        }
    }

    fun encryptDiskLuks(disk: VirtualDiskEntity, passphrase: String) {
        viewModelScope.launch {
            repository.encryptDiskLuks(disk, passphrase)
            _statusBanner.value = "Encrypted ${disk.name} with LUKS AES-256"
        }
    }

    fun verifyDiskPassphrase(disk: VirtualDiskEntity, passphrase: String): Boolean {
        val ok = repository.verifyLuksPassphrase(disk, passphrase)
        _statusBanner.value = if (ok) {
            "LUKS key slot verified for ${disk.name}"
        } else {
            "Invalid LUKS passphrase"
        }
        return ok
    }

    fun deleteDisk(disk: VirtualDiskEntity) {
        viewModelScope.launch {
            repository.deleteDisk(disk)
            _statusBanner.value = "Deleted ${disk.name}"
        }
    }

    fun getDiskFile(disk: VirtualDiskEntity): File = repository.getDiskFile(disk)

    fun createSnapshot(vm: VirtualMachineEntity, label: String) {
        viewModelScope.launch {
            repository.createSnapshot(vm, label)
            _statusBanner.value = "Saved snapshot for ${vm.name}"
        }
    }

    fun deleteSnapshot(snapshot: VmSnapshotEntity) {
        viewModelScope.launch {
            repository.deleteSnapshot(snapshot)
        }
    }

    fun bootVmInConsole(vm: VirtualMachineEntity) {
        viewModelScope.launch {
            repository.recordVmBoot(vm)
        }
        val disk = disks.value.find { it.id == vm.attachedDiskId }
        val firmware = FirmwareCatalog.findById(vm.firmwareId)
        val cmd = QemuCommandBuilder.buildCommand(vm, disk, firmware)
        val arch = VmArchitecture.fromId(vm.architecture)
        val display = DisplayDriver.fromId(vm.displayDriver)
        val renderer = GpuRenderer.fromId(vm.renderer)
        val audio = AudioDevice.fromId(vm.audioDevice)
        val telemetry = _hostTelemetry.value

        consoleTickerJob?.cancel()
        _consoleState.value = ConsoleSessionState(
            activeVm = vm,
            powerState = ConsolePowerState.BOOTING,
            generatedQemuCommand = cmd,
            terminalLines = listOf(
                "[SnapVM 11.1.4] Initializing ${arch.qemuBinary} (16 KB aligned: ${telemetry.is16KbAligned})",
                "[Silicon] ${telemetry.socName} • ${vm.cpuCores} vCPU (${if (vm.tcgMultiThread) "TCG multi-thread" else "TCG single"}) • ${if (vm.pinPerformanceCores) "big.LITTLE core pinning active" else "scheduler auto"}",
                "[Firmware] Loading ${firmware?.name ?: "Default Firmware"} (${firmware?.romFile ?: "bios.bin"})",
                "[Display] ${display.label} -> ${renderer.label}",
                "[Audio] ${audio.label}",
                if (disk != null) "[Storage] VirtIO-Blk ${disk.name} (${disk.format.uppercase()}, ${disk.virtualSizeGb} GB${if (vm.ufsDirectIo) ", UFS Direct I/O" else ""})" else "[Storage] No virtual disk attached (firmware/live shell)",
                if (!vm.isoDisplayName.isNullOrBlank()) "[Optical] Mounted ISO: ${vm.isoDisplayName}" else "[Optical] Tray empty",
                "Booting guest firmware..."
            ),
            simulatedCpuLoadPct = 38,
            simulatedRamUsedMb = (vm.ramMb * 0.22f).toInt()
        )

        consoleTickerJob = viewModelScope.launch {
            delay(900L)
            _consoleState.update { state ->
                if (state.powerState != ConsolePowerState.BOOTING) return@update state
                state.copy(
                    powerState = ConsolePowerState.RUNNING,
                    terminalLines = state.terminalLines + listOf(
                        "[ACPI] ACPI tables verified • PCIe bus enumerated",
                        "[Console] Serial monitor ready. Type 'help' for guest console commands."
                    ),
                    simulatedCpuLoadPct = 24,
                    simulatedRamUsedMb = (vm.ramMb * 0.36f).toInt()
                )
            }
            while (true) {
                delay(1000L)
                _consoleState.update { state ->
                    if (state.powerState != ConsolePowerState.RUNNING) return@update state
                    val jitter = ((state.uptimeSeconds % 5).toInt() - 2) * 3
                    state.copy(
                        uptimeSeconds = state.uptimeSeconds + 1,
                        simulatedCpuLoadPct = (18 + jitter).coerceIn(6, 92)
                    )
                }
            }
        }
    }

    fun togglePauseConsole() {
        _consoleState.update { state ->
            when (state.powerState) {
                ConsolePowerState.RUNNING -> state.copy(
                    powerState = ConsolePowerState.PAUSED,
                    terminalLines = state.terminalLines + "[Monitor] vCPU execution paused (stop)"
                )
                ConsolePowerState.PAUSED -> state.copy(
                    powerState = ConsolePowerState.RUNNING,
                    terminalLines = state.terminalLines + "[Monitor] vCPU execution resumed (cont)"
                )
                else -> state
            }
        }
    }

    fun resetConsole() {
        val vm = _consoleState.value.activeVm ?: return
        bootVmInConsole(vm)
    }

    fun powerOffConsole() {
        consoleTickerJob?.cancel()
        _consoleState.update { state ->
            state.copy(
                powerState = ConsolePowerState.OFF,
                simulatedCpuLoadPct = 0,
                simulatedRamUsedMb = 0,
                terminalLines = state.terminalLines + "[ACPI] Guest powered off cleanly."
            )
        }
    }

    fun toggleAudioMute() {
        _consoleState.update { it.copy(audioMuted = !it.audioMuted) }
    }

    fun togglePointerCapture() {
        _consoleState.update { it.copy(pointerCapture = !it.pointerCapture) }
    }

    fun sendKeyCombo(combo: String) {
        _consoleState.update { state ->
            state.copy(
                terminalLines = state.terminalLines + "[HID] Sent key event: $combo"
            )
        }
    }

    fun sendConsoleCommand(rawInput: String) {
        val cmd = rawInput.trim()
        if (cmd.isEmpty()) return
        val vm = _consoleState.value.activeVm ?: return
        val disk = disks.value.find { it.id == vm.attachedDiskId }

        if (cmd.equals("clear", ignoreCase = true)) {
            _consoleState.update { it.copy(terminalLines = emptyList()) }
            return
        }
        if (cmd.equals("poweroff", ignoreCase = true) || cmd.equals("shutdown", ignoreCase = true)) {
            powerOffConsole()
            return
        }
        if (cmd.equals("reboot", ignoreCase = true)) {
            resetConsole()
            return
        }

        val response = when (cmd.lowercase()) {
            "help" -> listOf(
                "SnapVM Serial Console Commands:",
                "  uname -a   - Show guest architecture & machine target",
                "  lscpu      - Show vCPU topology & TCG pinning",
                "  free -h    - Show allocated guest RAM",
                "  lsblk      - Show attached VirtIO block & optical drives",
                "  qemu-cmd   - Print active QEMU 11.1.4 invocation",
                "  snapshot   - Capture instant VM state snapshot",
                "  reboot     - Warm reset guest",
                "  poweroff   - ACPI power down",
                "  clear      - Clear terminal buffer"
            )
            "uname -a" -> listOf(
                "SnapVM-Guest ${vm.name.replace(" ", "_")} 6.12.0-snapvm #1 SMP ${vm.architecture} QEMU/${vm.machineType}"
            )
            "lscpu" -> listOf(
                "Architecture:          ${vm.architecture}",
                "CPU(s):                ${vm.cpuCores}",
                "Model name:            ${vm.cpuModel}",
                "TCG Multi-Threading:   ${vm.tcgMultiThread}",
                "big.LITTLE Pinning:    ${vm.pinPerformanceCores}"
            )
            "free -h" -> listOf(
                "MemTotal:  ${vm.ramMb} MiB",
                "MemUsed:   ${_consoleState.value.simulatedRamUsedMb} MiB",
                "MemFree:   ${(vm.ramMb - _consoleState.value.simulatedRamUsedMb).coerceAtLeast(0)} MiB"
            )
            "lsblk" -> listOf(
                if (disk != null) "vda   ${disk.virtualSizeGb}G  ${disk.format.uppercase()}  ${disk.fileName}${if (disk.isEncryptedLuks) " [LUKS2]" else ""}" else "(no VirtIO disk attached)",
                if (!vm.isoDisplayName.isNullOrBlank()) "sr0   rom   ${vm.isoDisplayName}" else "sr0   empty"
            )
            "qemu-cmd" -> _consoleState.value.generatedQemuCommand.lines()
            "snapshot" -> {
                createSnapshot(vm, "Console Snapshot")
                listOf("[Monitor] Snapshot queued for ${vm.name}.")
            }
            else -> listOf("snapvm-mon> $cmd: executed (exit 0)")
        }

        _consoleState.update { state ->
            state.copy(terminalLines = state.terminalLines + listOf("$ $cmd") + response)
        }
    }
}
