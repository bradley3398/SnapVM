package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.view.WindowManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.QemuProcessState
import com.example.engine.VmAssetId
import com.example.ui.screens.DisksAndSnapshotsScreen
import com.example.ui.screens.VmDriversBottomSheet
import com.example.ui.screens.DisplayAndConsoleScreen
import com.example.ui.screens.MachinesScreen
import com.example.ui.screens.SafPickerTarget
import com.example.ui.screens.TelemetryDashboardScreen
import com.example.ui.screens.ToolsAndSettingsScreen
import com.example.ui.screens.WelcomeScreen
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.HorizontalDivider
import com.example.ui.theme.LocalOsVisualTheme
import com.example.ui.theme.LocalSnapVmThemeTokens
import com.example.ui.theme.MacTrafficLightDots
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.OsVisualTheme
import com.example.ui.theme.SnapVmWindowHeaderStrip
import com.example.ui.theme.nestedPanelShape
import com.example.viewmodel.AppTab
import com.example.viewmodel.PickedSafFile
import com.example.viewmodel.VmManagerViewModel

class MainActivity : ComponentActivity() {
    private val vmViewModel: VmManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val osTheme by vmViewModel.osTheme.collectAsStateWithLifecycle()
            MyApplicationTheme(osTheme = osTheme) {
                SnapVmStudioApp(vmViewModel = vmViewModel)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val isDown = when (event.action) {
                KeyEvent.ACTION_DOWN -> true
                KeyEvent.ACTION_UP -> false
                else -> return super.dispatchKeyEvent(event)
            }
            if (vmViewModel.handleHardwareVolumeMouseKey(keyCode, isDown)) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun SnapVmStudioApp(
    vmViewModel: VmManagerViewModel = viewModel()
) {
    val context = LocalContext.current
    val virtualMachines by vmViewModel.virtualMachines.collectAsStateWithLifecycle()
    val snapshots by vmViewModel.snapshots.collectAsStateWithLifecycle()
    val createdLocalDisks by vmViewModel.createdLocalDisks.collectAsStateWithLifecycle()
    val inspectedSafDisks by vmViewModel.inspectedSafDisks.collectAsStateWithLifecycle()
    val selectedTab by vmViewModel.selectedTab.collectAsStateWithLifecycle()
    val preFlightStatus by vmViewModel.preFlightStatus.collectAsStateWithLifecycle()
    val processState by vmViewModel.processState.collectAsStateWithLifecycle()
    val activeVmId by vmViewModel.activeVmId.collectAsStateWithLifecycle()
    val activeEngineId by vmViewModel.activeEngineId.collectAsStateWithLifecycle()
    val activePid by vmViewModel.activePid.collectAsStateWithLifecycle()
    val activeCommandLine by vmViewModel.activeCommandLine.collectAsStateWithLifecycle()
    val lastError by vmViewModel.lastError.collectAsStateWithLifecycle()
    val consoleLogs by vmViewModel.consoleLogs.collectAsStateWithLifecycle()
    val vmRuntimeErrors by vmViewModel.vmRuntimeErrors.collectAsStateWithLifecycle()
    val serialConsoleText by vmViewModel.serialConsoleText.collectAsStateWithLifecycle()
    val managedAssets by vmViewModel.managedAssets.collectAsStateWithLifecycle()
    val onDemandModules by vmViewModel.onDemandModules.collectAsStateWithLifecycle()
    val hostSpecs by vmViewModel.hostSpecs.collectAsStateWithLifecycle()
    val processTelemetry by vmViewModel.processTelemetry.collectAsStateWithLifecycle()
    val showNetworkStatus by vmViewModel.showNetworkStatus.collectAsStateWithLifecycle()
    val isImmersiveFullscreen by vmViewModel.isImmersiveFullscreen.collectAsStateWithLifecycle()
    val scalingMode by vmViewModel.scalingMode.collectAsStateWithLifecycle()
    val cursorMode by vmViewModel.cursorMode.collectAsStateWithLifecycle()
    val bannerMessage by vmViewModel.statusBanner.collectAsStateWithLifecycle()
    val vncConnectionState by vmViewModel.vncConnectionState.collectAsStateWithLifecycle()
    val useNativeSurfaceRenderer by vmViewModel.useNativeSurfaceRenderer.collectAsStateWithLifecycle()
    val vncCurrentFps by vmViewModel.vncCurrentFps.collectAsStateWithLifecycle()
    val vncTargetFps by vmViewModel.vncTargetFps.collectAsStateWithLifecycle()
    val vncTurboVideoMode by vmViewModel.vncTurboVideoMode.collectAsStateWithLifecycle()
    val vncActiveButtonMask by vmViewModel.vncActiveButtonMask.collectAsStateWithLifecycle()
    val audioStreaming by vmViewModel.audioStreaming.collectAsStateWithLifecycle()
    val audioMuted by vmViewModel.audioMuted.collectAsStateWithLifecycle()
    val osTheme by vmViewModel.osTheme.collectAsStateWithLifecycle()
    val diskTargetDirectoryName by vmViewModel.diskTargetDirectoryName.collectAsStateWithLifecycle()
    val welcomeCompleted by vmViewModel.welcomeCompleted.collectAsStateWithLifecycle()
    val showWelcomeOnLaunch by vmViewModel.showWelcomeOnLaunch.collectAsStateWithLifecycle()
    val keepScreenOnWhenVmActive by vmViewModel.keepScreenOnWhenVmActive.collectAsStateWithLifecycle()
    val sustainedPerformanceMode by vmViewModel.sustainedPerformanceMode.collectAsStateWithLifecycle()
    val autoFullscreenOnLaunch by vmViewModel.autoFullscreenOnLaunch.collectAsStateWithLifecycle()
    val liveInspector by vmViewModel.liveInspector.collectAsStateWithLifecycle()
    val toolsHubSection by vmViewModel.toolsHubSection.collectAsStateWithLifecycle()
    val qemuFileInventory by vmViewModel.qemuFileInventory.collectAsStateWithLifecycle()
    val storageBreakdown by vmViewModel.storageBreakdown.collectAsStateWithLifecycle()
    val binaryProbeResults by vmViewModel.binaryProbeResults.collectAsStateWithLifecycle()
    val binaryProbeRunning by vmViewModel.binaryProbeRunning.collectAsStateWithLifecycle()
    val localPortProbes by vmViewModel.localPortProbes.collectAsStateWithLifecycle()
    val qemuImgInfoOutput by vmViewModel.qemuImgInfoOutput.collectAsStateWithLifecycle()
    val cvbiImportProgress by vmViewModel.cvbiImportProgress.collectAsStateWithLifecycle()
    val vmDriverStates by vmViewModel.vmDriverStates.collectAsStateWithLifecycle()
    val vmPackagedDriverIsos by vmViewModel.vmPackagedDriverIsos.collectAsStateWithLifecycle()
    val vmIsPackagingDriverIso by vmViewModel.vmIsPackagingDriverIso.collectAsStateWithLifecycle()
    val globalSpeedOverrideEnabled by vmViewModel.globalSpeedOverrideEnabled.collectAsStateWithLifecycle()
    val globalSpeedProfile by vmViewModel.globalSpeedProfile.collectAsStateWithLifecycle()
    val globalTcgTbSizeMb by vmViewModel.globalTcgTbSizeMb.collectAsStateWithLifecycle()
    val globalDiskCacheMode by vmViewModel.globalDiskCacheMode.collectAsStateWithLifecycle()
    val globalDiskAioMode by vmViewModel.globalDiskAioMode.collectAsStateWithLifecycle()
    val globalIoThreadEnabled by vmViewModel.globalIoThreadEnabled.collectAsStateWithLifecycle()
    val globalPinPerformanceCores by vmViewModel.globalPinPerformanceCores.collectAsStateWithLifecycle()
    val globalFastTrimDiscard by vmViewModel.globalFastTrimDiscard.collectAsStateWithLifecycle()
    val globalRamPreallocEnabled by vmViewModel.globalRamPreallocEnabled.collectAsStateWithLifecycle()
    val startVmsMuted by vmViewModel.startVmsMuted.collectAsStateWithLifecycle()
    val hostBenchmarkResult by vmViewModel.hostBenchmarkResult.collectAsStateWithLifecycle()
    val hostBenchmarkRunning by vmViewModel.hostBenchmarkRunning.collectAsStateWithLifecycle()

    var openCreateVmFromSetup by remember { mutableStateOf(false) }
    var driversSheetVmId by remember { mutableStateOf<Int?>(null) }

    if (!welcomeCompleted) {
        WelcomeScreen(
            hostSpecs = hostSpecs,
            preFlightStatus = preFlightStatus,
            onEnterStudio = { skipNext -> vmViewModel.enterMainStudio(skipNext) },
            onCreateFirstVm = { skipNext ->
                vmViewModel.enterMainStudio(skipNext)
                vmViewModel.selectTab(AppTab.MACHINES)
                openCreateVmFromSetup = true
            },
            onEnterToolsAndSettings = { skipNext ->
                vmViewModel.enterMainStudio(skipNext)
                vmViewModel.setToolsHubSection(0)
                vmViewModel.selectTab(AppTab.SETUP_ASSETS_LICENSES)
            }
        )
        return
    }

    val view = LocalView.current
    DisposableEffect(isImmersiveFullscreen, view) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isImmersiveFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val windowOnDispose = (context as? Activity)?.window
            if (windowOnDispose != null && isImmersiveFullscreen) {
                WindowCompat.getInsetsController(windowOnDispose, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Request Android Sustained Performance Mode, Keep Screen On + up to 120 Hz Display Refresh Rate while VM is active
    DisposableEffect(processState, vncTargetFps, keepScreenOnWhenVmActive, sustainedPerformanceMode, context) {
        val window = (context as? Activity)?.window
        val vmActive = processState == QemuProcessState.RUNNING || processState == QemuProcessState.STARTING
        if (window != null) {
            if (vmActive && keepScreenOnWhenVmActive) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                window.setSustainedPerformanceMode(vmActive && sustainedPerformanceMode)
            } catch (_: Exception) {
            }
        }
        if (window != null) {
            try {
                val attrs = window.attributes
                val desiredHz = vncTargetFps.toFloat().coerceIn(30f, 144f)
                attrs.preferredRefreshRate = desiredHz
                val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.display
                } else {
                    @Suppress("DEPRECATION")
                    window.windowManager.defaultDisplay
                }
                if (display != null) {
                    val curMode = display.mode
                    val bestMode = display.supportedModes
                        .filter {
                            it.physicalWidth == curMode.physicalWidth &&
                                it.physicalHeight == curMode.physicalHeight &&
                                it.refreshRate <= desiredHz + 1f
                        }
                        .maxByOrNull { it.refreshRate }
                    if (bestMode != null) {
                        attrs.preferredDisplayModeId = bestMode.modeId
                    }
                }
                window.attributes = attrs
            } catch (_: Exception) {
            }
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    window.setSustainedPerformanceMode(false)
                } catch (_: Exception) {
                }
            }
        }
    }

    var currentSafTarget by remember { mutableStateOf(SafPickerTarget.PRIMARY_IMAGE) }
    var mountTargetVm by remember { mutableStateOf<com.example.data.VirtualMachineEntity?>(null) }
    var pendingPrimaryFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingDriverFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingBiosFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingKernelFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingInitrdFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingDtbFile by remember { mutableStateOf<PickedSafFile?>(null) }
    var pendingSharedFolder by remember { mutableStateOf<Pair<String, String>?>(null) }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            when (currentSafTarget) {
                SafPickerTarget.PRIMARY_IMAGE -> {
                    pendingPrimaryFile = vmViewModel.resolvePickedPrimaryImage(uri)
                }
                SafPickerTarget.DRIVER_ISO -> {
                    pendingDriverFile = vmViewModel.resolvePickedAuxiliaryFile(uri)
                }
                SafPickerTarget.UEFI_BIOS -> {
                    pendingBiosFile = vmViewModel.resolvePickedAuxiliaryFile(uri)
                }
                SafPickerTarget.HOTSWAP_ISO -> {
                    vmViewModel.hotSwapCdromIso(uri)
                }
                SafPickerTarget.KERNEL_FILE -> {
                    pendingKernelFile = vmViewModel.resolvePickedAuxiliaryFile(uri)
                }
                SafPickerTarget.INITRD_FILE -> {
                    pendingInitrdFile = vmViewModel.resolvePickedAuxiliaryFile(uri)
                }
                SafPickerTarget.DTB_FILE -> {
                    pendingDtbFile = vmViewModel.resolvePickedAuxiliaryFile(uri)
                }
                SafPickerTarget.MOUNT_VM_ISO -> {
                    val target = mountTargetVm
                        ?: virtualMachines.firstOrNull { it.id == activeVmId }
                        ?: virtualMachines.firstOrNull()
                    if (target != null) {
                        vmViewModel.mountIsoForVm(target, uri)
                    } else {
                        vmViewModel.hotSwapCdromIso(uri)
                    }
                    mountTargetVm = null
                }
                SafPickerTarget.MOUNT_VM_DRIVERS_ISO -> {
                    val target = mountTargetVm
                        ?: virtualMachines.firstOrNull { it.id == activeVmId }
                        ?: virtualMachines.firstOrNull()
                    vmViewModel.mountDriversIsoForVm(target, uri)
                    mountTargetVm = null
                }
                SafPickerTarget.MOUNT_VM_DISK -> {
                    val target = mountTargetVm
                        ?: virtualMachines.firstOrNull { it.id == activeVmId }
                        ?: virtualMachines.firstOrNull()
                    if (target != null) {
                        vmViewModel.mountDiskForVm(target, uri)
                    }
                    mountTargetVm = null
                }
                SafPickerTarget.IMPORT_VECTRAS_CVBI -> {
                    vmViewModel.importVectrasCvbi(uri)
                }
                SafPickerTarget.IMPORT_SNAPVM -> {
                    vmViewModel.importSnapVmPackage(uri)
                }
            }
        }
    }

    val sharedFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            pendingSharedFolder = vmViewModel.resolvePickedSharedFolder(treeUri)
        }
    }

    val diskTargetDirectoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            vmViewModel.resolvePickedDiskTargetDirectory(treeUri)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vmViewModel.ensureVncConnectedIfVmRunning()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var askedNotificationPermission by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(processState) {
        val vmStartingOrRunning = processState == QemuProcessState.STARTING || processState == QemuProcessState.RUNNING
        if (vmStartingOrRunning && !askedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val vmActiveInBackground = processState == QemuProcessState.RUNNING ||
        processState == QemuProcessState.PAUSED ||
        processState == QemuProcessState.STARTING

    if (isImmersiveFullscreen) {
        BackHandler {
            vmViewModel.setImmersiveFullscreen(false)
        }
    } else if (selectedTab != AppTab.MACHINES) {
        BackHandler {
            vmViewModel.selectTab(AppTab.MACHINES)
        }
    } else if (vmActiveInBackground) {
        BackHandler {
            vmViewModel.notifyBackgroundRunning()
            (context as? Activity)?.moveTaskToBack(true)
        }
    }

    val activeVm = virtualMachines.firstOrNull { it.id == activeVmId } ?: virtualMachines.firstOrNull()

    val autoLinkedArm64Uefi = remember(managedAssets) {
        vmViewModel.getVerifiedAssetAsPickedFile(VmAssetId.ARM64_UEFI_FIRMWARE)
    }
    val autoLinkedX86Uefi = remember(managedAssets) {
        vmViewModel.getVerifiedAssetAsPickedFile(VmAssetId.X86_64_UEFI_FIRMWARE)
    }
    val autoLinkedSeaBios = remember(managedAssets) {
        vmViewModel.getVerifiedAssetAsPickedFile(VmAssetId.SEABIOS_FIRMWARE)
    }
    val autoLinkedVirtioWinIso = remember(managedAssets) {
        vmViewModel.getVerifiedAssetAsPickedFile(VmAssetId.VIRTIO_WIN_DRIVER_ISO)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isImmersiveFullscreen) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        val isExpandedScreen = maxWidth >= 640.dp

        Scaffold(
            containerColor = if (isImmersiveFullscreen) Color.Black else MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isImmersiveFullscreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (!isImmersiveFullscreen) {
                    SnapVmTopAppBar(
                        processState = processState,
                        activeEngineId = activeEngineId,
                        activePid = activePid,
                        primaryAbi = hostSpecs.supportedAbis.firstOrNull() ?: "arm64-v8a",
                        bannerMessage = bannerMessage,
                        onDismissBanner = { vmViewModel.clearBanner() },
                        onOpenSettings = { vmViewModel.openSettingsDirectly() }
                    )
                }
            },
            bottomBar = {
                if (!isExpandedScreen && !isImmersiveFullscreen) {
                    SnapVmBottomNavigation(
                        selectedTab = selectedTab,
                        onSelectTab = { vmViewModel.selectTab(it) }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedScreen && !isImmersiveFullscreen) {
                    SnapVmNavigationRail(
                        selectedTab = selectedTab,
                        onSelectTab = { vmViewModel.selectTab(it) }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (selectedTab) {
                        AppTab.MACHINES -> {
                            MachinesScreen(
                                virtualMachines = virtualMachines,
                                preFlightStatus = preFlightStatus,
                                hostSpecs = hostSpecs,
                                processState = processState,
                                activeVmId = activeVmId,
                                activePid = activePid,
                                lastError = lastError,
                                osTheme = osTheme,
                                onSelectOsTheme = { vmViewModel.setOsTheme(it) },
                                createdLocalDisks = createdLocalDisks,
                                diskTargetDirectoryName = diskTargetDirectoryName,
                                onPickDiskTargetDirectoryClick = {
                                    diskTargetDirectoryPickerLauncher.launch(null)
                                },
                                onResetDiskTargetDirectoryClick = {
                                    vmViewModel.resetDiskTargetDirectoryToInternal()
                                },
                                onCreateInlineVirtualDisk = { name, fmt, sizeGb, clusterKb, prealloc, lazyRef ->
                                    vmViewModel.createNewVirtualDisk(
                                        name = name,
                                        format = fmt,
                                        sizeGb = sizeGb,
                                        clusterSizeKb = clusterKb,
                                        preallocation = prealloc,
                                        lazyRefcounts = lazyRef
                                    ) { createdPickedFile ->
                                        pendingPrimaryFile = createdPickedFile
                                    }
                                },
                                onSelectExistingCreatedDisk = { diskInfo ->
                                    pendingPrimaryFile = vmViewModel.diskInfoToPickedSafFile(diskInfo)
                                },
                                pendingPrimaryFile = pendingPrimaryFile,
                                pendingDriverFile = pendingDriverFile,
                                pendingBiosFile = pendingBiosFile,
                                pendingKernelFile = pendingKernelFile,
                                pendingInitrdFile = pendingInitrdFile,
                                pendingDtbFile = pendingDtbFile,
                                pendingSharedFolder = pendingSharedFolder,
                                autoLinkedArm64Uefi = autoLinkedArm64Uefi,
                                autoLinkedX86Uefi = autoLinkedX86Uefi,
                                autoLinkedSeaBios = autoLinkedSeaBios,
                                autoLinkedVirtioWinIso = autoLinkedVirtioWinIso,
                                onLaunchSafPicker = { target ->
                                    currentSafTarget = target
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onLaunchSharedFolderPicker = {
                                    sharedFolderPickerLauncher.launch(null)
                                },
                                onClearPendingFiles = {
                                    pendingPrimaryFile = null
                                    pendingDriverFile = null
                                    pendingBiosFile = null
                                    pendingKernelFile = null
                                    pendingInitrdFile = null
                                    pendingDtbFile = null
                                    pendingSharedFolder = null
                                },
                                onRefreshPreFlight = { vmViewModel.refreshPreFlight() },
                                onOpenSetupAndAssets = {
                                    vmViewModel.selectTab(AppTab.SETUP_ASSETS_LICENSES)
                                },
                                onCreateVm = { req ->
                                    vmViewModel.createVm(
                                        name = req.name,
                                        osFamily = req.osFamily,
                                        engineType = req.engineType,
                                        architecture = req.architecture,
                                        cpuCores = req.cores,
                                        ramLimitMb = req.ramMb,
                                        primaryImage = req.primaryImage,
                                        driverIso = req.driverIso,
                                        uefiBios = req.uefiBios,
                                        useKvm = req.useKvm,
                                        displayBackend = req.displayBackend,
                                        displayPort = req.displayPort,
                                        virglOpenGlEs = req.virglOpenGlEs,
                                        turnipZinkEnabled = req.turnipZinkEnabled,
                                        vGpuEnabled = req.vGpuEnabled,
                                        gpuAccelMode = req.gpuAccelMode,
                                        vulkanIcdMode = req.vulkanIcdMode,
                                        displayResolution = req.displayResolution,
                                        audioBackend = req.audioBackend,
                                        audioDevice = req.audioDevice,
                                        ethernetEnabled = req.ethernetEnabled,
                                        portForwardRules = req.portForwardRules,
                                        sharedFolderUri = req.sharedFolderUri,
                                        sharedFolderName = req.sharedFolderName,
                                        sharedFolderMode = req.sharedFolderMode,
                                        bootloaderMode = req.bootloaderMode,
                                        bootOrder = req.bootOrder,
                                        bootMenuEnabled = req.bootMenuEnabled,
                                        biosFirmwareOption = req.biosFirmwareOption,
                                        kernelFile = req.kernelFile,
                                        initrdFile = req.initrdFile,
                                        dtbFile = req.dtbFile,
                                        kernelCmdline = req.kernelCmdline,
                                        performancePreset = req.performancePreset,
                                        tcgTbSizeMb = req.tcgTbSizeMb,
                                        diskCacheMode = req.diskCacheMode,
                                        diskAioMode = req.diskAioMode,
                                        ioThreadEnabled = req.ioThreadEnabled,
                                        virtioMultiQueue = req.virtioMultiQueue,
                                        virtioRngEnabled = req.virtioRngEnabled,
                                        virtioBalloonEnabled = req.virtioBalloonEnabled,
                                        usbXhciEnabled = req.usbXhciEnabled,
                                        guestAgentEnabled = req.guestAgentEnabled,
                                        virtioInputEnabled = req.virtioInputEnabled,
                                        gicVersion = req.gicVersion,
                                        rtcHostClock = req.rtcHostClock,
                                        pinPerformanceCores = req.pinPerformanceCores,
                                        fastTrimDiscard = req.fastTrimDiscard,
                                        ramPreallocEnabled = req.ramPreallocEnabled,
                                        noHpetOnX86 = req.noHpetOnX86,
                                        hyperVEnlightenments = req.hyperVEnlightenments,
                                        cpuExtraFlags = req.cpuExtraFlags,
                                        vgaCard = req.vgaCard,
                                        enable3dAcceleration = req.enable3dAcceleration,
                                        nicModel = req.nicModel,
                                        storageController = req.storageController,
                                        usbController = req.usbController,
                                        hidDeviceMode = req.hidDeviceMode,
                                        cpuModel = req.cpuModel,
                                        nativeSpeedMode = req.nativeSpeedMode,
                                        tpm2Enabled = req.tpm2Enabled,
                                        customCliFlags = req.customCliFlags,
                                        launchImmediately = req.launchNow
                                    )
                                },
                                onUpdateVm = { vmViewModel.updateVm(it) },
                                onCloneVm = { vmViewModel.cloneVm(it) },
                                onNativeSpeedBoost = { vmViewModel.applyNativeSpeedBoost(it) },
                                onAutoOptimizeVm = { vmViewModel.autoOptimizeVm(it) },
                                onApplyPerformanceTier = { vm, tier -> vmViewModel.applyVmPerformanceTier(vm, tier) },
                                onExportSnapVmConfig = { vmViewModel.exportVmConfigPackage(it) },
                                onImportSnapVmClick = {
                                    currentSafTarget = SafPickerTarget.IMPORT_SNAPVM
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onEnableAero3d = { vmViewModel.enableAero3dAccelerator(it) },
                                onLaunchVm = { vmViewModel.launchVm(it) },
                                onPauseVm = { vmViewModel.pauseActiveVmViaQmp() },
                                onResumeVm = { vmViewModel.resumeActiveVmViaQmp() },
                                onStopActiveVm = { vmViewModel.stopActiveVm() },
                                onDeleteVmEntity = { vmViewModel.deleteVm(it) },
                                onBuildCliPreview = { vmViewModel.buildCliPreview(it) },
                                onMountIsoForVm = { target ->
                                    mountTargetVm = target
                                    currentSafTarget = SafPickerTarget.MOUNT_VM_ISO
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onMountDriversIsoForVm = { target ->
                                    driversSheetVmId = target.id
                                },
                                onMountVirtioDriversForVm = { target ->
                                    vmViewModel.mountVirtioDriversIsoForVm(target)
                                },
                                onAttachVirtioDriversIso = {
                                    vmViewModel.mountVirtioDriversIsoForVm(
                                        vm = null,
                                        onPickedForSheet = { picked ->
                                            pendingDriverFile = picked
                                        }
                                    )
                                },
                                onEjectIsoForVm = { target ->
                                    vmViewModel.ejectIsoForVm(target)
                                },
                                onMountDiskForVm = { target ->
                                    mountTargetVm = target
                                    currentSafTarget = SafPickerTarget.MOUNT_VM_DISK
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onMountLocalDiskForVm = { target, disk ->
                                    vmViewModel.mountLocalDiskForVm(target, disk)
                                },
                                cvbiImportProgress = cvbiImportProgress,
                                onImportCvbiClick = {
                                    currentSafTarget = SafPickerTarget.IMPORT_VECTRAS_CVBI
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onDismissCvbiStatus = {
                                    vmViewModel.dismissCvbiImportStatus()
                                },
                                managedAssets = managedAssets,
                                onUpdateAssetUrlOrHash = { id, url, sha ->
                                    vmViewModel.updateAssetUrlOrExpectedSha(id, url, sha)
                                },
                                onDownloadAsset = { id ->
                                    vmViewModel.downloadVmAsset(id)
                                },
                                onCancelAssetDownload = { id ->
                                    vmViewModel.cancelVmAssetDownload(id)
                                },
                                onDeleteAsset = { id ->
                                    vmViewModel.deleteVmAsset(id)
                                },
                                onCreateVmFromAsset = { id, launch ->
                                    vmViewModel.createQuickVmFromDownloadedAsset(id, launch)
                                },
                                openCreateVmRequested = openCreateVmFromSetup,
                                onConsumeOpenCreateVmRequest = { openCreateVmFromSetup = false },
                                vmRuntimeErrors = vmRuntimeErrors,
                                onClearVmRuntimeErrors = { vmId -> vmViewModel.clearVmRuntimeErrors(vmId) },
                                onCopyCrashReport = { vmViewModel.copyCrashLogsToClipboard(context) },
                                onOpenDisplayTab = { vmViewModel.selectTab(AppTab.DISPLAY_CONSOLE) }
                            )
                        }

                        AppTab.DISKS_SNAPSHOTS -> {
                            DisksAndSnapshotsScreen(
                                virtualMachines = virtualMachines,
                                snapshots = snapshots,
                                createdLocalDisks = createdLocalDisks,
                                inspectedSafDisks = inspectedSafDisks,
                                diskTargetDirectoryName = diskTargetDirectoryName,
                                onPickDiskTargetDirectoryClick = {
                                    diskTargetDirectoryPickerLauncher.launch(null)
                                },
                                onResetDiskTargetDirectoryClick = {
                                    vmViewModel.resetDiskTargetDirectoryToInternal()
                                },
                                onCreateVirtualDisk = { name, fmt, sizeGb, clusterKb, prealloc, lazyRef ->
                                    vmViewModel.createNewVirtualDisk(
                                        name = name,
                                        format = fmt,
                                        sizeGb = sizeGb,
                                        clusterSizeKb = clusterKb,
                                        preallocation = prealloc,
                                        lazyRefcounts = lazyRef
                                    )
                                },
                                onDeleteLocalDisk = { path ->
                                    vmViewModel.deleteLocalVirtualDisk(path)
                                },
                                onResizeLocalDisk = { path, addGb ->
                                    vmViewModel.resizeLocalDisk(path, addGb)
                                },
                                onConvertLocalDisk = { path, targetFmt ->
                                    vmViewModel.convertLocalDisk(path, targetFmt)
                                },
                                onCheckLocalDisk = { path ->
                                    vmViewModel.checkLocalDisk(path)
                                },
                                onCompactLocalDisk = { path ->
                                    vmViewModel.compactLocalQcow2Disk(path)
                                },
                                onRepairLocalDisk = { path ->
                                    vmViewModel.repairLocalQcow2Disk(path)
                                },
                                onInspectSafDiskClick = {
                                    currentSafTarget = SafPickerTarget.PRIMARY_IMAGE
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onHotSwapIsoClick = {
                                    currentSafTarget = SafPickerTarget.HOTSWAP_ISO
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onCreateSnapshot = { vmId, tag, desc ->
                                    vmViewModel.createSnapshot(vmId, tag, desc)
                                },
                                onRestoreSnapshot = { snap ->
                                    vmViewModel.restoreSnapshot(snap)
                                },
                                onDeleteSnapshot = { snap ->
                                    vmViewModel.deleteSnapshot(snap)
                                }
                            )
                        }

                        AppTab.TELEMETRY -> {
                            TelemetryDashboardScreen(
                                activeVm = activeVm,
                                processState = processState,
                                telemetry = processTelemetry,
                                hostSpecs = hostSpecs,
                                showNetworkStatus = showNetworkStatus,
                                onToggleShowNetworkStatus = { vmViewModel.toggleNetworkStatus(it) }
                            )
                        }

                        AppTab.DISPLAY_CONSOLE -> {
                            DisplayAndConsoleScreen(
                                activeVm = activeVm,
                                processState = processState,
                                activePid = activePid,
                                activeCommandLine = activeCommandLine,
                                consoleLogs = consoleLogs,
                                vmRuntimeErrors = activeVm?.let { vmRuntimeErrors[it.id] }.orEmpty(),
                                lastError = lastError,
                                onClearVmErrors = { activeVm?.let { vmViewModel.clearVmRuntimeErrors(it.id) } },
                                serialConsoleText = serialConsoleText,
                                onSendSerialText = { text -> vmViewModel.sendSerialText(text) },
                                vncConnectionState = vncConnectionState,
                                vncClient = vmViewModel.displayVncClient,
                                useNativeSurfaceRenderer = useNativeSurfaceRenderer,
                                onToggleNativeSurfaceRenderer = { vmViewModel.toggleNativeSurfaceRenderer() },
                                onOpenExternalDisplay = { mode, port -> vmViewModel.openExternalDisplayClient(context, mode, port) },
                                vncCurrentFps = vncCurrentFps,
                                vncTargetFps = vncTargetFps,
                                vncTurboVideoMode = vncTurboVideoMode,
                                vncActiveButtonMask = vncActiveButtonMask,
                                audioStreaming = audioStreaming,
                                audioMuted = audioMuted,
                                isImmersiveFullscreen = isImmersiveFullscreen,
                                scalingMode = scalingMode,
                                cursorMode = cursorMode,
                                onToggleFullscreen = { vmViewModel.setImmersiveFullscreen(it) },
                                onCycleScalingMode = { vmViewModel.cycleScalingMode() },
                                onToggleCursorMode = { vmViewModel.toggleCursorMode() },
                                onCycleTargetFps = { vmViewModel.cycleVncTargetFps() },
                                onToggleTurboVideoMode = { vmViewModel.toggleVncTurboVideoMode() },
                                onToggleAudioMute = { vmViewModel.toggleAudioMute() },
                                onPasteClipboardToVm = { vmViewModel.pasteAndroidClipboardToVm(context) },
                                onTypeClipboardViaQmp = { vmViewModel.typeClipboardViaQmp(context) },
                                onSendMacro = { macro -> vmViewModel.sendDisplayMacro(macro) },
                                onQmpBalloonReclaim = { vmViewModel.reclaimGuestRamViaQmpBalloon() },
                                onQmpWakeup = { vmViewModel.systemWakeupViaQmp() },
                                liveInspector = liveInspector,
                                onRefreshLiveInspector = { vmViewModel.refreshLiveInspector() },
                                onSetGuestNicLink = { up -> vmViewModel.setGuestNicLink(up) },
                                onInjectGuestNmi = { vmViewModel.injectGuestNmi() },
                                onConnectVnc = { port -> vmViewModel.connectVnc(port) },
                                onDisconnectVnc = { vmViewModel.disconnectVnc() },
                                onSendVncPointer = { mask, x, y -> vmViewModel.sendVncPointer(mask, x, y) },
                                onSetVncPointerButton = { bit, pressed -> vmViewModel.setVncPointerButtonState(bit, pressed) },
                                onSendVncKeyWithModifiers = { keysym, ctrl, alt, shift, superWin ->
                                    vmViewModel.sendVncKeyWithModifiers(keysym, ctrl, alt, shift, superWin)
                                },
                                onSendVncKeyRaw = { keysym, down -> vmViewModel.sendVncKey(keysym, down) },
                                onSendVncText = { text -> vmViewModel.sendVncText(text) },
                                onSendCtrlAltDel = { vmViewModel.sendVncCtrlAltDel() },
                                onSendBootAnyKey = { vmViewModel.sendBootAnyKeyPulse() },
                                onMoveToBackground = {
                                    vmViewModel.notifyBackgroundRunning()
                                    (context as? Activity)?.moveTaskToBack(true)
                                },
                                onQmpPause = { vmViewModel.pauseActiveVmViaQmp() },
                                onQmpResume = { vmViewModel.resumeActiveVmViaQmp() },
                                onQmpReset = { vmViewModel.resetActiveVmViaQmp() },
                                onQmpAcpiPowerdown = { vmViewModel.acpiPowerdownViaQmp() },
                                onQmpScreenshot = { vmViewModel.captureVmScreenshotViaQmp() },
                                onRunCustomHmpCommand = { cmd -> vmViewModel.runCustomHmpCommand(cmd) },
                                onHotSwapIsoClick = {
                                    mountTargetVm = activeVm
                                    currentSafTarget = SafPickerTarget.MOUNT_VM_ISO
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onMountDriversIsoClick = {
                                    activeVm?.let { driversSheetVmId = it.id } ?: run {
                                        mountTargetVm = activeVm
                                        currentSafTarget = SafPickerTarget.MOUNT_VM_DRIVERS_ISO
                                        safPickerLauncher.launch(arrayOf("*/*"))
                                    }
                                },
                                onMountVirtioDriversClick = {
                                    vmViewModel.mountVirtioDriversIsoForVm(activeVm)
                                },
                                onMountDiskClick = {
                                    mountTargetVm = activeVm
                                    currentSafTarget = SafPickerTarget.MOUNT_VM_DISK
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onRelaunchVmClick = { vmViewModel.relaunchActiveVm() },
                                snapshots = snapshots,
                                onSaveSnapshot = { tag ->
                                    activeVm?.let { vmViewModel.createSnapshot(it.id, tag, "QMP Live Snapshot") }
                                },
                                onLoadSnapshot = { snap -> vmViewModel.restoreSnapshot(snap) },
                                onDeleteSnapshot = { snap -> vmViewModel.deleteSnapshot(snap) },
                                onEjectIsoClick = { vmViewModel.ejectActiveIsoViaQmp() },
                                onClearLogs = { vmViewModel.clearConsoleLogs() },
                                onCopyLogs = { vmViewModel.copyCrashLogsToClipboard(context) },
                                onShareLogs = { vmViewModel.shareCrashLogs(context) }
                            )
                        }

                        AppTab.SETUP_ASSETS_LICENSES -> {
                            ToolsAndSettingsScreen(
                                selectedSection = toolsHubSection,
                                onSelectSection = { vmViewModel.setToolsHubSection(it) },
                                hostSpecs = hostSpecs,
                                preFlightStatus = preFlightStatus,
                                onDemandModules = onDemandModules,
                                managedAssets = managedAssets,
                                createdLocalDisks = createdLocalDisks,
                                qemuFileInventory = qemuFileInventory,
                                storageBreakdown = storageBreakdown,
                                binaryProbeResults = binaryProbeResults,
                                binaryProbeRunning = binaryProbeRunning,
                                localPortProbes = localPortProbes,
                                qemuImgInfoOutput = qemuImgInfoOutput,
                                osTheme = osTheme,
                                showWelcomeOnLaunch = showWelcomeOnLaunch,
                                keepScreenOnWhenVmActive = keepScreenOnWhenVmActive,
                                sustainedPerformanceMode = sustainedPerformanceMode,
                                autoFullscreenOnLaunch = autoFullscreenOnLaunch,
                                vncTargetFps = vncTargetFps,
                                vncTurboVideoMode = vncTurboVideoMode,
                                diskTargetDirectoryName = diskTargetDirectoryName,
                                onSelectOsTheme = { vmViewModel.setOsTheme(it) },
                                onSetShowWelcomeOnLaunch = { vmViewModel.setShowWelcomeOnLaunch(it) },
                                onReopenWelcomeScreen = { vmViewModel.reopenWelcomeScreen() },
                                onSetKeepScreenOnWhenVmActive = { vmViewModel.setKeepScreenOnWhenVmActive(it) },
                                onSetSustainedPerformanceMode = { vmViewModel.setSustainedPerformanceMode(it) },
                                onSetAutoFullscreenOnLaunch = { vmViewModel.setAutoFullscreenOnLaunch(it) },
                                onSetTargetFps = { vmViewModel.setTargetFpsSetting(it) },
                                onSetTurboVideo = { vmViewModel.setTurboVideoSetting(it) },
                                onPickDiskTargetDirectoryClick = {
                                    diskTargetDirectoryPickerLauncher.launch(null)
                                },
                                onResetDiskTargetDirectoryClick = {
                                    vmViewModel.resetDiskTargetDirectoryToInternal()
                                },
                                onRunBinaryProbes = { vmViewModel.runQemuBinaryProbes() },
                                onRunLocalPortScan = { vmViewModel.runLocalPortScan() },
                                onRunQemuImgInfo = { path -> vmViewModel.runQemuImgInfoOnPath(path) },
                                onReExtractAllQemuFiles = { vmViewModel.reExtractAllQemuFiles() },
                                onClearSafCache = { vmViewModel.clearSafStagingCache() },
                                onClearTempFiles = { vmViewModel.clearTempAudioAndScreenshots() },
                                onExportFullDiagnostic = { ctx -> vmViewModel.exportFullSystemDiagnostic(ctx) },
                                onRefreshCheck = { vmViewModel.refreshPreFlight() },
                                onRequestOnDemandModule = { mod ->
                                    vmViewModel.requestOnDemandEngineModule(mod)
                                },
                                onUpdateAssetUrlOrHash = { id, url, sha ->
                                    vmViewModel.updateAssetUrlOrExpectedSha(id, url, sha)
                                },
                                onDownloadAsset = { id ->
                                    vmViewModel.downloadVmAsset(id)
                                },
                                onCancelAssetDownload = { id ->
                                    vmViewModel.cancelVmAssetDownload(id)
                                },
                                onDeleteAsset = { id ->
                                    vmViewModel.deleteVmAsset(id)
                                },
                                cvbiImportProgress = cvbiImportProgress,
                                onImportCvbiClick = {
                                    currentSafTarget = SafPickerTarget.IMPORT_VECTRAS_CVBI
                                    safPickerLauncher.launch(arrayOf("*/*"))
                                },
                                onCreateVmFromAsset = { id, launch ->
                                    vmViewModel.createQuickVmFromDownloadedAsset(id, launch)
                                },
                                onCreateVmClick = {
                                    vmViewModel.selectTab(AppTab.MACHINES)
                                    openCreateVmFromSetup = true
                                },
                                savedVms = virtualMachines,
                                hostBenchmarkResult = hostBenchmarkResult,
                                hostBenchmarkRunning = hostBenchmarkRunning,
                                onRunHostBenchmark = { vmViewModel.runHostCpuBenchmark() },
                                onAutoFixVm = { vm -> vmViewModel.autoOptimizeVm(vm) },
                                onAutoFixAllVms = { vmViewModel.autoFixAllVms() },
                                onBoostAllVms = { vmViewModel.boostAllVmsToMaxSpeed() },
                                onCheckLocalDisk = { path -> vmViewModel.checkLocalDisk(path) },
                                onCompactLocalDisk = { path -> vmViewModel.compactLocalQcow2Disk(path) },
                                useNativeSurfaceRenderer = useNativeSurfaceRenderer,
                                onToggleNativeSurfaceRenderer = { vmViewModel.toggleNativeSurfaceRenderer() },
                                globalSpeedOverrideEnabled = globalSpeedOverrideEnabled,
                                globalSpeedProfile = globalSpeedProfile,
                                globalTcgTbSizeMb = globalTcgTbSizeMb,
                                globalDiskCacheMode = globalDiskCacheMode,
                                globalDiskAioMode = globalDiskAioMode,
                                globalIoThreadEnabled = globalIoThreadEnabled,
                                globalPinPerformanceCores = globalPinPerformanceCores,
                                globalFastTrimDiscard = globalFastTrimDiscard,
                                globalRamPreallocEnabled = globalRamPreallocEnabled,
                                startVmsMuted = startVmsMuted,
                                onSetGlobalSpeedOverrideEnabled = { vmViewModel.setGlobalSpeedOverrideEnabled(it) },
                                onSetGlobalSpeedProfile = { vmViewModel.setGlobalSpeedProfile(it) },
                                onSetGlobalTcgTbSizeMb = { vmViewModel.setGlobalTcgTbSizeMb(it) },
                                onSetGlobalDiskCacheMode = { vmViewModel.setGlobalDiskCacheMode(it) },
                                onSetGlobalDiskAioMode = { vmViewModel.setGlobalDiskAioMode(it) },
                                onSetGlobalIoThreadEnabled = { vmViewModel.setGlobalIoThreadEnabled(it) },
                                onSetGlobalPinPerformanceCores = { vmViewModel.setGlobalPinPerformanceCores(it) },
                                onSetGlobalFastTrimDiscard = { vmViewModel.setGlobalFastTrimDiscard(it) },
                                onSetGlobalRamPreallocEnabled = { vmViewModel.setGlobalRamPreallocEnabled(it) },
                                onSetStartVmsMuted = { vmViewModel.setStartVmsMuted(it) }
                            )
                        }
                    }
                }
            }
        }

        val driversVm = driversSheetVmId?.let { id -> virtualMachines.firstOrNull { it.id == id } }
        if (driversVm != null) {
            VmDriversBottomSheet(
                vm = driversVm,
                recommendedIds = remember(driversVm) { vmViewModel.getRecommendedDriverIdsForVm(driversVm) },
                driverStates = vmDriverStates,
                packagedIsoInfo = vmPackagedDriverIsos[driversVm.id],
                isPackagingIso = vmIsPackagingDriverIso[driversVm.id] == true,
                onRefreshVmDrivers = { vmId -> vmViewModel.refreshDriversForVm(vmId) },
                onDownloadAndAutoPackage = { vm, drvId -> vmViewModel.downloadAndAutoPackageVmDriver(vm, drvId) },
                onCancelDownload = { vmId, drvId -> vmViewModel.cancelVmDriverDownload(vmId, drvId) },
                onRepackageAndMountIso = { vm -> vmViewModel.repackageAndMountVmDriverIso(vm) },
                onDownloadCustomUrl = { vm, url -> vmViewModel.downloadCustomDriverUrlForVm(vm, url) },
                onQuickSwitchGpu = { vm, gpu -> vmViewModel.quickSwitchVmGpu(vm, gpu) },
                onImportLocalIsoClick = { target ->
                    driversSheetVmId = null
                    mountTargetVm = target
                    currentSafTarget = SafPickerTarget.MOUNT_VM_DRIVERS_ISO
                    safPickerLauncher.launch(arrayOf("*/*"))
                },
                onDismiss = { driversSheetVmId = null }
            )
        }
    }
}

@Composable
private fun SnapVmTopAppBar(
    processState: QemuProcessState,
    activeEngineId: String,
    activePid: Int?,
    primaryAbi: String,
    bannerMessage: String?,
    onDismissBanner: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeOsTheme = LocalOsVisualTheme.current
    val tokens = LocalSnapVmThemeTokens.current
    val topBarBg = when (activeOsTheme) {
        OsVisualTheme.WINDOWS_7_AERO -> Color(0xCC112035)
        else -> MaterialTheme.colorScheme.surface
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(topBarBg)
            .statusBarsPadding()
    ) {
        when (activeOsTheme) {
            OsVisualTheme.WINDOWS_95_CLASSIC -> {
                SnapVmWindowHeaderStrip(
                    title = "SnapVM Studio — Hypervisor Manager",
                    tokens = tokens
                )
            }
            OsVisualTheme.WINDOWS_XP_LUNA -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(Brush.verticalGradient(tokens.headerGradientColors))
                )
            }
            OsVisualTheme.WINDOWS_11_FLUENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(tokens.primaryAccent)
                )
            }
            OsVisualTheme.WINDOWS_7_AERO -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Brush.horizontalGradient(listOf(tokens.specularInnerBorderColor, tokens.primaryAccent, tokens.specularInnerBorderColor)))
                )
            }
            else -> Unit
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tokens.hasTrafficLights) {
                            MacTrafficLightDots(dotSize = 10.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Default.DeveloperBoard,
                                contentDescription = "SnapVM Studio Logo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "SnapVM Studio",
                            style = if (tokens.useMonospaceHeaders) {
                                MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Move ABI and Engine PID badges to subtitle row so SnapVM Studio title is never cut off
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(tokens.nestedPanelShape())
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = primaryAbi.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        val isLive = processState == QemuProcessState.RUNNING || processState == QemuProcessState.PAUSED
                        Box(
                            modifier = Modifier
                                .clip(tokens.nestedPanelShape())
                                .background(
                                    if (isLive) MaterialTheme.colorScheme.secondaryContainer
                                    else if (processState == QemuProcessState.ERROR) MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isLive) "$activeEngineId (${activePid ?: "?"})" else processState.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLive) MaterialTheme.colorScheme.secondary
                                else if (processState == QemuProcessState.ERROR) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("top_bar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = "By Lord Bradley Callison • ${activeOsTheme.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            AnimatedVisibility(visible = bannerMessage != null) {
                bannerMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(tokens.nestedPanelShape())
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissBanner,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notification",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = if (tokens.hasWin95Bevel) 2.dp else 1.dp,
            color = if (tokens.hasWin95Bevel) tokens.bevelShadowColor else tokens.borderColor.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun SnapVmBottomNavigation(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val tokens = LocalSnapVmThemeTokens.current
    val navBg = when (tokens.theme) {
        OsVisualTheme.WINDOWS_7_AERO -> Color(0xCC112035)
        else -> tokens.surfaceColor
    }
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = if (tokens.hasWin95Bevel) tokens.chipSelectedLabelColor else tokens.primaryAccent,
        selectedTextColor = tokens.primaryAccent,
        indicatorColor = tokens.chipSelectedContainerColor,
        unselectedIconColor = tokens.textSecondary,
        unselectedTextColor = tokens.textSecondary
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = if (tokens.hasWin95Bevel) 2.dp else 1.dp,
            color = if (tokens.hasWin95Bevel) tokens.bevelLightColor else tokens.borderColor.copy(alpha = 0.65f)
        )
        NavigationBar(
            containerColor = navBg,
            tonalElevation = if (tokens.hasWin95Bevel) 0.dp else 6.dp
        ) {
            NavigationBarItem(
                selected = selectedTab == AppTab.MACHINES,
                onClick = { onSelectTab(AppTab.MACHINES) },
                icon = { Icon(Icons.Default.Computer, contentDescription = "Machines") },
                label = {
                    Text(
                        "Machines",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_machines")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.DISKS_SNAPSHOTS,
                onClick = { onSelectTab(AppTab.DISKS_SNAPSHOTS) },
                icon = { Icon(Icons.Default.Storage, contentDescription = "Disks & Snapshots") },
                label = {
                    Text(
                        "Disks",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_disks_snapshots")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.TELEMETRY,
                onClick = { onSelectTab(AppTab.TELEMETRY) },
                icon = { Icon(Icons.Default.Speed, contentDescription = "Telemetry") },
                label = {
                    Text(
                        "Stats",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_telemetry")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.DISPLAY_CONSOLE,
                onClick = { onSelectTab(AppTab.DISPLAY_CONSOLE) },
                icon = { Icon(Icons.Default.DesktopWindows, contentDescription = "Display & Console") },
                label = {
                    Text(
                        "Display",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_display_console")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.SETUP_ASSETS_LICENSES,
                onClick = { onSelectTab(AppTab.SETUP_ASSETS_LICENSES) },
                icon = { Icon(Icons.Default.Build, contentDescription = "Tools, Settings & QEMU Files") },
                label = {
                    Text(
                        "Tools",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_setup_assets")
            )
        }
    }
}

@Composable
private fun SnapVmNavigationRail(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val tokens = LocalSnapVmThemeTokens.current
    val railColors = androidx.compose.material3.NavigationRailItemDefaults.colors(
        selectedIconColor = if (tokens.hasWin95Bevel) tokens.chipSelectedLabelColor else tokens.primaryAccent,
        selectedTextColor = tokens.primaryAccent,
        indicatorColor = tokens.chipSelectedContainerColor,
        unselectedIconColor = tokens.textSecondary,
        unselectedTextColor = tokens.textSecondary
    )
    NavigationRail(
        containerColor = if (tokens.theme == OsVisualTheme.WINDOWS_7_AERO) Color(0xCC112035) else tokens.surfaceColor,
        modifier = Modifier.fillMaxHeight()
    ) {
        NavigationRailItem(
            selected = selectedTab == AppTab.MACHINES,
            onClick = { onSelectTab(AppTab.MACHINES) },
            icon = { Icon(Icons.Default.Computer, contentDescription = "Machines") },
            label = { Text("Machines", maxLines = 1, softWrap = false) },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_machines")
        )
        NavigationRailItem(
            selected = selectedTab == AppTab.DISKS_SNAPSHOTS,
            onClick = { onSelectTab(AppTab.DISKS_SNAPSHOTS) },
            icon = { Icon(Icons.Default.Storage, contentDescription = "Disks & Snapshots") },
            label = { Text("Disks", maxLines = 1, softWrap = false) },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_disks_snapshots")
        )
        NavigationRailItem(
            selected = selectedTab == AppTab.TELEMETRY,
            onClick = { onSelectTab(AppTab.TELEMETRY) },
            icon = { Icon(Icons.Default.Speed, contentDescription = "Telemetry") },
            label = { Text("Stats", maxLines = 1, softWrap = false) },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_telemetry")
        )
        NavigationRailItem(
            selected = selectedTab == AppTab.DISPLAY_CONSOLE,
            onClick = { onSelectTab(AppTab.DISPLAY_CONSOLE) },
            icon = { Icon(Icons.Default.DesktopWindows, contentDescription = "Display & Console") },
            label = { Text("Display", maxLines = 1, softWrap = false) },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_display_console")
        )
        NavigationRailItem(
            selected = selectedTab == AppTab.SETUP_ASSETS_LICENSES,
            onClick = { onSelectTab(AppTab.SETUP_ASSETS_LICENSES) },
            icon = { Icon(Icons.Default.Build, contentDescription = "Tools, Settings & QEMU Files") },
            label = { Text("Tools", maxLines = 1, softWrap = false) },
            colors = railColors,
            modifier = Modifier.testTag("rail_tab_setup_assets")
        )
    }
}
