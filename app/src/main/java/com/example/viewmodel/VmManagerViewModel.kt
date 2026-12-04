package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.VirtualMachineEntity
import com.example.data.VirtualMachineRepository
import com.example.data.VmSnapshotEntity
import com.example.engine.AppStorageBreakdown
import com.example.engine.ConsoleLogLine
import com.example.engine.DiskImageInfo
import com.example.engine.DiskImageParser
import com.example.engine.HostBenchmarkResult
import com.example.engine.HostSystemSpecs
import com.example.engine.IsoOsDetectionResult
import com.example.engine.IsoOsDetector
import com.example.engine.LocalPortProbeResult
import com.example.engine.ManagedVmAssetState
import com.example.engine.OnDemandEngineModuleStatus
import com.example.engine.ProcTelemetryReader
import com.example.engine.ProcessTelemetrySnapshot
import com.example.engine.QemuBinaryProbeResult
import com.example.engine.QemuBundledFileEntry
import com.example.engine.QemuCommandBuilder
import com.example.engine.QemuDiskCreator
import com.example.engine.QemuFirmwareManager
import com.example.engine.QemuPreFlightStatus
import com.example.engine.QemuProcessManager
import com.example.engine.QemuProcessState
import com.example.engine.QmpClient
import com.example.engine.QmpLiveInspectorSnapshot
import com.example.engine.CvbiImportProgress
import com.example.engine.SafStorageHelper
import com.example.engine.SnapVmPackageManager
import com.example.engine.SnapVmRuntimeHost
import com.example.engine.SystemToolsRunner
import com.example.engine.VectrasCvbiImporter
import com.example.engine.VirtualizationEngineRegistry
import com.example.engine.VirtualizationEngineType
import com.example.engine.VmAssetCategory
import com.example.engine.VmAssetDownloadManager
import com.example.engine.VmAssetId
import com.example.engine.VmBootHealthAdvisor
import com.example.engine.VmDriverDownloadState
import com.example.engine.VmDriverManager
import com.example.engine.VmDriverPackageId
import com.example.engine.VmPackagedDriverIsoInfo
import com.example.engine.VncClient
import com.example.engine.VncConnectionState
import com.example.ui.theme.OsVisualTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab {
    MACHINES,
    DISKS_SNAPSHOTS,
    TELEMETRY,
    DISPLAY_CONSOLE,
    SETUP_ASSETS_LICENSES
}

enum class ResolutionScalingMode(val label: String) {
    FIT_ASPECT("Fit Aspect"),
    STRETCH_FILL("Stretch"),
    INTEGER_1X("1:1 Native")
}

enum class CursorInputMode(val label: String) {
    DIRECT_TOUCH("Direct Touch"),
    TRACKPAD_RELATIVE("Trackpad Mode")
}

enum class VmPerformanceTier(
    val id: String,
    val label: String,
    val cores: Int,
    val tbSizeMb: Int,
    val targetFps: Int,
    val rgb565Turbo: Boolean,
    val pauthImpdef: Boolean
) {
    ECO("ECO", "Eco", 2, 128, 30, false, false),
    BALANCED("BALANCED", "Balanced", 4, 256, 60, false, false),
    MAX_TURBO("MAX_TURBO", "Max Turbo", 6, 512, 144, true, true);

    companion object {
        fun fromVm(vm: VirtualMachineEntity): VmPerformanceTier {
            return when (vm.performancePreset.uppercase()) {
                "ECO" -> ECO
                "BALANCED" -> BALANCED
                "MAX_TURBO", "TURBO_MAX" -> MAX_TURBO
                else -> when {
                    vm.cpuCores <= 2 && vm.tcgTbSizeMb <= 128 -> ECO
                    vm.cpuCores >= 6 && vm.tcgTbSizeMb >= 512 -> MAX_TURBO
                    else -> BALANCED
                }
            }
        }

        fun applyToVm(vm: VirtualMachineEntity, tier: VmPerformanceTier): VirtualMachineEntity {
            val isArm64 = vm.architecture.equals(QemuCommandBuilder.ARCH_AARCH64, ignoreCase = true)
            val cleanedTokens = vm.cpuExtraFlags
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("pauth", ignoreCase = true) }
                .toMutableList()
            if (isArm64 && tier.pauthImpdef) {
                cleanedTokens.add("pauth-impdef=on")
            }
            return vm.copy(
                cpuCores = tier.cores,
                tcgTbSizeMb = tier.tbSizeMb,
                performancePreset = tier.id,
                nativeSpeedMode = (tier == MAX_TURBO),
                pinPerformanceCores = (tier != ECO),
                cpuExtraFlags = cleanedTokens.joinToString(",")
            )
        }
    }
}

data class PickedSafFile(
    val uriString: String,
    val displayName: String,
    val format: String,
    val sizeBytes: Long,
    val inspectedInfo: DiskImageInfo? = null,
    val detectedOs: IsoOsDetectionResult? = null
)

class VmManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("snapvm_studio_prefs", Context.MODE_PRIVATE)
    private val repository: VirtualMachineRepository
    private val safHelper = SnapVmRuntimeHost.getSafHelper(application)
    private val diskParser = DiskImageParser(application)
    private val diskCreator = QemuDiskCreator(application, diskParser, safHelper)
    private val procReader = ProcTelemetryReader(application)
    private val processManager = SnapVmRuntimeHost.getProcessManager(application)
    private val assetDownloadManager = VmAssetDownloadManager(application, viewModelScope)
    private val driverManager = VmDriverManager(application, viewModelScope)
    private val vncClient = SnapVmRuntimeHost.getVncClient()

    val virtualMachines: StateFlow<List<VirtualMachineEntity>>
    val snapshots: StateFlow<List<VmSnapshotEntity>>

    val preFlightStatus: StateFlow<QemuPreFlightStatus> = processManager.preFlightStatus
    val processState: StateFlow<QemuProcessState> = processManager.processState
    val activeVmId: StateFlow<Int?> = processManager.activeVmId
    val activeEngineId: StateFlow<String> = processManager.activeEngineId
    val activePid: StateFlow<Int?> = processManager.activePid
    val activeCommandLine: StateFlow<String> = processManager.activeCommandLine
    val lastError: StateFlow<String?> = processManager.lastError
    val consoleLogs: StateFlow<List<ConsoleLogLine>> = processManager.consoleLogs
    val vmRuntimeErrors: StateFlow<Map<Int, List<ConsoleLogLine>>> = processManager.vmRuntimeErrors

    fun clearVmRuntimeErrors(vmId: Int) {
        processManager.clearErrorsForVm(vmId)
    }
    val serialConsoleText: StateFlow<String> = processManager.serialConsoleText
    val liveInspector: StateFlow<QmpLiveInspectorSnapshot?> = processManager.liveInspector

    val managedAssets: StateFlow<Map<VmAssetId, ManagedVmAssetState>> = assetDownloadManager.assetsState
    val onDemandModules: StateFlow<List<OnDemandEngineModuleStatus>> = assetDownloadManager.onDemandModules
    val vmDriverStates: StateFlow<Map<String, VmDriverDownloadState>> = driverManager.driverStates
    val vmPackagedDriverIsos: StateFlow<Map<Int, VmPackagedDriverIsoInfo>> = driverManager.packagedIsos
    val vmIsPackagingDriverIso: StateFlow<Map<Int, Boolean>> = driverManager.isPackagingForVm

    val displayVncClient: VncClient get() = vncClient
    val vncConnectionState: StateFlow<VncConnectionState> = vncClient.connectionState
    val vncFramebuffer: StateFlow<ImageBitmap?> = vncClient.framebuffer
    val vncCurrentFps: StateFlow<Int> = vncClient.currentFps
    val vncTargetFps: StateFlow<Int> = vncClient.targetFps
    val vncTurboVideoMode: StateFlow<Boolean> = vncClient.turboVideoMode
    val vncActiveButtonMask: StateFlow<Int> = vncClient.activeButtonMask
    val audioStreaming: StateFlow<Boolean> = processManager.audioStreaming
    val audioMuted: StateFlow<Boolean> = processManager.audioMuted

    private val _useNativeSurfaceRenderer = MutableStateFlow(
        prefs.getBoolean("use_native_surface_renderer", true)
    )
    val useNativeSurfaceRenderer: StateFlow<Boolean> = _useNativeSurfaceRenderer.asStateFlow()

    private val _osTheme = MutableStateFlow(
        OsVisualTheme.fromId(prefs.getString("selected_os_theme", OsVisualTheme.SNAPVM_CYBER.id))
    )
    val osTheme: StateFlow<OsVisualTheme> = _osTheme.asStateFlow()

    private val _diskTargetDirectoryUri = MutableStateFlow<String?>(
        prefs.getString("disk_target_dir_uri", null)
    )
    val diskTargetDirectoryUri: StateFlow<String?> = _diskTargetDirectoryUri.asStateFlow()

    private val _diskTargetDirectoryName = MutableStateFlow(
        prefs.getString("disk_target_dir_name", null) ?: "Internal Storage (filesDir/disks)"
    )
    val diskTargetDirectoryName: StateFlow<String> = _diskTargetDirectoryName.asStateFlow()

    private val _selectedTab = MutableStateFlow(AppTab.MACHINES)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _hostSpecs = MutableStateFlow(procReader.readHostSpecs())
    val hostSpecs: StateFlow<HostSystemSpecs> = _hostSpecs.asStateFlow()

    private val _processTelemetry = MutableStateFlow(
        procReader.sampleProcessTelemetry(pid = null, allocatedCores = 1, previousHistory = null)
    )
    val processTelemetry: StateFlow<ProcessTelemetrySnapshot> = _processTelemetry.asStateFlow()

    private val _createdLocalDisks = MutableStateFlow<List<DiskImageInfo>>(emptyList())
    val createdLocalDisks: StateFlow<List<DiskImageInfo>> = _createdLocalDisks.asStateFlow()

    private val _inspectedSafDisks = MutableStateFlow<List<DiskImageInfo>>(emptyList())
    val inspectedSafDisks: StateFlow<List<DiskImageInfo>> = _inspectedSafDisks.asStateFlow()

    private val _showNetworkStatus = MutableStateFlow(true)
    val showNetworkStatus: StateFlow<Boolean> = _showNetworkStatus.asStateFlow()

    private val _isImmersiveFullscreen = MutableStateFlow(false)
    val isImmersiveFullscreen: StateFlow<Boolean> = _isImmersiveFullscreen.asStateFlow()

    private val _scalingMode = MutableStateFlow(ResolutionScalingMode.FIT_ASPECT)
    val scalingMode: StateFlow<ResolutionScalingMode> = _scalingMode.asStateFlow()

    private val _cursorMode = MutableStateFlow(CursorInputMode.DIRECT_TOUCH)
    val cursorMode: StateFlow<CursorInputMode> = _cursorMode.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // Welcome Screen & Persisted App Settings
    private val _showWelcomeOnLaunch = MutableStateFlow(prefs.getBoolean("show_welcome_on_launch", true))
    val showWelcomeOnLaunch: StateFlow<Boolean> = _showWelcomeOnLaunch.asStateFlow()

    private val _welcomeCompleted = MutableStateFlow(!prefs.getBoolean("show_welcome_on_launch", true))
    val welcomeCompleted: StateFlow<Boolean> = _welcomeCompleted.asStateFlow()

    private val _keepScreenOnWhenVmActive = MutableStateFlow(prefs.getBoolean("keep_screen_on_vm", true))
    val keepScreenOnWhenVmActive: StateFlow<Boolean> = _keepScreenOnWhenVmActive.asStateFlow()

    private val _sustainedPerformanceMode = MutableStateFlow(prefs.getBoolean("sustained_perf_mode", true))
    val sustainedPerformanceMode: StateFlow<Boolean> = _sustainedPerformanceMode.asStateFlow()

    private val _autoFullscreenOnLaunch = MutableStateFlow(prefs.getBoolean("auto_fullscreen_launch", true))
    val autoFullscreenOnLaunch: StateFlow<Boolean> = _autoFullscreenOnLaunch.asStateFlow()

    // Tools, QEMU Files Inventory & Setup Sub-Section Routing
    private val _toolsHubSection = MutableStateFlow(0) // 0=Tools, 1=Settings, 2=QEMU Files, 3=Assets, 4=Engines & About
    val toolsHubSection: StateFlow<Int> = _toolsHubSection.asStateFlow()

    private val _qemuFileInventory = MutableStateFlow<List<QemuBundledFileEntry>>(emptyList())
    val qemuFileInventory: StateFlow<List<QemuBundledFileEntry>> = _qemuFileInventory.asStateFlow()

    private val _storageBreakdown = MutableStateFlow(
        AppStorageBreakdown(0L, 0L, 0, 0L, 0, 0L, 0L)
    )
    val storageBreakdown: StateFlow<AppStorageBreakdown> = _storageBreakdown.asStateFlow()

    private val _binaryProbeResults = MutableStateFlow<List<QemuBinaryProbeResult>>(emptyList())
    val binaryProbeResults: StateFlow<List<QemuBinaryProbeResult>> = _binaryProbeResults.asStateFlow()

    private val _binaryProbeRunning = MutableStateFlow(false)
    val binaryProbeRunning: StateFlow<Boolean> = _binaryProbeRunning.asStateFlow()

    private val _localPortProbes = MutableStateFlow<List<LocalPortProbeResult>>(emptyList())
    val localPortProbes: StateFlow<List<LocalPortProbeResult>> = _localPortProbes.asStateFlow()

    private val _qemuImgInfoOutput = MutableStateFlow<String?>(null)
    val qemuImgInfoOutput: StateFlow<String?> = _qemuImgInfoOutput.asStateFlow()

    private val _cvbiImportProgress = MutableStateFlow(CvbiImportProgress())
    val cvbiImportProgress: StateFlow<CvbiImportProgress> = _cvbiImportProgress.asStateFlow()

    // Global VM Performance & Engine Override Settings
    private val _globalSpeedOverrideEnabled = MutableStateFlow(prefs.getBoolean("global_speed_override_enabled", false))
    val globalSpeedOverrideEnabled: StateFlow<Boolean> = _globalSpeedOverrideEnabled.asStateFlow()

    private val _globalSpeedProfile = MutableStateFlow(prefs.getString("global_speed_profile", "TURBO_MAX") ?: "TURBO_MAX")
    val globalSpeedProfile: StateFlow<String> = _globalSpeedProfile.asStateFlow()

    private val _globalTcgTbSizeMb = MutableStateFlow(prefs.getInt("global_tcg_tb_size_mb", 512).coerceIn(128, 2048))
    val globalTcgTbSizeMb: StateFlow<Int> = _globalTcgTbSizeMb.asStateFlow()

    private val _globalDiskCacheMode = MutableStateFlow(prefs.getString("global_disk_cache_mode", "unsafe") ?: "unsafe")
    val globalDiskCacheMode: StateFlow<String> = _globalDiskCacheMode.asStateFlow()

    private val _globalDiskAioMode = MutableStateFlow(prefs.getString("global_disk_aio_mode", "threads") ?: "threads")
    val globalDiskAioMode: StateFlow<String> = _globalDiskAioMode.asStateFlow()

    private val _globalIoThreadEnabled = MutableStateFlow(prefs.getBoolean("global_iothread_enabled", true))
    val globalIoThreadEnabled: StateFlow<Boolean> = _globalIoThreadEnabled.asStateFlow()

    private val _globalPinPerformanceCores = MutableStateFlow(prefs.getBoolean("global_pin_perf_cores", true))
    val globalPinPerformanceCores: StateFlow<Boolean> = _globalPinPerformanceCores.asStateFlow()

    private val _globalFastTrimDiscard = MutableStateFlow(prefs.getBoolean("global_fast_trim_discard", true))
    val globalFastTrimDiscard: StateFlow<Boolean> = _globalFastTrimDiscard.asStateFlow()

    private val _globalRamPreallocEnabled = MutableStateFlow(prefs.getBoolean("global_ram_prealloc_enabled", false))
    val globalRamPreallocEnabled: StateFlow<Boolean> = _globalRamPreallocEnabled.asStateFlow()

    private val _startVmsMuted = MutableStateFlow(prefs.getBoolean("start_vms_muted", false))
    val startVmsMuted: StateFlow<Boolean> = _startVmsMuted.asStateFlow()

    private val _hostBenchmarkResult = MutableStateFlow<HostBenchmarkResult?>(null)
    val hostBenchmarkResult: StateFlow<HostBenchmarkResult?> = _hostBenchmarkResult.asStateFlow()

    private val _hostBenchmarkRunning = MutableStateFlow(false)
    val hostBenchmarkRunning: StateFlow<Boolean> = _hostBenchmarkRunning.asStateFlow()

    companion object {
        fun applyGlobalSpeedOverrides(
            vm: VirtualMachineEntity,
            profileId: String,
            tbSizeMb: Int,
            diskCacheMode: String,
            diskAioMode: String,
            ioThreadEnabled: Boolean,
            pinPerformanceCores: Boolean,
            fastTrimDiscard: Boolean,
            ramPreallocEnabled: Boolean,
            hostSpecs: HostSystemSpecs,
            kvmAccessible: Boolean
        ): VirtualMachineEntity {
            val normalizedProfile = when (profileId.uppercase()) {
                "ECO" -> "ECO"
                "BALANCED" -> "BALANCED"
                else -> "TURBO_MAX"
            }
            val isArm64 = vm.architecture.equals(QemuCommandBuilder.ARCH_AARCH64, ignoreCase = true)
            val isX86 = vm.architecture.equals(QemuCommandBuilder.ARCH_X86_64, ignoreCase = true) ||
                vm.architecture.equals(QemuCommandBuilder.ARCH_I386, ignoreCase = true)
            val isWindows = vm.osFamily.equals("Windows", ignoreCase = true)
            val hintLower = "${vm.name} ${vm.primaryImageName} ${vm.driverIsoName.orEmpty()}".lowercase()
            val isPreVistaWindows = isWindows && isX86 && listOf(
                "winxp", "win xp", "windows xp", "windows_xp", "xp x64", "xpx64", "xp64",
                "server 2003", "server2003", "win2003", "win 2003", "windows 2003",
                "armpx", "crmpx", "win2000", "win 2000", "windows 2000", "win98", "win 98", "windows 98"
            ).any { hintLower.contains(it) }

            val targetCores = when (normalizedProfile) {
                "ECO" -> 2.coerceAtMost(hostSpecs.cpuCoreCount.coerceAtLeast(1))
                "BALANCED" -> 4.coerceAtMost(hostSpecs.cpuCoreCount.coerceAtLeast(2))
                else -> if (kvmAccessible) {
                    hostSpecs.cpuCoreCount.coerceIn(2, 8)
                } else {
                    ProcTelemetryReader.recommendedTcgCores().coerceAtLeast(vm.cpuCores.coerceIn(2, 6))
                }
            }
            val effectiveTbMb = when (normalizedProfile) {
                "ECO" -> tbSizeMb.coerceAtMost(256)
                "BALANCED" -> tbSizeMb.coerceIn(256, 512)
                else -> tbSizeMb.coerceIn(256, 2048)
            }
            val safeCache = if (diskCacheMode in setOf("unsafe", "writeback", "none", "writethrough")) diskCacheMode else "unsafe"
            val safeAio = if (diskAioMode in setOf("threads", "io_uring", "native")) diskAioMode else "threads"
            val effectiveIoThread = if (isPreVistaWindows) false else ioThreadEnabled
            val effectiveHyperV = if (isPreVistaWindows) false else if (isX86 && isWindows) true else vm.hyperVEnlightenments
            val cleanedTokens = vm.cpuExtraFlags
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("pauth", ignoreCase = true) }
                .toMutableList()
            if (isArm64 && normalizedProfile == "TURBO_MAX") {
                cleanedTokens.add("pauth-impdef=on")
            }

            return vm.copy(
                cpuCores = targetCores,
                performancePreset = normalizedProfile,
                tcgTbSizeMb = effectiveTbMb,
                diskCacheMode = safeCache,
                diskAioMode = safeAio,
                ioThreadEnabled = effectiveIoThread,
                pinPerformanceCores = pinPerformanceCores,
                fastTrimDiscard = fastTrimDiscard,
                ramPreallocEnabled = ramPreallocEnabled,
                nativeSpeedMode = (normalizedProfile != "ECO"),
                noHpetOnX86 = if (isX86) true else vm.noHpetOnX86,
                hyperVEnlightenments = effectiveHyperV,
                cpuExtraFlags = cleanedTokens.joinToString(",")
            )
        }
    }

    init {
        val dao = AppDatabase.getDatabase(application).virtualMachineDao()
        repository = VirtualMachineRepository(dao)
        virtualMachines = repository.allVirtualMachines.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        snapshots = repository.allSnapshots.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Restore saved VNC FPS and Turbo Video preferences
        vncClient.setTargetFps(prefs.getInt("default_target_fps", 120).coerceIn(30, 144))
        vncClient.setTurboVideoMode(prefs.getBoolean("default_turbo_video", true))

        viewModelScope.launch(Dispatchers.IO) {
            QemuFirmwareManager.ensureFirmwareExtracted(application)
            assetDownloadManager.refreshLocalAssetInventory()
            processManager.runPreFlightCheck()
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            _qemuFileInventory.value = QemuFirmwareManager.listAllExtractedQemuFiles(application)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(application)
            // Preserve user-selected live audio backends (android_live, spice, pa, wav, none)
            repository.allVirtualMachines.collect { list ->
                for (existing in list) {
                    if (existing.audioDevice != "none" &&
                        existing.audioBackend.lowercase() !in setOf("android_live", "wav", "spice", "pa", "none")
                    ) {
                        repository.updateVm(existing.copy(audioBackend = "android_live"))
                    }
                }
            }
        }

        startRealProcTelemetryPolling()

        // Bidirectional Clipboard: auto-sync text copied inside the guest VM -> Android host clipboard
        viewModelScope.launch(Dispatchers.Main) {
            vncClient.guestClipboardText.collect { guestText ->
                if (!guestText.isNullOrEmpty()) {
                    try {
                        val cm = application.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SnapVM Guest Clipboard", guestText))
                    } catch (_: Exception) {
                    }
                }
            }
        }

        // Auto-exit Display Console container back to Machines tab when the guest OS shuts down
        viewModelScope.launch(Dispatchers.Main) {
            var previousState = processManager.processState.value
            processManager.processState.collect { currentState ->
                val wasActive = previousState == QemuProcessState.RUNNING ||
                    previousState == QemuProcessState.PAUSED ||
                    previousState == QemuProcessState.STARTING
                if (wasActive && currentState == QemuProcessState.STOPPED) {
                    vncClient.disconnect()
                    _isImmersiveFullscreen.value = false
                    if (_selectedTab.value == AppTab.DISPLAY_CONSOLE) {
                        _selectedTab.value = AppTab.MACHINES
                    }
                    if (_statusBanner.value == null) {
                        _statusBanner.value = "Guest VM shut down — exited display container to Machines tab"
                    }
                }
                previousState = currentState
            }
        }

        // Auto-dismiss status toast banner after 3 seconds
        viewModelScope.launch(Dispatchers.Main) {
            _statusBanner.collectLatest { banner ->
                if (banner != null) {
                    delay(3000L)
                    if (_statusBanner.value == banner) {
                        _statusBanner.value = null
                    }
                }
            }
        }
    }

    private fun startRealProcTelemetryPolling() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                _hostSpecs.value = procReader.readHostSpecs()

                val pid = processManager.activePid.value
                val vm = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
                val cores = vm?.cpuCores ?: _hostSpecs.value.cpuCoreCount

                _processTelemetry.value = procReader.sampleProcessTelemetry(
                    pid = pid,
                    allocatedCores = cores,
                    previousHistory = _processTelemetry.value
                )
                delay(1000L)
            }
        }
    }

    fun setOsTheme(theme: OsVisualTheme) {
        _osTheme.value = theme
        prefs.edit().putString("selected_os_theme", theme.id).apply()
        _statusBanner.value = "Applied OS Visual Theme: ${theme.label} (${theme.badge})"
    }

    fun resolvePickedDiskTargetDirectory(treeUri: Uri) {
        safHelper.persistUriPermission(treeUri)
        val folderName = safHelper.queryDirectoryTreeName(treeUri)
        val resolvedPosix = safHelper.resolveDirectoryPathForQemu(treeUri.toString())
        val label = if (!resolvedPosix.isNullOrBlank()) {
            "$folderName ($resolvedPosix)"
        } else {
            "SAF Folder: $folderName"
        }
        _diskTargetDirectoryUri.value = treeUri.toString()
        _diskTargetDirectoryName.value = label
        prefs.edit()
            .putString("disk_target_dir_uri", treeUri.toString())
            .putString("disk_target_dir_name", label)
            .apply()
        _statusBanner.value = "Disk target directory set to: $label"
    }

    fun resetDiskTargetDirectoryToInternal() {
        _diskTargetDirectoryUri.value = null
        val defaultLabel = "Internal Storage (filesDir/disks)"
        _diskTargetDirectoryName.value = defaultLabel
        prefs.edit()
            .remove("disk_target_dir_uri")
            .putString("disk_target_dir_name", defaultLabel)
            .apply()
        _statusBanner.value = "Disk target directory reset to $defaultLabel"
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        _statusBanner.value = null
    }

    fun setImmersiveFullscreen(enabled: Boolean) {
        _isImmersiveFullscreen.value = enabled
    }

    fun cycleScalingMode() {
        val values = ResolutionScalingMode.entries
        val next = values[(values.indexOf(_scalingMode.value) + 1) % values.size]
        _scalingMode.value = next
    }

    fun toggleCursorMode() {
        _cursorMode.value = if (_cursorMode.value == CursorInputMode.DIRECT_TOUCH) {
            CursorInputMode.TRACKPAD_RELATIVE
        } else {
            CursorInputMode.DIRECT_TOUCH
        }
    }

    fun toggleNativeSurfaceRenderer() {
        val next = !_useNativeSurfaceRenderer.value
        _useNativeSurfaceRenderer.value = next
        prefs.edit().putBoolean("use_native_surface_renderer", next).apply()
        _statusBanner.value = if (next) {
            "Switched to Hardware NativeDisplaySurfaceView (zero-recomposition 60/120Hz)"
        } else {
            "Switched to Compose Canvas Fallback Renderer"
        }
    }

    fun openExternalDisplayClient(context: Context, mode: String, displayPort: Int) {
        val uriString = when (mode.uppercase()) {
            QemuCommandBuilder.DISPLAY_SPICE -> "spice://127.0.0.1:${QemuCommandBuilder.spicePortForDisplayPort(displayPort)}"
            QemuCommandBuilder.DISPLAY_RDP -> "rdp://127.0.0.1:${QemuCommandBuilder.rdpHostPortForDisplayPort(displayPort)}"
            else -> "vnc://127.0.0.1:$displayPort"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val hint = when (mode.uppercase()) {
                QemuCommandBuilder.DISPLAY_SPICE -> "Install aSPICE and connect to $uriString"
                QemuCommandBuilder.DISPLAY_RDP -> "Install Windows App / aFreeRDP and connect to $uriString"
                else -> "Install bVNC / RealVNC and connect to $uriString"
            }
            _statusBanner.value = "No external app handled $uriString — $hint"
        }
    }

    fun applyVmPerformanceTier(vm: VirtualMachineEntity, tier: VmPerformanceTier) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = VmPerformanceTier.applyToVm(vm, tier)
            repository.updateVm(updated)
            vncClient.setTargetFps(tier.targetFps)
            vncClient.setTurboVideoMode(tier.rgb565Turbo)
            prefs.edit()
                .putInt("default_target_fps", tier.targetFps)
                .putBoolean("default_turbo_video", tier.rgb565Turbo)
                .apply()
            _statusBanner.value = "Applied ${tier.label} to '${vm.name}': ${tier.cores} vCPUs, TB=${tier.tbSizeMb}M, ${tier.targetFps} FPS" +
                if (tier.rgb565Turbo) " + RGB565 Turbo" else ""
        }
    }

    fun exportVmConfigPackage(vm: VirtualMachineEntity) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val result = SnapVmPackageManager.exportVmPackage(app, vm)
            if (result.success) {
                val nvramNote = if (result.includedNvram) " + vars.fd NVRAM" else ""
                _statusBanner.value = "Exported '${result.fileName}'$nvramNote -> ${result.displayPath}"
            } else {
                _statusBanner.value = result.error ?: "Failed to export .snapvm package"
            }
        }
    }

    fun importSnapVmPackage(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val parsed = SnapVmPackageManager.importVmPackageFromUri(app, uri)
            if (!parsed.success || parsed.vm == null) {
                _statusBanner.value = parsed.error ?: "Invalid .snapvm archive"
                return@launch
            }
            val importedVm = parsed.vm
            val newId = repository.insertVm(importedVm).toInt()
            val restoredNvram = SnapVmPackageManager.restoreNvramFileForVm(
                context = app,
                newVmId = newId,
                architecture = importedVm.architecture,
                tempNvramFile = parsed.restoredNvramTempFile
            )
            val nvramSuffix = if (restoredNvram != null) " + restored vars.fd NVRAM" else ""
            _statusBanner.value = "Imported SnapVM '${importedVm.name}' (${importedVm.architecture})$nvramSuffix"
        }
    }

    fun refreshPreFlight() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            processManager.runPreFlightCheck()
            assetDownloadManager.refreshLocalAssetInventory()
            assetDownloadManager.refreshOnDemandModuleStatuses()
            _hostSpecs.value = procReader.readHostSpecs()
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            _qemuFileInventory.value = QemuFirmwareManager.listAllExtractedQemuFiles(app)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
        }
    }

    fun enterMainStudio(skipNextLaunch: Boolean = false) {
        if (skipNextLaunch) {
            setShowWelcomeOnLaunch(false)
        }
        _welcomeCompleted.value = true
    }

    fun reopenWelcomeScreen() {
        _welcomeCompleted.value = false
    }

    fun setShowWelcomeOnLaunch(enabled: Boolean) {
        _showWelcomeOnLaunch.value = enabled
        prefs.edit().putBoolean("show_welcome_on_launch", enabled).apply()
    }

    fun setKeepScreenOnWhenVmActive(enabled: Boolean) {
        _keepScreenOnWhenVmActive.value = enabled
        prefs.edit().putBoolean("keep_screen_on_vm", enabled).apply()
    }

    fun setSustainedPerformanceMode(enabled: Boolean) {
        _sustainedPerformanceMode.value = enabled
        prefs.edit().putBoolean("sustained_perf_mode", enabled).apply()
    }

    fun setAutoFullscreenOnLaunch(enabled: Boolean) {
        _autoFullscreenOnLaunch.value = enabled
        prefs.edit().putBoolean("auto_fullscreen_launch", enabled).apply()
    }

    fun setTargetFpsSetting(fps: Int) {
        val clamped = fps.coerceIn(30, 144)
        vncClient.setTargetFps(clamped)
        prefs.edit().putInt("default_target_fps", clamped).apply()
        _statusBanner.value = "Display performance target set to $clamped FPS"
    }

    fun setTurboVideoSetting(enabled: Boolean) {
        vncClient.setTurboVideoMode(enabled)
        prefs.edit().putBoolean("default_turbo_video", enabled).apply()
        _statusBanner.value = if (enabled) "Enabled 16-bit RGB565 Turbo Video" else "Enabled 32-bit TrueColor ARGB"
    }

    fun setToolsHubSection(sectionIndex: Int) {
        _toolsHubSection.value = sectionIndex.coerceIn(0, 4)
    }

    fun openSettingsDirectly() {
        _toolsHubSection.value = 1
        _selectedTab.value = AppTab.SETUP_ASSETS_LICENSES
    }

    fun runQemuBinaryProbes() {
        if (_binaryProbeRunning.value) return
        val app = getApplication<Application>()
        _binaryProbeRunning.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val results = SystemToolsRunner.probeAllQemuBinaries(app)
            _binaryProbeResults.value = results
            _binaryProbeRunning.value = false
            val okCount = results.count { it.exitCode == 0 }
            _statusBanner.value = "Probed ${results.size} QEMU ARM64 binaries ($okCount executable & verified)"
        }
    }

    fun setGlobalSpeedOverrideEnabled(enabled: Boolean) {
        _globalSpeedOverrideEnabled.value = enabled
        prefs.edit().putBoolean("global_speed_override_enabled", enabled).apply()
        _statusBanner.value = if (enabled) {
            "Global VM Speed Override active (${_globalSpeedProfile.value} • ${_globalTcgTbSizeMb.value} MB TB)"
        } else {
            "Using per-VM saved hardware performance settings"
        }
    }

    fun setGlobalSpeedProfile(profileId: String) {
        val norm = profileId.uppercase()
        val presetTb = when (norm) {
            "ECO" -> 128
            "BALANCED" -> 256
            else -> 1024
        }
        val presetCache = if (norm == "ECO") "writeback" else "unsafe"
        _globalSpeedProfile.value = norm
        _globalTcgTbSizeMb.value = presetTb
        _globalDiskCacheMode.value = presetCache
        _globalPinPerformanceCores.value = (norm != "ECO")
        _globalIoThreadEnabled.value = true
        _globalFastTrimDiscard.value = true
        prefs.edit()
            .putString("global_speed_profile", norm)
            .putInt("global_tcg_tb_size_mb", presetTb)
            .putString("global_disk_cache_mode", presetCache)
            .putBoolean("global_pin_perf_cores", norm != "ECO")
            .putBoolean("global_iothread_enabled", true)
            .putBoolean("global_fast_trim_discard", true)
            .apply()
        _statusBanner.value = "Speed profile set to $norm (TB=$presetTb MB, cache=$presetCache)"
    }

    fun setGlobalTcgTbSizeMb(sizeMb: Int) {
        val clamped = sizeMb.coerceIn(128, 2048)
        _globalTcgTbSizeMb.value = clamped
        prefs.edit().putInt("global_tcg_tb_size_mb", clamped).apply()
    }

    fun setGlobalDiskCacheMode(mode: String) {
        _globalDiskCacheMode.value = mode
        prefs.edit().putString("global_disk_cache_mode", mode).apply()
    }

    fun setGlobalDiskAioMode(mode: String) {
        _globalDiskAioMode.value = mode
        prefs.edit().putString("global_disk_aio_mode", mode).apply()
    }

    fun setGlobalIoThreadEnabled(enabled: Boolean) {
        _globalIoThreadEnabled.value = enabled
        prefs.edit().putBoolean("global_iothread_enabled", enabled).apply()
    }

    fun setGlobalPinPerformanceCores(enabled: Boolean) {
        _globalPinPerformanceCores.value = enabled
        prefs.edit().putBoolean("global_pin_perf_cores", enabled).apply()
    }

    fun setGlobalFastTrimDiscard(enabled: Boolean) {
        _globalFastTrimDiscard.value = enabled
        prefs.edit().putBoolean("global_fast_trim_discard", enabled).apply()
    }

    fun setGlobalRamPreallocEnabled(enabled: Boolean) {
        _globalRamPreallocEnabled.value = enabled
        prefs.edit().putBoolean("global_ram_prealloc_enabled", enabled).apply()
    }

    fun setStartVmsMuted(muted: Boolean) {
        _startVmsMuted.value = muted
        prefs.edit().putBoolean("start_vms_muted", muted).apply()
        processManager.setAudioMuted(muted)
        _statusBanner.value = if (muted) "All VMs will start muted" else "VMs will start with live stereo audio"
    }

    fun runHostCpuBenchmark() {
        if (_hostBenchmarkRunning.value) return
        _hostBenchmarkRunning.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val result = SystemToolsRunner.runHostCpuAndMemoryBenchmark(_hostSpecs.value)
            _hostBenchmarkResult.value = result
            _hostBenchmarkRunning.value = false
            _statusBanner.value = String.format(
                java.util.Locale.US,
                "Benchmark: %.0f MOPS • %.0f MB/s RAM -> Recommended %s (%d cores)",
                result.cpuScoreMops,
                result.memoryBandwidthMbPerSec,
                result.recommendedProfile,
                result.recommendedTcgCores
            )
        }
    }

    fun runLocalPortScan() {
        viewModelScope.launch(Dispatchers.IO) {
            val results = SystemToolsRunner.scanVmServicePorts()
            _localPortProbes.value = results
            val openCount = results.count { it.isListening }
            _statusBanner.value = "Scanned VM service ports (VNC/SPICE/RDP/SSH/HTTP — $openCount active)"
        }
    }

    fun runQemuImgInfoOnPath(imagePath: String) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = safHelper.resolveForQemuProcess(imagePath, readOnly = true)?.pathForQemu ?: imagePath
            val out = SystemToolsRunner.runQemuImgInfo(app, resolved)
            _qemuImgInfoOutput.value = out
            _statusBanner.value = "Ran qemu-img info on ${java.io.File(resolved).name}"
        }
    }

    fun reExtractAllQemuFiles() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val count = QemuFirmwareManager.forceReExtractAllQemuFiles(app)
            assetDownloadManager.refreshLocalAssetInventory()
            processManager.runPreFlightCheck()
            _qemuFileInventory.value = QemuFirmwareManager.listAllExtractedQemuFiles(app)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = "Verified & extracted all $count QEMU BIOS, UEFI, VGA, NIC & keymap files"
        }
    }

    fun clearSafStagingCache() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val (count, freed) = safHelper.clearSafCache()
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = "Cleared $count staged SAF file(s) (freed ${DiskImageParser.formatSize(freed)})"
        }
    }

    fun clearTempAudioAndScreenshots() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val (count, freed) = SystemToolsRunner.clearTempAudioAndScreenshots(app)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = "Cleaned $count temporary audio/screenshot file(s) (freed ${DiskImageParser.formatSize(freed)})"
        }
    }

    fun exportFullSystemDiagnostic(context: Context) {
        val specs = _hostSpecs.value
        val pf = preFlightStatus.value
        val storage = _storageBreakdown.value
        val report = buildString {
            appendLine("=== SnapVM Studio System & QEMU Diagnostic ===")
            appendLine("Device: ${specs.deviceManufacturer} ${specs.deviceModel} (${specs.deviceCodename} / ${specs.deviceBoard})")
            appendLine("SoC: ${specs.socLabel} | Cores: ${specs.cpuCoreCount} | Big Mask: ${specs.bigCoreMaskHex}")
            appendLine("Android: ${specs.androidRelease} (SDK ${specs.androidSdkInt}) | Patch: ${specs.securityPatch}")
            appendLine("Kernel: ${specs.kernelVersion}")
            appendLine("ABIs: ${specs.supportedAbis.joinToString(", ")}")
            appendLine("RAM: ${specs.availableRamMb} MB free / ${specs.totalRamMb} MB total (Swap: ${specs.swapTotalMb} MB)")
            appendLine("Display: ${specs.displayResolutionPx} @ ${specs.displayRefreshRateHz} Hz (Modes: ${specs.supportedRefreshRatesHz.joinToString("/")} Hz)")
            appendLine("GPU: ${specs.vulkanVersionLabel} | OpenGL ES ${specs.openGlEsVersion} | Turnip: ${specs.adrenoTurnipDetected}")
            appendLine("Battery: ${specs.batteryPercent}% (${specs.batteryTempC}C, ${specs.batteryVoltageMv} mV) | Thermal: ${specs.thermalStatusLabel}")
            appendLine("QEMU ELF Libs: ${pf.installedNativeSoFiles.size} | Extracted QEMU Files: ${pf.bundledRomCount}")
            appendLine("KVM: ${pf.kvmAccessible} | AVF: ${pf.avfStatusSummary}")
            appendLine("Storage Managed: ${DiskImageParser.formatSize(storage.totalManagedBytes)} (Disks: ${DiskImageParser.formatSize(storage.disksBytes)}, SAF Cache: ${DiskImageParser.formatSize(storage.safCacheBytes)})")
            appendLine()
            append(processManager.buildExportableCrashReport())
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("SnapVM Full Diagnostic", report))
        _statusBanner.value = "Copied full Device & QEMU diagnostic bundle to clipboard"
    }

    fun updateAssetUrlOrExpectedSha(assetId: VmAssetId, customUrl: String, expectedSha256: String) {
        assetDownloadManager.updateAssetUrlOrExpectedSha(assetId, customUrl, expectedSha256)
    }

    fun downloadVmAsset(assetId: VmAssetId) {
        assetDownloadManager.downloadAsset(assetId) { result ->
            if (result.isReadyForVm) {
                val msg = "Verified ${assetId.fileName} (SHA-256: ${result.computedSha256?.take(12)}...) -> Ready for VM creation"
                processManager.appendLog("SYSTEM", msg)
                _statusBanner.value = msg
            } else if (result.errorMessage != null) {
                processManager.appendLog("STDERR", "${assetId.fileName}: ${result.errorMessage}")
                _statusBanner.value = "${assetId.fileName}: ${result.errorMessage}"
            }
        }
    }

    fun cancelVmAssetDownload(assetId: VmAssetId) {
        assetDownloadManager.cancelDownload(assetId)
        _statusBanner.value = "Cancelled download for ${assetId.fileName}"
    }

    fun deleteVmAsset(assetId: VmAssetId) {
        assetDownloadManager.deleteDownloadedAsset(assetId)
        _statusBanner.value = "Deleted ${assetId.fileName} from filesDir/assets/"
    }

    fun requestOnDemandEngineModule(moduleName: String) {
        assetDownloadManager.requestOnDemandEngineModule(moduleName) { msg ->
            processManager.appendLog("SYSTEM", msg)
            _statusBanner.value = msg
        }
    }

    /**
     * Returns a PickedSafFile pointing to a verified downloaded firmware or driver asset
     * in `context.filesDir/assets/` if available, so the VM Creation screen can auto-link it.
     */
    fun getVerifiedAssetAsPickedFile(assetId: VmAssetId): PickedSafFile? {
        val state = managedAssets.value[assetId] ?: return null
        if (!state.isReadyForVm) return null
        return PickedSafFile(
            uriString = state.localFilePath,
            displayName = assetId.fileName,
            format = DiskImageParser.inferFormatFromExtension(assetId.fileName),
            sizeBytes = state.downloadedBytes
        )
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun toggleNetworkStatus(enabled: Boolean) {
        _showNetworkStatus.value = enabled
    }

    fun resolvePickedPrimaryImage(uri: Uri): PickedSafFile {
        safHelper.persistUriPermission(uri)
        val (name, size) = safHelper.queryUriDisplayNameAndSize(uri)
        val info = diskParser.inspectUri(uri, name, size)
        val isIso = info.detectedFormat.equals("ISO", ignoreCase = true) || name.lowercase().endsWith(".iso")
        val detected = if (isIso) {
            IsoOsDetector.inspectUri(getApplication(), uri, name, info.physicalSizeBytes).also { res ->
                if (!res.isDriverOrUtilityIso) {
                    _statusBanner.value = "Detected ${res.displayTitle} — auto-selected ${res.hardwareSummary}"
                }
            }
        } else {
            null
        }
        _inspectedSafDisks.value = (listOf(info) + _inspectedSafDisks.value).distinctBy { it.uriOrPath }
        return PickedSafFile(
            uriString = uri.toString(),
            displayName = name,
            format = info.detectedFormat,
            sizeBytes = info.physicalSizeBytes,
            inspectedInfo = info,
            detectedOs = detected
        )
    }

    fun resolvePickedAuxiliaryFile(uri: Uri): PickedSafFile {
        safHelper.persistUriPermission(uri)
        val (name, size) = safHelper.queryUriDisplayNameAndSize(uri)
        val format = DiskImageParser.inferFormatFromExtension(name)
        val isIso = format.equals("ISO", ignoreCase = true) || name.lowercase().endsWith(".iso")
        val detected = if (isIso) {
            IsoOsDetector.inspectUri(getApplication(), uri, name, size).also { res ->
                if (!res.isDriverOrUtilityIso) {
                    _statusBanner.value = "Detected ${res.displayTitle} — auto-selected ${res.hardwareSummary}"
                }
            }
        } else {
            null
        }
        return PickedSafFile(
            uriString = uri.toString(),
            displayName = name,
            format = format,
            sizeBytes = size,
            detectedOs = detected
        )
    }

    fun resolvePickedSharedFolder(treeUri: Uri): Pair<String, String> {
        safHelper.persistUriPermission(treeUri)
        val folderName = safHelper.queryDirectoryTreeName(treeUri)
        return treeUri.toString() to folderName
    }

    fun diskInfoToPickedSafFile(info: DiskImageInfo): PickedSafFile {
        return PickedSafFile(
            uriString = info.uriOrPath,
            displayName = info.displayName,
            format = info.detectedFormat,
            sizeBytes = info.physicalSizeBytes,
            inspectedInfo = info
        )
    }

    fun createNewVirtualDisk(
        name: String,
        format: String,
        sizeGb: Int,
        clusterSizeKb: Int = 64,
        preallocation: String = "off",
        lazyRefcounts: Boolean = true,
        targetDirectoryUri: String? = _diskTargetDirectoryUri.value,
        onCreated: ((PickedSafFile) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = diskCreator.createVirtualDisk(
                rawName = name,
                format = format,
                virtualSizeGb = sizeGb,
                clusterSizeKb = clusterSizeKb,
                preallocation = preallocation,
                lazyRefcounts = lazyRefcounts,
                targetDirectoryTreeUri = targetDirectoryUri
            )
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            processManager.appendLog("SYSTEM", res.commandOutput)
            _statusBanner.value = res.commandOutput
            val picked = PickedSafFile(
                uriString = res.file.absolutePath,
                displayName = res.file.name,
                format = res.info.detectedFormat,
                sizeBytes = res.info.physicalSizeBytes,
                inspectedInfo = res.info
            )
            if (onCreated != null) {
                withContext(Dispatchers.Main) {
                    onCreated(picked)
                }
            }
        }
    }

    fun deleteLocalVirtualDisk(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (diskCreator.deleteLocalDisk(path)) {
                _createdLocalDisks.value = diskCreator.listCreatedDisks()
                _statusBanner.value = "Deleted local virtual disk"
            }
        }
    }

    fun resizeLocalDisk(path: String, addGb: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.resizeVirtualDisk(path, addGb)
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun convertLocalDisk(path: String, targetFormat: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.convertVirtualDisk(path, targetFormat)
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun checkLocalDisk(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.checkVirtualDiskIntegrity(path)
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun compactLocalQcow2Disk(path: String) {
        val state = processManager.processState.value
        val activeId = processManager.activeVmId.value
        if (activeId != null && (state == QemuProcessState.RUNNING || state == QemuProcessState.PAUSED || state == QemuProcessState.STARTING)) {
            val activeVm = virtualMachines.value.firstOrNull { it.id == activeId }
            val activePath = activeVm?.primaryImageUri.orEmpty()
            if (activePath == path || (activePath.isNotBlank() && java.io.File(activePath).name == java.io.File(path).name)) {
                _statusBanner.value = "Stop '${activeVm?.name ?: "the running VM"}' before compacting its active QCOW2 disk"
                return
            }
        }
        _statusBanner.value = "Compacting QCOW2 disk safely via qemu-img convert (temp file + verify)..."
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.compactQcow2Disk(path)
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(getApplication())
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun repairLocalQcow2Disk(path: String) {
        val state = processManager.processState.value
        val activeId = processManager.activeVmId.value
        if (activeId != null && (state == QemuProcessState.RUNNING || state == QemuProcessState.PAUSED || state == QemuProcessState.STARTING)) {
            val activeVm = virtualMachines.value.firstOrNull { it.id == activeId }
            val activePath = activeVm?.primaryImageUri.orEmpty()
            if (activePath == path || (activePath.isNotBlank() && java.io.File(activePath).name == java.io.File(path).name)) {
                _statusBanner.value = "Stop '${activeVm?.name ?: "the running VM"}' before repairing its active QCOW2 disk"
                return
            }
        }
        _statusBanner.value = "Repairing QCOW2 refcounts via qemu-img check -r all..."
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.repairQcow2Disk(path)
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun getAutoLinkedBiosForConfig(arch: String, bootloaderMode: String): PickedSafFile? {
        return when {
            bootloaderMode == "SEABIOS_LEGACY" -> getVerifiedAssetAsPickedFile(VmAssetId.SEABIOS_FIRMWARE)
            arch == QemuCommandBuilder.ARCH_AARCH64 -> getVerifiedAssetAsPickedFile(VmAssetId.ARM64_UEFI_FIRMWARE)
            arch == QemuCommandBuilder.ARCH_X86_64 -> getVerifiedAssetAsPickedFile(VmAssetId.X86_64_UEFI_FIRMWARE)
            else -> null
        }
    }

    fun createVm(
        name: String,
        osFamily: String,
        engineType: String = VirtualizationEngineType.QEMU,
        architecture: String,
        cpuCores: Int,
        ramLimitMb: Int,
        primaryImage: PickedSafFile,
        driverIso: PickedSafFile?,
        uefiBios: PickedSafFile?,
        useKvm: Boolean,
        displayBackend: String,
        displayPort: Int,
        virglOpenGlEs: Boolean,
        turnipZinkEnabled: Boolean = true,
        vGpuEnabled: Boolean,
        gpuAccelMode: String = if (virglOpenGlEs) "VIRGL_OPENGL_ES" else "VIRTIO_2D",
        vulkanIcdMode: String = "AUTO",
        displayResolution: String = "1280x720",
        audioBackend: String,
        audioDevice: String,
        ethernetEnabled: Boolean,
        portForwardRules: String,
        sharedFolderUri: String?,
        sharedFolderName: String?,
        sharedFolderMode: String,
        bootloaderMode: String = "UEFI_EDK2",
        bootOrder: String = "dc",
        bootMenuEnabled: Boolean = true,
        biosFirmwareOption: String = "AUTO",
        kernelFile: PickedSafFile? = null,
        initrdFile: PickedSafFile? = null,
        dtbFile: PickedSafFile? = null,
        kernelCmdline: String = "console=ttyAMA0 root=/dev/vda1 rw",
        performancePreset: String = "TURBO_MAX",
        tcgTbSizeMb: Int = 1024,
        diskCacheMode: String = "unsafe",
        diskAioMode: String = "threads",
        ioThreadEnabled: Boolean = true,
        virtioMultiQueue: Boolean = true,
        virtioRngEnabled: Boolean = true,
        virtioBalloonEnabled: Boolean = true,
        usbXhciEnabled: Boolean = true,
        guestAgentEnabled: Boolean = true,
        virtioInputEnabled: Boolean = true,
        gicVersion: Int = 3,
        rtcHostClock: Boolean = true,
        pinPerformanceCores: Boolean = true,
        fastTrimDiscard: Boolean = true,
        ramPreallocEnabled: Boolean = false,
        noHpetOnX86: Boolean = true,
        hyperVEnlightenments: Boolean = true,
        cpuExtraFlags: String = "pmu=off",
        vgaCard: String = "virtio-gpu-pci",
        enable3dAcceleration: Boolean = true,
        nicModel: String = "virtio-net-pci",
        storageController: String = "virtio-blk",
        usbController: String = "qemu-xhci",
        hidDeviceMode: String = "VIRTIO_AND_USB",
        cpuModel: String = "AUTO_FAST",
        nativeSpeedMode: Boolean = true,
        tpm2Enabled: Boolean = false,
        customCliFlags: String,
        launchImmediately: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = VirtualMachineEntity(
                name = name.trim().ifBlank { "$osFamily ($engineType / $architecture)" },
                osFamily = osFamily,
                engineType = engineType,
                architecture = architecture,
                cpuCores = cpuCores,
                ramLimitMb = ramLimitMb,
                primaryImageUri = primaryImage.uriString,
                primaryImageName = primaryImage.displayName,
                primaryImageFormat = primaryImage.format,
                primaryImageSizeBytes = primaryImage.sizeBytes,
                driverIsoUri = driverIso?.uriString,
                driverIsoName = driverIso?.displayName,
                uefiBiosUri = uefiBios?.uriString,
                uefiBiosName = uefiBios?.displayName,
                useKvmIfAvailable = useKvm,
                displayBackend = displayBackend,
                displayPort = displayPort,
                virglOpenGlEs = virglOpenGlEs || enable3dAcceleration || gpuAccelMode == "VIRGL_OPENGL_ES" || gpuAccelMode == "VULKAN_VENUS" || gpuAccelMode == "ZINK_TURNIP",
                turnipZinkEnabled = turnipZinkEnabled || gpuAccelMode == "ZINK_TURNIP",
                vGpuEnabled = vGpuEnabled,
                gpuAccelMode = gpuAccelMode,
                vulkanIcdMode = vulkanIcdMode,
                displayResolution = displayResolution,
                audioBackend = audioBackend,
                audioDevice = audioDevice,
                ethernetEnabled = ethernetEnabled,
                portForwardRules = portForwardRules,
                sharedFolderUri = sharedFolderUri,
                sharedFolderName = sharedFolderName,
                sharedFolderMode = sharedFolderMode,
                bootloaderMode = bootloaderMode,
                bootOrder = bootOrder,
                bootMenuEnabled = bootMenuEnabled,
                biosFirmwareOption = biosFirmwareOption,
                kernelUri = kernelFile?.uriString,
                kernelName = kernelFile?.displayName,
                initrdUri = initrdFile?.uriString,
                initrdName = initrdFile?.displayName,
                dtbUri = dtbFile?.uriString,
                dtbName = dtbFile?.displayName,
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
                customCliFlags = customCliFlags
            )
            val insertedId = repository.insertVm(entity).toInt()
            val savedVm = entity.copy(id = insertedId)
            _statusBanner.value = "Saved VM '${savedVm.name}' (${savedVm.cpuModel} • ${savedVm.vgaCard})"
            if (launchImmediately) {
                launchVm(savedVm)
            }
        }
    }

    fun updateVm(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVm(vm)
            _statusBanner.value = "Updated '${vm.name}'"
        }
    }

    fun cloneVm(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val cloned = vm.copy(
                id = 0,
                name = "${vm.name} (Clone)",
                displayPort = (vm.displayPort + 1).coerceAtMost(65535),
                createdAt = System.currentTimeMillis()
            )
            repository.insertVm(cloned)
            _statusBanner.value = "Cloned '${vm.name}' -> '${cloned.name}' (port :${cloned.displayPort})"
        }
    }

    fun applyNativeSpeedBoost(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val isArm64 = vm.architecture == QemuCommandBuilder.ARCH_AARCH64
            val isWin = vm.osFamily.equals("Windows", ignoreCase = true)
            val optimalCores = if (preFlightStatus.value.kvmAccessible) {
                _hostSpecs.value.cpuCoreCount.coerceIn(2, 6)
            } else {
                ProcTelemetryReader.recommendedTcgCores()
            }
            val isLinuxArm64 = isArm64 && !isWin
            val boosted = vm.copy(
                cpuCores = optimalCores,
                nativeSpeedMode = true,
                performancePreset = "TURBO_MAX",
                tcgTbSizeMb = 512,
                diskCacheMode = "unsafe",
                diskAioMode = "threads",
                ioThreadEnabled = true,
                virtioMultiQueue = true,
                virtioRngEnabled = true,
                virtioBalloonEnabled = false,
                fastTrimDiscard = true,
                ramPreallocEnabled = false,
                pinPerformanceCores = true,
                noHpetOnX86 = true,
                hyperVEnlightenments = true,
                enable3dAcceleration = false,
                virglOpenGlEs = false,
                gpuAccelMode = "VIRTIO_2D",
                usbController = if (isLinuxArm64) "none" else vm.usbController,
                hidDeviceMode = if (isLinuxArm64) "VIRTIO_ONLY" else vm.hidDeviceMode,
                cpuModel = when {
                    isArm64 && isWin && vm.cpuModel == "AUTO_FAST" -> "SNAPDRAGON_X2_ELITE"
                    isLinuxArm64 && (vm.cpuModel == "AUTO_FAST" || vm.cpuModel == "max" || vm.cpuModel.isBlank()) -> "cortex-a76"
                    vm.cpuModel.isBlank() -> "AUTO_FAST"
                    else -> vm.cpuModel
                },
                cpuExtraFlags = if (isArm64) "pmu=off" else "+topoext,+invtsc"
            )
            repository.updateVm(boosted)
            val accelLabel = if (preFlightStatus.value.kvmAccessible) "KVM Bare-Metal" else "Cortex-A76 Fast-TCG (512MB TB, pmu=off)"
            _statusBanner.value = "Native Speed Boost applied to '${vm.name}' (${optimalCores} Big-Core vCPUs • $accelLabel)"
        }
    }

    fun enableAero3dAccelerator(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val isArm64 = vm.architecture == QemuCommandBuilder.ARCH_AARCH64
            val aeroCard = if (isArm64) "virtio-gpu-pci" else "qxl-vga"
            val updated = vm.copy(
                enable3dAcceleration = true,
                virglOpenGlEs = isArm64,
                vGpuEnabled = true,
                gpuAccelMode = "AERO_WDDM_3D",
                vgaCard = aeroCard,
                hyperVEnlightenments = true
            )
            repository.updateVm(updated)
            _statusBanner.value = "Enabled Windows WDDM Display ($aeroCard 128MB VRAM, -vga none, no Code 43) on '${vm.name}'"
        }
    }

    fun deleteVm(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (processManager.activeVmId.value == vm.id) {
                vncClient.disconnect()
                processManager.stopActiveVm()
            }
            repository.deleteVmById(vm.id)
            _statusBanner.value = "Deleted '${vm.name}'"
        }
    }

    fun autoOptimizeVm(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val optimized = VmBootHealthAdvisor.applyAutoOptimize(
                vm = vm,
                hostSpecs = _hostSpecs.value,
                preFlight = preFlightStatus.value
            )
            repository.updateVm(optimized)
            _statusBanner.value = "Auto-Optimized '${vm.name}' (${optimized.architecture} • ${optimized.vgaCard} • ${optimized.ramLimitMb} MB RAM)"
        }
    }

    fun boostAllVmsToMaxSpeed() {
        viewModelScope.launch(Dispatchers.IO) {
            val vms = virtualMachines.value
            val specs = _hostSpecs.value
            val kvm = preFlightStatus.value.kvmAccessible
            _globalSpeedProfile.value = "TURBO_MAX"
            _globalTcgTbSizeMb.value = 1024
            _globalDiskCacheMode.value = "unsafe"
            _globalDiskAioMode.value = "threads"
            _globalIoThreadEnabled.value = true
            _globalPinPerformanceCores.value = true
            _globalFastTrimDiscard.value = true
            _globalSpeedOverrideEnabled.value = true
            prefs.edit()
                .putBoolean("global_speed_override_enabled", true)
                .putString("global_speed_profile", "TURBO_MAX")
                .putInt("global_tcg_tb_size_mb", 1024)
                .putString("global_disk_cache_mode", "unsafe")
                .putString("global_disk_aio_mode", "threads")
                .putBoolean("global_iothread_enabled", true)
                .putBoolean("global_pin_perf_cores", true)
                .putBoolean("global_fast_trim_discard", true)
                .apply()

            vms.forEach { vm ->
                val boosted = applyGlobalSpeedOverrides(
                    vm = vm,
                    profileId = "TURBO_MAX",
                    tbSizeMb = 1024,
                    diskCacheMode = "unsafe",
                    diskAioMode = "threads",
                    ioThreadEnabled = true,
                    pinPerformanceCores = true,
                    fastTrimDiscard = true,
                    ramPreallocEnabled = _globalRamPreallocEnabled.value,
                    hostSpecs = specs,
                    kvmAccessible = kvm
                )
                repository.updateVm(boosted)
            }
            vncClient.setTargetFps(120)
            vncClient.setTurboVideoMode(true)
            prefs.edit().putInt("default_target_fps", 120).putBoolean("default_turbo_video", true).apply()
            _statusBanner.value = "Boosted ${vms.size} VM(s) to Turbo Max (1024 MB TB, Big-Core Pin, Fast I/O)"
        }
    }

    fun autoFixAllVms() {
        viewModelScope.launch(Dispatchers.IO) {
            val vms = virtualMachines.value
            val specs = _hostSpecs.value
            val pf = preFlightStatus.value
            var tunedCount = 0
            vms.forEach { vm ->
                val report = VmBootHealthAdvisor.auditVm(vm, specs, pf)
                if (report.canAutoOptimize) {
                    val optimized = VmBootHealthAdvisor.applyAutoOptimize(vm, specs, pf)
                    repository.updateVm(optimized)
                    tunedCount++
                }
            }
            _statusBanner.value = if (tunedCount > 0) {
                "Auto-tuned $tunedCount VM(s) across your fleet"
            } else {
                "All ${vms.size} saved VM(s) already report Optimal health"
            }
        }
    }

    fun launchVm(vm: VirtualMachineEntity) {
        val tier = VmPerformanceTier.fromVm(vm)
        val effectiveFps = if (prefs.contains("default_target_fps")) {
            prefs.getInt("default_target_fps", tier.targetFps).coerceIn(30, 144)
        } else {
            tier.targetFps
        }
        val effectiveTurboVideo = if (prefs.contains("default_turbo_video")) {
            prefs.getBoolean("default_turbo_video", tier.rgb565Turbo)
        } else {
            tier.rgb565Turbo
        }
        val launchTarget = if (_globalSpeedOverrideEnabled.value) {
            applyGlobalSpeedOverrides(
                vm = vm,
                profileId = _globalSpeedProfile.value,
                tbSizeMb = _globalTcgTbSizeMb.value,
                diskCacheMode = _globalDiskCacheMode.value,
                diskAioMode = _globalDiskAioMode.value,
                ioThreadEnabled = _globalIoThreadEnabled.value,
                pinPerformanceCores = _globalPinPerformanceCores.value,
                fastTrimDiscard = _globalFastTrimDiscard.value,
                ramPreallocEnabled = _globalRamPreallocEnabled.value,
                hostSpecs = _hostSpecs.value,
                kvmAccessible = preFlightStatus.value.kvmAccessible
            )
        } else {
            vm
        }
        vncClient.setTargetFps(effectiveFps)
        vncClient.setTurboVideoMode(effectiveTurboVideo)
        processManager.setAudioMuted(_startVmsMuted.value)
        processManager.launchVm(launchTarget)
        _selectedTab.value = AppTab.DISPLAY_CONSOLE
        _isImmersiveFullscreen.value = _autoFullscreenOnLaunch.value
        viewModelScope.launch(Dispatchers.IO) {
            delay(80L)
            val state = processManager.processState.value
            if (state != QemuProcessState.ERROR &&
                state != QemuProcessState.STOPPED
            ) {
                vncClient.connect("127.0.0.1", launchTarget.displayPort, retryDurationMs = 12000L)
            }
        }
    }

    fun stopActiveVm(force: Boolean = false) {
        val isShuttingDown = processManager.isShuttingDownCleanly.value
        if (isShuttingDown || force) {
            vncClient.disconnect()
            processManager.stopActiveVm(force = true) { msg ->
                _statusBanner.value = msg
            }
            _isImmersiveFullscreen.value = false
            if (_selectedTab.value == AppTab.DISPLAY_CONSOLE) {
                _selectedTab.value = AppTab.MACHINES
            }
        } else {
            processManager.stopActiveVm(force = false) { msg ->
                _statusBanner.value = msg
            }
        }
    }

    fun pauseActiveVmViaQmp() {
        processManager.pauseActiveVmViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun resumeActiveVmViaQmp() {
        processManager.resumeActiveVmViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun resetActiveVmViaQmp() {
        processManager.resetActiveVmViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun acpiPowerdownViaQmp() {
        processManager.acpiPowerdownViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun hotSwapCdromIso(uri: Uri) {
        val active = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: virtualMachines.value.firstOrNull()
        if (active != null) {
            mountIsoForVm(active, uri, rebootIfRunning = false)
        } else {
            safHelper.persistUriPermission(uri)
            val (name, _) = safHelper.queryUriDisplayNameAndSize(uri)
            processManager.hotSwapIsoViaQmp(uri.toString()) { res ->
                _statusBanner.value = if (res.success) "Mounted ISO '$name' — tap Reset to boot" else res.message
            }
        }
    }

    fun mountIsoForVm(vm: VirtualMachineEntity, uri: Uri, rebootIfRunning: Boolean = false) {
        safHelper.persistUriPermission(uri)
        val (name, size) = safHelper.queryUriDisplayNameAndSize(uri)
        viewModelScope.launch(Dispatchers.IO) {
            val detected = IsoOsDetector.inspectUri(getApplication(), uri, name, size)
            val baseWithIso = vm.copy(
                driverIsoUri = uri.toString(),
                driverIsoName = name,
                bootOrder = if (vm.bootOrder.startsWith("d")) vm.bootOrder else "dc"
            )
            val maxCores = _hostSpecs.value.cpuCoreCount.coerceAtLeast(2)
            val safeMaxRam = VmBootHealthAdvisor.computeSafeRamCapMb(_hostSpecs.value.totalRamMb)
            val updated = if (!detected.isDriverOrUtilityIso) {
                detected.applyToVm(baseWithIso, maxCores, safeMaxRam)
            } else {
                baseWithIso
            }
            val machineChanged = updated.architecture != vm.architecture ||
                updated.bootloaderMode != vm.bootloaderMode ||
                updated.storageController != vm.storageController ||
                updated.vgaCard != vm.vgaCard ||
                updated.cpuModel != vm.cpuModel
            repository.updateVm(updated)
            val isRunning = processManager.activeVmId.value == vm.id &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            val detectedPrefix = if (!detected.isDriverOrUtilityIso) {
                "Detected ${detected.displayTitle} (${detected.hardwareSummary})"
            } else {
                "Mounted '$name'"
            }
            if (isRunning) {
                if (machineChanged) {
                    _statusBanner.value = "$detectedPrefix — tap Relaunch to boot with new hardware"
                } else {
                    processManager.hotSwapIsoViaQmp(uri.toString()) { res ->
                        if (res.success) {
                            if (rebootIfRunning) {
                                processManager.resetActiveVmViaQmp {
                                    _statusBanner.value = "$detectedPrefix & rebooted VM"
                                }
                            } else {
                                _statusBanner.value = "$detectedPrefix in cdrom0 (tap Reset to boot ISO)"
                            }
                        } else {
                            _statusBanner.value = "$detectedPrefix — relaunch VM to boot it"
                        }
                    }
                }
            } else {
                _statusBanner.value = "$detectedPrefix — Boot Order: ISO First"
            }
        }
    }

    /**
     * Mounts a Device Drivers ISO disk image (`virtio-win.iso` or any custom drivers `.iso`) into
     * `cdrom0` (`scsi_cdrom0`) without forcing CD-first boot order, and live hot-mounts it via QMP
     * if the VM is currently running so the guest OS can open the CD drive and install drivers immediately.
     */
    fun mountDriversIsoForVm(vm: VirtualMachineEntity?, uri: Uri) {
        safHelper.persistUriPermission(uri)
        val (name, _) = safHelper.queryUriDisplayNameAndSize(uri)
        val targetVm = vm
            ?: virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: virtualMachines.value.firstOrNull()
        if (targetVm == null) {
            processManager.hotSwapIsoViaQmp(uri.toString()) { res ->
                _statusBanner.value = if (res.success) {
                    "Mounted Device Drivers ISO '$name' in CD-ROM drive"
                } else {
                    res.message
                }
            }
            return
        }
        val updated = targetVm.copy(
            driverIsoUri = uri.toString(),
            driverIsoName = name
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVm(updated)
            val isRunning = processManager.activeVmId.value == targetVm.id &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            if (isRunning) {
                processManager.hotSwapIsoViaQmp(uri.toString()) { res ->
                    _statusBanner.value = if (res.success) {
                        "Mounted Device Drivers ISO '$name' in cdrom0 — open CD drive in guest to install drivers"
                    } else {
                        "Attached Device Drivers ISO '$name' to '${targetVm.name}' (relaunch VM if drive was detached)"
                    }
                }
            } else {
                _statusBanner.value = "Mounted Device Drivers ISO '$name' on '${targetVm.name}' (ready in cdrom0)"
            }
        }
    }

    /**
     * One-tap mounts the official VirtIO WHQL Device Drivers ISO (`virtio-win.iso`) onto the target VM
     * (or downloads and auto-mounts it if not yet downloaded).
     */
    fun mountVirtioDriversIsoForVm(
        vm: VirtualMachineEntity? = null,
        onPickedForSheet: ((PickedSafFile) -> Unit)? = null
    ) {
        val targetVm = vm
            ?: virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: virtualMachines.value.firstOrNull()

        fun applyReadyDriverFile(picked: PickedSafFile) {
            onPickedForSheet?.invoke(picked)
            if (targetVm != null) {
                val updated = targetVm.copy(
                    driverIsoUri = picked.uriString,
                    driverIsoName = picked.displayName
                )
                viewModelScope.launch(Dispatchers.IO) {
                    repository.updateVm(updated)
                    val isRunning = processManager.activeVmId.value == targetVm.id &&
                        (processManager.processState.value == QemuProcessState.RUNNING ||
                            processManager.processState.value == QemuProcessState.PAUSED)
                    if (isRunning) {
                        processManager.hotSwapIsoViaQmp(picked.uriString) { res ->
                            _statusBanner.value = if (res.success) {
                                "Mounted VirtIO Device Drivers ISO ('${picked.displayName}') in CD-ROM drive — install drivers in guest"
                            } else {
                                "Attached VirtIO Drivers ISO ('${picked.displayName}') to '${targetVm.name}'"
                            }
                        }
                    } else {
                        _statusBanner.value = "Mounted VirtIO Device Drivers ISO ('${picked.displayName}') on '${targetVm.name}'"
                    }
                }
            } else {
                _statusBanner.value = "Attached VirtIO Device Drivers ISO ('${picked.displayName}')"
            }
        }

        val readyVirtio = getVerifiedAssetAsPickedFile(VmAssetId.VIRTIO_WIN_DRIVER_ISO)
        if (readyVirtio != null) {
            applyReadyDriverFile(readyVirtio)
            return
        }

        _statusBanner.value = "Downloading VirtIO Device Drivers ISO (virtio-win.iso) — will auto-mount when ready..."
        assetDownloadManager.downloadAsset(VmAssetId.VIRTIO_WIN_DRIVER_ISO) { result ->
            if (result.isReadyForVm) {
                val downloaded = PickedSafFile(
                    uriString = result.localFilePath,
                    displayName = VmAssetId.VIRTIO_WIN_DRIVER_ISO.fileName,
                    format = "ISO",
                    sizeBytes = result.downloadedBytes
                )
                applyReadyDriverFile(downloaded)
            } else if (result.errorMessage != null) {
                _statusBanner.value = "VirtIO Drivers ISO download failed: ${result.errorMessage}"
            }
        }
    }

    fun refreshDriversForVm(vmId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            driverManager.refreshStateForVm(vmId)
        }
    }

    fun getRecommendedDriverIdsForVm(vm: VirtualMachineEntity): Set<VmDriverPackageId> =
        driverManager.recommendedDriverIdsForVm(vm)

    private fun attachPackagedDriverIsoToVm(vm: VirtualMachineEntity, isoFile: java.io.File, bannerText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val latestVm = virtualMachines.value.firstOrNull { it.id == vm.id } ?: vm
            val updated = latestVm.copy(
                driverIsoUri = isoFile.absolutePath,
                driverIsoName = isoFile.name
            )
            repository.updateVm(updated)
            val isRunning = processManager.activeVmId.value == latestVm.id &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            if (isRunning) {
                processManager.hotSwapIsoViaQmp(isoFile.absolutePath) { res ->
                    _statusBanner.value = if (res.success) {
                        "$bannerText • Hot-swapped into live CD-ROM!"
                    } else {
                        bannerText
                    }
                }
            } else {
                _statusBanner.value = bannerText
            }
        }
    }

    fun downloadAndAutoPackageVmDriver(vm: VirtualMachineEntity, driverId: VmDriverPackageId) {
        _statusBanner.value = "Downloading '${driverId.title}' for '${vm.name}'..."
        driverManager.downloadAndAutoPackageDriver(vm, driverId) { isoFile, summary ->
            attachPackagedDriverIsoToVm(vm, isoFile, summary)
        }
    }

    fun cancelVmDriverDownload(vmId: Int, driverId: VmDriverPackageId) {
        driverManager.cancelDownload(vmId, driverId)
    }

    fun repackageAndMountVmDriverIso(vm: VirtualMachineEntity) {
        driverManager.repackageAllForVm(vm) { isoFile, msg ->
            if (isoFile != null) {
                attachPackagedDriverIsoToVm(vm, isoFile, msg)
            } else {
                _statusBanner.value = msg
            }
        }
    }

    fun downloadCustomDriverUrlForVm(vm: VirtualMachineEntity, rawUrl: String) {
        _statusBanner.value = "Downloading custom driver URL & packaging ISO..."
        driverManager.downloadCustomUrlAndPackage(vm, rawUrl) { isoFile, msg ->
            if (isoFile != null) {
                attachPackagedDriverIsoToVm(vm, isoFile, msg)
            } else {
                _statusBanner.value = msg
            }
        }
    }

    fun quickSwitchVmGpu(vm: VirtualMachineEntity, newVgaCard: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val latestVm = virtualMachines.value.firstOrNull { it.id == vm.id } ?: vm
            val enableAero = newVgaCard in setOf("qxl-vga", "intel-hd-graphics", "intel-gvt-vgpu", "virtio-vga-gl", "virtio-gpu-gl-pci")
            val updated = latestVm.copy(
                vGpuEnabled = true,
                vgaCard = newVgaCard,
                enable3dAcceleration = enableAero,
                gpuAccelMode = if (newVgaCard in setOf("virtio-vga-gl", "virtio-gpu-gl-pci")) "VIRGL_OPENGL_ES" else "AERO_WDDM_3D"
            )
            repository.updateVm(updated)
            _statusBanner.value = "Switched '${latestVm.name}' display adapter to $newVgaCard"
        }
    }

    fun ejectIsoForVm(vm: VirtualMachineEntity) {
        val updated = vm.copy(driverIsoUri = null, driverIsoName = null)
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVm(updated)
            val isRunning = processManager.activeVmId.value == vm.id &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            if (isRunning) {
                processManager.ejectIsoViaQmp { res ->
                    _statusBanner.value = res.message
                }
            } else {
                _statusBanner.value = "Ejected ISO from '${vm.name}'"
            }
        }
    }

    fun ejectActiveIsoViaQmp() {
        val active = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
        if (active != null) {
            ejectIsoForVm(active)
        } else {
            processManager.ejectIsoViaQmp { res ->
                _statusBanner.value = res.message
            }
        }
    }

    fun mountDiskForVm(vm: VirtualMachineEntity, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val picked = resolvePickedPrimaryImage(uri)
            val isIso = picked.format.equals("ISO", ignoreCase = true)
            val detected = picked.detectedOs
            val baseWithDisk = vm.copy(
                primaryImageUri = picked.uriString,
                primaryImageName = picked.displayName,
                primaryImageFormat = picked.format,
                primaryImageSizeBytes = picked.sizeBytes,
                bootOrder = if (isIso) "dc" else vm.bootOrder
            )
            val maxCores = _hostSpecs.value.cpuCoreCount.coerceAtLeast(2)
            val safeMaxRam = VmBootHealthAdvisor.computeSafeRamCapMb(_hostSpecs.value.totalRamMb)
            val updated = if (isIso && detected != null && !detected.isDriverOrUtilityIso) {
                detected.applyToVm(baseWithDisk, maxCores, safeMaxRam)
            } else {
                baseWithDisk
            }
            repository.updateVm(updated)
            val isRunning = processManager.activeVmId.value == vm.id &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            _statusBanner.value = when {
                isIso && detected != null && !detected.isDriverOrUtilityIso -> {
                    val suffix = if (isRunning) " — tap Relaunch to boot" else ""
                    "Detected ${detected.displayTitle} (${detected.hardwareSummary})$suffix"
                }
                isRunning -> "Attached ${picked.format} '${picked.displayName}' — tap Relaunch to boot"
                else -> "Mounted ${picked.format} '${picked.displayName}' on '${vm.name}'"
            }
        }
    }

    fun mountLocalDiskForVm(vm: VirtualMachineEntity, disk: DiskImageInfo) {
        val updated = vm.copy(
            primaryImageUri = disk.uriOrPath,
            primaryImageName = disk.displayName,
            primaryImageFormat = disk.detectedFormat,
            primaryImageSizeBytes = disk.virtualSizeBytes.coerceAtLeast(disk.physicalSizeBytes)
        )
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVm(updated)
            _statusBanner.value = "Mounted disk '${disk.displayName}' (${disk.detectedFormat}) on '${vm.name}'"
        }
    }

    fun relaunchActiveVm() {
        val active = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: virtualMachines.value.firstOrNull()
            ?: return
        viewModelScope.launch(Dispatchers.IO) {
            vncClient.disconnect()
            processManager.stopActiveVm()
            delay(450L)
            withContext(Dispatchers.Main) {
                launchVm(active)
            }
        }
    }

    fun captureVmScreenshotViaQmp() {
        processManager.captureVmScreenshotViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun runCustomHmpCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        processManager.runCustomHmpViaQmp(clean) { res ->
            _statusBanner.value = if (res.success) "HMP '$clean' executed (see Console)" else res.message
        }
    }

    fun reclaimGuestRamViaQmpBalloon() {
        val vm = virtualMachines.value.firstOrNull { it.id == activeVmId.value } ?: return
        val reducedMb = (vm.ramLimitMb - 256).coerceAtLeast(512)
        processManager.setBalloonMemoryViaQmp(reducedMb) { res ->
            _statusBanner.value = res.message
        }
    }

    fun systemWakeupViaQmp() {
        processManager.systemWakeupViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun refreshLiveInspector() {
        processManager.refreshLiveInspectorViaQmp { snap ->
            if (snap == null) {
                _statusBanner.value = "Start a QEMU VM to inspect live QMP state"
            }
        }
    }

    fun setGuestNicLink(up: Boolean) {
        processManager.setGuestNicLinkViaQmp(up = up) { res ->
            _statusBanner.value = res.message
            if (res.success) {
                processManager.refreshLiveInspectorViaQmp()
            }
        }
    }

    fun injectGuestNmi() {
        processManager.injectNmiViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun toggleAudioMute() {
        val muted = processManager.toggleAudioMute()
        _statusBanner.value = if (muted) "Guest speaker audio muted" else "Guest speaker audio active (44.1kHz Stereo)"
    }

    fun cycleVncTargetFps() {
        val next = vncClient.cycleTargetFps()
        _statusBanner.value = when {
            next >= 144 -> "Screen Performance: 144 FPS Hyper-Refresh Turbo"
            next >= 120 -> "Screen Performance: 120 FPS Turbo"
            else -> "Screen Performance target set to $next FPS"
        }
    }

    fun toggleVncTurboVideoMode() {
        val turbo = vncClient.toggleTurboVideoMode()
        _statusBanner.value = if (turbo) {
            "Display mode: Turbo Video 16-bit RGB565 (Max 144 FPS speed)"
        } else {
            "Display mode: TrueColor 32-bit ARGB + Zlib"
        }
    }

    fun pasteAndroidClipboardToVm(context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        if (text.isNullOrEmpty()) {
            _statusBanner.value = "Android clipboard is empty"
            return
        }
        vncClient.sendClientCutText(text)
        _statusBanner.value = "Sent ${text.length} chars from Android clipboard to VM"
    }

    fun typeClipboardViaQmp(context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        if (text.isNullOrEmpty()) {
            _statusBanner.value = "Android clipboard is empty"
            return
        }
        _statusBanner.value = "Typing ${text.length.coerceAtMost(2048)} clipboard chars into guest via QMP send-key..."
        processManager.typeTextViaQmp(text) { res ->
            if (res.success) {
                _statusBanner.value = res.message
            } else {
                // Fallback to VNC typing if QMP socket isn't ready
                ensureVncConnectedIfVmRunning()
                vncClient.sendTextString(text.take(2048))
                _statusBanner.value = "Typed ${text.length.coerceAtMost(2048)} clipboard chars via VNC fallback (${res.message})"
            }
        }
    }

    fun sendDisplayMacro(macro: QmpClient.MacroCombo) {
        ensureVncConnectedIfVmRunning()
        processManager.sendKeyViaQmp(macro.qcodes, holdTimeMs = 150) { res ->
            if (!res.success) {
                vncClient.sendKeyClick(
                    keysym = macro.vncKeysym,
                    ctrl = macro.vncCtrl,
                    alt = macro.vncAlt,
                    shift = macro.vncShift,
                    superWin = macro.vncSuper,
                    holdMs = 110L
                )
            }
        }
        _statusBanner.value = "Dispatched macro ${macro.label} (${macro.description})"
    }

    fun createSnapshot(vmId: Int, tag: String, description: String) {
        val cleanTag = tag.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank {
            "snap_${System.currentTimeMillis() / 1000}"
        }
        viewModelScope.launch(Dispatchers.IO) {
            val snap = VmSnapshotEntity(
                vmId = vmId,
                tag = cleanTag,
                description = description.ifBlank { "QMP savevm snapshot" }
            )
            repository.insertSnapshot(snap)
            if (processManager.activeVmId.value == vmId &&
                (processManager.processState.value == QemuProcessState.RUNNING ||
                    processManager.processState.value == QemuProcessState.PAUSED)
            ) {
                processManager.saveSnapshotViaQmp(cleanTag) { res ->
                    _statusBanner.value = res.message
                }
            } else {
                _statusBanner.value = "Recorded snapshot '$cleanTag' (start VM to execute QMP savevm)"
            }
        }
    }

    fun restoreSnapshot(snapshot: VmSnapshotEntity) {
        processManager.loadSnapshotViaQmp(snapshot.tag) { res ->
            _statusBanner.value = res.message
        }
    }

    fun deleteSnapshot(snapshot: VmSnapshotEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSnapshotById(snapshot.id)
            if (processManager.activeVmId.value == snapshot.vmId) {
                processManager.deleteSnapshotViaQmp(snapshot.tag)
            }
            _statusBanner.value = "Deleted snapshot '${snapshot.tag}'"
        }
    }

    fun dismissCvbiImportStatus() {
        _cvbiImportProgress.value = CvbiImportProgress()
    }

    fun importVectrasCvbi(uri: Uri) {
        if (_cvbiImportProgress.value.isImporting) return
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            _cvbiImportProgress.value = CvbiImportProgress(
                isImporting = true,
                archiveName = uri.lastPathSegment?.substringAfterLast('/') ?: "archive.cvbi",
                currentEntry = "Opening .cvbi archive...",
                statusMessage = "Extracting Vectras VM .cvbi package..."
            )
            try {
                val result = VectrasCvbiImporter.importFromUri(
                    context = app,
                    uri = uri
                ) { entryName, bytesExtracted, filesExtracted ->
                    _cvbiImportProgress.value = _cvbiImportProgress.value.copy(
                        isImporting = true,
                        currentEntry = entryName,
                        bytesExtracted = bytesExtracted,
                        filesExtracted = filesExtracted,
                        statusMessage = "Extracting $entryName (${bytesExtracted / (1024L * 1024L)} MB)..."
                    )
                }
                repository.insertVm(result.vm)
                _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
                _cvbiImportProgress.value = CvbiImportProgress(
                    isImporting = false,
                    archiveName = result.vm.name,
                    bytesExtracted = result.totalExtractedBytes,
                    filesExtracted = result.extractedFileCount,
                    statusMessage = result.summary
                )
                _statusBanner.value = result.summary
                _selectedTab.value = AppTab.MACHINES
            } catch (e: Exception) {
                val errMsg = "CVBI import failed: ${e.message ?: e.javaClass.simpleName}"
                _cvbiImportProgress.value = CvbiImportProgress(
                    isImporting = false,
                    error = errMsg
                )
                _statusBanner.value = errMsg
            }
        }
    }

    fun createQuickVmFromDownloadedAsset(assetId: VmAssetId, launchImmediately: Boolean = false) {
        val state = managedAssets.value[assetId] ?: return
        val file = java.io.File(state.localFilePath)
        if (!file.exists() || file.length() <= 0L) {
            _statusBanner.value = "Download '${assetId.title}' first before creating a VM."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val isIso = file.extension.equals("iso", ignoreCase = true)
            val targetArch = assetId.targetArch.ifBlank { QemuCommandBuilder.ARCH_AARCH64 }
            val isX86 = targetArch == QemuCommandBuilder.ARCH_X86_64 || targetArch == QemuCommandBuilder.ARCH_I386
            val isWindowsCategory = assetId.category == VmAssetCategory.WINDOWS_PREMADE &&
                assetId != VmAssetId.FREEDOS_13_LIVE_CD_ISO

            // Automatically provision a blank virtual hard drive when creating a VM from a persistent OS installer ISO
            val needsCompanionInstallDisk = isIso && assetId in setOf(
                VmAssetId.WIN11_ENTERPRISE_EVAL_X64_ISO,
                VmAssetId.WIN10_ENTERPRISE_LTSC_EVAL_X64_ISO,
                VmAssetId.WIN_SERVER_2022_EVAL_X64_ISO,
                VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                VmAssetId.FREEBSD_14_X64_ISO
            )
            val createdInstallDisk = if (needsCompanionInstallDisk) {
                val diskGb = if (assetId == VmAssetId.REACTOS_WIN_INSTALLER_ISO || assetId == VmAssetId.FREEBSD_14_X64_ISO) 32 else 64
                val baseName = "${assetId.name.lowercase()}_system_disk"
                val result = diskCreator.createVirtualDisk(
                    rawName = baseName,
                    format = "qcow2",
                    virtualSizeGb = diskGb,
                    clusterSizeKb = 128,
                    preallocation = "off",
                    lazyRefcounts = true,
                    targetDirectoryTreeUri = _diskTargetDirectoryUri.value
                )
                _createdLocalDisks.value = diskCreator.listCreatedDisks()
                result.file
            } else {
                null
            }

            val ramMb = when (assetId) {
                VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO -> 512
                VmAssetId.TINYCORE_PURE64_GUI_ISO,
                VmAssetId.ALPINE_VIRT_ARM64_ISO,
                VmAssetId.ALPINE_NOCLOUD_ARM64_QCOW2,
                VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                VmAssetId.SLAX_DEBIAN_FAST_GUI_ISO,
                VmAssetId.GPARTED_LIVE_X64_ISO -> 1024
                VmAssetId.PUPPY_LINUX_BOOKWORM_GUI_ISO,
                VmAssetId.HAIKU_R1B5_X64_GUI_ISO,
                VmAssetId.DEBIAN_NOCLOUD_ARM64_QCOW2,
                VmAssetId.DEBIAN_NOCLOUD_X64_QCOW2,
                VmAssetId.FEDORA_CLOUD_BASE_ARM64_QCOW2,
                VmAssetId.UBUNTU_CLOUD_ARM64_IMG,
                VmAssetId.UBUNTU_CLOUD_X64_IMG,
                VmAssetId.FEDORA_LXQT_ARM64_ISO,
                VmAssetId.FEDORA_XFCE_ARM64_ISO,
                VmAssetId.LUBUNTU_2404_X64_ISO,
                VmAssetId.FREEBSD_14_X64_ISO,
                VmAssetId.ALMALINUX_9_ARM64_QCOW2,
                VmAssetId.ROCKY_9_ARM64_QCOW2,
                VmAssetId.FREEBSD_14_ARM64_QCOW2 -> 2048
                VmAssetId.WIN11_ENTERPRISE_EVAL_X64_ISO,
                VmAssetId.WIN10_ENTERPRISE_LTSC_EVAL_X64_ISO,
                VmAssetId.WIN_SERVER_2022_EVAL_X64_ISO,
                VmAssetId.WINDOWS_PE_HIRE_RESCUE_X64_ISO,
                VmAssetId.UBUNTU_DESKTOP_ARM64_ISO,
                VmAssetId.UBUNTU_DESKTOP_X64_ISO,
                VmAssetId.LINUX_MINT_CINNAMON_X64_ISO,
                VmAssetId.LINUX_MINT_XFCE_X64_ISO,
                VmAssetId.XUBUNTU_2404_X64_ISO,
                VmAssetId.ZORIN_OS_CORE_X64_ISO,
                VmAssetId.FEDORA_KDE_PLASMA_ARM64_ISO,
                VmAssetId.FEDORA_WORKSTATION_ARM64_ISO,
                VmAssetId.KALI_LINUX_ARM64_ISO,
                VmAssetId.KALI_LIVE_X64_ISO -> 3072
                else -> 2048
            }
            val vmName = assetId.title
            val osFamily = when {
                isWindowsCategory -> "Windows"
                assetId == VmAssetId.HAIKU_R1B5_X64_GUI_ISO ||
                    assetId == VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO ||
                    assetId == VmAssetId.FREEDOS_13_LIVE_CD_ISO ||
                    assetId == VmAssetId.FREEBSD_14_X64_ISO ||
                    assetId == VmAssetId.FREEBSD_14_ARM64_QCOW2 -> "Other"
                else -> "Linux"
            }
            val useLegacyBios = isX86 && assetId in setOf(
                VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                VmAssetId.TINYCORE_PURE64_GUI_ISO,
                VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO,
                VmAssetId.SLAX_DEBIAN_FAST_GUI_ISO,
                VmAssetId.PUPPY_LINUX_BOOKWORM_GUI_ISO,
                VmAssetId.HAIKU_R1B5_X64_GUI_ISO,
                VmAssetId.LINUX_MINT_CINNAMON_X64_ISO,
                VmAssetId.LINUX_MINT_XFCE_X64_ISO,
                VmAssetId.XUBUNTU_2404_X64_ISO,
                VmAssetId.LUBUNTU_2404_X64_ISO,
                VmAssetId.ZORIN_OS_CORE_X64_ISO,
                VmAssetId.DEBIAN_LIVE_LXQT_X64_ISO,
                VmAssetId.DEBIAN_LIVE_XFCE_X64_ISO,
                VmAssetId.UBUNTU_DESKTOP_X64_ISO,
                VmAssetId.DEBIAN_NOCLOUD_X64_QCOW2,
                VmAssetId.UBUNTU_CLOUD_X64_IMG,
                VmAssetId.KALI_LIVE_X64_ISO,
                VmAssetId.FREEBSD_14_X64_ISO,
                VmAssetId.GPARTED_LIVE_X64_ISO
            )
            val enableAero3d = assetId in setOf(
                VmAssetId.WIN11_ENTERPRISE_EVAL_X64_ISO,
                VmAssetId.WIN10_ENTERPRISE_LTSC_EVAL_X64_ISO,
                VmAssetId.WIN_SERVER_2022_EVAL_X64_ISO
            )
            val vgaCard = when {
                enableAero3d -> "vmware-svga"
                assetId in setOf(
                    VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                    VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                    VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                    VmAssetId.WINDOWS_PE_HIRE_RESCUE_X64_ISO,
                    VmAssetId.TINYCORE_PURE64_GUI_ISO,
                    VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO,
                    VmAssetId.SLAX_DEBIAN_FAST_GUI_ISO,
                    VmAssetId.PUPPY_LINUX_BOOKWORM_GUI_ISO,
                    VmAssetId.HAIKU_R1B5_X64_GUI_ISO,
                    VmAssetId.FREEBSD_14_X64_ISO,
                    VmAssetId.GPARTED_LIVE_X64_ISO
                ) -> "std"
                isX86 -> "virtio-vga"
                !assetId.hasGuiDesktop -> "ramfb"
                else -> "virtio-gpu-pci"
            }
            val storageCtrl = when {
                assetId in setOf(
                    VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                    VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                    VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                    VmAssetId.TINYCORE_PURE64_GUI_ISO,
                    VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO
                ) -> "ide"
                isX86 -> "ahci"
                else -> "virtio-blk"
            }
            val nicModel = when (assetId) {
                VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO -> "pcnet"
                VmAssetId.WIN11_ENTERPRISE_EVAL_X64_ISO,
                VmAssetId.WIN10_ENTERPRISE_LTSC_EVAL_X64_ISO,
                VmAssetId.WIN_SERVER_2022_EVAL_X64_ISO,
                VmAssetId.WINDOWS_PE_HIRE_RESCUE_X64_ISO,
                VmAssetId.FREEBSD_14_X64_ISO,
                VmAssetId.FREEBSD_14_ARM64_QCOW2 -> "e1000e"
                VmAssetId.TINYCORE_PURE64_GUI_ISO,
                VmAssetId.SLAX_DEBIAN_FAST_GUI_ISO,
                VmAssetId.PUPPY_LINUX_BOOKWORM_GUI_ISO,
                VmAssetId.HAIKU_R1B5_X64_GUI_ISO,
                VmAssetId.GPARTED_LIVE_X64_ISO -> "e1000"
                else -> "virtio-net-pci"
            }
            val soundCard = when {
                assetId == VmAssetId.FREEDOS_13_LIVE_CD_ISO -> "sb16"
                assetId in setOf(
                    VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                    VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                    VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO
                ) -> "AC97"
                !assetId.hasGuiDesktop -> "none"
                isX86 -> "intel-hda"
                else -> "virtio-sound-pci"
            }
            val isLinuxArm64 = !isX86 && !osFamily.equals("Windows", ignoreCase = true) && !assetId.name.startsWith("FREEBSD")
            val optimalCores = if (preFlightStatus.value.kvmAccessible) {
                _hostSpecs.value.cpuCoreCount.coerceIn(2, 6)
            } else {
                ProcTelemetryReader.recommendedTcgCores()
            }

            val primaryFile = createdInstallDisk ?: file
            val primaryFormat = if (createdInstallDisk != null || !isIso) "QCOW2" else "ISO"
            val attachedDriverIsoUri = if (createdInstallDisk != null) file.absolutePath else null
            val attachedDriverIsoName = if (createdInstallDisk != null) file.name else null

            val vm = VirtualMachineEntity(
                name = vmName,
                osFamily = osFamily,
                engineType = VirtualizationEngineType.QEMU,
                architecture = targetArch,
                cpuCores = optimalCores,
                ramLimitMb = ramMb,
                primaryImageUri = primaryFile.absolutePath,
                primaryImageName = primaryFile.name,
                primaryImageFormat = primaryFormat,
                primaryImageSizeBytes = primaryFile.length(),
                driverIsoUri = attachedDriverIsoUri,
                driverIsoName = attachedDriverIsoName,
                useKvmIfAvailable = true,
                displayBackend = QemuCommandBuilder.DISPLAY_VNC,
                displayPort = 5900,
                vGpuEnabled = true,
                virglOpenGlEs = enableAero3d,
                gpuAccelMode = if (enableAero3d) "AERO_WDDM_3D" else "VIRTIO_2D",
                displayResolution = if (assetId in setOf(
                        VmAssetId.TINYCORE_PURE64_GUI_ISO,
                        VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                        VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                        VmAssetId.FREEDOS_13_LIVE_CD_ISO,
                        VmAssetId.KOLIBRIOS_INSTANT_GUI_ISO
                    )
                ) "1024x768" else "1280x720",
                audioBackend = "android_live",
                audioDevice = soundCard,
                ethernetEnabled = true,
                bootloaderMode = if (useLegacyBios) "SEABIOS_LEGACY" else "UEFI_EDK2",
                bootOrder = if (isIso) "dc" else "cd",
                bootMenuEnabled = true,
                performancePreset = "TURBO_MAX",
                tcgTbSizeMb = if (isWindowsCategory) 512 else 384,
                diskCacheMode = "unsafe",
                diskAioMode = "threads",
                ioThreadEnabled = true,
                virtioMultiQueue = true,
                virtioBalloonEnabled = false,
                vgaCard = vgaCard,
                enable3dAcceleration = enableAero3d,
                nicModel = nicModel,
                storageController = storageCtrl,
                usbController = when {
                    isLinuxArm64 -> "none"
                    assetId in setOf(
                        VmAssetId.REACTOS_WIN_LIVE_GUI_ISO,
                        VmAssetId.REACTOS_WIN_INSTALLER_ISO,
                        VmAssetId.FREEDOS_13_LIVE_CD_ISO
                    ) -> "piix3-usb-uhci"
                    else -> "qemu-xhci"
                },
                hidDeviceMode = when {
                    isLinuxArm64 -> "VIRTIO_ONLY"
                    isX86 -> "USB_TABLET_KBD"
                    else -> "VIRTIO_AND_USB"
                },
                cpuModel = if (isLinuxArm64) "cortex-a76" else "AUTO_FAST",
                cpuExtraFlags = if (isX86) "+topoext,+invtsc" else "pmu=off",
                nativeSpeedMode = true
            )
            val insertedId = repository.insertVm(vm).toInt()
            val insertedVm = vm.copy(id = insertedId)
            val diskMsg = if (createdInstallDisk != null) " + ${createdInstallDisk.name} hard drive" else ""
            _statusBanner.value = "Created '$vmName' (${targetArch.uppercase()}) from ${file.name}$diskMsg!"
            if (launchImmediately) {
                launchVm(insertedVm)
            } else {
                _selectedTab.value = AppTab.MACHINES
            }
        }
    }

    fun buildCliPreview(vm: VirtualMachineEntity): String {
        val status = preFlightStatus.value
        val app = getApplication<Application>()
        val qmpSock = "${app.filesDir.absolutePath}/qmp/qmp_vm_${vm.id}.sock"
        val qgaSock = "${app.filesDir.absolutePath}/qmp/qga_vm_${vm.id}.sock"
        val sharedHost = safHelper.resolveDirectoryPathForQemu(vm.sharedFolderUri)
        val engine = VirtualizationEngineRegistry.getEngine(vm.engineType)
        val plan = engine.prepareLaunchPlan(
            context = app,
            vm = vm,
            nativeLibraryDir = status.nativeLibraryDir,
            kvmAccessible = status.kvmAccessible,
            primaryImagePath = vm.primaryImageName.ifBlank { vm.primaryImageUri },
            driverIsoPath = vm.driverIsoName,
            uefiBiosPath = vm.uefiBiosName,
            qmpSocketPath = qmpSock,
            sharedFolderHostPath = sharedHost,
            kernelPath = vm.kernelName,
            initrdPath = vm.initrdName,
            dtbPath = vm.dtbName,
            guestAgentSocketPath = if (vm.guestAgentEnabled) qgaSock else null,
            qemuCapabilities = status.capabilities
        )
        return plan.commandArgs.joinToString(" ")
    }

    fun connectVnc(port: Int = 5900, preserveLastFrame: Boolean = false) {
        vncClient.connect("127.0.0.1", port, retryDurationMs = 10000L, preserveLastFrame = preserveLastFrame)
    }

    fun ensureVncConnectedIfVmRunning() {
        val state = processManager.processState.value
        val vm = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
        if ((state == QemuProcessState.RUNNING || state == QemuProcessState.STARTING) &&
            vm != null
        ) {
            val vncState = vncClient.connectionState.value
            if (vncState is VncConnectionState.Disconnected || vncState is VncConnectionState.Error) {
                vncClient.connect("127.0.0.1", vm.displayPort, retryDurationMs = 5000L, preserveLastFrame = true)
            }
        }
    }

    fun notifyBackgroundRunning() {
        val state = processManager.processState.value
        if (state == QemuProcessState.RUNNING || state == QemuProcessState.PAUSED || state == QemuProcessState.STARTING) {
            _statusBanner.value = "VM running in background via Foreground Service — tap notification to return"
        }
    }

    fun disconnectVnc() {
        vncClient.disconnect()
    }

    fun sendVncPointer(buttonMask: Int, x: Int, y: Int) {
        vncClient.sendPointerEvent(buttonMask, x, y)
    }

    fun setVncPointerButtonState(buttonBit: Int, pressed: Boolean) {
        vncClient.setPointerButtonState(buttonBit, pressed)
    }

    /**
     * Maps hardware Volume Up -> Left Mouse Click (bit 1) and Volume Down -> Right Mouse Click (bit 4)
     * whenever the user is viewing the VM display screen. Supports holding Volume Up while gliding
     * on the touchscreen to drag windows or select text.
     */
    fun handleHardwareVolumeMouseKey(keyCode: Int, isDown: Boolean): Boolean {
        if (!_welcomeCompleted.value || _selectedTab.value != AppTab.DISPLAY_CONSOLE) {
            return false
        }
        return when (keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                vncClient.setPointerButtonState(1, isDown)
                true
            }
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                vncClient.setPointerButtonState(4, isDown)
                true
            }
            else -> false
        }
    }

    fun sendVncKey(keysym: Int, down: Boolean) {
        vncClient.sendKeyEvent(keysym, down)
    }

    fun sendVncKeyWithModifiers(
        keysym: Int,
        ctrl: Boolean,
        alt: Boolean,
        shift: Boolean,
        superWin: Boolean
    ) {
        ensureVncConnectedIfVmRunning()
        vncClient.sendKeyClick(
            keysym = keysym,
            ctrl = ctrl,
            alt = alt,
            shift = shift,
            superWin = superWin,
            holdMs = 90L
        )
        // Also inject direct QMP hardware keystrokes for Space, Enter, navigation, and firmware keys
        if (!ctrl && !alt && !shift && !superWin) {
            val qcode = when (keysym) {
                0x0020 -> "spc"
                0xFF0D -> "ret"
                0xFF09 -> "tab"
                0xFF08 -> "backspace"
                0xFF1B -> "esc"
                0xFFBF -> "f2"
                0xFFC9 -> "f12"
                0xFFFF -> "delete"
                else -> null
            }
            if (qcode != null) {
                processManager.sendKeyViaQmp(listOf(qcode), holdTimeMs = 160)
            }
            if (processManager.isWithinEarlyBootWindow() && (keysym == 0x0020 || keysym == 0xFF0D || keysym == 0xFF1B)) {
                val serialPayload = when (keysym) {
                    0x0020 -> " "
                    0xFF0D -> "\r"
                    0xFF1B -> "\u001B"
                    else -> ""
                }
                if (serialPayload.isNotEmpty()) {
                    processManager.sendSerialText(serialPayload)
                }
            }
        }
    }

    fun sendBootAnyKeyPulse() {
        ensureVncConnectedIfVmRunning()
        vncClient.sendKeyClick(0x0020, holdMs = 140L) // Space
        vncClient.sendKeyClick(0xFF0D, holdMs = 140L) // Enter
        processManager.sendKeyViaQmp(listOf("spc"), holdTimeMs = 180)
        processManager.sendKeyViaQmp(listOf("ret"), holdTimeMs = 180)
        processManager.sendSerialText(" \r")
        processManager.appendLog("SYSTEM", "Dispatched Boot Key pulse (Space + Enter via USB HID, QMP & UEFI Serial)")
        _statusBanner.value = "Sent Boot Key pulse (Space + Enter via USB HID, QMP & Serial)"
    }

    fun sendVncText(text: String) {
        ensureVncConnectedIfVmRunning()
        vncClient.sendTextString(text)
    }

    fun sendSerialText(text: String) {
        processManager.sendSerialText(text)
    }

    fun sendVncCtrlAltDel() {
        ensureVncConnectedIfVmRunning()
        vncClient.sendCtrlAltDel()
        processManager.sendKeyViaQmp(listOf("ctrl", "alt", "delete"), holdTimeMs = 150)
    }

    fun clearConsoleLogs() {
        processManager.clearLogs()
    }

    fun copyCrashLogsToClipboard(context: Context) {
        val report = processManager.buildExportableCrashReport()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("SnapVM QEMU Diagnostic Report", report))
        _statusBanner.value = "Copied QEMU diagnostic & crash report to clipboard"
    }

    fun shareCrashLogs(context: Context) {
        val report = processManager.buildExportableCrashReport()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "SnapVM Studio QEMU Diagnostic Report")
            putExtra(Intent.EXTRA_TEXT, report)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export QEMU Logs").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    override fun onCleared() {
        super.onCleared()
        // Keep SnapVmRuntimeHost (QemuProcessManager & VncClient) alive so active VMs keep running in the background.
    }
}
