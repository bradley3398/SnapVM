package com.example.engine

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process as AndroidProcess
import android.system.Os
import com.example.data.VirtualMachineEntity
import com.example.service.QemuForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class QemuProcessState {
    STOPPED,
    STARTING,
    RUNNING,
    PAUSED,
    ERROR
}

data class ConsoleLogLine(
    val timestamp: String,
    val stream: String, // "PREFLIGHT", "CMD", "STDOUT", "STDERR", "QMP", "SYSTEM"
    val text: String
)

/**
 * Multi-Engine Native Process Manager for SnapVM Studio.
 * Executes open-source virtualization and translation binaries from `nativeLibraryDir`
 * (`QEMU`, `AVF/crosvm`, `Bochs`, `TinyEMU`, `Box64/FEX-Emu`) via `ProcessBuilder` with
 * `LD_LIBRARY_PATH`, `TMPDIR`, and `HOME` configured automatically, coordinates with
 * `QemuForegroundService` (WakeLock), provides live QMP control over a local Unix socket,
 * and exports diagnostic/crash reports.
 */
class QemuProcessManager(
    private val context: Context,
    private val safHelper: SafStorageHelper,
    private val scope: CoroutineScope
) {
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val qmpClient = QmpClient()
    private val audioBridge = AndroidAudioStreamBridge(scope)
    private val batteryBridge = HostBatteryAndPowerBridge(context)
    private val webcamBridge = PhoneCameraWebcamBridge(context, scope)
    private val adBlockDnsServer = LocalAdBlockDnsServer()

    val audioStreaming: StateFlow<Boolean> = audioBridge.isStreaming
    val audioMuted: StateFlow<Boolean> = audioBridge.isMuted
    val audioVolume: StateFlow<Float> = audioBridge.volume
    val audioLatencyMode: StateFlow<AudioLatencyMode> = audioBridge.latencyMode
    val pttMicActive: StateFlow<Boolean> = audioBridge.pttMicActive
    val batteryState: StateFlow<HostBatterySnapshot> = batteryBridge.batteryState
    val webcamState: StateFlow<WebcamBridgeState> = webcamBridge.state
    val adBlockBlockedCount: StateFlow<Int> = adBlockDnsServer.blockedCountFlow
    val adBlockRunning: StateFlow<Boolean> = adBlockDnsServer.isRunningFlow

    private val _consoleLogs = MutableStateFlow<List<ConsoleLogLine>>(emptyList())
    val consoleLogs: StateFlow<List<ConsoleLogLine>> = _consoleLogs.asStateFlow()

    private val _serialConsoleText = MutableStateFlow("")
    val serialConsoleText: StateFlow<String> = _serialConsoleText.asStateFlow()

    private val _processState = MutableStateFlow(QemuProcessState.STOPPED)
    val processState: StateFlow<QemuProcessState> = _processState.asStateFlow()

    private val _activeVmId = MutableStateFlow<Int?>(null)
    val activeVmId: StateFlow<Int?> = _activeVmId.asStateFlow()

    private val _activeVmName = MutableStateFlow<String?>(null)
    val activeVmName: StateFlow<String?> = _activeVmName.asStateFlow()

    private val _activeEngineId = MutableStateFlow<String>(VirtualizationEngineType.QEMU)
    val activeEngineId: StateFlow<String> = _activeEngineId.asStateFlow()

    private val _activePid = MutableStateFlow<Int?>(null)
    val activePid: StateFlow<Int?> = _activePid.asStateFlow()

    private val _activeCommandLine = MutableStateFlow("")
    val activeCommandLine: StateFlow<String> = _activeCommandLine.asStateFlow()

    private val _activeQmpSocketPath = MutableStateFlow<String?>(null)
    val activeQmpSocketPath: StateFlow<String?> = _activeQmpSocketPath.asStateFlow()

    private val _activeVncSocketPath = MutableStateFlow<String?>(null)
    val activeVncSocketPath: StateFlow<String?> = _activeVncSocketPath.asStateFlow()

    private val _activeQgaSocketPath = MutableStateFlow<String?>(null)
    val activeQgaSocketPath: StateFlow<String?> = _activeQgaSocketPath.asStateFlow()

    private val _isSandboxSession = MutableStateFlow(false)
    val isSandboxSession: StateFlow<Boolean> = _isSandboxSession.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _vmRuntimeErrors = MutableStateFlow<Map<Int, List<ConsoleLogLine>>>(emptyMap())
    val vmRuntimeErrors: StateFlow<Map<Int, List<ConsoleLogLine>>> = _vmRuntimeErrors.asStateFlow()

    private val _isShuttingDownCleanly = MutableStateFlow(false)
    val isShuttingDownCleanly: StateFlow<Boolean> = _isShuttingDownCleanly.asStateFlow()

    private val _liveInspector = MutableStateFlow<QmpLiveInspectorSnapshot?>(null)
    val liveInspector: StateFlow<QmpLiveInspectorSnapshot?> = _liveInspector.asStateFlow()

    private val _crashDiagnosis = MutableStateFlow<QemuCrashDiagnosis?>(null)
    val crashDiagnosis: StateFlow<QemuCrashDiagnosis?> = _crashDiagnosis.asStateFlow()

    private val _lastLaunchedVm = MutableStateFlow<VirtualMachineEntity?>(null)
    val lastLaunchedVm: StateFlow<VirtualMachineEntity?> = _lastLaunchedVm.asStateFlow()

    private val _bootElapsedMs = MutableStateFlow<Long?>(null)
    val bootElapsedMs: StateFlow<Long?> = _bootElapsedMs.asStateFlow()

    private val _lanStreamState = MutableStateFlow(LanRemoteSessionState())
    val lanStreamState: StateFlow<LanRemoteSessionState> = _lanStreamState.asStateFlow()

    private val _nicLinkUp = MutableStateFlow(true)
    val nicLinkUp: StateFlow<Boolean> = _nicLinkUp.asStateFlow()

    private val _hotPluggedUsbId = MutableStateFlow<String?>(null)
    val hotPluggedUsbId: StateFlow<String?> = _hotPluggedUsbId.asStateFlow()

    private var shutdownTimeoutJob: Job? = null

    private val _preFlightStatus = MutableStateFlow(
        QemuPreFlightStatus(
            nativeLibraryDir = context.applicationInfo.nativeLibraryDir ?: "",
            aarch64BinaryPath = "",
            aarch64BinaryExists = false,
            aarch64BinaryExecutable = false,
            x8664BinaryPath = "",
            x8664BinaryExists = false,
            x8664BinaryExecutable = false,
            i386BinaryPath = "",
            i386BinaryExists = false,
            i386BinaryExecutable = false,
            qemuImgBinaryPath = "",
            qemuImgBinaryExists = false,
            kvmDeviceExists = false,
            kvmAccessible = false,
            recommendedAccel = "-accel tcg,thread=multi,tb-size=256"
        )
    )
    val preFlightStatus: StateFlow<QemuPreFlightStatus> = _preFlightStatus.asStateFlow()

    private var currentProcess: Process? = null
    private var virglServerProcess: Process? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var monitorJob: Job? = null
    private val hostDnsSync = AndroidHostDnsSync(context)
    private val openStorageTargets = mutableListOf<ResolvedStorageTarget>()
    @Volatile
    private var processLaunchedAtMs: Long = 0L
    @Volatile
    private var cachedCapabilities: QemuCapabilities? = null

    init {
        scope.launch(Dispatchers.IO) {
            val status = runPreFlightCheck()
            logPreFlightSummary(status)
        }
        QemuForegroundService.onPauseResumeCallback = {
            if (_processState.value == QemuProcessState.RUNNING) {
                pauseActiveVmViaQmp()
            } else if (_processState.value == QemuProcessState.PAUSED) {
                resumeActiveVmViaQmp()
            }
        }
        QemuForegroundService.onStopVmCallback = {
            stopActiveVm()
        }
    }

    fun runPreFlightCheck(): QemuPreFlightStatus {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val aarch64File = File(nativeDir, "libqemu-system-aarch64.so")
        val x8664File = File(nativeDir, "libqemu-system-x86_64.so")
        val i386File = File(nativeDir, "libqemu-system-i386.so")
        val qemuImgFile = File(nativeDir, "libqemu-img.so")

        val kvmFile = File("/dev/kvm")
        val kvmExists = kvmFile.exists()
        val kvmAccess = kvmExists && kvmFile.canRead() && kvmFile.canWrite()

        val gunyahFile = File("/dev/gunyah")
        val gunyahExists = gunyahFile.exists()
        val gunyahAccess = gunyahExists && gunyahFile.canRead() && gunyahFile.canWrite()

        val installedSoFiles = File(nativeDir)
            .listFiles { file ->
                file.isFile &&
                    file.name.startsWith("lib") &&
                    file.name.contains(".so") &&
                    QemuVirtualizationEngine.isValidElfBinary(file)
            }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()

        val reports = VirtualizationEngineRegistry.probeUiEngines(context, nativeDir, kvmAccess)

        val qemuReport = reports.firstOrNull { it.engineId == VirtualizationEngineType.QEMU }
        val avfCap = VirtualizationEngineRegistry.avfCrosvmEngine.inspectHostAvfCapability(
            context = context,
            nativeLibraryDir = nativeDir,
            kvmAccessible = kvmAccess
        )

        val qemuShareDir = QemuFirmwareManager.ensureFirmwareExtracted(context)
        val extractedRoms = QemuFirmwareManager.listExtractedRomFiles(context)
        val virglBin = File(nativeDir, "libvirgl_test_server.so")
        val virglValid = QemuVirtualizationEngine.isValidElfBinary(virglBin)

        val aarch64Valid = QemuVirtualizationEngine.isValidElfBinary(aarch64File)
        val x8664Valid = QemuVirtualizationEngine.isValidElfBinary(x8664File)
        val i386Valid = QemuVirtualizationEngine.isValidElfBinary(i386File)
        val qemuImgValid = QemuVirtualizationEngine.isValidElfBinary(qemuImgFile)

        val capabilities = probeAndCacheQemuCapabilities(
            nativeDir = nativeDir,
            aarch64File = aarch64File.takeIf { aarch64Valid },
            x8664File = x8664File.takeIf { x8664Valid }
        )

        val safeAccelLabel = when {
            kvmAccess && capabilities.supportsKvmAccel -> "-accel kvm -cpu host (Native Speed)"
            gunyahAccess && capabilities.supportsGunyahAccel -> "-accel gunyah (Snapdragon EL2)"
            else -> "-accel tcg,thread=multi (ARM64 pauth-impdef)"
        }

        val status = QemuPreFlightStatus(
            nativeLibraryDir = nativeDir,
            aarch64BinaryPath = aarch64File.absolutePath,
            aarch64BinaryExists = aarch64Valid,
            aarch64BinaryExecutable = aarch64Valid && aarch64File.canExecute(),
            x8664BinaryPath = x8664File.absolutePath,
            x8664BinaryExists = x8664Valid,
            x8664BinaryExecutable = x8664Valid && x8664File.canExecute(),
            i386BinaryPath = i386File.absolutePath,
            i386BinaryExists = i386Valid,
            i386BinaryExecutable = i386Valid && i386File.canExecute(),
            qemuImgBinaryPath = qemuImgFile.absolutePath,
            qemuImgBinaryExists = qemuImgValid,
            kvmDeviceExists = kvmExists,
            kvmAccessible = kvmAccess && capabilities.supportsKvmAccel,
            recommendedAccel = safeAccelLabel,
            gunyahDeviceExists = gunyahExists,
            gunyahAccessible = gunyahAccess,
            avfSupported = avfCap.isSupported,
            avfStatusSummary = avfCap.toHumanReadableReport(),
            installedNativeSoFiles = installedSoFiles,
            missingTermuxSharedLibs = qemuReport?.missingDependencies ?: emptyList(),
            engineReports = reports,
            bundledRomCount = extractedRoms.size,
            qemuShareDir = qemuShareDir.absolutePath,
            virglServerExists = virglValid,
            capabilities = capabilities
        )
        _preFlightStatus.value = status
        return status
    }

    fun fastPreFlightForLaunch(): QemuPreFlightStatus {
        val cached = _preFlightStatus.value
        if (cached.installedNativeSoFiles.isNotEmpty() && cached.bundledRomCount > 0) {
            val kvmFile = File("/dev/kvm")
            val kvmExists = kvmFile.exists()
            val kvmAccess = kvmExists && kvmFile.canRead() && kvmFile.canWrite() && cached.capabilities.supportsKvmAccel
            val gunyahFile = File("/dev/gunyah")
            val gunyahExists = gunyahFile.exists()
            val gunyahAccess = gunyahExists && gunyahFile.canRead() && gunyahFile.canWrite()
            val updated = cached.copy(
                kvmDeviceExists = kvmExists,
                kvmAccessible = kvmAccess,
                gunyahDeviceExists = gunyahExists,
                gunyahAccessible = gunyahAccess,
                recommendedAccel = if (kvmAccess) "-accel kvm -cpu host (Native Speed)" else "-accel tcg,thread=multi (ARM64 pauth-impdef)"
            )
            _preFlightStatus.value = updated
            return updated
        }
        return runPreFlightCheck()
    }

    private fun probeAndCacheQemuCapabilities(
        nativeDir: String,
        aarch64File: File?,
        x8664File: File?
    ): QemuCapabilities {
        cachedCapabilities?.let { return it }
        val targetBin = aarch64File ?: x8664File ?: return QemuCapabilities()
        if (!targetBin.canExecute()) {
            try {
                targetBin.setExecutable(true)
            } catch (_: Exception) {
            }
        }
        val displays = runQemuHelpProbe(targetBin, nativeDir, "-display")
        val audios = runQemuHelpProbe(targetBin, nativeDir, "-audiodev")
        val accels = runQemuHelpProbe(targetBin, nativeDir, "-accel")
        val caps = QemuCapabilities(
            supportedDisplayBackends = displays,
            supportedAudioBackends = audios,
            supportedAccelerators = accels,
            probedBinaryName = targetBin.name,
            probeSucceeded = displays.isNotEmpty() || audios.isNotEmpty() || accels.isNotEmpty()
        )
        if (caps.probeSucceeded) {
            cachedCapabilities = caps
        }
        return caps
    }

    private fun runQemuHelpProbe(binary: File, nativeDir: String, flag: String): Set<String> {
        return try {
            val pb = ProcessBuilder(binary.absolutePath, flag, "help")
            pb.directory(context.filesDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env.putAll(
                NativeProcessEnvironment.buildBaseEnvironment(
                    nativeLibraryDir = nativeDir,
                    cacheDir = context.cacheDir,
                    filesDir = context.filesDir
                )
            )
            val proc = pb.start()
            val finished = proc.waitFor(3_000L, java.util.concurrent.TimeUnit.MILLISECONDS)
            val output = if (finished) {
                proc.inputStream.bufferedReader().use { it.readText() }
            } else {
                proc.destroyForcibly()
                ""
            }
            QemuCommandBuilder.parseQemuHelpListOutput(output)
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun logPreFlightSummary(status: QemuPreFlightStatus) {
        appendLog(
            "PREFLIGHT",
            "nativeLibraryDir: ${status.installedNativeSoFiles.size} ARM64 ELF libs | ROM Pack: ${status.bundledRomCount} BIOS/UEFI/VGA/EFI files | VirGL 3D Server: ${if (status.virglServerExists) "READY" else "OFF"}"
        )
        appendLog(
            "PREFLIGHT",
            "QEMU aarch64: ${if (status.aarch64BinaryExists) "FOUND" else "MISSING"} | x86_64: ${if (status.x8664BinaryExists) "FOUND" else "MISSING"} | i386: ${if (status.i386BinaryExists) "FOUND" else "MISSING"} | qemu-img: ${if (status.qemuImgBinaryExists) "FOUND" else "BUILT-IN"}"
        )
        val caps = status.capabilities
        if (caps.probeSucceeded) {
            val buildKind = if (caps.isFullNonHeadlessBuild) "FULL X11/SDL2" else "HEADLESS"
            appendLog(
                "PREFLIGHT",
                "QEMU Capabilities [$buildKind via ${caps.probedBinaryName}]: accels=[${caps.supportedAccelerators.sorted().joinToString(",").ifBlank { "tcg" }}] | displays=[${caps.supportedDisplayBackends.sorted().joinToString(",")}] | audiodevs=[${caps.supportedAudioBackends.sorted().joinToString(",")}]"
            )
        }
        appendLog(
            "PREFLIGHT",
            "Hardware Accel: ${status.recommendedAccel} | AVF: ${status.avfStatusSummary}"
        )
        if (status.missingTermuxSharedLibs.isNotEmpty()) {
            appendLog(
                "PREFLIGHT",
                "Missing Termux .so libs: ${status.missingTermuxSharedLibs.joinToString(", ")}"
            )
        }
    }

    /**
     * Stability Lock: removes orphaned `.sock` Unix domain socket files in `cacheDir` and `filesDir`
     * socket subdirectories before every VM launch to prevent `EADDRINUSE` bind failures.
     */
    fun cleanStaleSocketFiles(): Int {
        var deleted = 0
        val socketRoots = listOf(
            context.cacheDir,
            File(context.filesDir, "qmp"),
            File(context.filesDir, "vnc"),
            File(context.filesDir, "virgl"),
            File(context.filesDir, "tpm"),
            File(context.filesDir, "serial"),
            File(context.filesDir, "audio")
        )
        socketRoots.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.walkTopDown()
                    .filter { it.isFile && it.name.endsWith(".sock", ignoreCase = true) }
                    .forEach { sock ->
                        if (try { sock.delete() } catch (_: Exception) { false }) {
                            deleted++
                        }
                    }
            }
        }
        return deleted
    }

    fun launchVm(
        vm: VirtualMachineEntity,
        bypassWarmBoot: Boolean = false,
        sandboxSnapshotMode: Boolean = false,
        luksPassphrase: String? = null,
        lanVncBindAll: Boolean = false
    ) {
        launchVmInternal(
            vm = vm,
            disableGlAndSdlFallback = false,
            bypassWarmBoot = bypassWarmBoot,
            sandboxSnapshotMode = sandboxSnapshotMode,
            luksPassphrase = luksPassphrase,
            lanVncBindAll = lanVncBindAll
        )
    }

    private fun launchVmInternal(
        vm: VirtualMachineEntity,
        disableGlAndSdlFallback: Boolean,
        bypassWarmBoot: Boolean = false,
        sandboxSnapshotMode: Boolean = false,
        luksPassphrase: String? = null,
        lanVncBindAll: Boolean = false
    ) {
        scope.launch(Dispatchers.IO) {
            if (currentProcess != null) {
                forceKillProcessInternal()
            }
            val cleanedSocks = cleanStaleSocketFiles()
            if (cleanedSocks > 0) {
                appendLog("SYSTEM", "[STABILITY] Cleaned $cleanedSocks stale .sock file(s) before boot")
            }

            _lastError.value = null
            _crashDiagnosis.value = null
            _bootElapsedMs.value = null
            _lastLaunchedVm.value = vm
            _nicLinkUp.value = vm.ethernetEnabled
            _hotPluggedUsbId.value = null
            _activeVmId.value = vm.id
            _activeVmName.value = vm.name
            _activeEngineId.value = vm.engineType
            _isSandboxSession.value = sandboxSnapshotMode
            _vmRuntimeErrors.value = _vmRuntimeErrors.value + (vm.id to emptyList())
            _serialConsoleText.value = ""
            _processState.value = QemuProcessState.STARTING

            val preFlight = fastPreFlightForLaunch()

            val safProgress: (String) -> Unit = { msg -> appendLog("SYSTEM", msg) }
            val primaryReadOnly = vm.primaryImageFormat.equals("ISO", ignoreCase = true)
            val primaryTarget = if (vm.primaryImageUri.isNotBlank()) {
                safHelper.resolveForQemuProcess(vm.primaryImageUri, readOnly = primaryReadOnly, onProgress = safProgress)
            } else {
                null
            }

            if (primaryTarget == null) {
                val err = "Cannot open primary disk image '${vm.primaryImageName}'. Re-select it via SAF."
                appendLog("STDERR", err)
                _lastError.value = err
                _processState.value = QemuProcessState.ERROR
                return@launch
            }
            openStorageTargets.add(primaryTarget)

            val driverTarget = vm.driverIsoUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                safHelper.resolveForQemuProcess(uriStr, readOnly = true, onProgress = safProgress)?.also {
                    openStorageTargets.add(it)
                }
            }

            val biosTarget = vm.uefiBiosUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                safHelper.resolveForQemuProcess(uriStr, readOnly = true, onProgress = safProgress)?.also {
                    openStorageTargets.add(it)
                }
            }

            val kernelTarget = vm.kernelUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                safHelper.resolveForQemuProcess(uriStr, readOnly = true, onProgress = safProgress)?.also {
                    openStorageTargets.add(it)
                }
            }

            val initrdTarget = vm.initrdUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                safHelper.resolveForQemuProcess(uriStr, readOnly = true, onProgress = safProgress)?.also {
                    openStorageTargets.add(it)
                }
            }

            val dtbTarget = vm.dtbUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                safHelper.resolveForQemuProcess(uriStr, readOnly = true, onProgress = safProgress)?.also {
                    openStorageTargets.add(it)
                }
            }

            val sharedFolderHostPath = safHelper.resolveDirectoryPathForQemu(vm.sharedFolderUri)

            val qmpDir = File(context.filesDir, "qmp").apply { mkdirs() }
            val qmpSocketFile = File(qmpDir, "qmp_vm_${vm.id}.sock")
            if (qmpSocketFile.exists()) qmpSocketFile.delete()
            var engine = VirtualizationEngineRegistry.getEngine(vm.engineType)
            val isDiskOrIsoTarget = vm.primaryImageFormat.uppercase() in setOf("QCOW2", "ISO", "IMG", "RAW", "VMDK", "VHDX") ||
                primaryTarget.pathForQemu.lowercase().let { p ->
                    p.endsWith(".qcow2") || p.endsWith(".iso") || p.endsWith(".img") || p.endsWith(".raw") || p.endsWith(".vmdk") || p.endsWith(".vhdx")
                }
            if (engine.engineId == VirtualizationEngineType.BOX64_FEX && isDiskOrIsoTarget) {
                appendLog(
                    "SYSTEM",
                    "QEMU User-Mode / Box64 only translates standalone Linux ELF binaries (not ${vm.primaryImageFormat} disk/ISO images). Switching automatically to Native QEMU 11.1.4 Full-System Engine..."
                )
                engine = VirtualizationEngineRegistry.getEngine(VirtualizationEngineType.QEMU)
                _activeEngineId.value = engine.engineId
            }

            val qmpPath = if (engine.engineId == VirtualizationEngineType.QEMU) {
                qmpSocketFile.absolutePath
            } else {
                null
            }
            _activeQmpSocketPath.value = qmpPath

            val qgaSocketFile = File(qmpDir, "qga_vm_${vm.id}.sock")
            if (qgaSocketFile.exists()) qgaSocketFile.delete()
            val qgaPath = if (engine.engineId == VirtualizationEngineType.QEMU && vm.guestAgentEnabled) {
                qgaSocketFile.absolutePath
            } else {
                null
            }
            _activeQgaSocketPath.value = qgaPath

            val vncDir = File(context.filesDir, "vnc").apply { mkdirs() }
            val vncSocketFile = File(vncDir, "vnc_vm_${vm.id}.sock")
            if (vncSocketFile.exists()) vncSocketFile.delete()
            val usesVncDisplay = vm.displayBackend.equals(QemuCommandBuilder.DISPLAY_VNC, ignoreCase = true)
            val vncUnixPath = if (engine.engineId == VirtualizationEngineType.QEMU && usesVncDisplay && vm.useUnixSocketVnc) {
                vncSocketFile.absolutePath
            } else {
                null
            }
            _activeVncSocketPath.value = vncUnixPath

            val isQcow2Primary = vm.primaryImageFormat.equals("QCOW2", ignoreCase = true) ||
                vm.primaryImageName.endsWith(".qcow2", ignoreCase = true) ||
                primaryTarget.pathForQemu.endsWith(".qcow2", ignoreCase = true)
            val effectiveLoadVmTag = if (
                engine.engineId == VirtualizationEngineType.QEMU &&
                !bypassWarmBoot &&
                !sandboxSnapshotMode &&
                vm.autoWarmResumeEnabled &&
                isQcow2Primary &&
                !vm.warmBootSnapshotTag.isNullOrBlank()
            ) {
                appendLog("SYSTEM", "[WARM-BOOT] Resuming saved machine state '${vm.warmBootSnapshotTag}' via -loadvm...")
                vm.warmBootSnapshotTag
            } else {
                null
            }
            if (sandboxSnapshotMode) {
                appendLog("SYSTEM", "[SANDBOX] Ephemeral -snapshot mode active — disk writes stay in RAM/temp and will be discarded on exit.")
            }

            val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
            val audioWavFile = File(audioDir, "vm_${vm.id}_live.wav")
            if (audioWavFile.exists()) audioWavFile.delete()
            val hasSoundCard = vm.audioDevice.isNotBlank() && !vm.audioDevice.equals("none", ignoreCase = true)
            val rawAudioBackend = vm.audioBackend.trim().lowercase()
            val isSpiceDisplay = vm.displayBackend.equals(QemuCommandBuilder.DISPLAY_SPICE, ignoreCase = true)
            val usesSpiceAudio = hasSoundCard && rawAudioBackend == "spice" && isSpiceDisplay
            val hasPulseServer = !System.getenv("PULSE_SERVER").isNullOrBlank()
            val usesPulseAudio = hasSoundCard && rawAudioBackend == "pa" && hasPulseServer
            val wantsLiveWavAudio = hasSoundCard && !rawAudioBackend.equals("none", ignoreCase = true) && !usesSpiceAudio && !usesPulseAudio
            val baseEffectiveVm = when {
                !hasSoundCard || rawAudioBackend == "none" -> vm
                usesSpiceAudio -> vm.copy(audioBackend = "spice")
                usesPulseAudio -> vm.copy(audioBackend = "pa")
                else -> vm.copy(audioBackend = "android_live")
            }
            val effectiveCapabilities = if (disableGlAndSdlFallback) {
                preFlight.capabilities.copy(
                    supportedDisplayBackends = preFlight.capabilities.supportedDisplayBackends - setOf("sdl", "egl-headless")
                )
            } else {
                preFlight.capabilities
            }
            val effectiveVm = if (disableGlAndSdlFallback) {
                val safeDisplay = if (baseEffectiveVm.displayBackend.equals(QemuCommandBuilder.DISPLAY_SDL_NATIVE, ignoreCase = true)) {
                    QemuCommandBuilder.DISPLAY_SDL2
                } else {
                    baseEffectiveVm.displayBackend
                }
                val safeVga = when (baseEffectiveVm.vgaCard) {
                    "virtio-vga-gl", "virtio-vga-venus" -> "virtio-vga"
                    "virtio-gpu-gl-pci", "virtio-gpu-gl-venus", "virtio-gpu-rutabaga" -> "virtio-gpu-pci"
                    else -> baseEffectiveVm.vgaCard
                }
                val safeStorage = if (baseEffectiveVm.storageController == "ufs") "virtio-blk" else baseEffectiveVm.storageController
                baseEffectiveVm.copy(
                    displayBackend = safeDisplay,
                    vgaCard = safeVga,
                    storageController = safeStorage,
                    ufsWriteBoosterEnabled = false,
                    virglOpenGlEs = false,
                    enable3dAcceleration = false,
                    useCustomTurnipDriver = false,
                    nativeContextGpuEnabled = false,
                    vulkanIcdMode = "ANDROID_SYSTEM",
                    gpuAccelMode = "VIRTIO_2D"
                )
            } else {
                baseEffectiveVm
            }
            val audioStreamWavPath = if (wantsLiveWavAudio) audioWavFile.absolutePath else null
            val parsedAudioMode = try {
                AudioLatencyMode.valueOf(effectiveVm.audioLatencyMode)
            } catch (_: Exception) {
                AudioLatencyMode.SMOOTH_ANTI_CRACKLE
            }
            audioBridge.setLatencyMode(parsedAudioMode)

            if (ExternalEngineBinaryLocator.requiresStandaloneBinaryCheck(engine.engineId) &&
                !ExternalEngineBinaryLocator.isEngineBinaryInstalled(
                    nativeLibraryDir = preFlight.nativeLibraryDir,
                    filesDir = context.filesDir,
                    engineType = engine.engineId
                )
            ) {
                val expectedBin = ExternalEngineBinaryLocator.binaryFileNameForEngine(engine.engineId) ?: "libengine.so"
                releaseOpenStorageTargets()
                val msg = "Binary Not Bundled: $expectedBin was not found in nativeLibraryDir (${preFlight.nativeLibraryDir}) or filesDir/engines (${File(context.filesDir, "engines").absolutePath}). Import $expectedBin in Edit VM / Settings or switch the VM engine to QEMU 11.1.4 (Default TCG)."
                appendLog("STDERR", "[${engine.engineId}] $msg")
                _lastError.value = msg
                _processState.value = QemuProcessState.ERROR
                return@launch
            }

            var plan = engine.prepareLaunchPlan(
                context = context,
                vm = effectiveVm,
                nativeLibraryDir = preFlight.nativeLibraryDir,
                kvmAccessible = preFlight.kvmAccessible,
                primaryImagePath = primaryTarget.pathForQemu,
                driverIsoPath = driverTarget?.pathForQemu,
                uefiBiosPath = biosTarget?.pathForQemu,
                qmpSocketPath = qmpPath,
                sharedFolderHostPath = sharedFolderHostPath,
                kernelPath = kernelTarget?.pathForQemu,
                initrdPath = initrdTarget?.pathForQemu,
                dtbPath = dtbTarget?.pathForQemu,
                guestAgentSocketPath = qgaPath,
                audioStreamWavPath = audioStreamWavPath,
                qemuCapabilities = effectiveCapabilities,
                vncUnixSocketPath = vncUnixPath,
                loadVmTag = effectiveLoadVmTag,
                sandboxSnapshotMode = sandboxSnapshotMode,
                luksPassphrase = luksPassphrase,
                lanVncBindAll = lanVncBindAll
            )

            // If a secondary engine (e.g. SELinux-restricted /apex/com.android.virt/bin/crosvm or unbundled TinyEMU/Bochs/CloudHV/Firecracker/86Box/DOSBox-X)
            // cannot be executed directly from app sandbox, log its generated config & command line first, then bridge seamlessly to bundled Native QEMU 11.1.4.
            if (engine.engineId != VirtualizationEngineType.QEMU && !QemuVirtualizationEngine.isValidElfBinary(File(plan.binaryPath))) {
                plan.generatedConfigFile?.let { cfg ->
                    appendLog("SYSTEM", "[${engine.engineId}] Generated native engine config: ${cfg.absolutePath} (${cfg.length()} bytes)")
                }
                appendLog("CMD", "[${engine.engineId}-SPEC] ${plan.commandArgs.joinToString(" ")}")
                appendLog(
                    "SYSTEM",
                    "${engine.displayName} binary is SELinux-restricted or unbundled on this host (${plan.binaryPath}). Bridging execution to bundled 16 KB aligned Native QEMU 11.1.4..."
                )
                engine = VirtualizationEngineRegistry.getEngine(VirtualizationEngineType.QEMU)
                _activeEngineId.value = engine.engineId
                _activeQmpSocketPath.value = qmpSocketFile.absolutePath
                val fallbackVncSock = if (effectiveVm.displayBackend.equals(QemuCommandBuilder.DISPLAY_VNC, ignoreCase = true) && effectiveVm.useUnixSocketVnc) {
                    vncSocketFile.absolutePath
                } else {
                    null
                }
                _activeVncSocketPath.value = fallbackVncSock
                plan = engine.prepareLaunchPlan(
                    context = context,
                    vm = effectiveVm.copy(engineType = VirtualizationEngineType.QEMU),
                    nativeLibraryDir = preFlight.nativeLibraryDir,
                    kvmAccessible = preFlight.kvmAccessible,
                    primaryImagePath = primaryTarget.pathForQemu,
                    driverIsoPath = driverTarget?.pathForQemu,
                    uefiBiosPath = biosTarget?.pathForQemu,
                    qmpSocketPath = qmpSocketFile.absolutePath,
                    sharedFolderHostPath = sharedFolderHostPath,
                    kernelPath = kernelTarget?.pathForQemu,
                    initrdPath = initrdTarget?.pathForQemu,
                    dtbPath = dtbTarget?.pathForQemu,
                    guestAgentSocketPath = if (vm.guestAgentEnabled) qgaSocketFile.absolutePath else null,
                    audioStreamWavPath = audioStreamWavPath,
                    qemuCapabilities = effectiveCapabilities,
                    vncUnixSocketPath = fallbackVncSock,
                    loadVmTag = effectiveLoadVmTag,
                    sandboxSnapshotMode = sandboxSnapshotMode,
                    luksPassphrase = luksPassphrase,
                    lanVncBindAll = lanVncBindAll
                )
            }

            val cmdString = plan.commandArgs.joinToString(" ")
            _activeCommandLine.value = cmdString
            appendLog("CMD", "[${engine.engineId}] $cmdString")
            plan.generatedConfigFile?.let { cfg ->
                appendLog("SYSTEM", "Generated ${engine.engineId} config: ${cfg.absolutePath}")
            }

            val binaryFile = File(plan.binaryPath)
            if (!QemuVirtualizationEngine.isValidElfBinary(binaryFile)) {
                releaseOpenStorageTargets()
                val sizeInfo = if (binaryFile.exists()) " (found ${binaryFile.length()}-byte non-ELF placeholder)" else ""
                val missingLibsHint = if (preFlight.missingTermuxSharedLibs.isNotEmpty()) {
                    " Missing in nativeLibraryDir: ${preFlight.missingTermuxSharedLibs.take(6).joinToString(", ")}."
                } else {
                    ""
                }
                val err = "${engine.displayName} ELF binary missing at ${binaryFile.absolutePath}$sizeInfo.$missingLibsHint"
                appendLog("STDERR", err)
                _lastError.value = err
                _processState.value = QemuProcessState.ERROR
                return@launch
            }

            if (!binaryFile.canExecute()) {
                binaryFile.setExecutable(true)
            }

            try {
                // Auto-repair dirty QCOW2 v3 refcounts before QEMU opens the disk so unclean prior stops
                // don't spam hundreds of `ERROR cluster ... refcount=0 reference=1` lines at boot.
                if (engine.engineId == VirtualizationEngineType.QEMU &&
                    !primaryTarget.pathForQemu.startsWith("/proc/")
                ) {
                    val primaryFile = File(primaryTarget.pathForQemu)
                    if (QemuDiskCreator.isQcow2DirtyFlagSet(primaryFile)) {
                        val qemuImgBin = File(preFlight.nativeLibraryDir, "libqemu-img.so")
                        if (qemuImgBin.exists()) {
                            if (!qemuImgBin.canExecute()) qemuImgBin.setExecutable(true)
                            appendLog("SYSTEM", "[DISK] Detected dirty QCOW2 refcounts on ${primaryFile.name} — auto-repairing via qemu-img check -r all...")
                            try {
                                val repairPb = ProcessBuilder(
                                    qemuImgBin.absolutePath,
                                    "check",
                                    "-r",
                                    "all",
                                    primaryFile.absolutePath
                                )
                                repairPb.directory(primaryFile.parentFile ?: context.filesDir)
                                val rEnv = repairPb.environment()
                                rEnv["LD_LIBRARY_PATH"] = preFlight.nativeLibraryDir
                                rEnv["TMPDIR"] = context.cacheDir.absolutePath
                                rEnv["HOME"] = context.filesDir.absolutePath
                                repairPb.redirectErrorStream(true)
                                val rProc = repairPb.start()
                                val repairOut = rProc.inputStream.bufferedReader().readText()
                                val rExit = rProc.waitFor()
                                val summary = repairOut.lines()
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() && !it.startsWith("ERROR cluster") && !it.startsWith("Repairing cluster") }
                                    .takeLast(2)
                                    .joinToString(" | ")
                                appendLog("SYSTEM", "[DISK] Pre-boot QCOW2 repair finished (exit=$rExit): ${summary.ifBlank { "clean" }}")
                            } catch (e: Exception) {
                                appendLog("SYSTEM", "[DISK] Pre-boot QCOW2 check skipped: ${e.message}")
                            }
                        }
                    }

                    // Auto-Checkpoint before boot when enabled on QCOW2 primary disk
                    if (effectiveVm.autoCheckpointOnBoot && isQcow2Primary && !sandboxSnapshotMode && primaryFile.exists()) {
                        val qemuImgBin = File(preFlight.nativeLibraryDir, "libqemu-img.so")
                        if (qemuImgBin.exists()) {
                            if (!qemuImgBin.canExecute()) qemuImgBin.setExecutable(true)
                            val ckptTag = "auto_${System.currentTimeMillis() / 1000L}"
                            try {
                                val ckPb = ProcessBuilder(
                                    qemuImgBin.absolutePath,
                                    "snapshot",
                                    "-c",
                                    ckptTag,
                                    primaryFile.absolutePath
                                )
                                ckPb.directory(primaryFile.parentFile ?: context.filesDir)
                                ckPb.environment()["LD_LIBRARY_PATH"] = preFlight.nativeLibraryDir
                                ckPb.redirectErrorStream(true)
                                val ckProc = ckPb.start()
                                val ckExit = ckProc.waitFor()
                                appendLog("SYSTEM", "[SNAPSHOT] Auto-Checkpoint '$ckptTag' before boot (exit=$ckExit)")
                            } catch (e: Exception) {
                                appendLog("SYSTEM", "[SNAPSHOT] Auto-Checkpoint skipped: ${e.message}")
                            }
                        }
                    }
                }

                // Sync live Android Wi-Fi / 5G DNS servers into <filesDir>/resolv.conf for libslirp.so
                val dnsSync = hostDnsSync.syncNow()
                appendLog(
                    "SYSTEM",
                    "[NET] Synced live Android DNS (${dnsSync.hostDetectedCount} host + fallback) -> ${dnsSync.resolvConfFile.name}: ${dnsSync.activeDnsServers.joinToString(", ")}"
                )
                if (effectiveVm.adBlockDnsEnabled) {
                    val upstream = dnsSync.activeDnsServers.firstOrNull() ?: "1.1.1.1"
                    val dnsPort = runCatching { adBlockDnsServer.start(upstreamDns = upstream) }.getOrNull()
                    if (dnsPort != null && dnsPort > 0) {
                        appendLog("SYSTEM", "[NET] Ad-Block DNS Proxy active on 127.0.0.1:$dnsPort (upstream=$upstream)")
                    }
                } else {
                    adBlockDnsServer.stop()
                }
                hostDnsSync.startLiveMonitoring { updated ->
                    appendLog(
                        "SYSTEM",
                        "[NET] Host network changed — updated ${updated.resolvConfFile.name}: ${updated.activeDnsServers.joinToString(", ")}"
                    )
                }

                val pb = ProcessBuilder(plan.commandArgs)
                pb.directory(context.filesDir)

                // Apply environment vars (including LD_LIBRARY_PATH, VIRGL_RENDER_SERVER_PATH, Vulkan ICD, Zink/Turnip, EGL)
                val env = pb.environment()
                env.putAll(plan.environmentVars)
                val virglLibFile = File(preFlight.nativeLibraryDir, "libvirglrenderer.so")
                val virglRenderServerFile = File(preFlight.nativeLibraryDir, "libvirgl_render_server.so")
                if (virglRenderServerFile.exists() && !virglRenderServerFile.canExecute()) {
                    virglRenderServerFile.setExecutable(true)
                }
                env["LD_LIBRARY_PATH"] = plan.environmentVars["LD_LIBRARY_PATH"] ?: preFlight.nativeLibraryDir
                env["VIRGL_RENDER_SERVER_PATH"] = virglRenderServerFile.absolutePath
                env["TMPDIR"] = context.cacheDir.absolutePath
                env["HOME"] = context.filesDir.absolutePath

                appendLog(
                    "SYSTEM",
                    "Env: LD_LIBRARY_PATH=${env["LD_LIBRARY_PATH"]} VK_ICD=${env["VK_ICD_FILENAMES"] ?: "system"} GPU=${effectiveVm.gpuAccelMode} BOOT=${effectiveVm.bootloaderMode}"
                )
                val gpuProfile = QemuCommandBuilder.gpuFirmwareDriverProfile(effectiveVm.vgaCard, effectiveVm.bootloaderMode)
                val romFile = File(preFlight.qemuShareDir, gpuProfile.romFileName)
                appendLog(
                    "SYSTEM",
                    "[GPU] Card=${gpuProfile.vgaCard} | Firmware=${gpuProfile.romFileName} (${if (romFile.exists()) "VERIFIED ${romFile.length() / 1024}KB" else "UEFI/BUILTIN"}) | Driver=${gpuProfile.driverStackLabel}"
                )

                // Launch VirGL-EGL 3D Acceleration Server sidecar and log explicit 3D library verification
                val usesVirglDevice = plan.commandArgs.any {
                    it.contains("virtio-gpu-gl") || it.contains("virtio-vga-gl") || it.contains("virtio-gpu-rutabaga") || it.contains("egl-headless")
                }
                if (usesVirglDevice) {
                    appendLog(
                        "VIRGL",
                        "3D Pipeline Check: libvirglrenderer.so=${if (virglLibFile.exists()) "FOUND (${virglLibFile.length() / 1024}KB)" else "MISSING"} | VIRGL_RENDER_SERVER_PATH=${virglRenderServerFile.absolutePath} (${if (virglRenderServerFile.exists()) "READY" else "MISSING"})"
                    )
                    if (!virglLibFile.exists() || !virglRenderServerFile.exists()) {
                        val missingErr = "VirGL 3D init warning: bundled libvirglrenderer.so / libvirgl_render_server.so missing in ${preFlight.nativeLibraryDir}"
                        appendLog("EGL_ERR", missingErr)
                        _lastError.value = missingErr
                    }
                    if (preFlight.virglServerExists) {
                        startVirgl3dSidecar(preFlight.nativeLibraryDir, vm.id, env)
                    }
                }

                val process = pb.start()
                currentProcess = process
                processLaunchedAtMs = System.currentTimeMillis()

                batteryBridge.startMonitoring(qmpPath) { snap ->
                    if (effectiveVm.chargerOnlyMode && !snap.isCharging && _processState.value == QemuProcessState.RUNNING) {
                        appendLog("SYSTEM", "[POWER] Charger-Only Policy triggered (${snap.plugSourceLabel}) — pausing guest VM")
                        pauseActiveVmViaQmp()
                    }
                }

                if (lanVncBindAll && qmpPath != null) {
                    val otp = _lanStreamState.value.oneTimePassword.ifBlank { LanRemoteServerAndQr.generateOneTimePassword() }
                    _lanStreamState.value = LanRemoteServerAndQr.buildSession(
                        context = context,
                        port = effectiveVm.displayPort,
                        enabled = true,
                        existingPassword = otp
                    )
                    launch(Dispatchers.IO) {
                        kotlinx.coroutines.delay(900L)
                        if (currentProcess === process) {
                            val pwRes = qmpClient.setVncPassword(qmpPath, otp)
                            appendLog("QMP", "[LAN-QR] ${pwRes.message} (IP=${_lanStreamState.value.hostIp}:${effectiveVm.displayPort})")
                        }
                    }
                }

                if (wantsLiveWavAudio) {
                    audioBridge.startStreaming(audioWavFile) { msg ->
                        appendLog("SYSTEM", msg)
                    }
                }

                acquireCpuWakeLock()

                val pid = extractChildPid(process)
                _activePid.value = pid
                _processState.value = QemuProcessState.RUNNING
                QemuForegroundService.startOrUpdate(context, "${vm.name} (${engine.engineId})", pid, isPaused = false)
                val startupChime = VmStartupChime.fromId(effectiveVm.startupChimeId)
                if (startupChime != VmStartupChime.NONE) {
                    VmStartupChimePlayer.playAsync(startupChime.id)
                }
                appendLog(
                    "SYSTEM",
                    "${engine.displayName} started (PID=${pid ?: "unknown"}, Display=${effectiveVm.displayBackend}:${effectiveVm.displayPort}, VGA=${effectiveVm.vgaCard}, 3D=${effectiveVm.enable3dAcceleration}, CPU=${effectiveVm.cpuModel})"
                )

                if (pid != null) {
                    launch(Dispatchers.IO) {
                        val (fastCores, maskHex) = ProcTelemetryReader.readPerformanceCpuMask()
                        // Re-apply big-core CPU affinity & high thread priority immediately and as QEMU spawns MTTCG vCPU & IOThread workers
                        val delaysMs = listOf(0L, 120L, 600L, 2000L)
                        for ((stageIdx, waitMs) in delaysMs.withIndex()) {
                            kotlinx.coroutines.delay(waitMs)
                            if (currentProcess !== process) break
                            val boostedThreads = boostProcessThreadsPriority(pid)
                            if (vm.pinPerformanceCores) {
                                val pinnedOk = pinProcessTreeToMask(pid, maskHex)
                                if (stageIdx == 0 && pinnedOk) {
                                    appendLog(
                                        "SYSTEM",
                                        "Native Speed Scheduler: Pinned PID $pid ($boostedThreads threads) to Big/Prime cores $fastCores (mask=$maskHex)"
                                    )
                                }
                            }
                        }
                    }
                }

                val stderrBuffer = java.util.Collections.synchronizedList(mutableListOf<String>())

                // Stream stdout / -serial stdio (ttyAMA0) non-blocking by chunks so partial prompts
                // like "debian login: " or "root@debian:~# " appear immediately without waiting for '\n'
                launch(Dispatchers.IO) {
                    try {
                        java.io.InputStreamReader(process.inputStream, Charsets.UTF_8).use { reader ->
                            val buf = CharArray(1024)
                            val lineBuf = StringBuilder()
                            val serialAccum = StringBuilder()
                            var lastAutoBootKeyMs = 0L
                            var readCount: Int
                            while (reader.read(buf).also { readCount = it } != -1) {
                                if (readCount <= 0) continue
                                val chunk = stripAnsiControlSequences(String(buf, 0, readCount))
                                if (chunk.isNotEmpty()) {
                                    for (ch in chunk) {
                                        when (ch) {
                                            '\r' -> Unit
                                            '\n' -> {
                                                serialAccum.append('\n')
                                                if (lineBuf.isNotEmpty()) {
                                                    val completedLine = lineBuf.toString()
                                                    appendLog("STDOUT", completedLine)
                                                    lineBuf.clear()
                                                    val lineNowMs = System.currentTimeMillis()
                                                    if (isUefiRemovableBootStartLine(completedLine) && (lineNowMs - lastAutoBootKeyMs) > 5_000L) {
                                                        lastAutoBootKeyMs = lineNowMs
                                                        appendLog(
                                                            "SYSTEM",
                                                            "[AUTO-BOOT] EDK2 starting USB/CD-ROM installer — auto-pulsing Space + Enter (USB HID QMP & Serial) to catch Windows \"Press any key\" 3s window..."
                                                        )
                                                        launch(Dispatchers.IO) {
                                                            val qmpSock = _activeQmpSocketPath.value
                                                            for (delayMs in longArrayOf(350L, 650L, 750L)) {
                                                                kotlinx.coroutines.delay(delayMs)
                                                                if (currentProcess !== process) break
                                                                sendSerialText(" \r")
                                                                if (!qmpSock.isNullOrBlank()) {
                                                                    val spcRes = qmpClient.sendKeys(qmpSock, listOf("spc"), 120)
                                                                    appendLog("QMP", spcRes.message)
                                                                    val retRes = qmpClient.sendKeys(qmpSock, listOf("ret"), 120)
                                                                    appendLog("QMP", retRes.message)
                                                                }
                                                            }
                                                            if (currentProcess === process) {
                                                                appendLog(
                                                                    "SYSTEM",
                                                                    "[AUTO-BOOT] Boot key accepted — Windows 11 ARM64 boot.wim (~650 MB) decompresses over TCG in 1–3 min with a dark/spinner screen. Avoid tapping Reset; wait for Setup to appear."
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            '\b' -> {
                                                if (serialAccum.isNotEmpty() && serialAccum.last() != '\n') {
                                                    serialAccum.deleteCharAt(serialAccum.length - 1)
                                                }
                                                if (lineBuf.isNotEmpty()) {
                                                    lineBuf.deleteCharAt(lineBuf.length - 1)
                                                }
                                            }
                                            else -> {
                                                serialAccum.append(ch)
                                                lineBuf.append(ch)
                                            }
                                        }
                                    }
                                    if (serialAccum.length > 16_000) {
                                        serialAccum.delete(0, serialAccum.length - 12_000)
                                    }
                                    _serialConsoleText.value = serialAccum.toString()

                                    // Flush partial interactive prompts into Logcat immediately too
                                    val partial = lineBuf.toString()
                                    val nowMs = System.currentTimeMillis()
                                    if ((isUefiCdBootPrompt(partial) || isUefiCdBootPrompt(chunk)) && (nowMs - lastAutoBootKeyMs) > 4_000L) {
                                        lastAutoBootKeyMs = nowMs
                                        appendLog(
                                            "SYSTEM",
                                            "[AUTO-BOOT] Detected Windows/UEFI \"Press any key to boot from CD or DVD\" prompt — auto-sending Space + Enter via UEFI Serial & QMP (eject ISO after OS install)."
                                        )
                                        sendSerialText(" \r")
                                        sendKeyViaQmp(listOf("spc"), holdTimeMs = 150)
                                        sendKeyViaQmp(listOf("ret"), holdTimeMs = 150)
                                        launch(Dispatchers.IO) {
                                            kotlinx.coroutines.delay(450L)
                                            if (currentProcess === process) {
                                                sendSerialText(" \r")
                                                sendKeyViaQmp(listOf("spc"), holdTimeMs = 150)
                                                sendKeyViaQmp(listOf("ret"), holdTimeMs = 150)
                                            }
                                        }
                                    }
                                    if (partial.endsWith("login: ", ignoreCase = true) ||
                                        partial.endsWith("Password: ", ignoreCase = true) ||
                                        partial.endsWith("# ") ||
                                        partial.endsWith("$ ")
                                    ) {
                                        appendLog("STDOUT", partial)
                                        lineBuf.clear()
                                    }
                                }
                            }
                            if (lineBuf.isNotEmpty()) {
                                appendLog("STDOUT", lineBuf.toString())
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                // Stream stderr and surface any EGL / VirGL / Vulkan 3D init diagnostics directly in Full Log
                val stderrJob = launch(Dispatchers.IO) {
                    var suppressedRefcountLines = 0
                    var loggedRefcountNotice = false
                    try {
                        BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                line?.let { text ->
                                    val low = text.lowercase()
                                    val isBenignRefcountRepair =
                                        text.startsWith("ERROR cluster ") && text.contains("refcount=") ||
                                            text.startsWith("Repairing cluster ") ||
                                            text.startsWith("Rebuilding refcount structure")
                                    if (isBenignRefcountRepair) {
                                        suppressedRefcountLines++
                                        if (!loggedRefcountNotice) {
                                            loggedRefcountNotice = true
                                            appendLog(
                                                "SYSTEM",
                                                "[DISK] QEMU auto-rebuilding dirty QCOW2 refcount table (use Disks -> Repair QCOW2 or Graceful Stop to keep disks clean)..."
                                            )
                                        }
                                        return@let
                                    }
                                    if (suppressedRefcountLines > 0) {
                                        appendLog(
                                            "SYSTEM",
                                            "[DISK] QEMU finished automatic QCOW2 refcount rebuild ($suppressedRefcountLines cluster entries repaired)."
                                        )
                                        suppressedRefcountLines = 0
                                    }
                                    stderrBuffer.add(text)
                                    val isGlOrEglLine = low.contains("egl") ||
                                        low.contains("virgl") ||
                                        low.contains("venus") ||
                                        low.contains("virtio-gpu-gl") ||
                                        low.contains("virtio-vga-gl") ||
                                        low.contains("opengl") ||
                                        low.contains("render_server") ||
                                        low.contains("gl=") ||
                                        low.contains("vulkan") ||
                                        low.contains("dri")
                                    val isGlError = isGlOrEglLine && (
                                        low.contains("fail") ||
                                            low.contains("error") ||
                                            low.contains("not available") ||
                                            low.contains("not supported") ||
                                            low.contains("cannot") ||
                                            low.contains("unknown") ||
                                            low.contains("invalid") ||
                                            low.contains("unable")
                                        )
                                    val isBenignTcgWarning = low.contains("warning: tcg doesn't support requested feature")
                                    when {
                                        isGlError -> {
                                            appendLog("EGL_ERR", text)
                                            _lastError.value = "EGL/VirGL 3D Error: $text"
                                        }
                                        isGlOrEglLine -> {
                                            appendLog("VIRGL", text)
                                        }
                                        isBenignTcgWarning -> {
                                            appendLog("SYSTEM", "[TCG] $text")
                                        }
                                        else -> {
                                            appendLog("STDERR", text)
                                        }
                                    }
                                }
                            }
                            if (suppressedRefcountLines > 0) {
                                appendLog(
                                    "SYSTEM",
                                    "[DISK] QEMU finished automatic QCOW2 refcount rebuild ($suppressedRefcountLines cluster entries repaired)."
                                )
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                monitorJob = launch(Dispatchers.IO) {
                    val exitCode = try {
                        process.waitFor()
                    } catch (_: InterruptedException) {
                        -1
                    }
                    // Give stderr reader a brief moment to finish draining buffers
                    kotlinx.coroutines.withTimeoutOrNull(450L) {
                        stderrJob.join()
                    }
                    appendLog("SYSTEM", "${engine.engineId} process exited with code $exitCode")
                    if (exitCode != 0 &&
                        (_processState.value == QemuProcessState.RUNNING || _processState.value == QemuProcessState.PAUSED)
                    ) {
                        val stderrTail = stderrBuffer
                            .filter { it.isNotBlank() }
                            .takeLast(3)
                            .joinToString(" | ")
                        val elapsedMs = System.currentTimeMillis() - processLaunchedAtMs
                        val launchedWithSdlOrEgl = plan.commandArgs.any {
                            it.startsWith("sdl") || it.startsWith("egl-headless")
                        }
                        val lowTail = stderrTail.lowercase()
                        val fullStderrLow = stderrBuffer.joinToString("\n").lowercase()
                        val isMissingWarmSnapshotFailure = !bypassWarmBoot &&
                            !effectiveLoadVmTag.isNullOrBlank() &&
                            engine.engineId == VirtualizationEngineType.QEMU && (
                            fullStderrLow.contains("does not exist in one or more devices") ||
                                fullStderrLow.contains("could not load vm state") ||
                                fullStderrLow.contains("error while loading state") ||
                                (fullStderrLow.contains("snapshot") && (
                                    fullStderrLow.contains("does not exist") ||
                                        fullStderrLow.contains("not found") ||
                                        fullStderrLow.contains("not supported") ||
                                        fullStderrLow.contains("loadvm")
                                    ))
                            )
                        if (isMissingWarmSnapshotFailure) {
                            appendLog(
                                "SYSTEM",
                                "[WARM-BOOT] Saved state '$effectiveLoadVmTag' is missing or incompatible with an attached device/NVRAM — automatically falling back to normal Cold Boot..."
                            )
                            _lastError.value = null
                            cleanupAfterExit()
                            launchVmInternal(
                                vm = vm,
                                disableGlAndSdlFallback = disableGlAndSdlFallback,
                                bypassWarmBoot = true,
                                sandboxSnapshotMode = sandboxSnapshotMode,
                                luksPassphrase = luksPassphrase,
                                lanVncBindAll = lanVncBindAll
                            )
                            return@launch
                        }
                        val isDisplayOrExperimentalFlagFailure = (launchedWithSdlOrEgl || effectiveVm.useCustomTurnipDriver || effectiveVm.nativeContextGpuEnabled || effectiveVm.storageController == "ufs") &&
                            elapsedMs < 8_000L && (
                            lowTail.contains("sdl") ||
                                lowTail.contains("egl") ||
                                lowTail.contains("display") ||
                                lowTail.contains("opengl") ||
                                lowTail.contains("virgl") ||
                                lowTail.contains("venus") ||
                                lowTail.contains("vulkan") ||
                                lowTail.contains("turnip") ||
                                lowTail.contains("native-context") ||
                                lowTail.contains("blob") ||
                                lowTail.contains("ufs") ||
                                lowTail.contains("x11") ||
                                lowTail.contains("dri") ||
                                lowTail.contains("video device") ||
                                lowTail.isBlank()
                            )
                        if (!disableGlAndSdlFallback && isDisplayOrExperimentalFlagFailure && engine.engineId == VirtualizationEngineType.QEMU) {
                            val reason = stderrTail.ifBlank { "Experimental GPU/Vulkan/UFS initialization failed (exit=$exitCode)" }
                            appendLog(
                                "EGL_ERR",
                                "Auto-fallback triggered: $reason -> switching automatically to Safe VirGL/Standard VGA & System Vulkan..."
                            )
                            _lastError.value = "Auto-fallback ($reason) — running in Safe Display/Storage mode"
                            cleanupAfterExit()
                            launchVmInternal(
                                vm = vm,
                                disableGlAndSdlFallback = true,
                                bypassWarmBoot = bypassWarmBoot,
                                sandboxSnapshotMode = sandboxSnapshotMode,
                                luksPassphrase = luksPassphrase,
                                lanVncBindAll = lanVncBindAll
                            )
                            return@launch
                        }
                        val diagnosis = QemuCrashAnalyzer.analyze(stderrBuffer.toList(), exitCode)
                        _crashDiagnosis.value = diagnosis
                        if (diagnosis != null) {
                            appendLog("SYSTEM", "[CRASH-ANALYZER] ${diagnosis.category.title}: ${diagnosis.summary}")
                        }
                        val missingHint = if (preFlight.missingTermuxSharedLibs.isNotEmpty() && stderrTail.contains("library", ignoreCase = true)) {
                            " (Missing Termux libs: ${preFlight.missingTermuxSharedLibs.take(4).joinToString(", ")})"
                        } else {
                            ""
                        }
                        _lastError.value = if (stderrTail.isNotBlank()) {
                            "${engine.engineId} exited ($exitCode): $stderrTail$missingHint"
                        } else if (preFlight.missingTermuxSharedLibs.isNotEmpty()) {
                            "${engine.engineId} exited ($exitCode). Missing Termux shared .so libs in nativeLibraryDir: ${preFlight.missingTermuxSharedLibs.take(5).joinToString(", ")}"
                        } else {
                            "${engine.engineId} terminated with exit code $exitCode (check stderr console)"
                        }
                        _processState.value = QemuProcessState.ERROR
                    }
                    cleanupAfterExit()
                }
            } catch (e: Exception) {
                releaseOpenStorageTargets()
                val err = "ProcessBuilder failed to start ${engine.engineId}: ${e.message ?: e.javaClass.simpleName}"
                appendLog("STDERR", err)
                _lastError.value = err
                _processState.value = QemuProcessState.ERROR
                _activePid.value = null
                QemuForegroundService.stopService(context)
            }
        }
    }

    fun pauseActiveVmViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.pauseVm(sockPath)
            appendLog("QMP", res.message)
            if (res.success) {
                _processState.value = QemuProcessState.PAUSED
                QemuForegroundService.startOrUpdate(
                    context,
                    _activeVmName.value ?: "VM",
                    _activePid.value,
                    isPaused = true
                )
            }
            onResult?.invoke(res)
        }
    }

    fun resumeActiveVmViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.resumeVm(sockPath)
            appendLog("QMP", res.message)
            if (res.success) {
                _processState.value = QemuProcessState.RUNNING
                QemuForegroundService.startOrUpdate(
                    context,
                    _activeVmName.value ?: "VM",
                    _activePid.value,
                    isPaused = false
                )
            }
            onResult?.invoke(res)
        }
    }

    fun resetActiveVmViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.resetVm(sockPath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun acpiPowerdownViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.powerdownVm(sockPath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun saveSnapshotViaQmp(tag: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before running QMP savevm '$tag'")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.saveSnapshot(sockPath, tag)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    /**
     * Warm-Boot Save & Exit: freezes live RAM + CPU + disk state under `tag` via QMP `savevm`
     * and gracefully quits QEMU so next launch can resume in ~3 seconds with `-loadvm`.
     */
    fun saveWarmStateAndQuit(tag: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "QMP socket inactive — cannot save warm-boot state")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            _isShuttingDownCleanly.value = true
            val saveRes = qmpClient.saveSnapshot(sockPath, tag)
            appendLog("QMP", "[WARM-BOOT] ${saveRes.message}")
            if (saveRes.success) {
                qmpClient.executeCommand(sockPath, """{"execute":"quit"}""", "Quit QEMU for Warm-Boot")
            } else {
                _isShuttingDownCleanly.value = false
            }
            onResult?.invoke(saveRes)
        }
    }

    fun loadSnapshotViaQmp(tag: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before running QMP loadvm '$tag'")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.loadSnapshot(sockPath, tag)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun deleteSnapshotViaQmp(tag: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (!sockPath.isNullOrBlank()) {
                val res = qmpClient.deleteSnapshot(sockPath, tag)
                appendLog("QMP", res.message)
                onResult?.invoke(res)
            }
        }
    }

    fun hotSwapIsoViaQmp(newIsoUriOrPath: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "VM is not running with QMP; ISO hot-swap requires an active QEMU VM")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val resolved = safHelper.resolveForQemuProcess(newIsoUriOrPath, readOnly = true) { msg ->
                appendLog("SYSTEM", msg)
            }
            if (resolved == null) {
                val res = QmpResponse(false, "", "Unable to open ISO descriptor for $newIsoUriOrPath")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            openStorageTargets.add(resolved)
            val res = qmpClient.hotSwapCdromIso(sockPath, resolved.pathForQemu)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun ejectIsoViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "VM is not running with QMP; cannot eject CD-ROM")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.ejectCdromIso(sockPath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun captureVmScreenshotViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before capturing a QMP screenshot")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val shotsDir = File(context.filesDir, "screenshots").apply { mkdirs() }
            val outFile = File(shotsDir, "vm_shot_${System.currentTimeMillis()}.ppm")
            val res = qmpClient.captureScreenshot(sockPath, outFile.absolutePath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun runCustomHmpViaQmp(hmpCommand: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "VM is not running with an active QMP socket")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.runHumanMonitorCommand(sockPath, hmpCommand)
            val cleaned = res.rawJson.ifBlank { res.message }
            appendLog("QMP", "> $hmpCommand => $cleaned")
            onResult?.invoke(res)
        }
    }

    fun setBalloonMemoryViaQmp(targetMb: Int, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM with VirtIO Balloon enabled to resize RAM live")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.setBalloonMemoryMb(sockPath, targetMb)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun systemWakeupViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.systemWakeup(sockPath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun sendKeyViaQmp(
        qcodes: List<String>,
        holdTimeMs: Int = 150,
        onResult: ((QmpResponse) -> Unit)? = null
    ) {
        val sockPath = _activeQmpSocketPath.value
        if (sockPath.isNullOrBlank()) {
            onResult?.invoke(QmpResponse(false, "", "QMP socket not active"))
            return
        }
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.sendKeys(sockPath, qcodes, holdTimeMs)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun typeTextViaQmp(
        text: String,
        onResult: ((QmpResponse) -> Unit)? = null
    ) {
        val sockPath = _activeQmpSocketPath.value
        if (sockPath.isNullOrBlank()) {
            onResult?.invoke(QmpResponse(false, "", "QMP socket not active"))
            return
        }
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.typeTextViaQmp(sockPath, text)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    /**
     * Writes raw bytes directly into QEMU `-serial stdio` (EDK2 PL011 UART ConIn), allowing
     * immediate keypress acknowledgement in UEFI/cdboot prompts even if USB HID is busy.
     */
    fun sendSerialText(text: String) {
        val proc = currentProcess ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val out = proc.outputStream
                out.write(text.toByteArray(Charsets.US_ASCII))
                out.flush()
            } catch (_: Exception) {
            }
        }
    }

    fun refreshLiveInspectorViaQmp(onResult: ((QmpLiveInspectorSnapshot?) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                _liveInspector.value = null
                onResult?.invoke(null)
                return@launch
            }
            val snapshot = qmpClient.queryLiveInspectorSnapshot(sockPath)
            if (snapshot != null) {
                _liveInspector.value = snapshot
            }
            onResult?.invoke(snapshot)
        }
    }

    fun setGuestNicLinkViaQmp(
        up: Boolean,
        netDeviceName: String = "net0",
        onResult: ((QmpResponse) -> Unit)? = null
    ) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before toggling NIC link")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.setLinkStatus(sockPath, netDeviceName, up)
            if (res.success) {
                _nicLinkUp.value = up
            }
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun hotPlugUsbDriveViaQmp(uriOrPath: String, onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before hot-plugging a USB drive")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val resolved = safHelper.resolveForQemuProcess(uriOrPath, readOnly = false) { msg ->
                appendLog("SYSTEM", msg)
            }
            if (resolved == null) {
                val res = QmpResponse(false, "", "Unable to open USB drive image via SAF")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            openStorageTargets.add(resolved)
            val res = qmpClient.hotPlugUsbDrive(sockPath, resolved.pathForQemu)
            if (res.success) {
                _hotPluggedUsbId.value = "hotusb0"
            }
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun hotUnplugUsbDriveViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val res = qmpClient.hotUnplugUsbDrive(sockPath)
            if (res.success) {
                _hotPluggedUsbId.value = null
            }
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun injectNmiViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM before injecting NMI")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val res = qmpClient.injectNmi(sockPath)
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun dumpGuestMemoryViaQmp(onResult: ((QmpResponse) -> Unit)? = null) {
        val sockPath = _activeQmpSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (sockPath.isNullOrBlank()) {
                val res = QmpResponse(false, "", "Start a QEMU VM with vmcoreinfo before exporting crash dump")
                appendLog("QMP", res.message)
                onResult?.invoke(res)
                return@launch
            }
            val dumpsDir = File(context.filesDir, "crash_dumps").apply { mkdirs() }
            val outFile = File(dumpsDir, "vm_${_activeVmId.value ?: 0}_${System.currentTimeMillis()}.dmp")
            val res = qmpClient.dumpGuestMemory(sockPath, outFile.absolutePath, format = "win-dmp")
            appendLog("QMP", res.message)
            onResult?.invoke(res)
        }
    }

    fun pingGuestAgent(onResult: ((QemuGuestAgentClient.GuestAgentResult) -> Unit)? = null) {
        val qgaPath = _activeQgaSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (qgaPath.isNullOrBlank()) {
                val info = QemuGuestAgentClient.GuestAgentResult(
                    success = false,
                    summary = "Guest Agent socket inactive"
                )
                onResult?.invoke(info)
                return@launch
            }
            val info = QemuGuestAgentClient.pingAndQueryGuestInfo(qgaPath)
            appendLog("SYSTEM", "[QGA] ${info.summary}")
            onResult?.invoke(info)
        }
    }

    fun syncGuestAgentClock(onResult: ((QemuGuestAgentClient.GuestAgentResult) -> Unit)? = null) {
        val qgaPath = _activeQgaSocketPath.value
        scope.launch(Dispatchers.IO) {
            if (qgaPath.isNullOrBlank()) {
                onResult?.invoke(
                    QemuGuestAgentClient.GuestAgentResult(
                        success = false,
                        summary = "Guest Agent socket inactive"
                    )
                )
                return@launch
            }
            val res = QemuGuestAgentClient.syncGuestTime(qgaPath)
            appendLog("SYSTEM", "[QGA] ${res.summary}")
            onResult?.invoke(res)
        }
    }

    fun markBootReadyIfPending() {
        val start = processLaunchedAtMs
        if (start > 0L && _bootElapsedMs.value == null) {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(100L)
            _bootElapsedMs.value = elapsed
            appendLog("SYSTEM", "[BENCH] Guest desktop booted in ${String.format(Locale.US, "%.2f", elapsed / 1000.0)}s")
        }
    }

    fun onAppBackgroundStateChanged(isBackground: Boolean, vm: VirtualMachineEntity?) {
        val targetVm = vm ?: _lastLaunchedVm.value ?: return
        if (!targetVm.virtioBalloonEnabled || _processState.value != QemuProcessState.RUNNING) return
        val sockPath = _activeQmpSocketPath.value ?: return
        scope.launch(Dispatchers.IO) {
            val targetMb = if (isBackground) {
                (targetVm.ramLimitMb / 2).coerceAtLeast(512)
            } else {
                targetVm.ramLimitMb.coerceAtLeast(512)
            }
            val res = qmpClient.setBalloonMemoryMb(sockPath, targetMb)
            appendLog("QMP", "[BALLOON] ${if (isBackground) "App backgrounded" else "App foregrounded"} -> ${res.message}")
        }
    }

    fun toggleLanRemoteStream(enable: Boolean, vm: VirtualMachineEntity) {
        if (!enable) {
            _lanStreamState.value = LanRemoteSessionState(enabled = false)
            appendLog("SYSTEM", "[LAN-QR] Disabled LAN remote stream")
            return
        }
        val session = LanRemoteServerAndQr.buildSession(
            context = context,
            port = vm.displayPort,
            enabled = true
        )
        _lanStreamState.value = session
        appendLog("SYSTEM", "[LAN-QR] Streaming to ${session.hostIp}:${session.port} (OTP=${session.oneTimePassword}) — relaunching VNC listener")
        launchVm(vm = vm, bypassWarmBoot = false, sandboxSnapshotMode = _isSandboxSession.value, lanVncBindAll = true)
    }

    fun toggleWebcamBridge(
        enable: Boolean,
        lifecycleOwner: androidx.lifecycle.LifecycleOwner? = null,
        useFrontCamera: Boolean = webcamBridge.state.value.useFrontCamera,
        onResult: ((String) -> Unit)? = null
    ) {
        if (!enable) {
            webcamBridge.stop()
            appendLog("SYSTEM", "[WEBCAM] Phone camera bridge stopped")
            onResult?.invoke("Webcam bridge stopped")
            return
        }
        val url = webcamBridge.start(lifecycleOwner = lifecycleOwner, useFrontCamera = useFrontCamera, port = 8095)
        if (url != null) {
            appendLog("SYSTEM", "[WEBCAM] Serving MJPEG webcam inside guest at $url")
            onResult?.invoke("Webcam live at $url")
        } else {
            val err = webcamBridge.state.value.error ?: "Failed to start webcam bridge"
            appendLog("STDERR", "[WEBCAM] $err")
            onResult?.invoke(err)
        }
    }

    fun switchWebcamCamera(lifecycleOwner: androidx.lifecycle.LifecycleOwner) {
        webcamBridge.switchCamera(lifecycleOwner)
    }

    fun dismissCrashDiagnosis() {
        _crashDiagnosis.value = null
    }

    fun isWithinEarlyBootWindow(windowMs: Long = 35_000L): Boolean {
        val launched = processLaunchedAtMs
        return launched > 0L && (System.currentTimeMillis() - launched) <= windowMs
    }

    fun toggleAudioMute(): Boolean {
        val muted = audioBridge.toggleMute()
        appendLog("SYSTEM", if (muted) "[AUDIO] Guest audio output muted" else "[AUDIO] Guest audio output unmuted (44.1kHz Stereo)")
        return muted
    }

    fun setAudioMuted(muted: Boolean) {
        audioBridge.setMuted(muted)
        appendLog("SYSTEM", if (muted) "[AUDIO] Guest audio output muted" else "[AUDIO] Guest audio output unmuted (44.1kHz Stereo)")
    }

    fun setAudioVolume(volume: Float) {
        audioBridge.setVolume(volume)
    }

    fun setAudioLatencyMode(mode: AudioLatencyMode) {
        audioBridge.setLatencyMode(mode)
        appendLog("SYSTEM", "[AUDIO] Latency buffer switched to ${mode.label}")
    }

    fun setPttMicActive(active: Boolean) {
        audioBridge.setPttMicActive(active)
        appendLog("SYSTEM", if (active) "[AUDIO] Push-to-Talk microphone active" else "[AUDIO] Push-to-Talk microphone released")
    }

    /**
     * Dynamically dials down live QEMU worker thread priority and migrates threads onto Little/Efficiency cores
     * during automated thermal throttling, or restores Prime/Big-core affinity once the device cools down.
     */
    fun applyThermalScheduling(throttled: Boolean, pinBigCoresOnRestore: Boolean) {
        val pid = _activePid.value ?: return
        if (currentProcess == null) return
        scope.launch(Dispatchers.IO) {
            if (throttled) {
                val count = setProcessThreadsPriority(pid, 4)
                val (effCores, effMask) = ProcTelemetryReader.readEfficiencyCpuMask()
                val pinnedEff = pinProcessTreeToMask(pid, effMask)
                appendLog(
                    "THERMAL",
                    "Auto-Throttle: lowered priority on $count QEMU threads (PID $pid)" +
                        if (pinnedEff) " & moved workers to efficiency cores $effCores ($effMask)" else ""
                )
            } else {
                val count = setProcessThreadsPriority(pid, -16)
                if (pinBigCoresOnRestore) {
                    val (fastCores, fastMask) = ProcTelemetryReader.readPerformanceCpuMask()
                    pinProcessTreeToMask(pid, fastMask)
                    appendLog("THERMAL", "Thermal Cooled: restored $count threads & Big-Core affinity $fastCores ($fastMask)")
                } else {
                    val allCores = Runtime.getRuntime().availableProcessors().coerceIn(1, 32)
                    val allMask = "0x${((1L shl allCores) - 1L).toString(16)}"
                    pinProcessTreeToMask(pid, allMask)
                    appendLog("THERMAL", "Thermal Cooled: restored normal scheduler priority on $count threads")
                }
            }
        }
    }

    private fun startVirgl3dSidecar(nativeLibraryDir: String, vmId: Int, launchEnv: Map<String, String> = emptyMap()) {
        stopVirgl3dSidecar()
        val virglBin = File(nativeLibraryDir, "libvirgl_test_server.so")
        if (!virglBin.exists()) return
        if (!virglBin.canExecute()) virglBin.setExecutable(true)
        try {
            val virglDir = File(context.filesDir, "virgl").apply { mkdirs() }
            val sockFile = File(virglDir, "virgl_vm_$vmId.sock")
            if (sockFile.exists()) sockFile.delete()
            val pb = ProcessBuilder(
                virglBin.absolutePath,
                "--use-egl-surfaceless",
                "--use-gles",
                "--socket-path",
                sockFile.absolutePath
            )
            pb.directory(virglDir)
            val env = pb.environment()
            env.putAll(launchEnv)
            env["LD_LIBRARY_PATH"] = launchEnv["LD_LIBRARY_PATH"] ?: nativeLibraryDir
            env["VIRGL_RENDER_SERVER_PATH"] = File(nativeLibraryDir, "libvirgl_render_server.so").absolutePath
            env["TMPDIR"] = context.cacheDir.absolutePath
            env["VTEST_USE_EGL_SURFACE"] = "1"
            pb.redirectErrorStream(true)
            val proc = pb.start()
            virglServerProcess = proc
            appendLog("VIRGL", "VirGL-EGL 3D render sidecar started on ${sockFile.name} (LD_LIBRARY_PATH=$nativeLibraryDir)")
            scope.launch(Dispatchers.IO) {
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            line?.takeIf { it.isNotBlank() }?.let { msg ->
                                val isErr = msg.contains("fail", ignoreCase = true) ||
                                    msg.contains("error", ignoreCase = true) ||
                                    msg.contains("unable", ignoreCase = true)
                                appendLog(if (isErr) "EGL_ERR" else "VIRGL", "[virgl-server] $msg")
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            val errMsg = "[virgl-server] EGL/VirGL sidecar failed to start: ${e.message ?: e.javaClass.simpleName}"
            appendLog("EGL_ERR", errMsg)
        }
    }

    private fun stopVirgl3dSidecar() {
        try {
            virglServerProcess?.destroy()
        } catch (_: Exception) {
        }
        virglServerProcess = null
    }

    fun stopActiveVm(force: Boolean = false, onProgress: ((String) -> Unit)? = null) {
        scope.launch(Dispatchers.IO) {
            val proc = currentProcess
            if (proc == null) {
                cleanupAfterExit()
                onProgress?.invoke("Virtual machine is stopped")
                return@launch
            }
            val sockPath = _activeQmpSocketPath.value
            val isAlreadyShuttingDown = _isShuttingDownCleanly.value

            if (force || isAlreadyShuttingDown || sockPath.isNullOrBlank()) {
                forceKillProcessInternal()
                onProgress?.invoke("Terminated QEMU process forcibly")
            } else {
                // First tap: send {"execute":"system_powerdown"} and wait up to 15s
                _isShuttingDownCleanly.value = true
                val cleanMsg = "Shutting down cleanly..."
                appendLog("SYSTEM", cleanMsg)
                onProgress?.invoke(cleanMsg)

                try {
                    val qmpRes = qmpClient.powerdownVm(sockPath)
                    appendLog("QMP", qmpRes.message)
                } catch (e: Exception) {
                    appendLog("QMP", "ACPI shutdown trigger error: ${e.message}")
                }

                shutdownTimeoutJob?.cancel()
                shutdownTimeoutJob = scope.launch(Dispatchers.IO) {
                    var elapsed = 0
                    while (elapsed < 15 && currentProcess != null && _isShuttingDownCleanly.value) {
                        kotlinx.coroutines.delay(1000L)
                        elapsed++
                    }
                    if (currentProcess != null && _isShuttingDownCleanly.value) {
                        appendLog("SYSTEM", "Clean shutdown timed out after 15s — force killing QEMU process...")
                        try {
                            currentProcess?.destroyForcibly()
                        } catch (_: Exception) {
                        }
                        cleanupAfterExit()
                    }
                    _isShuttingDownCleanly.value = false
                }
            }
        }
    }

    fun clearLogs() {
        _consoleLogs.value = emptyList()
        _serialConsoleText.value = ""
        logPreFlightSummary(_preFlightStatus.value)
    }

    fun buildExportableCrashReport(): String {
        val pre = _preFlightStatus.value
        val sb = StringBuilder()
        sb.appendLine("=== SnapVM Studio Multi-Engine Diagnostic & Crash Report ===")
        sb.appendLine("Timestamp: ${Date()}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS?.joinToString(", ")}")
        sb.appendLine("nativeLibraryDir: ${pre.nativeLibraryDir}")
        sb.appendLine("LD_LIBRARY_PATH: ${pre.nativeLibraryDir}")
        sb.appendLine("TMPDIR: ${context.cacheDir.absolutePath}")
        sb.appendLine("HOME: ${context.filesDir.absolutePath}")
        sb.appendLine("/dev/kvm accessible: ${pre.kvmAccessible}")
        sb.appendLine("AVF / crosvm status: ${pre.avfStatusSummary}")
        sb.appendLine("Installed .so files (${pre.installedNativeSoFiles.size}): ${pre.installedNativeSoFiles.joinToString(", ")}")
        sb.appendLine("Missing Termux .so libs (${pre.missingTermuxSharedLibs.size}): ${pre.missingTermuxSharedLibs.joinToString(", ")}")
        sb.appendLine("Active Engine: ${_activeEngineId.value} | State: ${_processState.value} (PID: ${_activePid.value ?: "none"})")
        sb.appendLine("Active Command Line: ${_activeCommandLine.value}")
        sb.appendLine("Last Error: ${_lastError.value ?: "none"}")
        sb.appendLine("--- Console Output (stdout / stderr / QMP) ---")
        for (line in _consoleLogs.value) {
            sb.appendLine("[${line.timestamp}] [${line.stream}] ${line.text}")
        }
        return sb.toString()
    }

    private fun cleanupAfterExit() {
        shutdownTimeoutJob?.cancel()
        shutdownTimeoutJob = null
        _isShuttingDownCleanly.value = false
        releaseCpuWakeLock()
        hostDnsSync.stopLiveMonitoring()
        batteryBridge.stopMonitoring()
        webcamBridge.stop()
        audioBridge.stopStreaming()
        adBlockDnsServer.stop()
        stopVirgl3dSidecar()
        currentProcess = null
        _activePid.value = null
        _activeVmId.value = null
        _activeVmName.value = null
        _lanStreamState.value = LanRemoteSessionState(enabled = false)
        _hotPluggedUsbId.value = null
        _activeQmpSocketPath.value?.let { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        _activeQmpSocketPath.value = null
        _activeQgaSocketPath.value = null
        _activeVncSocketPath.value?.let { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        _activeVncSocketPath.value = null
        _isSandboxSession.value = false
        _liveInspector.value = null
        if (_processState.value != QemuProcessState.ERROR) {
            _processState.value = QemuProcessState.STOPPED
        }
        releaseOpenStorageTargets()
        QemuForegroundService.stopService(context)
    }

    private fun acquireCpuWakeLock() {
        try {
            if (cpuWakeLock?.isHeld == true) return
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnapVMStudio:QemuCpuLock")
            lock.setReferenceCounted(false)
            lock.acquire(4L * 60L * 60L * 1000L)
            cpuWakeLock = lock
        } catch (_: Exception) {
        }
    }

    private fun releaseCpuWakeLock() {
        try {
            cpuWakeLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
        } catch (_: Exception) {
        }
        cpuWakeLock = null
    }

    private fun boostProcessThreadsPriority(pid: Int): Int {
        return setProcessThreadsPriority(pid, -16)
    }

    private fun setProcessThreadsPriority(pid: Int, nicePriority: Int): Int {
        var count = 0
        try {
            val taskDir = File("/proc/$pid/task")
            val tids = taskDir.listFiles()?.mapNotNull { it.name.toIntOrNull() } ?: listOf(pid)
            for (tid in tids) {
                count++
                try {
                    AndroidProcess.setThreadPriority(tid, nicePriority)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        return count
    }

    private fun pinProcessTreeToMask(pid: Int, maskHex: String): Boolean {
        try {
            val proc = ProcessBuilder("taskset", "-ap", maskHex, pid.toString())
                .redirectErrorStream(true)
                .start()
            val finished = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                proc.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
            } else {
                proc.waitFor() == 0
            }
            if (finished && proc.exitValue() == 0) return true
        } catch (_: Exception) {
        }
        var anyPinned = false
        try {
            val taskDir = File("/proc/$pid/task")
            val tids = taskDir.listFiles()?.mapNotNull { it.name.toIntOrNull() } ?: listOf(pid)
            for (tid in tids) {
                try {
                    val p = ProcessBuilder("taskset", "-p", maskHex, tid.toString())
                        .redirectErrorStream(true)
                        .start()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        if (p.waitFor(1, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) {
                            anyPinned = true
                        }
                    } else if (p.waitFor() == 0) {
                        anyPinned = true
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        return anyPinned
    }

    private fun releaseOpenStorageTargets() {
        synchronized(openStorageTargets) {
            for (target in openStorageTargets) {
                try {
                    target.dupedFd?.let { Os.close(it) }
                } catch (_: Exception) {
                }
                try {
                    target.inheritablePfd?.close()
                } catch (_: Exception) {
                }
            }
            openStorageTargets.clear()
        }
    }

    private fun extractChildPid(process: Process): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val pidMethod = Process::class.java.getMethod("pid")
                val pidLong = pidMethod.invoke(process) as? Long
                if (pidLong != null && pidLong > 0L) return pidLong.toInt()
            } catch (_: Exception) {
            }
        }
        return try {
            val field = process.javaClass.getDeclaredField("pid")
            field.isAccessible = true
            (field.get(process) as? Number)?.toInt()
        } catch (_: Exception) {
            null
        }
    }

    fun clearErrorsForVm(vmId: Int) {
        _vmRuntimeErrors.value = _vmRuntimeErrors.value + (vmId to emptyList())
    }

    fun appendLog(stream: String, text: String) {
        val entry = ConsoleLogLine(
            timestamp = timeFormat.format(Date()),
            stream = stream,
            text = text
        )
        _consoleLogs.value = (_consoleLogs.value + entry).takeLast(400)

        val currentVmId = _activeVmId.value
        if (currentVmId != null && isRuntimeErrorOrWarning(stream, text)) {
            val prev = _vmRuntimeErrors.value[currentVmId].orEmpty()
            _vmRuntimeErrors.value = _vmRuntimeErrors.value + (currentVmId to (prev + entry).takeLast(150))
        }
    }

    private fun isRuntimeErrorOrWarning(stream: String, text: String): Boolean {
        if (stream == "STDERR" || stream == "EGL_ERR" || stream == "VNC_ERR") return true
        val low = text.lowercase()
        if (stream == "VIRGL") {
            return low.contains("fail") || low.contains("error") || low.contains("warn") ||
                low.contains("missing") || low.contains("unable") || low.contains("denied")
        }
        return low.contains("error:") ||
            low.contains("qmp error") ||
            low.contains("failed") ||
            low.contains("cannot ") ||
            low.contains("not available") ||
            low.contains("not supported") ||
            low.contains("fatal") ||
            low.contains("crash") ||
            low.contains("permission denied")
    }

    private fun forceKillProcessInternal() {
        shutdownTimeoutJob?.cancel()
        shutdownTimeoutJob = null
        _isShuttingDownCleanly.value = false
        val proc = currentProcess
        if (proc != null) {
            appendLog("SYSTEM", "Force terminating ${_activeEngineId.value} process (PID=${_activePid.value ?: "?"})...")
            try {
                proc.destroyForcibly()
            } catch (_: Exception) {
            }
        }
        cleanupAfterExit()
    }

    fun shutdown() {
        monitorJob?.cancel()
        forceKillProcessInternal()
    }

    companion object {
        private val ANSI_CSI_OSC_REGEX = Regex("\\u001B\\[[0-9;?=<>]*[A-Za-z]|\\u001B\\][^\\u0007]*\\u0007|\\u001B[()AB012]")

        fun stripAnsiControlSequences(raw: String): String =
            raw.replace(ANSI_CSI_OSC_REGEX, "")

        fun isUefiCdBootPrompt(text: String): Boolean {
            val low = text.lowercase()
            return low.contains("press any key to boot from cd") ||
                low.contains("press any key to boot from dvd") ||
                low.contains("press any key to boot from usb")
        }

        /**
         * Matches EDK2 ARM64/x64 `BdsDxe: starting BootXXXX` when booting a USB or CD-ROM installer.
         * Windows 11 ARM64 `cdboot.efi` draws "Press any key to boot from CD or DVD" ONLY on the
         * graphical `ramfb` GOP console (never on UART stdout) for 3 seconds before exiting with
         * `start failed: Time out`; matching this line lets SnapVM pulse Space+Enter reliably.
         */
        fun isUefiRemovableBootStartLine(line: String): Boolean {
            val low = line.lowercase()
            if (!low.contains("bdsdxe: starting boot")) return false
            return low.contains("usb") ||
                low.contains("cdrom") ||
                low.contains("cd-rom") ||
                low.contains("dvd") ||
                low.contains("optical")
        }
    }
}

/**
 * Application-scoped runtime host holding the live QEMU process manager and VNC client
 * so active VMs continue running uninterrupted in the background even if MainActivity is paused,
 * moved to back, or recreated.
 */
object SnapVmRuntimeHost {
    private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var safHelper: SafStorageHelper? = null

    @Volatile
    private var processManager: QemuProcessManager? = null

    @Volatile
    private var secondaryProcessManager: QemuProcessManager? = null

    @Volatile
    private var vncClient: VncClient? = null

    @Volatile
    private var secondaryVncClient: VncClient? = null

    @Synchronized
    fun getSafHelper(context: Context): SafStorageHelper {
        return safHelper ?: SafStorageHelper(context.applicationContext).also { safHelper = it }
    }

    @Synchronized
    fun getProcessManager(context: Context): QemuProcessManager {
        return processManager ?: QemuProcessManager(
            context = context.applicationContext,
            safHelper = getSafHelper(context),
            scope = runtimeScope
        ).also { processManager = it }
    }

    @Synchronized
    fun getSecondaryProcessManager(context: Context): QemuProcessManager {
        return secondaryProcessManager ?: QemuProcessManager(
            context = context.applicationContext,
            safHelper = getSafHelper(context),
            scope = runtimeScope
        ).also { secondaryProcessManager = it }
    }

    fun getProcessManagerForSlot(context: Context, slotIndex: Int): QemuProcessManager =
        if (slotIndex == 1) getSecondaryProcessManager(context) else getProcessManager(context)

    @Synchronized
    fun getVncClient(): VncClient {
        return vncClient ?: VncClient(runtimeScope).also { vncClient = it }
    }

    @Synchronized
    fun getSecondaryVncClient(): VncClient {
        return secondaryVncClient ?: VncClient(runtimeScope).also { secondaryVncClient = it }
    }

    fun getVncClientForSlot(slotIndex: Int): VncClient =
        if (slotIndex == 1) getSecondaryVncClient() else getVncClient()

    fun hasAvailableRamForDualVm(context: Context, requestedGuestRamMb: Int): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val availMb = (mi.availMem / (1024L * 1024L)).toInt()
            availMb >= requestedGuestRamMb + 512
        } catch (_: Exception) {
            true
        }
    }
}
