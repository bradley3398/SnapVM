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
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.engine.AdaptiveRefreshRateHelper
import com.example.engine.AndroidAudioInputBridge
import com.example.engine.AssetDownloadPhase
import com.example.engine.AudioLatencyMode
import com.example.engine.BenchmarkCardRenderer
import com.example.engine.BenchmarkFlexCardResult
import com.example.engine.CvbiImportProgress
import com.example.engine.DisplayShaderFilter
import com.example.engine.AppUpdateManager
import com.example.engine.AppUpdateUiState
import com.example.engine.ExternalDisplayHelper
import com.example.engine.ExternalDisplayInfo
import com.example.engine.FolderToIsoMaker
import com.example.engine.GamepadOverlayConfig
import com.example.engine.QemuGuestAgentClient
import com.example.engine.GuestSnapAndTextResult
import com.example.engine.GuestTextCaptureHelper
import com.example.engine.HardwareAutoRecommender
import com.example.engine.HostBatterySnapshot
import com.example.engine.HostGpuProbeResult
import com.example.engine.HostGuestShareServer
import com.example.engine.InstalledTurnipDriver
import com.example.engine.LanRemoteSessionState
import com.example.engine.LinuxCloudInitConfig
import com.example.engine.LinuxCloudInitGenerator
import com.example.engine.LiveUpdateProgressNotificationManager
import com.example.engine.LiveVmMp4Recorder
import com.example.engine.QemuCrashAnalyzer
import com.example.engine.QemuCrashDiagnosis
import com.example.engine.RecommendedVmHardware
import com.example.engine.RemoteHttpIsoProbeResult
import com.example.engine.RemoteHttpIsoValidator
import com.example.engine.SafStorageHelper
import com.example.engine.SharedFolderFileItem
import com.example.engine.SnapVmPackageManager
import com.example.engine.SnapVmRuntimeHost
import com.example.engine.SystemToolsRunner
import com.example.engine.TactileHapticsEngine
import com.example.engine.ThermalThrottleAction
import com.example.engine.ThermalThrottleGovernor
import com.example.engine.ThermalThrottleStatus
import com.example.engine.UsbOtgDeviceInfo
import com.example.engine.UsbOtgHelper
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
import com.example.engine.VulkanDriverManager
import com.example.engine.WebcamBridgeState
import com.example.engine.WindowsUnattendedConfig
import com.example.engine.WindowsUnattendedIsoGenerator
import com.example.ui.theme.OsVisualTheme
import com.example.widget.SnapVmPinnedWidget
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import java.util.concurrent.atomic.AtomicBoolean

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

data class CustomKeyMacro(
    val id: String,
    val label: String,
    val qcodes: List<String>
)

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
    private val secondaryProcessManager = SnapVmRuntimeHost.getSecondaryProcessManager(application)
    private val assetDownloadManager = VmAssetDownloadManager(application, viewModelScope)
    private val driverManager = VmDriverManager(application, viewModelScope)
    private val vncClient = SnapVmRuntimeHost.getVncClient()
    private val secondaryVncClient = SnapVmRuntimeHost.getSecondaryVncClient()
    private val shareServer = HostGuestShareServer(application)
    private val usbHelper = UsbOtgHelper(application)
    private val micBridge = AndroidAudioInputBridge(application, viewModelScope)
    private val liveRecorder = LiveVmMp4Recorder(application, viewModelScope)
    private val tactileHaptics = TactileHapticsEngine(application)
    private val displayManager = application.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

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

    // Dual-VM Slot 2 & Advanced Engine Flows
    private val _activeSlotIndex = MutableStateFlow(0)
    val activeSlotIndex: StateFlow<Int> = _activeSlotIndex.asStateFlow()
    val secondaryProcessState: StateFlow<QemuProcessState> = secondaryProcessManager.processState
    val secondaryActiveVmId: StateFlow<Int?> = secondaryProcessManager.activeVmId
    val secondaryActiveVmName: StateFlow<String?> = secondaryProcessManager.activeVmName
    val crashDiagnosis: StateFlow<QemuCrashDiagnosis?> = processManager.crashDiagnosis
    val audioVolume: StateFlow<Float> = processManager.audioVolume
    val audioLatencyMode: StateFlow<AudioLatencyMode> = processManager.audioLatencyMode
    val pttMicActive: StateFlow<Boolean> = processManager.pttMicActive
    val batteryState: StateFlow<HostBatterySnapshot> = processManager.batteryState
    val webcamState: StateFlow<WebcamBridgeState> = processManager.webcamState
    val lanStreamState: StateFlow<LanRemoteSessionState> = processManager.lanStreamState
    val nicLinkUp: StateFlow<Boolean> = processManager.nicLinkUp
    val hotPluggedUsbId: StateFlow<String?> = processManager.hotPluggedUsbId
    val bootElapsedMs: StateFlow<Long?> = processManager.bootElapsedMs
    val adBlockBlockedCount: StateFlow<Int> = processManager.adBlockBlockedCount
    val adBlockRunning: StateFlow<Boolean> = processManager.adBlockRunning
    val isRecordingVm: StateFlow<Boolean> = liveRecorder.isRecording
    val recordingElapsedSeconds: StateFlow<Long> = liveRecorder.elapsedSeconds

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

    val displayVncClient: VncClient
        get() = if (_activeSlotIndex.value == 1) secondaryVncClient else vncClient
    val vncConnectionState: StateFlow<VncConnectionState> = vncClient.connectionState
    val secondaryVncConnectionState: StateFlow<VncConnectionState> = secondaryVncClient.connectionState
    val vncFramebuffer: StateFlow<ImageBitmap?> = vncClient.framebuffer
    val secondaryVncFramebuffer: StateFlow<ImageBitmap?> = secondaryVncClient.framebuffer
    val vncCurrentFps: StateFlow<Int> = vncClient.currentFps
    val vncTargetFps: StateFlow<Int> = vncClient.targetFps
    val vncTurboVideoMode: StateFlow<Boolean> = vncClient.turboVideoMode
    val vncActiveButtonMask: StateFlow<Int> = vncClient.activeButtonMask
    val renderScale: StateFlow<Float> = vncClient.renderScale
    val isSandboxSession: StateFlow<Boolean> = processManager.isSandboxSession
    val activeVncSocketPath: StateFlow<String?> = processManager.activeVncSocketPath
    val audioStreaming: StateFlow<Boolean> = processManager.audioStreaming
    val audioMuted: StateFlow<Boolean> = processManager.audioMuted

    val shareServerRunning: StateFlow<Boolean> = shareServer.isRunning
    val shareServerPort: StateFlow<Int> = shareServer.listenPort
    val shareServerGuestUrl: StateFlow<String> = shareServer.guestHttpUrl
    val shareServerWebDavPath: StateFlow<String> = shareServer.guestWebDavPath
    val shareServerFiles: StateFlow<List<SharedFolderFileItem>> = shareServer.sharedFiles
    val shareServerStatus: StateFlow<String> = shareServer.statusText
    val shareServerRootLabel: StateFlow<String> = shareServer.activeRootLabel

    private val _usbDevices = MutableStateFlow<List<UsbOtgDeviceInfo>>(emptyList())
    val usbDevices: StateFlow<List<UsbOtgDeviceInfo>> = _usbDevices.asStateFlow()

    val micCapturing: StateFlow<Boolean> = micBridge.isCapturing
    val micLevel: StateFlow<Float> = micBridge.inputLevel

    private val _externalDisplays = MutableStateFlow<List<ExternalDisplayInfo>>(emptyList())
    val externalDisplays: StateFlow<List<ExternalDisplayInfo>> = _externalDisplays.asStateFlow()

    private val _isExternalDisplayProjected = MutableStateFlow(false)
    val isExternalDisplayProjected: StateFlow<Boolean> = _isExternalDisplayProjected.asStateFlow()

    private val _activeExternalDisplayId = MutableStateFlow<Int?>(null)
    val activeExternalDisplayId: StateFlow<Int?> = _activeExternalDisplayId.asStateFlow()

    // Infinity Pack & Master Upgrade StateFlows
    private val _displayShaderFilter = MutableStateFlow(
        DisplayShaderFilter.fromId(prefs.getString("display_shader_filter", DisplayShaderFilter.OFF.id))
    )
    val displayShaderFilter: StateFlow<DisplayShaderFilter> = _displayShaderFilter.asStateFlow()

    private val _arrSyncEnabled = MutableStateFlow(prefs.getBoolean("arr_sync_enabled", true))
    val arrSyncEnabled: StateFlow<Boolean> = _arrSyncEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(prefs.getBoolean("haptics_enabled", true))
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _autoSuspendOnLockEnabled = MutableStateFlow(prefs.getBoolean("auto_suspend_on_lock", false))
    val autoSuspendOnLockEnabled: StateFlow<Boolean> = _autoSuspendOnLockEnabled.asStateFlow()

    private val _kioskPinCode = MutableStateFlow(prefs.getString("kiosk_pin_code", "") ?: "")
    val kioskPinCode: StateFlow<String> = _kioskPinCode.asStateFlow()

    private val _kioskLocked = MutableStateFlow(false)
    val kioskLocked: StateFlow<Boolean> = _kioskLocked.asStateFlow()

    private val _activeMonitorIndex = MutableStateFlow(0)
    val activeMonitorIndex: StateFlow<Int> = _activeMonitorIndex.asStateFlow()

    private val _hostGpuProbe = MutableStateFlow(VulkanDriverManager.probeHostGpu())
    val hostGpuProbe: StateFlow<HostGpuProbeResult> = _hostGpuProbe.asStateFlow()

    private val _installedTurnipDrivers = MutableStateFlow<List<InstalledTurnipDriver>>(emptyList())
    val installedTurnipDrivers: StateFlow<List<InstalledTurnipDriver>> = _installedTurnipDrivers.asStateFlow()

    private val _activeTurnipDriverId = MutableStateFlow<String?>(VulkanDriverManager.getActiveDriverId(application))
    val activeTurnipDriverId: StateFlow<String?> = _activeTurnipDriverId.asStateFlow()

    private val _turnipTuDebugSysmem = MutableStateFlow(VulkanDriverManager.isTuDebugSysmemEnabled(application))
    val turnipTuDebugSysmem: StateFlow<Boolean> = _turnipTuDebugSysmem.asStateFlow()

    private val _turnipAutoInstallBusy = MutableStateFlow(false)
    val turnipAutoInstallBusy: StateFlow<Boolean> = _turnipAutoInstallBusy.asStateFlow()

    private val _turnipStatusMessage = MutableStateFlow<String?>(null)
    val turnipStatusMessage: StateFlow<String?> = _turnipStatusMessage.asStateFlow()

    private val _appUpdateState = MutableStateFlow(AppUpdateManager.initialState())
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private val _appUpdateAutoCheckEnabled = MutableStateFlow(prefs.getBoolean("app_update_auto_check", true))
    val appUpdateAutoCheckEnabled: StateFlow<Boolean> = _appUpdateAutoCheckEnabled.asStateFlow()

    private val _dismissedUpdateBannerTag = MutableStateFlow<String?>(null)
    val dismissedUpdateBannerTag: StateFlow<String?> = _dismissedUpdateBannerTag.asStateFlow()

    private val _lastOcrResult = MutableStateFlow<GuestSnapAndTextResult?>(null)
    val lastOcrResult: StateFlow<GuestSnapAndTextResult?> = _lastOcrResult.asStateFlow()

    private val _lastBenchmarkCard = MutableStateFlow<BenchmarkFlexCardResult?>(null)
    val lastBenchmarkCard: StateFlow<BenchmarkFlexCardResult?> = _lastBenchmarkCard.asStateFlow()

    private val _guestAgentStatus = MutableStateFlow<QemuGuestAgentClient.GuestAgentResult?>(null)
    val guestAgentStatus: StateFlow<QemuGuestAgentClient.GuestAgentResult?> = _guestAgentStatus.asStateFlow()

    private val _remoteIsoProbeResult = MutableStateFlow<RemoteHttpIsoProbeResult?>(null)
    val remoteIsoProbeResult: StateFlow<RemoteHttpIsoProbeResult?> = _remoteIsoProbeResult.asStateFlow()

    private val assetNotifJobs = java.util.concurrent.ConcurrentHashMap<VmAssetId, Job>()

    private val _box64RunnerOutput = MutableStateFlow<String?>(null)
    val box64RunnerOutput: StateFlow<String?> = _box64RunnerOutput.asStateFlow()

    private val _customMacros = MutableStateFlow<List<CustomKeyMacro>>(emptyList())
    val customMacros: StateFlow<List<CustomKeyMacro>> = _customMacros.asStateFlow()

    @Volatile
    private var capturedCursorX: Float = 400f

    @Volatile
    private var capturedCursorY: Float = 300f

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

    // Automated Thermal Throttling Preferences & Live Governor State
    private val _thermalThrottleEnabled = MutableStateFlow(
        prefs.getBoolean("thermal_throttle_enabled", true)
    )
    val thermalThrottleEnabled: StateFlow<Boolean> = _thermalThrottleEnabled.asStateFlow()

    private val _thermalThresholdC = MutableStateFlow(
        prefs.getFloat("thermal_threshold_c", ThermalThrottleGovernor.DEFAULT_THRESHOLD_C).coerceIn(35f, 55f)
    )
    val thermalThresholdC: StateFlow<Float> = _thermalThresholdC.asStateFlow()

    private val _thermalThrottleAction = MutableStateFlow(
        ThermalThrottleAction.fromId(prefs.getString("thermal_throttle_action", ThermalThrottleAction.REDUCE_BOTH.id))
    )
    val thermalThrottleAction: StateFlow<ThermalThrottleAction> = _thermalThrottleAction.asStateFlow()

    private val _thermalThrottledFps = MutableStateFlow(
        prefs.getInt("thermal_throttled_fps", ThermalThrottleGovernor.DEFAULT_THROTTLED_FPS).coerceIn(15, 60)
    )
    val thermalThrottledFps: StateFlow<Int> = _thermalThrottledFps.asStateFlow()

    private val _thermalThrottledVcpuCap = MutableStateFlow(
        prefs.getInt("thermal_throttled_vcpu_cap", ThermalThrottleGovernor.DEFAULT_THROTTLED_VCPU_CAP).coerceIn(1, 4)
    )
    val thermalThrottledVcpuCap: StateFlow<Int> = _thermalThrottledVcpuCap.asStateFlow()

    private var _preThrottleTargetFps: Int? = null
    private var _lastThermalTransitionMs: Long = 0L

    private val _thermalThrottleStatus = MutableStateFlow(
        ThermalThrottleStatus(
            enabled = _thermalThrottleEnabled.value,
            isThrottled = false,
            thresholdC = _thermalThresholdC.value,
            actionMode = _thermalThrottleAction.value,
            effectiveFps = prefs.getInt("default_target_fps", 120).coerceIn(15, 144),
            throttledVcpuCap = _thermalThrottledVcpuCap.value
        )
    )
    val thermalThrottleStatus: StateFlow<ThermalThrottleStatus> = _thermalThrottleStatus.asStateFlow()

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
        _customMacros.value = loadCustomMacrosFromPrefs()
        refreshExternalDisplays()
        refreshUsbDevices()
        registerDisplayListener()

        viewModelScope.launch(Dispatchers.IO) {
            if (_appUpdateAutoCheckEnabled.value) {
                checkForAppUpdates(userInitiated = false)
            }
            QemuFirmwareManager.ensureFirmwareExtracted(application)
            assetDownloadManager.refreshLocalAssetInventory()
            processManager.runPreFlightCheck()
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            _qemuFileInventory.value = QemuFirmwareManager.listAllExtractedQemuFiles(application)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(application)
            // Automatic GPU detection & zero-setup Adreno Turnip auto-installer
            val probe = VulkanDriverManager.probeHostGpu()
            _hostGpuProbe.value = probe
            val installedDrivers = VulkanDriverManager.listInstalledDrivers(application)
            _installedTurnipDrivers.value = installedDrivers
            _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(application)
            if (probe.family.supportsTurnip && installedDrivers.isEmpty() && !VulkanDriverManager.hasAttemptedAutoInstall(application)) {
                VulkanDriverManager.markAutoInstallAttempted(application)
                _turnipAutoInstallBusy.value = true
                _turnipStatusMessage.value = "Detected ${probe.rendererString} — fetching optimal Mesa Turnip..."
                val res = VulkanDriverManager.autoInstallBestTurnipDriver(application, probe.family)
                _turnipAutoInstallBusy.value = false
                _turnipStatusMessage.value = res.message
                _installedTurnipDrivers.value = VulkanDriverManager.listInstalledDrivers(application)
                _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(application)
            }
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
                val specs = procReader.readHostSpecs()
                _hostSpecs.value = specs

                val pid = processManager.activePid.value
                val vm = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
                val cores = vm?.cpuCores ?: specs.cpuCoreCount

                _processTelemetry.value = procReader.sampleProcessTelemetry(
                    pid = pid,
                    allocatedCores = cores,
                    previousHistory = _processTelemetry.value
                )
                evaluateThermalThrottling(specs, vm)
                delay(1000L)
            }
        }
    }

    @Synchronized
    private fun evaluateThermalThrottling(
        specs: HostSystemSpecs = _hostSpecs.value,
        activeVm: VirtualMachineEntity? = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
    ) {
        val enabled = _thermalThrottleEnabled.value
        val thresholdC = _thermalThresholdC.value
        val actionMode = _thermalThrottleAction.value
        val throttledFpsCap = _thermalThrottledFps.value
        val vcpuCap = _thermalThrottledVcpuCap.value
        val wasThrottled = _thermalThrottleStatus.value.isThrottled

        val shouldThrottle = ThermalThrottleGovernor.evaluateShouldThrottle(
            enabled = enabled,
            currentlyThrottled = wasThrottled,
            currentTempC = specs.batteryTempC,
            thresholdC = thresholdC,
            thermalStatusCode = specs.thermalStatusCode,
            batteryLevelPercent = specs.batteryPercent
        )

        val baseVcpus = activeVm?.cpuCores ?: 0
        val effectiveVcpus = if (shouldThrottle && actionMode != ThermalThrottleAction.REDUCE_FPS_ONLY && baseVcpus > 0) {
            ThermalThrottleGovernor.computeThrottledVcpuCount(baseVcpus, vcpuCap)
        } else {
            baseVcpus
        }

        if (!wasThrottled && shouldThrottle) {
            _lastThermalTransitionMs = System.currentTimeMillis()
            val savedNormalFps = prefs.getInt("default_target_fps", vncClient.targetFps.value).coerceIn(15, 144)
            _preThrottleTargetFps = savedNormalFps

            if (actionMode != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
                val cappedFps = ThermalThrottleGovernor.computeThrottledTargetFps(savedNormalFps, throttledFpsCap)
                vncClient.setTargetFps(cappedFps)
            }
            if (actionMode != ThermalThrottleAction.REDUCE_FPS_ONLY) {
                val pinRestore = activeVm?.pinPerformanceCores ?: _globalPinPerformanceCores.value
                processManager.applyThermalScheduling(throttled = true, pinBigCoresOnRestore = pinRestore)
            }

            val reason = ThermalThrottleGovernor.buildTriggerReason(
                currentTempC = specs.batteryTempC,
                thresholdC = thresholdC,
                thermalStatusCode = specs.thermalStatusCode,
                thermalStatusLabel = specs.thermalStatusLabel,
                batteryLevelPercent = specs.batteryPercent
            )
            _statusBanner.value = "Eco Guard Active: $reason -> ${actionMode.label}"
        } else if (wasThrottled && !shouldThrottle) {
            _lastThermalTransitionMs = System.currentTimeMillis()
            val restoreFps = _preThrottleTargetFps
                ?: prefs.getInt("default_target_fps", 120).coerceIn(15, 144)
            _preThrottleTargetFps = null
            vncClient.setTargetFps(restoreFps)

            val pinRestore = activeVm?.pinPerformanceCores ?: _globalPinPerformanceCores.value
            processManager.applyThermalScheduling(throttled = false, pinBigCoresOnRestore = pinRestore)

            _statusBanner.value = "Eco Guard Cleared (${String.format(java.util.Locale.US, "%.1f", specs.batteryTempC)}°C, ${specs.batteryPercent}%): restored ${restoreFps} FPS & normal vCPU clocks"
        } else if (shouldThrottle) {
            // Ensure active caps reflect setting edits immediately even while already throttled
            if (actionMode != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
                val baseFps = _preThrottleTargetFps ?: prefs.getInt("default_target_fps", vncClient.targetFps.value)
                val targetCap = ThermalThrottleGovernor.computeThrottledTargetFps(baseFps, throttledFpsCap)
                if (vncClient.targetFps.value > targetCap) {
                    vncClient.setTargetFps(targetCap)
                }
            }
        }

        val triggerReason = if (shouldThrottle) {
            ThermalThrottleGovernor.buildTriggerReason(
                currentTempC = specs.batteryTempC,
                thresholdC = thresholdC,
                thermalStatusCode = specs.thermalStatusCode,
                thermalStatusLabel = specs.thermalStatusLabel,
                batteryLevelPercent = specs.batteryPercent
            )
        } else {
            null
        }
        val batteryLow = specs.batteryPercent in 1..ThermalThrottleGovernor.DEFAULT_LOW_BATTERY_PERCENT

        _thermalThrottleStatus.value = ThermalThrottleStatus(
            enabled = enabled,
            isThrottled = shouldThrottle,
            triggerReason = triggerReason,
            currentTempC = specs.batteryTempC,
            thresholdC = thresholdC,
            thermalStatusLabel = specs.thermalStatusLabel,
            thermalStatusCode = specs.thermalStatusCode,
            batteryLevelPercent = specs.batteryPercent,
            batteryTriggered = batteryLow,
            actionMode = actionMode,
            originalFps = _preThrottleTargetFps,
            effectiveFps = vncClient.targetFps.value,
            throttledVcpuCap = vcpuCap,
            activeVmBaseVcpus = baseVcpus,
            activeVmEffectiveVcpus = effectiveVcpus,
            lastTransitionMs = _lastThermalTransitionMs
        )
    }

    fun setThermalThrottleEnabled(enabled: Boolean) {
        _thermalThrottleEnabled.value = enabled
        prefs.edit().putBoolean("thermal_throttle_enabled", enabled).apply()
        evaluateThermalThrottling()
        _statusBanner.value = if (enabled) {
            "Automated Thermal Throttling enabled (${_thermalThresholdC.value.toInt()}°C threshold)"
        } else {
            "Automated Thermal Throttling disabled"
        }
    }

    fun setThermalThresholdC(thresholdC: Float) {
        val clamped = thresholdC.coerceIn(35f, 55f)
        _thermalThresholdC.value = clamped
        prefs.edit().putFloat("thermal_threshold_c", clamped).apply()
        evaluateThermalThrottling()
        _statusBanner.value = "Thermal throttle threshold set to ${clamped.toInt()}°C"
    }

    fun setThermalThrottleAction(action: ThermalThrottleAction) {
        val prevAction = _thermalThrottleAction.value
        _thermalThrottleAction.value = action
        prefs.edit().putString("thermal_throttle_action", action.id).apply()
        if (_thermalThrottleStatus.value.isThrottled) {
            if (action == ThermalThrottleAction.REDUCE_VCPU_ONLY && prevAction != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
                val restoreFps = _preThrottleTargetFps ?: prefs.getInt("default_target_fps", 120)
                vncClient.setTargetFps(restoreFps)
            }
            val vm = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
            val pinRestore = vm?.pinPerformanceCores ?: _globalPinPerformanceCores.value
            if (action == ThermalThrottleAction.REDUCE_FPS_ONLY && prevAction != ThermalThrottleAction.REDUCE_FPS_ONLY) {
                processManager.applyThermalScheduling(throttled = false, pinBigCoresOnRestore = pinRestore)
            } else if (action != ThermalThrottleAction.REDUCE_FPS_ONLY) {
                processManager.applyThermalScheduling(throttled = true, pinBigCoresOnRestore = pinRestore)
            }
        }
        evaluateThermalThrottling()
        _statusBanner.value = "Thermal throttle action: ${action.label}"
    }

    fun setThermalThrottledFps(fps: Int) {
        val clamped = fps.coerceIn(15, 60)
        _thermalThrottledFps.value = clamped
        prefs.edit().putInt("thermal_throttled_fps", clamped).apply()
        if (_thermalThrottleStatus.value.isThrottled && _thermalThrottleAction.value != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
            val baseFps = _preThrottleTargetFps ?: prefs.getInt("default_target_fps", 120)
            vncClient.setTargetFps(ThermalThrottleGovernor.computeThrottledTargetFps(baseFps, clamped))
        }
        evaluateThermalThrottling()
        _statusBanner.value = "Throttled refresh target set to $clamped FPS"
    }

    fun setThermalThrottledVcpuCap(vcpuCap: Int) {
        val clamped = vcpuCap.coerceIn(1, 4)
        _thermalThrottledVcpuCap.value = clamped
        prefs.edit().putInt("thermal_throttled_vcpu_cap", clamped).apply()
        evaluateThermalThrottling()
        _statusBanner.value = "Throttled VM vCPU cap set to $clamped vCPU(s)"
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
        val modeUpper = mode.uppercase()
        val rdpHostPort = QemuCommandBuilder.rdpHostPortForDisplayPort(displayPort)
        val uriString = when (modeUpper) {
            QemuCommandBuilder.DISPLAY_SPICE -> "spice://127.0.0.1:${QemuCommandBuilder.spicePortForDisplayPort(displayPort)}"
            QemuCommandBuilder.DISPLAY_RDP -> "rdp://127.0.0.1:$rdpHostPort"
            else -> "vnc://127.0.0.1:$displayPort"
        }
        if (modeUpper == QemuCommandBuilder.DISPLAY_RDP) {
            try {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Windows 7 Aero RDP Endpoint", "127.0.0.1:$rdpHostPort"))
            } catch (_: Exception) {
            }
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if (modeUpper == QemuCommandBuilder.DISPLAY_RDP) {
                _statusBanner.value = "Opening $uriString (127.0.0.1:$rdpHostPort copied to clipboard for Aero 60 FPS)"
            }
        } catch (_: Exception) {
            val hint = when (modeUpper) {
                QemuCommandBuilder.DISPLAY_SPICE -> "Install aSPICE and connect to $uriString"
                QemuCommandBuilder.DISPLAY_RDP ->
                    "Copied 127.0.0.1:$rdpHostPort to clipboard — paste into Microsoft Remote Desktop / Windows App / aRDP for 60 FPS Aero Glass"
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

    fun exportVmConfigPackage(
        vm: VirtualMachineEntity,
        includeDiskImage: Boolean = false,
        safDestinationUri: Uri? = null
    ) {
        val app = getApplication<Application>()
        val taskId = "export_${vm.id}_${System.currentTimeMillis()}"
        val cancelFlag = AtomicBoolean(false)
        LiveUpdateProgressNotificationManager.registerCancelHandler(taskId) { cancelFlag.set(true) }
        LiveUpdateProgressNotificationManager.postProgress(
            context = app,
            taskId = taskId,
            title = "Exporting ${vm.name}.snapvm",
            detail = if (includeDiskImage) "Bundling config + virtual disk..." else "Bundling config + NVRAM...",
            progressPercent = 0
        )
        viewModelScope.launch(Dispatchers.IO) {
            val result = SnapVmPackageManager.exportVmPackage(
                context = app,
                vm = vm,
                includeDiskImage = includeDiskImage,
                safDestinationUri = safDestinationUri,
                onProgress = { pct, msg ->
                    LiveUpdateProgressNotificationManager.postProgress(
                        context = app,
                        taskId = taskId,
                        title = "Exporting ${vm.name}.snapvm",
                        detail = msg,
                        progressPercent = pct
                    )
                },
                cancelFlag = cancelFlag
            )
            if (result.success) {
                val nvramNote = if (result.includedNvram) " + vars.fd NVRAM" else ""
                val diskNote = if (result.includedDisk) " + disk" else ""
                val msg = "Exported '${result.fileName}'$nvramNote$diskNote -> ${result.displayPath}"
                LiveUpdateProgressNotificationManager.postCompleted(app, taskId, "Export Complete", msg, true)
                _statusBanner.value = msg
            } else {
                val err = result.error ?: "Failed to export .snapvm package"
                LiveUpdateProgressNotificationManager.postCompleted(app, taskId, "Export Stopped", err, false)
                _statusBanner.value = err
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
        val clamped = fps.coerceIn(15, 144)
        prefs.edit().putInt("default_target_fps", clamped).apply()
        if (_thermalThrottleStatus.value.isThrottled && _thermalThrottleAction.value != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
            _preThrottleTargetFps = clamped
            val capped = ThermalThrottleGovernor.computeThrottledTargetFps(clamped, _thermalThrottledFps.value)
            vncClient.setTargetFps(capped)
            _statusBanner.value = "Saved $clamped FPS (currently capped at $capped FPS by Thermal Throttle)"
        } else {
            vncClient.setTargetFps(clamped)
            _statusBanner.value = "Display performance target set to $clamped FPS"
        }
    }

    fun setTurboVideoSetting(enabled: Boolean) {
        vncClient.setTurboVideoMode(enabled)
        prefs.edit().putBoolean("default_turbo_video", enabled).apply()
        _statusBanner.value = if (enabled) "Enabled 16-bit RGB565 Turbo Video" else "Enabled 32-bit TrueColor ARGB"
    }

    fun setToolsHubSection(sectionIndex: Int) {
        _toolsHubSection.value = sectionIndex.coerceIn(0, 5)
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
        val app = getApplication<Application>()
        val taskId = "asset_${assetId.name}"
        assetNotifJobs.remove(assetId)?.cancel()
        LiveUpdateProgressNotificationManager.registerCancelHandler(taskId) { cancelVmAssetDownload(assetId) }
        LiveUpdateProgressNotificationManager.postProgress(
            context = app,
            taskId = taskId,
            title = "Downloading ${assetId.fileName}",
            detail = "Connecting...",
            progressPercent = 0
        )
        assetNotifJobs[assetId] = viewModelScope.launch(Dispatchers.IO) {
            var lastPct = -1
            managedAssets.collect { map ->
                val st = map[assetId] ?: return@collect
                when (st.phase) {
                    AssetDownloadPhase.DOWNLOADING, AssetDownloadPhase.VERIFYING_SHA256 -> {
                        val pct = (st.progressFraction * 100f).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            val detail = if (st.phase == AssetDownloadPhase.VERIFYING_SHA256) {
                                "Verifying SHA-256..."
                            } else {
                                "$pct% (${st.downloadedBytes / (1024 * 1024)} MB)"
                            }
                            LiveUpdateProgressNotificationManager.postProgress(
                                context = app,
                                taskId = taskId,
                                title = "Downloading ${assetId.fileName}",
                                detail = detail,
                                progressPercent = pct
                            )
                        }
                    }
                    AssetDownloadPhase.PAUSED -> {
                        LiveUpdateProgressNotificationManager.postCompleted(
                            app, taskId, "Download Paused", "${assetId.fileName} paused (resumable)", false
                        )
                        assetNotifJobs.remove(assetId)?.cancel()
                    }
                    AssetDownloadPhase.VERIFIED_READY -> {
                        LiveUpdateProgressNotificationManager.postCompleted(
                            app, taskId, "Download Verified", "${assetId.fileName} ready for VM creation", true
                        )
                        assetNotifJobs.remove(assetId)?.cancel()
                    }
                    AssetDownloadPhase.ERROR -> {
                        LiveUpdateProgressNotificationManager.postCompleted(
                            app, taskId, "Download Failed", st.errorMessage ?: "Network error", false
                        )
                        assetNotifJobs.remove(assetId)?.cancel()
                    }
                    else -> Unit
                }
            }
        }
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

    fun pauseVmAssetDownload(assetId: VmAssetId) {
        assetDownloadManager.pauseDownload(assetId)
        _statusBanner.value = "Paused download for ${assetId.fileName} (tap Resume anytime)"
    }

    fun cancelVmAssetDownload(assetId: VmAssetId) {
        assetNotifJobs.remove(assetId)?.cancel()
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
        encryptedLuks: Boolean = false,
        luksPassphrase: String? = null,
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
                targetDirectoryTreeUri = targetDirectoryUri,
                encryptedLuks = encryptedLuks,
                luksPassphrase = luksPassphrase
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

    fun createLinkedCloneLocalDisk(basePath: String, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, res) = diskCreator.createLinkedCloneDisk(basePath, newName)
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            val msg = if (ok && res != null) res.commandOutput else "Linked QCOW2 clone failed"
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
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
        val app = getApplication<Application>()
        val taskId = "convert_${path.hashCode()}"
        val cancelFlag = AtomicBoolean(false)
        val fileName = java.io.File(path).name
        LiveUpdateProgressNotificationManager.registerCancelHandler(taskId) { cancelFlag.set(true) }
        LiveUpdateProgressNotificationManager.postProgress(
            app, taskId, "Converting $fileName", "Starting qemu-img convert -> .$targetFormat", 0
        )
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.convertVirtualDisk(
                sourcePath = path,
                targetFormat = targetFormat,
                onProgress = { pct, detail ->
                    LiveUpdateProgressNotificationManager.postProgress(
                        app, taskId, "Converting $fileName", detail, pct
                    )
                },
                cancelFlag = cancelFlag
            )
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            LiveUpdateProgressNotificationManager.postCompleted(app, taskId, "Disk Conversion", msg, ok)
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
        val app = getApplication<Application>()
        val taskId = "compact_${path.hashCode()}"
        val cancelFlag = AtomicBoolean(false)
        val fileName = java.io.File(path).name
        _statusBanner.value = "Compacting QCOW2 disk safely via qemu-img convert (temp file + verify)..."
        LiveUpdateProgressNotificationManager.registerCancelHandler(taskId) { cancelFlag.set(true) }
        LiveUpdateProgressNotificationManager.postProgress(
            app, taskId, "Compacting $fileName", "Staging compacted QCOW2...", 0
        )
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.compactQcow2Disk(
                diskPath = path,
                onProgress = { pct, detail ->
                    LiveUpdateProgressNotificationManager.postProgress(
                        app, taskId, "Compacting $fileName", detail, pct
                    )
                },
                cancelFlag = cancelFlag
            )
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            LiveUpdateProgressNotificationManager.postCompleted(app, taskId, "QCOW2 Compaction", msg, ok)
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
        l2CacheSizeMb: Int = 0,
        displayRenderScale: Float = 1.0f,
        useUnixSocketVnc: Boolean = true,
        autoWarmResumeEnabled: Boolean = true,
        micPassthroughEnabled: Boolean = false,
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
                l2CacheSizeMb = l2CacheSizeMb,
                displayRenderScale = displayRenderScale,
                useUnixSocketVnc = useUnixSocketVnc,
                autoWarmResumeEnabled = autoWarmResumeEnabled,
                micPassthroughEnabled = micPassthroughEnabled,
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

    fun cloneVm(vm: VirtualMachineEntity, linkedClone: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val baseFileName = vm.primaryImageName.substringBeforeLast('.').ifBlank { "vm_disk" }
            val stamp = (System.currentTimeMillis() / 1000L) % 100000L
            val targetName = "${baseFileName}_${if (linkedClone) "linked" else "clone"}_$stamp"
            val srcUri = vm.primaryImageUri
            val localFile = srcUri.takeIf { it.isNotBlank() && !it.startsWith("content://") }?.let { java.io.File(it) }
            var newImageUri = srcUri
            var newImageName = vm.primaryImageName
            var newImageFormat = vm.primaryImageFormat
            var cloneNote = "config clone"

            if (localFile != null && localFile.exists() && localFile.isFile) {
                val (ok, createdResult) = if (linkedClone) {
                    diskCreator.createLinkedCloneDisk(
                        baseDiskPath = localFile.absolutePath,
                        newDiskName = targetName
                    )
                } else {
                    diskCreator.cloneStandaloneDisk(
                        baseDiskPath = localFile.absolutePath,
                        newDiskName = targetName
                    )
                }
                if (ok && createdResult != null) {
                    val clonedFile = createdResult.file
                    newImageUri = clonedFile.absolutePath
                    newImageName = clonedFile.name
                    newImageFormat = createdResult.info.detectedFormat.ifBlank { "QCOW2" }
                    cloneNote = if (linkedClone) "linked QCOW2 clone" else "full independent QCOW2 clone"
                    _createdLocalDisks.value = diskCreator.listCreatedDisks()
                } else {
                    processManager.appendLog("SYSTEM", "[CLONE] Disk clone fallback (using source disk reference)")
                }
            }

            val cloned = vm.copy(
                id = 0,
                name = "${vm.name} (${if (linkedClone) "Linked" else "Clone"})",
                primaryImageUri = newImageUri,
                primaryImageName = newImageName,
                primaryImageFormat = newImageFormat,
                warmBootSnapshotTag = "",
                displayPort = (vm.displayPort + 1).coerceAtMost(65535),
                createdAt = System.currentTimeMillis()
            )
            repository.insertVm(cloned)
            _statusBanner.value = "Cloned '${vm.name}' -> '${cloned.name}' ($cloneNote, port :${cloned.displayPort})"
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

    fun launchVm(
        vm: VirtualMachineEntity,
        bypassWarmBoot: Boolean = false,
        sandboxSnapshotMode: Boolean = false,
        luksPassphrase: String? = null
    ) {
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
        val speedTarget = if (_globalSpeedOverrideEnabled.value) {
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
        val thermalStatus = _thermalThrottleStatus.value
        val launchTarget = ThermalThrottleGovernor.applyThermalOverrideToVmForLaunch(
            vm = speedTarget,
            isThrottled = thermalStatus.isThrottled,
            actionMode = thermalStatus.actionMode,
            throttledVcpuCap = thermalStatus.throttledVcpuCap
        )
        val launchFps = if (thermalStatus.isThrottled && thermalStatus.actionMode != ThermalThrottleAction.REDUCE_VCPU_ONLY) {
            _preThrottleTargetFps = effectiveFps
            ThermalThrottleGovernor.computeThrottledTargetFps(effectiveFps, _thermalThrottledFps.value)
        } else {
            effectiveFps
        }
        _activeSlotIndex.value = 0
        _activeMonitorIndex.value = 0
        if (_hapticsEnabled.value) {
            tactileHaptics.performVmBootPulse()
        }
        vncClient.setTargetFps(launchFps)
        vncClient.setTurboVideoMode(effectiveTurboVideo)
        vncClient.setRenderScale(launchTarget.displayRenderScale)
        processManager.setAudioMuted(_startVmsMuted.value)
        processManager.launchVm(
            vm = launchTarget,
            bypassWarmBoot = bypassWarmBoot,
            sandboxSnapshotMode = sandboxSnapshotMode,
            luksPassphrase = luksPassphrase
        )
        _selectedTab.value = AppTab.DISPLAY_CONSOLE
        _isImmersiveFullscreen.value = _autoFullscreenOnLaunch.value
        when {
            sandboxSnapshotMode ->
                _statusBanner.value = "Sandbox Boot (-snapshot): changes to '${launchTarget.name}' will not be saved"
            launchTarget.cpuCores < speedTarget.cpuCores || launchFps < effectiveFps ->
                _statusBanner.value = "Eco Guard boot: ${launchTarget.cpuCores} vCPU(s), $launchFps FPS (${String.format(java.util.Locale.US, "%.1f", thermalStatus.currentTempC)}°C, ${thermalStatus.batteryLevelPercent}%)"
        }
        viewModelScope.launch(Dispatchers.IO) {
            SnapVmPinnedWidget.refreshAll(getApplication())
            delay(100L)
            val state = processManager.processState.value
            if (state != QemuProcessState.ERROR &&
                state != QemuProcessState.STOPPED
            ) {
                val unixSockPath = processManager.activeVncSocketPath.value
                if (!unixSockPath.isNullOrBlank()) {
                    vncClient.connectUnix(
                        socketPath = unixSockPath,
                        fallbackHost = "127.0.0.1",
                        fallbackPort = launchTarget.displayPort,
                        retryDurationMs = 12000L
                    )
                } else {
                    vncClient.connect("127.0.0.1", launchTarget.displayPort, retryDurationMs = 12000L)
                }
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

    /**
     * 1-tap downloads the official signed Red Hat QXL display driver for the active Windows VM
     * (`qxl_w7_x64.zip` ~150 KB on Win7 x64, `qxl_w7_x86.zip` ~140 KB on 32-bit, or `qxl-wddm-dod-0.21.exe`
     * on Win8/10/11), auto-extracts `qxl.inf` + `qxl.sys` + `qxldd.dll` onto the CD root with an
     * auto-elevating `Install_Drivers.bat` (`pnputil -i -a`), and live hot-mounts the ISO via QMP.
     */
    fun mountQuickQxlDriverIsoForVm(vm: VirtualMachineEntity? = null) {
        val targetVm = vm
            ?: virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: virtualMachines.value.firstOrNull()
        if (targetVm == null) {
            _statusBanner.value = "Select a Windows VM first to mount the QXL Display Driver ISO"
            return
        }
        val pkg = driverManager.quickQxlDriverPackageForVm(targetVm)
        _statusBanner.value = "Downloading '${pkg.title}' (${pkg.approxSizeLabel}) & building QXL Driver ISO..."
        driverManager.downloadAndAutoPackageDriver(targetVm, pkg) { isoFile, summary ->
            attachPackagedDriverIsoToVm(
                targetVm,
                isoFile,
                "$summary — Open CD Drive in Windows and run Install_Drivers.bat to install Red Hat QXL!"
            )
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
        val vncSock = if (vm.displayBackend.equals(QemuCommandBuilder.DISPLAY_VNC, true) && vm.useUnixSocketVnc) {
            "${app.filesDir.absolutePath}/vnc/vnc_vm_${vm.id}.sock"
        } else {
            null
        }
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
            qemuCapabilities = status.capabilities,
            vncUnixSocketPath = vncSock,
            loadVmTag = if (vm.autoWarmResumeEnabled) vm.warmBootSnapshotTag else null,
            sandboxSnapshotMode = false
        )
        return plan.commandArgs.joinToString(" ")
    }

    fun connectVnc(port: Int = 5900, preserveLastFrame: Boolean = false) {
        val unixSockPath = processManager.activeVncSocketPath.value
        if (!unixSockPath.isNullOrBlank()) {
            vncClient.connectUnix(
                socketPath = unixSockPath,
                fallbackHost = "127.0.0.1",
                fallbackPort = port,
                retryDurationMs = 10000L,
                preserveLastFrame = preserveLastFrame
            )
        } else {
            vncClient.connect("127.0.0.1", port, retryDurationMs = 10000L, preserveLastFrame = preserveLastFrame)
        }
    }

    fun ensureVncConnectedIfVmRunning() {
        val state = processManager.processState.value
        val vm = virtualMachines.value.firstOrNull { it.id == processManager.activeVmId.value }
        if ((state == QemuProcessState.RUNNING || state == QemuProcessState.STARTING) &&
            vm != null
        ) {
            val vncState = vncClient.connectionState.value
            if (vncState is VncConnectionState.Disconnected || vncState is VncConnectionState.Error) {
                val unixSockPath = processManager.activeVncSocketPath.value
                if (!unixSockPath.isNullOrBlank()) {
                    vncClient.connectUnix(unixSockPath, "127.0.0.1", vm.displayPort, retryDurationMs = 5000L, preserveLastFrame = true)
                } else {
                    vncClient.connect("127.0.0.1", vm.displayPort, retryDurationMs = 5000L, preserveLastFrame = true)
                }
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

    // ==================== v2.0 Power Tools, Warm-Boot, Share Server, USB/Mic, External Display ====================

    fun saveWarmBootAndExit(vm: VirtualMachineEntity? = null) {
        val target = vm
            ?: virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: return
        val tag = "warm_vm_${target.id}"
        _statusBanner.value = "Freezing RAM & CPU state to '$tag'..."
        processManager.saveWarmStateAndQuit(tag) { res ->
            if (res.success) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.updateVm(target.copy(warmBootSnapshotTag = tag, autoWarmResumeEnabled = true))
                }
                _statusBanner.value = "Saved Warm-Boot state ('$tag') — next boot resumes in ~3s!"
            } else {
                _statusBanner.value = "Warm-Boot save failed: ${res.message}"
            }
        }
    }

    fun clearWarmBootTag(vm: VirtualMachineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateVm(vm.copy(warmBootSnapshotTag = ""))
            _statusBanner.value = "Cleared saved Warm-Boot checkpoint for '${vm.name}'"
        }
    }

    fun setRenderScale(scale: Float) {
        val clamped = if (scale < 0.9f) 0.75f else 1.0f
        vncClient.setRenderScale(clamped)
        val activeVm = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
        if (activeVm != null) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.updateVm(activeVm.copy(displayRenderScale = clamped))
            }
        }
        _statusBanner.value = if (clamped < 1.0f) {
            "Surface Render Scale: 0.75x HWC Perf Upscale"
        } else {
            "Surface Render Scale: 1.0x Native Pixel Crispness"
        }
    }

    fun launchVmById(vmId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val vm = virtualMachines.value.firstOrNull { it.id == vmId }
                ?: AppDatabase.getDatabase(getApplication()).virtualMachineDao().getVmById(vmId)
            if (vm != null) {
                withContext(Dispatchers.Main) {
                    launchVm(vm)
                }
            } else {
                _statusBanner.value = "Pinned VM (#$vmId) was not found"
            }
        }
    }

    fun pinVmShortcutToHome(context: Context, vm: VirtualMachineEntity) {
        try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                _statusBanner.value = "Home launcher does not support pinning shortcuts"
                return
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_LAUNCH_PINNED_VM
                putExtra(MainActivity.EXTRA_LAUNCH_VM_ID, vm.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val shortcut = ShortcutInfoCompat.Builder(context, "snapvm_vm_${vm.id}")
                .setShortLabel(vm.name.take(18).ifBlank { "SnapVM" })
                .setLongLabel("Launch ${vm.name}")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build()
            val ok = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            _statusBanner.value = if (ok) {
                "Pin shortcut requested for '${vm.name}'"
            } else {
                "Unable to request Home Screen shortcut"
            }
        } catch (e: Exception) {
            _statusBanner.value = "Pin shortcut failed: ${e.message}"
        }
    }

    fun convertVmDiskAndAttach(vm: VirtualMachineEntity, targetFormat: String) {
        val rawPath = vm.primaryImageUri
        if (rawPath.isBlank() || rawPath.startsWith("content://")) {
            _statusBanner.value = "Select a local virtual disk or copy to filesDir/disks first to convert format"
            return
        }
        val app = getApplication<Application>()
        val taskId = "convert_vm_${vm.id}_${System.currentTimeMillis()}"
        val cancelFlag = AtomicBoolean(false)
        _statusBanner.value = "Converting '${vm.primaryImageName}' -> .$targetFormat via qemu-img..."
        LiveUpdateProgressNotificationManager.registerCancelHandler(taskId) { cancelFlag.set(true) }
        LiveUpdateProgressNotificationManager.postProgress(
            app, taskId, "Converting ${vm.primaryImageName}", "Starting conversion -> .$targetFormat", 0
        )
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = diskCreator.convertVirtualDisk(
                sourcePath = rawPath,
                targetFormat = targetFormat,
                onProgress = { pct, detail ->
                    LiveUpdateProgressNotificationManager.postProgress(
                        app, taskId, "Converting ${vm.primaryImageName}", detail, pct
                    )
                },
                cancelFlag = cancelFlag
            )
            _createdLocalDisks.value = diskCreator.listCreatedDisks()
            if (ok) {
                val srcFile = java.io.File(rawPath)
                val outName = srcFile.nameWithoutExtension + "_converted." + targetFormat.lowercase()
                val outFile = java.io.File(srcFile.parentFile ?: diskCreator.getDisksDirectory(), outName)
                if (outFile.exists()) {
                    val info = diskParser.inspectFile(outFile)
                    repository.updateVm(
                        vm.copy(
                            primaryImageUri = outFile.absolutePath,
                            primaryImageName = outFile.name,
                            primaryImageFormat = info.detectedFormat,
                            primaryImageSizeBytes = info.virtualSizeBytes.coerceAtLeast(info.physicalSizeBytes),
                            warmBootSnapshotTag = ""
                        )
                    )
                }
            }
            LiveUpdateProgressNotificationManager.postCompleted(app, taskId, "Disk Conversion", msg, ok)
            processManager.appendLog(if (ok) "SYSTEM" else "STDERR", msg)
            _statusBanner.value = msg
        }
    }

    fun startShareServer(rootPathOrTreeUri: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val activeVmFolder = virtualMachines.value.firstOrNull { it.id == activeVmId.value }?.sharedFolderUri
            val chosen = rootPathOrTreeUri ?: activeVmFolder
            val res = shareServer.start(chosen)
            res.onSuccess { port ->
                processManager.appendLog(
                    "SYSTEM",
                    "[SHARE] HTTP/WebDAV active: http://10.0.2.2:$port & \\\\10.0.2.2@$port\\DavWWWRoot"
                )
                _statusBanner.value = "Share Server live on guest http://10.0.2.2:$port"
            }.onFailure { err ->
                _statusBanner.value = "Share Server failed: ${err.message}"
            }
        }
    }

    fun stopShareServer() {
        shareServer.stop()
        _statusBanner.value = "Host-to-Guest Share Server stopped"
    }

    fun refreshShareServerFiles() {
        shareServer.refreshFiles()
    }

    fun uploadUriToShareServer(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val (name, _) = safHelper.queryUriDisplayNameAndSize(uri)
            val bytes = try {
                app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
            if (bytes == null) {
                _statusBanner.value = "Unable to read '$name' for shared folder upload"
                return@launch
            }
            if (!shareServer.isRunning.value) {
                shareServer.start(null)
            }
            shareServer.writeHostFile(name, bytes).onSuccess { savedName ->
                _statusBanner.value = "Copied '$savedName' to Shared Folder -> ${shareServer.guestHttpUrl.value}"
            }.onFailure { err ->
                _statusBanner.value = "Share upload failed: ${err.message}"
            }
        }
    }

    fun deleteShareServerFile(relativePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            shareServer.deleteHostFile(relativePath)
        }
    }

    fun refreshUsbDevices() {
        _usbDevices.value = usbHelper.enumerateDevices()
    }

    fun requestUsbPermission(deviceId: Int) {
        val granted = usbHelper.requestPermissionForDevice(deviceId) { dev, allowed ->
            refreshUsbDevices()
            _statusBanner.value = if (allowed) {
                "USB OTG authorized: ${dev.displayLabel}"
            } else {
                "USB permission denied for ${dev.displayLabel}"
            }
        }
        if (granted) {
            refreshUsbDevices()
        }
    }

    fun setMicPassthrough(enabled: Boolean) {
        if (enabled) {
            val ok = micBridge.startCapture()
            if (ok) {
                processManager.appendLog("SYSTEM", "[MIC] Started 16kHz PCM microphone capture bridge")
                _statusBanner.value = "Host microphone bridge active (16kHz PCM)"
            } else {
                _statusBanner.value = "Microphone capture requires RECORD_AUDIO permission"
            }
        } else {
            micBridge.stopCapture()
            _statusBanner.value = "Host microphone bridge stopped"
        }
    }

    fun runBox64QuickElf(binaryPath: String, argsString: String = "") {
        val app = getApplication<Application>()
        val cleanPath = binaryPath.trim()
        if (cleanPath.isBlank()) {
            _statusBanner.value = "Enter a Linux ELF path to test Box64 / QEMU-User"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val output = SystemToolsRunner.runBox64OrQemuUserBinary(
                context = app,
                preferBox64 = true,
                targetElfPath = cleanPath,
                extraArgs = argsString
            )
            _box64RunnerOutput.value = output
            processManager.appendLog("SYSTEM", "[USER-BIN] $output")
            _statusBanner.value = "Executed ${java.io.File(cleanPath).name}"
        }
    }

    private fun registerDisplayListener() {
        displayManager?.registerDisplayListener(object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = refreshExternalDisplays()
            override fun onDisplayRemoved(displayId: Int) = refreshExternalDisplays()
            override fun onDisplayChanged(displayId: Int) = refreshExternalDisplays()
        }, Handler(Looper.getMainLooper()))
    }

    fun refreshExternalDisplays() {
        val app = getApplication<Application>()
        val list = ExternalDisplayHelper.listExternalDisplays(app)
        _externalDisplays.value = list
        if (list.isEmpty() && _isExternalDisplayProjected.value) {
            _isExternalDisplayProjected.value = false
            _activeExternalDisplayId.value = null
        }
    }

    fun toggleExternalDisplayProjection(targetDisplayId: Int? = null) {
        val displays = ExternalDisplayHelper.listExternalDisplays(getApplication())
        _externalDisplays.value = displays
        if (_isExternalDisplayProjected.value) {
            _isExternalDisplayProjected.value = false
            _activeExternalDisplayId.value = null
            _statusBanner.value = "Returned VM display to phone screen"
            return
        }
        val chosen = displays.firstOrNull { targetDisplayId == null || it.displayId == targetDisplayId }
        if (chosen == null) {
            _statusBanner.value = "Connect a USB-C / HDMI or wireless external display first"
            return
        }
        _activeExternalDisplayId.value = chosen.displayId
        _isExternalDisplayProjected.value = true
        _cursorMode.value = CursorInputMode.TRACKPAD_RELATIVE
        _statusBanner.value = "Projected VM display to '${chosen.name}' — phone is now a Touchpad"
    }

    fun sendRelativePointerDelta(dx: Float, dy: Float, buttonMask: Int) {
        val (fbW, fbH) = vncClient.currentFramebufferSize()
        if (fbW <= 0 || fbH <= 0) return
        capturedCursorX = (capturedCursorX + dx * 1.15f).coerceIn(0f, (fbW - 1).toFloat())
        capturedCursorY = (capturedCursorY + dy * 1.15f).coerceIn(0f, (fbH - 1).toFloat())
        vncClient.sendPointerEvent(buttonMask, capturedCursorX.toInt(), capturedCursorY.toInt())
    }

    fun addCustomMacro(label: String, rawCombo: String) {
        val cleanLabel = label.trim()
        val qcodes = rawCombo.trim()
            .split(Regex("[+,\\s]+"))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (cleanLabel.isEmpty() || qcodes.isEmpty()) return
        val newMacro = CustomKeyMacro(
            id = "macro_${System.currentTimeMillis()}",
            label = cleanLabel,
            qcodes = qcodes
        )
        val updated = _customMacros.value + newMacro
        _customMacros.value = updated
        saveCustomMacrosToPrefs(updated)
        _statusBanner.value = "Saved custom macro '$cleanLabel' (${qcodes.joinToString("+")})"
    }

    fun deleteCustomMacro(macroId: String) {
        val updated = _customMacros.value.filterNot { it.id == macroId }
        _customMacros.value = updated
        saveCustomMacrosToPrefs(updated)
    }

    fun sendCustomMacro(macro: CustomKeyMacro) {
        ensureVncConnectedIfVmRunning()
        processManager.sendKeyViaQmp(macro.qcodes, holdTimeMs = 150) { res ->
            if (!res.success && macro.qcodes.isNotEmpty()) {
                val lastKey = macro.qcodes.last()
                val sym = when (lastKey) {
                    "ret", "enter" -> 0xFF0D
                    "esc" -> 0xFF1B
                    "tab" -> 0xFF09
                    "spc", "space" -> 0x0020
                    "delete", "del" -> 0xFFFF
                    else -> if (lastKey.length == 1) lastKey[0].code else 0x0020
                }
                val ctrl = macro.qcodes.any { it.contains("ctrl") }
                val alt = macro.qcodes.any { it.contains("alt") }
                val shift = macro.qcodes.any { it.contains("shift") }
                val win = macro.qcodes.any { it.contains("meta") || it == "win" || it == "super" }
                vncClient.sendKeyClick(sym, ctrl = ctrl, alt = alt, shift = shift, superWin = win)
            }
        }
        _statusBanner.value = "Sent macro: ${macro.label}"
    }

    private fun loadCustomMacrosFromPrefs(): List<CustomKeyMacro> {
        val raw = prefs.getString("custom_key_macros_json", null)
        if (raw.isNullOrBlank()) {
            return listOf(
                CustomKeyMacro("builtin_taskmgr", "Task Mgr", listOf("ctrl", "shift", "esc")),
                CustomKeyMacro("builtin_alttab", "Alt+Tab", listOf("alt", "tab")),
                CustomKeyMacro("builtin_winx", "Win+X", listOf("meta_l", "x")),
                CustomKeyMacro("builtin_winr", "Run (Win+R)", listOf("meta_l", "r"))
            )
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val codesArr = obj.optJSONArray("qcodes") ?: JSONArray()
                val codes = (0 until codesArr.length()).mapNotNull { j -> codesArr.optString(j).takeIf { it.isNotBlank() } }
                CustomKeyMacro(
                    id = obj.optString("id"),
                    label = obj.optString("label"),
                    qcodes = codes
                ).takeIf { it.id.isNotBlank() && it.label.isNotBlank() && it.qcodes.isNotEmpty() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustomMacrosToPrefs(list: List<CustomKeyMacro>) {
        val arr = JSONArray()
        list.forEach { macro ->
            val obj = JSONObject()
            obj.put("id", macro.id)
            obj.put("label", macro.label)
            val codes = JSONArray()
            macro.qcodes.forEach { codes.put(it) }
            obj.put("qcodes", codes)
            arr.put(obj)
        }
        prefs.edit().putString("custom_key_macros_json", arr.toString()).apply()
    }

    // ==================== SnapVM Studio v2.0 Final Master Upgrade & Infinity Pack ====================

    fun setDisplayShaderFilter(filter: DisplayShaderFilter) {
        _displayShaderFilter.value = filter
        prefs.edit().putString("display_shader_filter", filter.id).apply()
        _statusBanner.value = "Display Filter: ${filter.label}"
    }

    fun setArrSyncEnabled(enabled: Boolean) {
        _arrSyncEnabled.value = enabled
        prefs.edit().putBoolean("arr_sync_enabled", enabled).apply()
        _statusBanner.value = if (enabled) "Adaptive Refresh Rate (ARR) Sync enabled" else "Adaptive Refresh Rate Sync disabled"
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        prefs.edit().putBoolean("haptics_enabled", enabled).apply()
        if (enabled) tactileHaptics.performKeyClick()
        _statusBanner.value = if (enabled) "Tactile Haptic Feedback enabled" else "Tactile Haptic Feedback muted"
    }

    fun triggerKeyHaptic() {
        if (_hapticsEnabled.value) tactileHaptics.performKeyClick()
    }

    fun triggerGamepadHaptic(heavy: Boolean = false) {
        if (_hapticsEnabled.value) tactileHaptics.performGamepadTrigger(heavy)
    }

    fun setAutoSuspendOnLockEnabled(enabled: Boolean) {
        _autoSuspendOnLockEnabled.value = enabled
        prefs.edit().putBoolean("auto_suspend_on_lock", enabled).apply()
        _statusBanner.value = if (enabled) "Auto-Suspend on screen lock / call enabled" else "Auto-Suspend on screen lock disabled"
    }

    fun onHostScreenLockedOrCall() {
        if (_autoSuspendOnLockEnabled.value && processManager.processState.value == QemuProcessState.RUNNING) {
            processManager.pauseActiveVmViaQmp()
            processManager.appendLog("SYSTEM", "[POWER] Auto-Suspended VM on screen lock / incoming call")
        }
    }

    fun onHostAppBackgroundChanged(isBackground: Boolean) {
        val activeVm = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
        processManager.onAppBackgroundStateChanged(isBackground, activeVm)
    }

    fun setKioskPin(pin: String) {
        val cleaned = pin.filter { it.isDigit() }.take(8)
        _kioskPinCode.value = cleaned
        prefs.edit().putString("kiosk_pin_code", cleaned).apply()
        _statusBanner.value = if (cleaned.isNotEmpty()) "Kiosk Mode PIN updated" else "Kiosk Mode PIN cleared"
    }

    fun lockKioskMode() {
        if (_kioskPinCode.value.isBlank()) {
            _statusBanner.value = "Set a 4-digit Kiosk PIN first"
            return
        }
        _kioskLocked.value = true
        _isImmersiveFullscreen.value = true
        _statusBanner.value = "Kiosk / Demo Lock active — enter PIN to exit"
    }

    fun unlockKioskMode(enteredPin: String): Boolean {
        val ok = enteredPin.trim() == _kioskPinCode.value
        if (ok) {
            _kioskLocked.value = false
            _statusBanner.value = "Kiosk Mode unlocked"
        }
        return ok
    }

    fun selectVirtualMonitor(index: Int) {
        _activeMonitorIndex.value = index.coerceIn(0, 1)
        _statusBanner.value = "Switched active virtual display to Monitor ${_activeMonitorIndex.value + 1}"
    }

    fun launchVmInSecondSlot(vm: VirtualMachineEntity, luksPassphrase: String? = null) {
        val app = getApplication<Application>()
        if (!SnapVmRuntimeHost.hasAvailableRamForDualVm(app, vm.ramLimitMb)) {
            _statusBanner.value = "Low free RAM for Dual-VM Slot 2 (${vm.ramLimitMb} MB needed + 512 MB headroom)"
            return
        }
        val slot2Vm = vm.copy(
            displayPort = if (vm.displayPort == 5900) 5901 else vm.displayPort + 1,
            useUnixSocketVnc = false
        )
        secondaryProcessManager.launchVm(slot2Vm, luksPassphrase = luksPassphrase)
        _activeSlotIndex.value = 1
        _selectedTab.value = AppTab.DISPLAY_CONSOLE
        _statusBanner.value = "Launched '${vm.name}' in Dual-VM Slot 2 (VNC :${slot2Vm.displayPort})"
        viewModelScope.launch(Dispatchers.IO) {
            delay(250L)
            secondaryVncClient.connect("127.0.0.1", slot2Vm.displayPort, retryDurationMs = 12000L)
        }
    }

    fun switchActiveVmSlot(slotIndex: Int) {
        _activeSlotIndex.value = slotIndex.coerceIn(0, 1)
        _statusBanner.value = "Focused VM Slot ${_activeSlotIndex.value + 1}"
    }

    fun stopSecondarySlotVm(force: Boolean = false) {
        secondaryVncClient.disconnect()
        secondaryProcessManager.stopActiveVm(force = force) { msg -> _statusBanner.value = msg }
        if (_activeSlotIndex.value == 1) _activeSlotIndex.value = 0
    }

    fun autoFixAndRelaunchVm() {
        val diagnosis = processManager.crashDiagnosis.value ?: return
        val vm = processManager.lastLaunchedVm.value
            ?: virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: return
        viewModelScope.launch(Dispatchers.IO) {
            processManager.cleanStaleSocketFiles()
            val fixedVm = QemuCrashAnalyzer.applyAutoFix(vm, diagnosis.category)
            repository.updateVm(fixedVm)
            processManager.dismissCrashDiagnosis()
            withContext(Dispatchers.Main) {
                _statusBanner.value = "Auto-Fix applied (${diagnosis.category.autoFixLabel}) — relaunching..."
                launchVm(fixedVm, bypassWarmBoot = true)
            }
        }
    }

    fun dismissCrashDiagnosis() {
        processManager.dismissCrashDiagnosis()
    }

    fun toggleLanVncStreaming(enable: Boolean) {
        val activeVm = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: processManager.lastLaunchedVm.value
            ?: return
        processManager.toggleLanRemoteStream(enable, activeVm)
        _statusBanner.value = if (enable) {
            "LAN QR Remote VNC enabled on port ${activeVm.displayPort}"
        } else {
            "LAN QR Remote VNC disabled"
        }
    }

    fun toggleLiveRecording() {
        val client = displayVncClient
        if (liveRecorder.isRecording.value) {
            client.setFrameRecorderCallback(null)
            liveRecorder.stopRecording()
            _statusBanner.value = "Stopping MP4 screen recording..."
            return
        }
        val vmName = virtualMachines.value.firstOrNull { it.id == activeVmId.value }?.name ?: "SnapVM"
        client.setFrameRecorderCallback { bmp -> liveRecorder.onFrameAvailable(bmp) }
        liveRecorder.startRecording(vmName = vmName, initialBitmap = client.latestNativeBitmap()) { res ->
            client.setFrameRecorderCallback(null)
            _statusBanner.value = res.message
            processManager.appendLog(if (res.success) "SYSTEM" else "STDERR", "[REC] ${res.message}")
        }
        _statusBanner.value = "Recording live VM display to Movies/SnapVM/..."
    }

    fun toggleWebcamBridge(
        enable: Boolean,
        lifecycleOwner: androidx.lifecycle.LifecycleOwner? = null,
        useFrontCamera: Boolean = webcamState.value.useFrontCamera
    ) {
        processManager.toggleWebcamBridge(enable, lifecycleOwner, useFrontCamera) { msg ->
            _statusBanner.value = msg
        }
    }

    fun switchWebcamCamera(lifecycleOwner: androidx.lifecycle.LifecycleOwner) {
        processManager.switchWebcamCamera(lifecycleOwner)
    }

    fun captureGuestScreenshotAndOcr() {
        val app = getApplication<Application>()
        val bmp = displayVncClient.latestNativeBitmap()
        if (bmp == null) {
            _statusBanner.value = "No live VM framebuffer frame available yet for OCR"
            return
        }
        val vmName = virtualMachines.value.firstOrNull { it.id == activeVmId.value }?.name ?: "SnapVM"
        _statusBanner.value = "Running on-device ML Kit OCR on guest screen..."
        GuestTextCaptureHelper.captureAndRecognizeText(app, vmName, bmp) { res ->
            _lastOcrResult.value = res
            if (res.error != null) {
                _statusBanner.value = res.error
            } else {
                _statusBanner.value = "Extracted ${res.extractedText.length} chars from guest display"
            }
        }
    }

    fun dismissOcrResult() {
        _lastOcrResult.value = null
    }

    fun generateBenchmarkFlexCard() {
        val app = getApplication<Application>()
        val vm = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
            ?: processManager.lastLaunchedVm.value
            ?: virtualMachines.value.firstOrNull()
            ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val bootSec = processManager.bootElapsedMs.value?.let { it / 1000f }
            val result = BenchmarkCardRenderer.renderAndSaveCard(
                context = app,
                vm = vm,
                bootDurationSec = bootSec,
                vncFps = vncClient.currentFps.value,
                gpuRendererLabel = _hostGpuProbe.value.rendererString,
                hostBenchmark = _hostBenchmarkResult.value
            )
            _lastBenchmarkCard.value = result
            _statusBanner.value = "Generated Benchmark Flex Card (${result.file.name})"
        }
    }

    fun dismissBenchmarkFlexCard() {
        _lastBenchmarkCard.value = null
    }

    fun shareBenchmarkFlexCard(context: Context) {
        val card = _lastBenchmarkCard.value ?: return
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, card.shareUri)
                putExtra(Intent.EXTRA_TEXT, card.summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share SnapVM Benchmark Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            _statusBanner.value = "Unable to share benchmark card: ${e.message}"
        }
    }

    fun setAudioVolume(volume: Float) {
        processManager.setAudioVolume(volume)
    }

    fun setAudioLatencyMode(mode: AudioLatencyMode) {
        processManager.setAudioLatencyMode(mode)
        val activeVm = virtualMachines.value.firstOrNull { it.id == activeVmId.value }
        if (activeVm != null) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.updateVm(activeVm.copy(audioLatencyMode = mode.id))
            }
        }
        _statusBanner.value = "Audio latency: ${mode.label}"
    }

    fun setPttMicActive(active: Boolean) {
        processManager.setPttMicActive(active)
        setMicPassthrough(active)
    }

    fun saveVmGamepadLayout(vmId: Int, config: GamepadOverlayConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            val vm = virtualMachines.value.firstOrNull { it.id == vmId } ?: return@launch
            repository.updateVm(vm.copy(gamepadLayoutJson = config.toJson()))
            _statusBanner.value = "Saved custom Touch Gamepad layout for '${vm.name}'"
        }
    }

    fun generateWindowsUnattendedIso(
        vmId: Int,
        config: WindowsUnattendedConfig,
        onGenerated: (String) -> Unit
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val res = WindowsUnattendedIsoGenerator.generateIsoForVm(app, "vm_$vmId", config)
            val path = res.isoFile.absolutePath
            val vm = virtualMachines.value.firstOrNull { it.id == vmId }
            if (vm != null) {
                repository.updateVm(vm.copy(unattendedIsoPath = path))
            }
            withContext(Dispatchers.Main) {
                _statusBanner.value = "Generated Windows autounattend.xml ISO (${res.isoFile.name})"
                onGenerated(path)
            }
        }
    }

    fun generateLinuxCloudInitIso(
        vmId: Int,
        config: LinuxCloudInitConfig,
        onGenerated: (String) -> Unit
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val res = LinuxCloudInitGenerator.generateIsoForVm(app, "vm_$vmId", config)
            val path = res.isoFile.absolutePath
            val vm = virtualMachines.value.firstOrNull { it.id == vmId }
            if (vm != null) {
                repository.updateVm(vm.copy(cloudInitIsoPath = path))
            }
            withContext(Dispatchers.Main) {
                _statusBanner.value = "Generated Linux Cloud-Init cidata ISO (${res.isoFile.name})"
                onGenerated(path)
            }
        }
    }

    fun validateRemoteIsoUrl(url: String) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val res = RemoteHttpIsoValidator.validateRemoteIso(app, url)
            _remoteIsoProbeResult.value = res
            _statusBanner.value = res.message
        }
    }

    fun clearRemoteIsoProbe() {
        _remoteIsoProbeResult.value = null
    }

    fun recommendHardwareForHost(osFamily: String, architecture: String): RecommendedVmHardware {
        return HardwareAutoRecommender.recommendDefaults(
            hostSpecs = _hostSpecs.value,
            preFlight = preFlightStatus.value,
            gpuProbe = _hostGpuProbe.value,
            osFamily = osFamily,
            architecture = architecture
        )
    }

    fun resetVmNvram(vm: VirtualMachineEntity) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val reset = SnapVmPackageManager.resetPerVmNvramFile(app, vm)
            _statusBanner.value = if (reset) {
                "Reset UEFI NVRAM (vars.fd) for '${vm.name}' — fresh boot entries on next launch"
            } else {
                "No custom UEFI NVRAM file found for '${vm.name}' (already clean)"
            }
        }
    }

    fun clearCacheAndSockets() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val (count, bytes) = SystemToolsRunner.clearCacheAndTempSockets(app)
            val socks = processManager.cleanStaleSocketFiles()
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = "Cleaned ${count + socks} temp/socket files (reclaimed ${bytes / 1024} KB)"
        }
    }

    fun refreshTurnipDrivers() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            _hostGpuProbe.value = VulkanDriverManager.probeHostGpu()
            _installedTurnipDrivers.value = VulkanDriverManager.listInstalledDrivers(app)
            _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(app)
            _turnipTuDebugSysmem.value = VulkanDriverManager.isTuDebugSysmemEnabled(app)
        }
    }

    fun checkForTurnipUpdates() {
        val app = getApplication<Application>()
        if (_turnipAutoInstallBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _turnipAutoInstallBusy.value = true
            val probe = VulkanDriverManager.probeHostGpu()
            _hostGpuProbe.value = probe
            _turnipStatusMessage.value = "Checking latest Mesa Turnip releases for ${probe.family.label}..."
            val res = VulkanDriverManager.autoInstallBestTurnipDriver(app, probe.family)
            _turnipAutoInstallBusy.value = false
            _turnipStatusMessage.value = res.message
            _installedTurnipDrivers.value = VulkanDriverManager.listInstalledDrivers(app)
            _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(app)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = res.message
        }
    }

    fun checkForAppUpdates(userInitiated: Boolean = true) {
        val app = getApplication<Application>()
        if (_appUpdateState.value.checking) return
        viewModelScope.launch(Dispatchers.IO) {
            _appUpdateState.value = _appUpdateState.value.copy(
                checking = true,
                errorMessage = null,
                statusMessage = "Checking GitHub Releases (${AppUpdateManager.GITHUB_REPO_SLUG})..."
            )
            val result = AppUpdateManager.checkLatestRelease()
            _appUpdateState.value = result
            if (result.updateAvailable) {
                val tag = result.latestTag ?: result.latestReleaseName ?: "latest"
                val lastNotifiedTag = prefs.getString("last_notified_update_tag", null)
                if (userInitiated || (_appUpdateAutoCheckEnabled.value && lastNotifiedTag != tag)) {
                    val posted = AppUpdateManager.postUpdateAvailableNotification(app, result)
                    if (posted) {
                        prefs.edit().putString("last_notified_update_tag", tag).apply()
                    }
                }
                if (userInitiated) {
                    _statusBanner.value = "Update $tag available on GitHub (${AppUpdateManager.GITHUB_REPO_SLUG})"
                }
            } else if (userInitiated) {
                _statusBanner.value = result.errorMessage ?: result.statusMessage
            }
        }
    }

    fun setAppUpdateAutoCheckEnabled(enabled: Boolean) {
        _appUpdateAutoCheckEnabled.value = enabled
        prefs.edit().putBoolean("app_update_auto_check", enabled).apply()
        if (enabled && _appUpdateState.value.checkedAtEpochMs == 0L) {
            checkForAppUpdates(userInitiated = false)
        }
    }

    fun postCurrentAppUpdateNotification() {
        val app = getApplication<Application>()
        val state = _appUpdateState.value
        if (!state.updateAvailable) {
            _statusBanner.value = "No newer GitHub release detected yet — tap Check GitHub Releases Now."
            return
        }
        val posted = AppUpdateManager.postUpdateAvailableNotification(app, state)
        _statusBanner.value = if (posted) {
            "Posted update alert for ${state.latestTag ?: "latest release"}"
        } else {
            "Enable notification permission above to post Android system update alerts"
        }
    }

    fun dismissUpdateBanner() {
        _dismissedUpdateBannerTag.value = _appUpdateState.value.latestTag ?: "__dismissed__"
    }

    fun importCustomTurnipDriver(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val (name, _) = safHelper.queryUriDisplayNameAndSize(uri)
            val installed = VulkanDriverManager.importDriverFromUri(app, uri, name)
            _installedTurnipDrivers.value = VulkanDriverManager.listInstalledDrivers(app)
            _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(app)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            _statusBanner.value = if (installed != null) {
                "Installed custom Turnip driver: ${installed.displayName}"
            } else {
                "Failed to import Turnip driver ZIP/.so (no Vulkan ARM64 library found)"
            }
        }
    }

    fun selectVulkanDriver(driverId: String?) {
        val app = getApplication<Application>()
        VulkanDriverManager.setActiveDriverId(app, driverId)
        _activeTurnipDriverId.value = driverId
        _statusBanner.value = if (driverId == null) {
            "Switched Vulkan ICD to System Default Vulkan"
        } else {
            "Activated custom Mesa Turnip driver ($driverId)"
        }
    }

    fun deleteVulkanDriver(driverId: String) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            if (VulkanDriverManager.deleteDriver(app, driverId)) {
                _installedTurnipDrivers.value = VulkanDriverManager.listInstalledDrivers(app)
                _activeTurnipDriverId.value = VulkanDriverManager.getActiveDriverId(app)
                _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
                _statusBanner.value = "Removed Turnip driver package"
            }
        }
    }

    fun setTuDebugSysmem(enabled: Boolean) {
        val app = getApplication<Application>()
        VulkanDriverManager.setTuDebugSysmemEnabled(app, enabled)
        _turnipTuDebugSysmem.value = enabled
        _statusBanner.value = if (enabled) "TU_DEBUG=sysmem enabled (stability fallback)" else "TU_DEBUG=noconform (default)"
    }

    fun buildIsoFromFolderTree(treeUri: Uri, volumeLabel: String = "SNAPVM_DATA") {
        val app = getApplication<Application>()
        safHelper.persistUriPermission(treeUri)
        _statusBanner.value = "Packaging Android folder into ISO-9660 image..."
        viewModelScope.launch(Dispatchers.IO) {
            val res = FolderToIsoMaker.buildIsoFromSafTree(app, treeUri, volumeLabel)
            _storageBreakdown.value = SystemToolsRunner.computeAppStorageBreakdown(app)
            processManager.appendLog(if (res.success) "SYSTEM" else "STDERR", "[ISO-MAKER] ${res.message}")
            _statusBanner.value = res.message
        }
    }

    fun exportCloudConfigBackupToUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = SnapVmPackageManager.exportAllVmsConfigBackupJson(virtualMachines.value)
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                _statusBanner.value = "Backed up ${virtualMachines.value.size} VM profiles to Cloud/SAF JSON"
            } catch (e: Exception) {
                _statusBanner.value = "Cloud config backup failed: ${e.message}"
            }
        }
    }

    fun importCloudConfigBackupFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val imported = SnapVmPackageManager.importAllVmsConfigBackupJson(json)
                if (imported.isEmpty()) {
                    _statusBanner.value = "No VM profiles found in selected backup JSON"
                    return@launch
                }
                val existingNames = virtualMachines.value.map { it.name }.toSet()
                var added = 0
                for (vm in imported) {
                    val safeName = if (vm.name in existingNames) "${vm.name} (Restored)" else vm.name
                    repository.insertVm(vm.copy(id = 0, name = safeName))
                    added++
                }
                SnapVmPinnedWidget.refreshAll(app)
                _statusBanner.value = "Restored $added VM profile(s) from Cloud Config Backup"
            } catch (e: Exception) {
                _statusBanner.value = "Cloud config restore failed: ${e.message}"
            }
        }
    }

    fun pingGuestAgent() {
        processManager.pingGuestAgent { info ->
            _guestAgentStatus.value = info
            _statusBanner.value = info.summary
        }
    }

    fun syncGuestAgentClock() {
        processManager.syncGuestAgentClock { res ->
            _statusBanner.value = res.summary
        }
    }

    fun exportWindowsCrashDump() {
        processManager.dumpGuestMemoryViaQmp { res ->
            _statusBanner.value = res.message
        }
    }

    fun toggleVmWidgetPin(vm: VirtualMachineEntity) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val next = !vm.pinnedForWidget
            repository.updateVm(vm.copy(pinnedForWidget = next))
            SnapVmPinnedWidget.refreshAll(app)
            _statusBanner.value = if (next) "Pinned '${vm.name}' to Home Screen Widget" else "Unpinned '${vm.name}' from Home Screen Widget"
        }
    }

    override fun onCleared() {
        super.onCleared()
        micBridge.stopCapture()
        shareServer.stop()
        if (liveRecorder.isRecording.value) {
            vncClient.setFrameRecorderCallback(null)
            liveRecorder.stopRecording()
        }
        // Keep SnapVmRuntimeHost (QemuProcessManager & VncClient) alive so active VMs keep running in the background.
    }
}
