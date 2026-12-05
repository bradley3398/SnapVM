package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.example.engine.applyDisplayShaderFilter
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.VirtualMachineEntity
import com.example.data.VmSnapshotEntity
import com.example.engine.ConsoleLogLine
import com.example.engine.ExternalDisplayInfo
import com.example.engine.GamepadControllerMapper
import com.example.engine.KeySymMap
import com.example.engine.PointerAcceleration
import com.example.engine.QemuCommandBuilder
import com.example.engine.QemuProcessState
import com.example.engine.QmpClient
import com.example.engine.QmpLiveInspectorSnapshot
import com.example.engine.SharedFolderFileItem
import com.example.engine.ThermalThrottleStatus
import com.example.engine.UsbOtgDeviceInfo
import com.example.engine.VncClient
import com.example.engine.VncConnectionState
import com.example.ui.components.NativeDisplaySurfaceView
import com.example.ui.theme.LocalSnapVmThemeTokens
import com.example.ui.theme.buttonShape
import com.example.ui.theme.nestedPanelShape
import com.example.ui.theme.snapVmFilterChipBorder
import com.example.ui.theme.snapVmFilterChipColors
import com.example.ui.theme.snapVmSunkenPanel
import com.example.viewmodel.CursorInputMode
import com.example.viewmodel.CustomKeyMacro
import com.example.viewmodel.ResolutionScalingMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun DisplayAndConsoleScreen(
    activeVm: VirtualMachineEntity?,
    processState: QemuProcessState,
    activePid: Int?,
    activeCommandLine: String,
    consoleLogs: List<ConsoleLogLine>,
    vmRuntimeErrors: List<ConsoleLogLine> = emptyList(),
    lastError: String? = null,
    onClearVmErrors: () -> Unit = {},
    serialConsoleText: String = "",
    onSendSerialText: (String) -> Unit = {},
    vncConnectionState: VncConnectionState,
    vncClient: VncClient,
    useNativeSurfaceRenderer: Boolean = true,
    onToggleNativeSurfaceRenderer: () -> Unit = {},
    onOpenExternalDisplay: (String, Int) -> Unit = { _, _ -> },
    vncCurrentFps: Int = 0,
    vncTargetFps: Int = 120,
    vncTurboVideoMode: Boolean = true,
    vncActiveButtonMask: Int = 0,
    audioStreaming: Boolean = false,
    audioMuted: Boolean = false,
    isImmersiveFullscreen: Boolean,
    scalingMode: ResolutionScalingMode,
    cursorMode: CursorInputMode,
    onToggleFullscreen: (Boolean) -> Unit,
    onCycleScalingMode: () -> Unit,
    onToggleCursorMode: () -> Unit,
    onCycleTargetFps: () -> Unit = {},
    onToggleTurboVideoMode: () -> Unit = {},
    onToggleAudioMute: () -> Unit = {},
    onPasteClipboardToVm: () -> Unit = {},
    onTypeClipboardViaQmp: () -> Unit = {},
    onSendMacro: (QmpClient.MacroCombo) -> Unit = {},
    onQmpBalloonReclaim: () -> Unit = {},
    onQmpWakeup: () -> Unit = {},
    liveInspector: QmpLiveInspectorSnapshot? = null,
    onRefreshLiveInspector: () -> Unit = {},
    onSetGuestNicLink: (Boolean) -> Unit = {},
    onInjectGuestNmi: () -> Unit = {},
    onConnectVnc: (Int) -> Unit,
    onDisconnectVnc: () -> Unit,
    onSendVncPointer: (buttonMask: Int, x: Int, y: Int) -> Unit,
    onSetVncPointerButton: (buttonBit: Int, pressed: Boolean) -> Unit = { _, _ -> },
    onSendVncKeyWithModifiers: (keysym: Int, ctrl: Boolean, alt: Boolean, shift: Boolean, superWin: Boolean) -> Unit,
    onSendVncKeyRaw: (keysym: Int, down: Boolean) -> Unit,
    onSendVncText: (String) -> Unit,
    onSendCtrlAltDel: () -> Unit,
    onSendBootAnyKey: () -> Unit = {},
    onMoveToBackground: () -> Unit = {},
    onQmpPause: () -> Unit,
    onQmpResume: () -> Unit,
    onQmpReset: () -> Unit,
    onQmpAcpiPowerdown: () -> Unit,
    onQmpScreenshot: () -> Unit,
    onRunCustomHmpCommand: (String) -> Unit,
    onHotSwapIsoClick: () -> Unit,
    onMountDriversIsoClick: () -> Unit = onHotSwapIsoClick,
    onMountVirtioDriversClick: () -> Unit = {},
    onMountQuickQxlDriverClick: () -> Unit = {},
    onMountDiskClick: () -> Unit = {},
    onRelaunchVmClick: () -> Unit = {},
    snapshots: List<VmSnapshotEntity> = emptyList(),
    onSaveSnapshot: (String) -> Unit = {},
    onLoadSnapshot: (VmSnapshotEntity) -> Unit = {},
    onDeleteSnapshot: (VmSnapshotEntity) -> Unit = {},
    onEjectIsoClick: () -> Unit = {},
    onClearLogs: () -> Unit,
    onCopyLogs: () -> Unit,
    onShareLogs: () -> Unit,
    thermalThrottleStatus: ThermalThrottleStatus = ThermalThrottleStatus(),
    renderScale: Float = 1.0f,
    isSandboxSession: Boolean = false,
    onWarmBootSaveExit: () -> Unit = {},
    onCycleRenderScale: () -> Unit = {},
    onEnterPipMode: () -> Unit = {},
    externalDisplays: List<ExternalDisplayInfo> = emptyList(),
    isExternalDisplayProjected: Boolean = false,
    onToggleExternalDisplay: () -> Unit = {},
    onSendRelativePointerDelta: (dx: Float, dy: Float, buttonMask: Int) -> Unit = { _, _, _ -> },
    shareServerRunning: Boolean = false,
    shareServerGuestUrl: String = "",
    shareServerWebDavPath: String = "",
    shareServerFiles: List<SharedFolderFileItem> = emptyList(),
    shareServerRootLabel: String = "",
    onStartShareServer: () -> Unit = {},
    onStopShareServer: () -> Unit = {},
    onRefreshShareServer: () -> Unit = {},
    onUploadUriToShareServer: (Uri) -> Unit = {},
    onDeleteShareServerFile: (String) -> Unit = {},
    usbDevices: List<UsbOtgDeviceInfo> = emptyList(),
    micCapturing: Boolean = false,
    micLevel: Float = 0f,
    onRefreshUsbDevices: () -> Unit = {},
    onRequestUsbPermission: (Int) -> Unit = {},
    onSetMicPassthrough: (Boolean) -> Unit = {},
    customMacros: List<CustomKeyMacro> = emptyList(),
    onAddCustomMacro: (String, String) -> Unit = { _, _ -> },
    onDeleteCustomMacro: (String) -> Unit = {},
    onSendCustomMacro: (CustomKeyMacro) -> Unit = {},
    displayShaderFilter: com.example.engine.DisplayShaderFilter = com.example.engine.DisplayShaderFilter.OFF,
    onSelectDisplayShaderFilter: (com.example.engine.DisplayShaderFilter) -> Unit = {},
    arrSyncEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onTriggerKeyHaptic: () -> Unit = {},
    onTriggerGamepadHaptic: () -> Unit = {},
    crashDiagnosis: com.example.engine.QemuCrashDiagnosis? = null,
    onAutoFixAndRelaunch: () -> Unit = {},
    lanRemoteState: com.example.engine.LanRemoteSessionState = com.example.engine.LanRemoteSessionState(),
    onToggleLanStream: (Boolean) -> Unit = {},
    isRecordingVm: Boolean = false,
    recordingElapsedSeconds: Long = 0L,
    onToggleRecording: () -> Unit = {},
    webcamState: com.example.engine.WebcamBridgeState = com.example.engine.WebcamBridgeState(),
    onToggleWebcam: () -> Unit = {},
    onSwitchWebcamCamera: () -> Unit = {},
    batterySnapshot: com.example.engine.HostBatterySnapshot = com.example.engine.HostBatterySnapshot(),
    lastOcrResult: com.example.engine.GuestSnapAndTextResult? = null,
    onCaptureOcr: () -> Unit = {},
    onDismissOcr: () -> Unit = {},
    lastBenchmarkCard: com.example.engine.BenchmarkFlexCardResult? = null,
    onGenerateBenchmarkCard: () -> Unit = {},
    onDismissBenchmarkCard: () -> Unit = {},
    audioVolume: Float = 1.0f,
    audioLatencyMode: com.example.engine.AudioLatencyMode = com.example.engine.AudioLatencyMode.SMOOTH_ANTI_CRACKLE,
    pttMicActive: Boolean = false,
    onAudioVolumeChange: (Float) -> Unit = {},
    onAudioLatencyModeChange: (com.example.engine.AudioLatencyMode) -> Unit = {},
    onPttMicChange: (Boolean) -> Unit = {},
    gamepadConfig: com.example.engine.GamepadOverlayConfig = com.example.engine.GamepadOverlayConfig(),
    onSaveGamepadConfig: (com.example.engine.GamepadOverlayConfig) -> Unit = {},
    kioskModeLocked: Boolean = false,
    onLockKiosk: () -> Unit = {},
    onUnlockKiosk: (String) -> Boolean = { true },
    activeVirtualMonitor: Int = 1,
    onSelectVirtualMonitor: (Int) -> Unit = {},
    activeSlotIndex: Int = 1,
    secondaryVmName: String? = null,
    secondaryProcessState: QemuProcessState = QemuProcessState.STOPPED,
    onSwitchVmSlot: (Int) -> Unit = {},
    onStopSlot2: () -> Unit = {},
    onPingGuestAgent: () -> Unit = {},
    onSyncGuestClock: () -> Unit = {},
    onExportCrashDump: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val displayBackend = activeVm?.displayBackend ?: QemuCommandBuilder.DISPLAY_VNC
    val displayPort = activeVm?.displayPort ?: 5900

    var showSnapshotsDialog by remember { mutableStateOf(false) }
    var showInspectorDialog by remember { mutableStateOf(false) }
    var showGamepadOverlay by remember { mutableStateOf(false) }
    var showShareDrawerDialog by remember { mutableStateOf(false) }
    var showUsbMicDialog by remember { mutableStateOf(false) }
    var showAddMacroDialog by remember { mutableStateOf(false) }
    var showLanQrDialog by remember { mutableStateOf(false) }
    var showAudioMixerDialog by remember { mutableStateOf(false) }
    var showShaderPickerDialog by remember { mutableStateOf(false) }
    var showQuickComboBar by remember { mutableStateOf(false) }
    var showPerfHud by remember { mutableStateOf(true) }
    var showKioskUnlockDialog by remember { mutableStateOf(false) }
    var kioskPinInput by remember { mutableStateOf("") }
    var kioskPinError by remember { mutableStateOf(false) }
    var newMacroLabel by remember { mutableStateOf("") }
    var newMacroCombo by remember { mutableStateOf("ctrl+shift+esc") }
    var newSnapshotTag by remember { mutableStateOf("") }
    var showDisplayView by remember { mutableStateOf(true) }
    var consoleSubTab by remember { mutableIntStateOf(0) } // 0 = Interactive Serial (ttyAMA0), 1 = Logcat / QMP HMP
    var serialCommandText by remember { mutableStateOf("") }
    var showProKeyboardToolbar by remember { mutableStateOf(!isImmersiveFullscreen) }
    var softKeyboardActive by remember { mutableStateOf(false) }
    var liveImeFieldValue by remember { mutableStateOf(TextFieldValue(" ", TextRange(1))) }
    var showFunctionKeysRow by remember { mutableStateOf(false) }
    var showQuickMacrosMenu by remember { mutableStateOf(false) }
    var showHudMacrosMenu by remember { mutableStateOf(false) }
    var hudExpanded by remember { mutableStateOf(false) }
    var perfHudFullContainer by remember { mutableStateOf(false) }
    var edgeSliderOffsetY by remember { mutableFloatStateOf(0f) }
    var showLiveErrorWindow by remember(activeVm?.id) { mutableStateOf(false) }
    var dismissedErrorCount by remember(activeVm?.id) { mutableIntStateOf(0) }

    val shareUploadPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadUriToShareServer(uri)
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetMicPassthrough(true)
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleWebcam()
        }
    }
    val gamepadMapper = remember(onSendVncKeyRaw, onSendRelativePointerDelta, onSetVncPointerButton) {
        GamepadControllerMapper(
            sendKey = { keysym, down -> onSendVncKeyRaw(keysym, down) },
            sendMouseDelta = { dx, dy -> onSendRelativePointerDelta(dx, dy, 0) },
            sendMouseButton = { bit, down -> onSetVncPointerButton(bit, down) }
        )
    }
    val combinedRuntimeErrors = remember(vmRuntimeErrors, lastError, vncConnectionState) {
        val list = vmRuntimeErrors.toMutableList()
        if (!lastError.isNullOrBlank() && list.none { it.text == lastError }) {
            list.add(ConsoleLogLine("LIVE", "EGL_ERR", lastError))
        }
        val vncErr = (vncConnectionState as? VncConnectionState.Error)?.message
        if (!vncErr.isNullOrBlank() && list.none { it.text == vncErr }) {
            list.add(ConsoleLogLine("VNC", "VNC_ERR", vncErr))
        }
        list
    }
    val hasCriticalRuntimeError = remember(combinedRuntimeErrors) {
        combinedRuntimeErrors.any { it.stream == "EGL_ERR" || it.stream == "VNC_ERR" }
    }
    LaunchedEffect(combinedRuntimeErrors.size, hasCriticalRuntimeError, processState) {
        if ((processState == QemuProcessState.RUNNING || processState == QemuProcessState.ERROR) &&
            hasCriticalRuntimeError &&
            combinedRuntimeErrors.size > dismissedErrorCount
        ) {
            showLiveErrorWindow = true
        }
    }
    val serialHasPrompt = remember(serialConsoleText) {
        serialConsoleText.contains("login:", ignoreCase = true) ||
            serialConsoleText.contains("~#") ||
            serialConsoleText.contains("~$") ||
            serialConsoleText.contains(":/#")
    }

    LaunchedEffect(isImmersiveFullscreen) {
        if (isImmersiveFullscreen) {
            showProKeyboardToolbar = false
            hudExpanded = false
        }
    }

    // Sticky Modifier States
    var stickyCtrl by remember { mutableStateOf(false) }
    var stickyAlt by remember { mutableStateOf(false) }
    var stickyShift by remember { mutableStateOf(false) }
    var stickySuper by remember { mutableStateOf(false) }

    // Trackpad virtual cursor coordinates + ballistic sub-pixel pointer acceleration
    var trackpadX by remember { mutableFloatStateOf(400f) }
    var trackpadY by remember { mutableFloatStateOf(300f) }
    var lastSyncedFbDims by remember { mutableStateOf(0 to 0) }
    var trackpadDraggingButton by remember { mutableStateOf(false) }
    var lastSingleTapMs by remember { mutableLongStateOf(0L) }
    var pointerSpeedScale by remember { mutableFloatStateOf(1.4f) }
    val pointerAcceleration = remember { PointerAcceleration(1.4f) }
    val pointerCoroutineScope = rememberCoroutineScope()
    val densityPx = LocalDensity.current.density

    LaunchedEffect(pointerSpeedScale) {
        pointerAcceleration.speedScale = pointerSpeedScale
    }

    val connectedFbDims = (vncConnectionState as? VncConnectionState.Connected)?.let { it.width to it.height }
    LaunchedEffect(connectedFbDims) {
        val (fbW, fbH) = connectedFbDims ?: return@LaunchedEffect
        if (fbW > 0 && fbH > 0 && connectedFbDims != lastSyncedFbDims) {
            val cx = (fbW / 2f).coerceIn(0f, (fbW - 1).coerceAtLeast(0).toFloat())
            val cy = (fbH / 2f).coerceIn(0f, (fbH - 1).coerceAtLeast(0).toFloat())
            trackpadX = cx
            trackpadY = cy
            lastSyncedFbDims = connectedFbDims
            if (cursorMode == CursorInputMode.TRACKPAD_RELATIVE) {
                onSendVncPointer(0, cx.toInt(), cy.toInt())
            }
        }
    }

    var textToSend by remember { mutableStateOf("") }
    var hmpCommandText by remember { mutableStateOf("") }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val latestVncClient by rememberUpdatedState(vncClient)
    val latestCanvasSize by rememberUpdatedState(canvasSize)
    val latestCursorMode by rememberUpdatedState(cursorMode)
    val latestScalingMode by rememberUpdatedState(scalingMode)
    val latestSoftKeyboardActive by rememberUpdatedState(softKeyboardActive)
    val latestDensity by rememberUpdatedState(densityPx)
    val latestSendPointer by rememberUpdatedState(onSendVncPointer)
    val logListState = rememberLazyListState()
    val surfaceFocusRequester = remember { FocusRequester() }
    val imeFocusRequester = remember { FocusRequester() }

    LaunchedEffect(softKeyboardActive) {
        if (softKeyboardActive) {
            delay(60L)
            try {
                imeFocusRequester.requestFocus()
            } catch (_: Exception) {
            }
            keyboardController?.show()
        }
    }

    val toggleVmSoftKeyboard: () -> Unit = {
        if (softKeyboardActive) {
            softKeyboardActive = false
            keyboardController?.hide()
        } else {
            softKeyboardActive = true
            showProKeyboardToolbar = true
        }
    }

    LaunchedEffect(consoleLogs.size) {
        if (consoleLogs.isNotEmpty() && !showDisplayView) {
            logListState.animateScrollToItem(consoleLogs.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isImmersiveFullscreen) Color.Black else Color.Transparent)
            .padding(
                horizontal = if (isImmersiveFullscreen) 0.dp else 16.dp,
                vertical = if (isImmersiveFullscreen) 0.dp else 10.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (isImmersiveFullscreen) 0.dp else 8.dp)
    ) {
        // Top Display & QMP Control Bar (Hidden in fullscreen)
        AnimatedVisibility(visible = !isImmersiveFullscreen) {
            val tokens = LocalSnapVmThemeTokens.current
            val qmpToolbarListState = rememberLazyListState()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            FilterChip(
                                selected = showDisplayView,
                                onClick = { showDisplayView = true },
                                leadingIcon = {
                                    Icon(Icons.Default.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("$displayBackend :$displayPort", maxLines = 1, softWrap = false) },
                                colors = snapVmFilterChipColors(tokens),
                                border = snapVmFilterChipBorder(tokens, showDisplayView),
                                shape = tokens.buttonShape(),
                                modifier = Modifier.testTag("tab_vnc_display")
                            )
                        }
                        item {
                            val serialSelected = !showDisplayView && consoleSubTab == 0
                            FilterChip(
                                selected = serialSelected,
                                onClick = {
                                    consoleSubTab = 0
                                    showDisplayView = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(if (serialHasPrompt) "Serial Ready" else "Serial ttyAMA0", maxLines = 1, softWrap = false) },
                                colors = snapVmFilterChipColors(tokens),
                                border = snapVmFilterChipBorder(tokens, serialSelected),
                                shape = tokens.buttonShape(),
                                modifier = Modifier.testTag("tab_serial_console")
                            )
                        }
                        item {
                            val logsSelected = !showDisplayView && consoleSubTab == 1
                            FilterChip(
                                selected = logsSelected,
                                onClick = {
                                    consoleSubTab = 1
                                    showDisplayView = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Logs (${consoleLogs.size})", maxLines = 1, softWrap = false) },
                                colors = snapVmFilterChipColors(tokens),
                                border = snapVmFilterChipBorder(tokens, logsSelected),
                                shape = tokens.buttonShape(),
                                modifier = Modifier.testTag("tab_qemu_logcat")
                            )
                        }
                        item {
                            FilterChip(
                                selected = showLiveErrorWindow,
                                onClick = {
                                    showDisplayView = true
                                    showLiveErrorWindow = !showLiveErrorWindow
                                    if (!showLiveErrorWindow) dismissedErrorCount = combinedRuntimeErrors.size
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = if (combinedRuntimeErrors.isNotEmpty()) MaterialTheme.colorScheme.error else tokens.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (combinedRuntimeErrors.isNotEmpty()) "Errors (${combinedRuntimeErrors.size})" else "Errors",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.error,
                                    containerColor = tokens.chipUnselectedContainerColor,
                                    labelColor = tokens.textPrimary
                                ),
                                border = snapVmFilterChipBorder(tokens, showLiveErrorWindow),
                                shape = tokens.buttonShape(),
                                modifier = Modifier.testTag("toggle_live_error_window_chip")
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showDisplayView) {
                            val isWindowsVmForRdp = activeVm?.osFamily.equals("Windows", ignoreCase = true) == true ||
                                activeVm?.name?.contains("Win", ignoreCase = true) == true
                            if (isWindowsVmForRdp && processState == QemuProcessState.RUNNING) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(tokens.buttonShape())
                                        .background(tokens.chipSelectedContainerColor)
                                        .border(1.dp, tokens.secondaryAccent.copy(alpha = 0.85f), tokens.buttonShape())
                                        .clickable { onOpenExternalDisplay(QemuCommandBuilder.DISPLAY_RDP, displayPort) }
                                        .padding(horizontal = 9.dp, vertical = 7.dp)
                                        .testTag("aero_60fps_rdp_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DesktopWindows,
                                        contentDescription = "Launch Windows 7 Aero Glass 60 FPS over Local RDP (127.0.0.1:3389)",
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Aero 60 FPS (RDP)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.chipSelectedLabelColor,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            IconButton(
                                onClick = toggleVmSoftKeyboard,
                                modifier = Modifier.testTag("toggle_pro_keyboard_button")
                            ) {
                                Icon(
                                    imageVector = if (softKeyboardActive) Icons.Default.KeyboardHide else Icons.Default.Keyboard,
                                    contentDescription = "Pop Up On-Screen Keyboard",
                                    tint = if (softKeyboardActive || showProKeyboardToolbar) tokens.primaryAccent else tokens.textSecondary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(tokens.buttonShape())
                                    .background(tokens.chipSelectedContainerColor)
                                    .border(1.dp, tokens.primaryAccent.copy(alpha = 0.7f), tokens.buttonShape())
                                    .clickable { onToggleFullscreen(true) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .testTag("enter_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Enter Fullscreen Immersive Mode",
                                    tint = tokens.chipSelectedLabelColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Fullscreen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.chipSelectedLabelColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            IconButton(onClick = onCopyLogs, modifier = Modifier.testTag("copy_logs_button")) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Crash Report", tint = tokens.primaryAccent)
                            }
                            IconButton(onClick = onShareLogs, modifier = Modifier.testTag("share_logs_button")) {
                                Icon(Icons.Default.Share, contentDescription = "Export Crash Report", tint = tokens.secondaryAccent)
                            }
                            IconButton(onClick = onClearLogs, modifier = Modifier.testTag("clear_logs_button")) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Logs", tint = tokens.textSecondary)
                            }
                        }
                    }
                }

                // Live QMP Monitor & Bootloader Action Strip (Effortless LazyRow + Chevron Nudges)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .snapVmSunkenPanel(tokens, containerColor = tokens.surfaceColor)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { pointerCoroutineScope.launch { qmpToolbarListState.animateScrollBy(-260f) } },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Slide controls left", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                    }
                    LazyRow(
                        state = qmpToolbarListState,
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Fullscreen,
                                label = "Fullscreen",
                                onClick = { onToggleFullscreen(true) },
                                testTag = "qmp_fullscreen_button"
                            )
                        }
                        if (activeVm?.osFamily.equals("Windows", ignoreCase = true) == true ||
                            activeVm?.name?.contains("Win", ignoreCase = true) == true
                        ) {
                            item {
                                QmpActionChip(
                                    icon = Icons.Default.Album,
                                    label = "QXL Display Driver",
                                    onClick = onMountQuickQxlDriverClick,
                                    testTag = "qmp_mount_qxl_driver_button"
                                )
                            }
                            item {
                                QmpActionChip(
                                    icon = Icons.Default.DesktopWindows,
                                    label = "Aero 60 FPS (RDP)",
                                    onClick = { onOpenExternalDisplay(QemuCommandBuilder.DISPLAY_RDP, displayPort) },
                                    testTag = "qmp_aero_60fps_rdp_button"
                                )
                            }
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = "Boot Any Key",
                                onClick = onSendBootAnyKey,
                                testTag = "qmp_boot_any_key_quick_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.OpenInNew,
                                label = "Run in BG",
                                onClick = onMoveToBackground,
                                testTag = "qmp_run_in_background_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Album,
                                label = if (activeVm?.driverIsoName.isNullOrBlank()) "Mount ISO" else "Swap ISO",
                                onClick = onHotSwapIsoClick,
                                testTag = "qmp_hotswap_iso_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Album,
                                label = "Drivers ISO",
                                onClick = onMountDriversIsoClick,
                                testTag = "qmp_mount_drivers_iso_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = "VirtIO Drivers",
                                onClick = onMountVirtioDriversClick,
                                testTag = "qmp_mount_virtio_drivers_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Storage,
                                label = "Mount Disk",
                                onClick = onMountDiskClick,
                                testTag = "qmp_mount_disk_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = if (softKeyboardActive) "Hide Keyboard" else "Pop-Up Keyboard",
                                onClick = toggleVmSoftKeyboard,
                                testTag = "qmp_popup_keyboard_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.RestartAlt,
                                label = "Reset / Boot",
                                onClick = onQmpReset,
                                testTag = "qmp_reset_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.PlayArrow,
                                label = "Relaunch VM",
                                onClick = onRelaunchVmClick,
                                testTag = "qmp_relaunch_vm_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = "Boot Menu (Esc/F12)",
                                onClick = {
                                    onSendVncKeyWithModifiers(0xFF1B, false, false, false, false)
                                    onSendVncKeyWithModifiers(0xFFC9, false, false, false, false)
                                },
                                testTag = "qmp_boot_menu_button"
                            )
                        }
                        item {
                            if (processState == QemuProcessState.PAUSED) {
                                QmpActionChip(
                                    icon = Icons.Default.PlayArrow,
                                    label = "Resume",
                                    onClick = onQmpResume,
                                    testTag = "qmp_resume_button"
                                )
                            } else {
                                QmpActionChip(
                                    icon = Icons.Default.Pause,
                                    label = "Pause",
                                    onClick = onQmpPause,
                                    testTag = "qmp_pause_button"
                                )
                            }
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.PowerSettingsNew,
                                label = "ACPI Off",
                                onClick = onQmpAcpiPowerdown,
                                testTag = "qmp_acpi_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.CameraAlt,
                                label = "Screenshot",
                                onClick = onQmpScreenshot,
                                testTag = "qmp_screenshot_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.CameraAlt,
                                label = "Snapshots",
                                onClick = { showSnapshotsDialog = true },
                                testTag = "qmp_snapshots_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Eject,
                                label = "Eject ISO",
                                onClick = onEjectIsoClick,
                                testTag = "qmp_eject_iso_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = "${vncCurrentFps}/${vncTargetFps} FPS",
                                onClick = onCycleTargetFps,
                                testTag = "qmp_target_fps_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = if (audioMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                label = if (audioMuted) "Audio Off" else if (audioStreaming) "Audio Live" else "Audio On",
                                onClick = onToggleAudioMute,
                                testTag = "qmp_audio_mute_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.DesktopWindows,
                                label = if (vncTurboVideoMode) "16b Turbo" else "32b TrueColor",
                                onClick = onToggleTurboVideoMode,
                                testTag = "qmp_turbo_video_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = if (useNativeSurfaceRenderer) "SurfaceView HW" else "Compose Canvas",
                                onClick = onToggleNativeSurfaceRenderer,
                                testTag = "qmp_renderer_toggle_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.OpenInNew,
                                label = "Open aSPICE",
                                onClick = { onOpenExternalDisplay("SPICE", displayPort) },
                                testTag = "qmp_open_aspice_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.OpenInNew,
                                label = "Open RDP",
                                onClick = { onOpenExternalDisplay("RDP", 3389) },
                                testTag = "qmp_open_rdp_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.OpenInNew,
                                label = "External VNC",
                                onClick = { onOpenExternalDisplay("VNC", displayPort) },
                                testTag = "qmp_open_external_vnc_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.ContentPaste,
                                label = "Type Clipboard",
                                onClick = onTypeClipboardViaQmp,
                                testTag = "qmp_type_clipboard_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.ContentPaste,
                                label = "Paste -> VM",
                                onClick = onPasteClipboardToVm,
                                testTag = "qmp_paste_clipboard_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Memory,
                                label = "Balloon -256M",
                                onClick = onQmpBalloonReclaim,
                                testTag = "qmp_balloon_reclaim_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.WbSunny,
                                label = "Wakeup",
                                onClick = onQmpWakeup,
                                testTag = "qmp_wakeup_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Info,
                                label = "Inspector",
                                onClick = {
                                    onRefreshLiveInspector()
                                    showInspectorDialog = true
                                },
                                testTag = "qmp_inspector_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = "Boot Key",
                                onClick = onSendBootAnyKey,
                                testTag = "qmp_boot_any_key_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = "UEFI F2",
                                onClick = { onSendVncKeyWithModifiers(0xFFBF, false, false, false, false) },
                                testTag = "qmp_uefi_f2_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = "BIOS Del",
                                onClick = { onSendVncKeyWithModifiers(0xFFFF, false, false, false, false) },
                                testTag = "qmp_bios_del_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Bolt,
                                label = "Warm Exit",
                                onClick = onWarmBootSaveExit,
                                testTag = "qmp_warm_save_exit_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = if (renderScale < 0.9f) "0.75x Scale" else "1.0x Scale",
                                onClick = onCycleRenderScale,
                                testTag = "qmp_render_scale_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Gamepad,
                                label = if (showGamepadOverlay) "Hide Pad" else "Gamepad",
                                onClick = { showGamepadOverlay = !showGamepadOverlay },
                                testTag = "qmp_gamepad_toggle_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.FolderShared,
                                label = if (shareServerRunning) "Share LIVE" else "Share Folder",
                                onClick = {
                                    onRefreshShareServer()
                                    showShareDrawerDialog = true
                                },
                                testTag = "qmp_share_drawer_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Usb,
                                label = if (micCapturing) "USB • MIC" else "USB / Mic",
                                onClick = {
                                    onRefreshUsbDevices()
                                    showUsbMicDialog = true
                                },
                                testTag = "qmp_usb_mic_drawer_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.PictureInPictureAlt,
                                label = "PiP Window",
                                onClick = onEnterPipMode,
                                testTag = "qmp_pip_button"
                            )
                        }
                        item {
                            val extCount = externalDisplays.size
                            QmpActionChip(
                                icon = Icons.Default.Cast,
                                label = when {
                                    isExternalDisplayProjected -> "Touchpad Mode"
                                    extCount > 0 -> "Ext Display ($extCount)"
                                    else -> "Ext Display"
                                },
                                onClick = onToggleExternalDisplay,
                                testTag = "qmp_external_display_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.DesktopWindows,
                                label = "Filter: ${displayShaderFilter.label}",
                                onClick = { showShaderPickerDialog = true },
                                testTag = "qmp_display_shader_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Keyboard,
                                label = if (showQuickComboBar) "Hide Combos" else "Quick Combos",
                                onClick = { showQuickComboBar = !showQuickComboBar },
                                testTag = "qmp_quick_combos_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Bolt,
                                label = if (isRecordingVm) "Stop REC" else "Record MP4",
                                onClick = onToggleRecording,
                                testTag = "qmp_record_mp4_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Cast,
                                label = if (lanRemoteState.enabled) "LAN LIVE" else "LAN QR",
                                onClick = { showLanQrDialog = true },
                                testTag = "qmp_lan_qr_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = "Audio Mixer",
                                onClick = { showAudioMixerDialog = true },
                                testTag = "qmp_audio_mixer_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.DesktopWindows,
                                label = if (webcamState.isStreaming) "Cam LIVE" else "Webcam",
                                onClick = {
                                    if (webcamState.isStreaming) {
                                        onToggleWebcam()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onToggleWebcam() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                testTag = "qmp_webcam_bridge_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.ContentPaste,
                                label = "Snap & OCR",
                                onClick = onCaptureOcr,
                                testTag = "qmp_snap_ocr_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Speed,
                                label = "Flex Card",
                                onClick = onGenerateBenchmarkCard,
                                testTag = "qmp_flex_card_button"
                            )
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Info,
                                label = if (showPerfHud) "HUD On" else "HUD Off",
                                onClick = { showPerfHud = !showPerfHud },
                                testTag = "qmp_perf_hud_toggle_button"
                            )
                        }
                        if ((activeVm?.virtualDisplayCount ?: 1) >= 2) {
                            item {
                                QmpActionChip(
                                    icon = Icons.Default.DesktopWindows,
                                    label = "Monitor $activeVirtualMonitor",
                                    onClick = { onSelectVirtualMonitor(if (activeVirtualMonitor == 1) 2 else 1) },
                                    testTag = "qmp_monitor_switch_button"
                                )
                            }
                        }
                        if (secondaryVmName != null) {
                            item {
                                QmpActionChip(
                                    icon = Icons.Default.DesktopWindows,
                                    label = if (activeSlotIndex == 1) "Slot 1 -> Slot 2 ($secondaryVmName)" else "Slot 2 -> Slot 1",
                                    onClick = { onSwitchVmSlot(if (activeSlotIndex == 1) 2 else 1) },
                                    testTag = "qmp_dual_vm_slot_switch"
                                )
                            }
                        }
                        item {
                            QmpActionChip(
                                icon = Icons.Default.Info,
                                label = if (kioskModeLocked) "Kiosk Locked" else "Kiosk Lock",
                                onClick = {
                                    if (kioskModeLocked) showKioskUnlockDialog = true else onLockKiosk()
                                },
                                testTag = "qmp_kiosk_lock_button"
                            )
                        }
                    }
                    IconButton(
                        onClick = { pointerCoroutineScope.launch { qmpToolbarListState.animateScrollBy(260f) } },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Slide controls right", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (showDisplayView) {
            // Non-fullscreen Compact Connection, Media & Scaling Strip (single-line, zero vertical text wrap)
            AnimatedVisibility(visible = !isImmersiveFullscreen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val throttleTag = if (thermalThrottleStatus.isThrottled) {
                            " • THERMAL ${String.format(java.util.Locale.US, "%.0f", thermalThrottleStatus.currentTempC)}°C"
                        } else {
                            ""
                        }
                        val statusText = when (vncConnectionState) {
                            is VncConnectionState.Disconnected -> "$displayBackend 127.0.0.1:$displayPort$throttleTag"
                            is VncConnectionState.Connecting -> "Connecting :$displayPort...$throttleTag"
                            is VncConnectionState.Connected -> "${vncConnectionState.width}x${vncConnectionState.height} • ${vncCurrentFps}/${vncTargetFps} FPS$throttleTag"
                            is VncConnectionState.Error -> vncConnectionState.message
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            color = when (vncConnectionState) {
                                is VncConnectionState.Connected -> MaterialTheme.colorScheme.secondary
                                is VncConnectionState.Error -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            ProKeyButton(
                                label = cursorMode.label,
                                onClick = onToggleCursorMode,
                                testTag = "toggle_cursor_input_mode_button"
                            )
                            if (cursorMode == CursorInputMode.TRACKPAD_RELATIVE) {
                                ProKeyButton(
                                    label = "${pointerSpeedScale}x",
                                    onClick = {
                                        pointerSpeedScale = when (pointerSpeedScale) {
                                            0.7f -> 1.0f
                                            1.0f -> 1.4f
                                            1.4f -> 2.0f
                                            else -> 0.7f
                                        }
                                    }
                                )
                            }
                            ProKeyButton(
                                label = scalingMode.label,
                                onClick = onCycleScalingMode
                            )
                            if (vncConnectionState is VncConnectionState.Connected || vncConnectionState is VncConnectionState.Connecting) {
                                IconButton(
                                    onClick = onDisconnectVnc,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("vnc_disconnect_button")
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = "Disconnect", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                IconButton(
                                    onClick = { onConnectVnc(displayPort) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("vnc_connect_button")
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = "Connect", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    // Active Mounted Disk & Boot ISO + Volume Key Mouse Click Indicator + Eco Guard Banner
                    activeVm?.let { vm ->
                        val isoLabel = vm.driverIsoName?.ifBlank { null } ?: "No ISO"
                        val clickBadge = when {
                            (vncActiveButtonMask and 1) != 0 && (vncActiveButtonMask and 4) != 0 -> " • [L+R CLICK]"
                            (vncActiveButtonMask and 1) != 0 -> " • [L-CLICK]"
                            (vncActiveButtonMask and 4) != 0 -> " • [R-CLICK]"
                            else -> " • Vol+ L-Click / Vol- R-Click"
                        }
                        val sandboxBadge = if (isSandboxSession) " • SANDBOX (-snapshot)" else ""
                        Text(
                            text = "Disk: ${vm.primaryImageName.ifBlank { "None" }} • ISO: $isoLabel$sandboxBadge$clickBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSandboxSession) Color(0xFFFFAB00) else if (vncActiveButtonMask != 0) MaterialTheme.colorScheme.secondary else if (vm.driverIsoName.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    AnimatedVisibility(visible = thermalThrottleStatus.isThrottled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("eco_thermal_battery_guard_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Eco Guard Active",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Eco Guard Active: ${thermalThrottleStatus.triggerReason ?: "Thermal/Battery Cap"} -> ${thermalThrottleStatus.effectiveFps} FPS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF59E0B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val hasActiveFrame = vncConnectionState is VncConnectionState.Connected &&
                vncConnectionState.width > 0 &&
                vncConnectionState.height > 0

            // Primary Edge-to-Edge Display Surface + Sibling Floating Fullscreen HUD (isolated from canvas pointerInput)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("vnc_framebuffer_container")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isImmersiveFullscreen || hasActiveFrame) {
                                Modifier.background(Color.Black)
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            }
                        )
                        .focusRequester(surfaceFocusRequester)
                        .focusable()
                        .onPreviewKeyEvent { keyEvent ->
                            val nativeEvt = keyEvent.nativeKeyEvent
                            val nativeCode = nativeEvt.keyCode
                            val isDown = keyEvent.type == KeyEventType.KeyDown
                            val shouldIntercept =
                                nativeCode == KeyEvent.KEYCODE_ESCAPE ||
                                    nativeCode == KeyEvent.KEYCODE_META_LEFT ||
                                    nativeCode == KeyEvent.KEYCODE_META_RIGHT ||
                                    (nativeCode == KeyEvent.KEYCODE_TAB && nativeEvt.isAltPressed) ||
                                    (nativeCode in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12)
                            if (shouldIntercept) {
                                val keysym = KeySymMap.fromAndroidKeyEvent(nativeEvt, nativeCode)
                                if (keysym != null) {
                                    if (isDown && hapticsEnabled) onTriggerKeyHaptic()
                                    if (nativeCode == KeyEvent.KEYCODE_TAB && nativeEvt.isAltPressed && isDown) {
                                        onSendVncKeyWithModifiers(0xFF09, false, true, false, false)
                                    } else {
                                        onSendVncKeyRaw(keysym, isDown)
                                    }
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                        .onKeyEvent { keyEvent ->
                            val nativeCode = keyEvent.nativeKeyEvent.keyCode
                            val isDown = keyEvent.type == KeyEventType.KeyDown
                            when (nativeCode) {
                                KeyEvent.KEYCODE_VOLUME_UP -> {
                                    onSetVncPointerButton(1, isDown)
                                    true
                                }
                                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                                    onSetVncPointerButton(4, isDown)
                                    true
                                }
                                else -> {
                                    val keysym = KeySymMap.fromAndroidKeyEvent(keyEvent.nativeKeyEvent, nativeCode)
                                    if (keysym != null) {
                                        if (isDown && hapticsEnabled) onTriggerKeyHaptic()
                                        onSendVncKeyRaw(keysym, isDown)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }
                        }
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                        // Single stable pointerInput(Unit) prevents VNC frame arrivals from
                        // canceling/restarting active drags mid-glide!
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (!latestSoftKeyboardActive) {
                                surfaceFocusRequester.requestFocus()
                            } else {
                                try {
                                    imeFocusRequester.requestFocus()
                                } catch (_: Exception) {
                                }
                            }

                            val (fbWidth, fbHeight) = latestVncClient.currentFramebufferSize()
                            if (fbWidth <= 0 || fbHeight <= 0) return@awaitEachGesture
                            val fbMaxX = (fbWidth - 1).coerceAtLeast(0).toFloat()
                            val fbMaxY = (fbHeight - 1).coerceAtLeast(0).toFloat()
                            val downTimeMs = down.uptimeMillis
                            var lastEventTimeMs = downTimeMs
                            var totalTravelPx = 0f
                            var isMultiTouch = false
                            var twoFingerScrollAccum = 0f

                            if (latestCursorMode == CursorInputMode.DIRECT_TOUCH) {
                                val cSize = latestCanvasSize
                                if (cSize.width <= 0 || cSize.height <= 0) return@awaitEachGesture
                                var (lastVx, lastVy) = mapCanvasPointToFramebuffer(
                                    touchX = down.position.x,
                                    touchY = down.position.y,
                                    canvasWidth = cSize.width.toFloat(),
                                    canvasHeight = cSize.height.toFloat(),
                                    fbWidth = fbWidth,
                                    fbHeight = fbHeight,
                                    scalingMode = latestScalingMode
                                )
                                trackpadX = lastVx.toFloat()
                                trackpadY = lastVy.toFloat()
                                latestSendPointer(1, lastVx, lastVy)

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activeChange = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (activeChange != null && activeChange.pressed) {
                                        val delta = activeChange.positionChange()
                                        if (delta != Offset.Zero) {
                                            val curSize = latestCanvasSize
                                            if (curSize.width > 0 && curSize.height > 0) {
                                                val (vx, vy) = mapCanvasPointToFramebuffer(
                                                    touchX = activeChange.position.x,
                                                    touchY = activeChange.position.y,
                                                    canvasWidth = curSize.width.toFloat(),
                                                    canvasHeight = curSize.height.toFloat(),
                                                    fbWidth = fbWidth,
                                                    fbHeight = fbHeight,
                                                    scalingMode = latestScalingMode
                                                )
                                                lastVx = vx
                                                lastVy = vy
                                                trackpadX = vx.toFloat()
                                                trackpadY = vy.toFloat()
                                                latestSendPointer(1, vx, vy)
                                            }
                                            activeChange.consume()
                                        }
                                    }
                                    if (event.changes.none { it.pressed }) {
                                        // Release at final finger coordinate (never warp to 0, 0!)
                                        latestSendPointer(0, lastVx, lastVy)
                                        break
                                    }
                                }
                            } else {
                                // TRACKPAD_RELATIVE: zero-touchSlop raw finger glide + double-tap-drag + 2-finger scroll/right-click
                                var holdLeftButton = (downTimeMs - lastSingleTapMs) in 1L..270L
                                if (holdLeftButton) {
                                    trackpadDraggingButton = true
                                    latestSendPointer(1, trackpadX.toInt(), trackpadY.toInt())
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    val nowMs = event.changes.firstOrNull()?.uptimeMillis ?: downTimeMs
                                    val dtMs = (nowMs - lastEventTimeMs).coerceAtLeast(1L)
                                    lastEventTimeMs = nowMs

                                    if (pressedChanges.size >= 2) {
                                        if (holdLeftButton) {
                                            holdLeftButton = false
                                            trackpadDraggingButton = false
                                            latestSendPointer(0, trackpadX.toInt(), trackpadY.toInt())
                                        }
                                        isMultiTouch = true
                                        var sumDy = 0f
                                        var sumDx = 0f
                                        for (ch in pressedChanges) {
                                            val d = ch.positionChange()
                                            sumDx += d.x
                                            sumDy += d.y
                                            ch.consume()
                                        }
                                        val avgDx = sumDx / pressedChanges.size
                                        val avgDy = sumDy / pressedChanges.size
                                        totalTravelPx += hypot(avgDx, avgDy)
                                        twoFingerScrollAccum += avgDy
                                        val scrollStepPx = 18f * latestDensity
                                        while (abs(twoFingerScrollAccum) >= scrollStepPx) {
                                            val wheelMask = if (twoFingerScrollAccum > 0f) 16 else 8
                                            twoFingerScrollAccum += if (twoFingerScrollAccum > 0f) -scrollStepPx else scrollStepPx
                                            val px = trackpadX.toInt()
                                            val py = trackpadY.toInt()
                                            latestSendPointer(wheelMask, px, py)
                                            latestSendPointer(0, px, py)
                                        }
                                    } else if (pressedChanges.size == 1 && !isMultiTouch) {
                                        val primary = pressedChanges.first()
                                        val delta = primary.positionChange()
                                        if (delta != Offset.Zero) {
                                            totalTravelPx += hypot(delta.x, delta.y)
                                            val (stepX, stepY) = pointerAcceleration.updateTrackpadDelta(
                                                dxPx = delta.x,
                                                dyPx = delta.y,
                                                density = latestDensity,
                                                fbWidth = fbWidth,
                                                fbHeight = fbHeight,
                                                dtMs = dtMs
                                            )
                                            if (stepX != 0f || stepY != 0f) {
                                                trackpadX = (trackpadX + stepX).coerceIn(0f, fbMaxX)
                                                trackpadY = (trackpadY + stepY).coerceIn(0f, fbMaxY)
                                                latestSendPointer(
                                                    if (holdLeftButton) 1 else 0,
                                                    trackpadX.toInt(),
                                                    trackpadY.toInt()
                                                )
                                            }
                                            primary.consume()
                                        }
                                    }

                                    if (pressedChanges.isEmpty()) {
                                        pointerAcceleration.clear()
                                        val px = trackpadX.toInt()
                                        val py = trackpadY.toInt()
                                        if (holdLeftButton) {
                                            trackpadDraggingButton = false
                                            latestSendPointer(0, px, py)
                                            lastSingleTapMs = 0L
                                        } else if (isMultiTouch &&
                                            totalTravelPx < 24f * latestDensity &&
                                            (nowMs - downTimeMs) < 320L
                                        ) {
                                            pointerCoroutineScope.launch {
                                                latestSendPointer(4, px, py)
                                                delay(28L)
                                                latestSendPointer(0, px, py)
                                            }
                                        } else if (!isMultiTouch &&
                                            totalTravelPx < 10f * latestDensity &&
                                            (nowMs - downTimeMs) < 260L
                                        ) {
                                            lastSingleTapMs = nowMs
                                            pointerCoroutineScope.launch {
                                                latestSendPointer(1, px, py)
                                                delay(28L)
                                                latestSendPointer(0, px, py)
                                            }
                                        }
                                        break
                                    }
                                }
                            }
                        }
                    }
                    .testTag("vnc_framebuffer_canvas"),
                contentAlignment = Alignment.Center
            ) {
                if (isExternalDisplayProjected) {
                    ExternalTouchpadModeSurface(
                        activeVmName = activeVm?.name ?: "Virtual Machine",
                        externalDisplayName = externalDisplays.firstOrNull()?.name ?: "External Monitor",
                        onRelativeDelta = onSendRelativePointerDelta,
                        onMouseButton = onSetVncPointerButton,
                        onReturnDisplayToPhone = onToggleExternalDisplay
                    )
                } else if (hasActiveFrame) {
                    IsolatedVmDisplayCanvas(
                        useNativeSurfaceRenderer = useNativeSurfaceRenderer,
                        vncClient = vncClient,
                        vncTargetFps = if (thermalThrottleStatus.isThrottled) thermalThrottleStatus.effectiveFps else vncTargetFps,
                        renderScale = renderScale,
                        scalingMode = scalingMode,
                        cursorMode = cursorMode,
                        trackpadX = trackpadX,
                        trackpadY = trackpadY,
                        trackpadDraggingButton = trackpadDraggingButton,
                        vncActiveButtonMask = vncActiveButtonMask,
                        displayShaderFilter = displayShaderFilter,
                        arrSyncEnabled = arrSyncEnabled
                    )
                } else {
                    // Rich Live Bootloader & QEMU Diagnostic Overlay (Scrollable, never clips STDERR or actions!)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 16.dp, top = 58.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DesktopWindows,
                            contentDescription = null,
                            tint = if (processState == QemuProcessState.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = activeVm?.let { "${it.name} • ${it.bootloaderMode}" } ?: "$displayBackend Display ($displayPort)",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        val vncDiagText = when (vncConnectionState) {
                            is VncConnectionState.Connecting -> "Waiting for QEMU framebuffer on 127.0.0.1:$displayPort..."
                            is VncConnectionState.Connected -> "Connected (${vncConnectionState.width}x${vncConnectionState.height}), awaiting first frame..."
                            is VncConnectionState.Error -> vncConnectionState.message
                            is VncConnectionState.Disconnected -> "Process: ${processState.name} • GPU: ${activeVm?.gpuAccelMode ?: "VIRTIO_2D"}"
                        }
                        Text(
                            text = vncDiagText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (vncConnectionState is VncConnectionState.Error || processState == QemuProcessState.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )

                        // Scrollable live tail of QEMU stdout/stderr directly in the display viewport
                        val recentLogs = consoleLogs.takeLast(14)
                        if (recentLogs.isNotEmpty()) {
                            val diagScroll = rememberScrollState()
                            LaunchedEffect(recentLogs.size) {
                                diagScroll.animateScrollTo(diagScroll.maxValue)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xCC0D131F))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .verticalScroll(diagScroll)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "LIVE BOOT / STDERR OUTPUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                recentLogs.forEach { log ->
                                    val displayLine = if (log.stream == "CMD" && log.text.length > 220) {
                                        log.text.take(220) + " ... [see Full Logcat]"
                                    } else {
                                        log.text
                                    }
                                    val liveLogColor = when (log.stream) {
                                        "STDERR", "EGL_ERR" -> MaterialTheme.colorScheme.error
                                        "VIRGL" -> Color(0xFF00E5FF)
                                        else -> Color(0xFFE2E8F0)
                                    }
                                    Text(
                                        text = "[${log.stream}] $displayLine",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = liveLogColor
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onConnectVnc(displayPort) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Reconnect VNC", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    onToggleFullscreen(false)
                                    showDisplayView = false
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Full Logcat", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            } // END OF VNC CANVAS BOX — Sibling overlay bars live OUTSIDE pointerInput(Unit) so horizontal toolbar slides never get stolen!

            // Persistent Fullscreen Edge Slider + Top HUD: independent sibling over the canvas
                if (isImmersiveFullscreen) {
                    val statusDotColor = when {
                        hasActiveFrame -> Color(0xFF00E676)
                        processState == QemuProcessState.ERROR -> Color(0xFFFF5252)
                        else -> Color(0xFFFFAB00)
                    }
                    val hudListState = rememberLazyListState()

                    // Screen-edge docked slider tab when HUD is collapsed: tap or swipe inward to open, drag vertically to reposition
                    if (!hudExpanded) {
                        var dragAccumX by remember { mutableFloatStateOf(0f) }
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .offset { androidx.compose.ui.unit.IntOffset(0, edgeSliderOffsetY.toInt()) }
                                .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                                .background(Color(0xD90B101B))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
                                )
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { dragAccumX = 0f },
                                        onDragEnd = { dragAccumX = 0f },
                                        onDragCancel = { dragAccumX = 0f },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragAccumX += dragAmount.x
                                            if (dragAccumX < -28f) {
                                                dragAccumX = 0f
                                                hudExpanded = true
                                            } else {
                                                edgeSliderOffsetY = (edgeSliderOffsetY + dragAmount.y).coerceIn(-220f, 220f)
                                            }
                                        }
                                    )
                                }
                                .clickable { hudExpanded = true }
                                .padding(start = 10.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                                .testTag("fullscreen_hud_expand_button"),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Slide Open Controls",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor)
                                )
                                Text(
                                    text = "${vncCurrentFps}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (thermalThrottleStatus.isThrottled) Color(0xFFFFC107) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = hudExpanded,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 6.dp, start = 8.dp, end = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xDE0B101B))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onToggleFullscreen(false) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("exit_fullscreen_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FullscreenExit,
                                            contentDescription = "Exit Fullscreen",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusDotColor)
                                    )
                                    IconButton(
                                        onClick = { pointerCoroutineScope.launch { hudListState.animateScrollBy(-240f) } },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ChevronLeft,
                                            contentDescription = "Slide HUD left",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    LazyRow(
                                        state = hudListState,
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        item {
                                            ProKeyButton(if (softKeyboardActive) "Hide Keys" else "Keyboard") {
                                                toggleVmSoftKeyboard()
                                            }
                                        }
                                        item { ProKeyButton(cursorMode.label) { onToggleCursorMode() } }
                                        item { ProKeyButton(scalingMode.label) { onCycleScalingMode() } }
                                        item { ProKeyButton("Drivers ISO") { onMountDriversIsoClick() } }
                                        item { ProKeyButton("VirtIO ISO") { onMountVirtioDriversClick() } }
                                        item { ProKeyButton("Mount ISO") { onHotSwapIsoClick() } }
                                        item { ProKeyButton("Mount Disk") { onMountDiskClick() } }
                                        item { ProKeyButton("Boot Key") { onSendBootAnyKey() } }
                                        item { ProKeyButton("${vncCurrentFps}/${vncTargetFps} FPS") { onCycleTargetFps() } }
                                        item {
                                            ProKeyButton(
                                                if (perfHudFullContainer) "Hide Perf" else "Perf Tab",
                                                testTag = "hud_perf_tab_button"
                                            ) {
                                                showPerfHud = true
                                                perfHudFullContainer = !perfHudFullContainer
                                                hudExpanded = false
                                            }
                                        }
                                        item { ProKeyButton(if (vncTurboVideoMode) "16b Video" else "32b HD") { onToggleTurboVideoMode() } }
                                        item { ProKeyButton(if (audioMuted) "Muted" else "Sound") { onToggleAudioMute() } }
                                        item {
                                            ProKeyButton("Type Clip", testTag = "hud_type_clipboard_button") {
                                                onTypeClipboardViaQmp()
                                            }
                                        }
                                        item {
                                            Box {
                                                ProKeyButton("Macros", testTag = "hud_macros_button") {
                                                    showHudMacrosMenu = true
                                                }
                                                DropdownMenu(
                                                    expanded = showHudMacrosMenu,
                                                    onDismissRequest = { showHudMacrosMenu = false }
                                                ) {
                                                    QmpClient.MacroCombo.entries.forEach { macro ->
                                                        DropdownMenuItem(
                                                            text = {
                                                                Column {
                                                                    Text(macro.label, fontWeight = FontWeight.Bold)
                                                                    Text(
                                                                        macro.description,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                }
                                                            },
                                                            onClick = {
                                                                showHudMacrosMenu = false
                                                                onSendMacro(macro)
                                                            },
                                                            modifier = Modifier.testTag("hud_macro_${macro.id}")
                                                        )
                                                    }
                                                    if (customMacros.isNotEmpty()) {
                                                        HorizontalDivider()
                                                        customMacros.forEach { cm ->
                                                            DropdownMenuItem(
                                                                text = { Text("${cm.label} (${cm.qcodes.joinToString("+")})", fontWeight = FontWeight.SemiBold) },
                                                                onClick = {
                                                                    showHudMacrosMenu = false
                                                                    onSendCustomMacro(cm)
                                                                }
                                                            )
                                                        }
                                                    }
                                                    HorizontalDivider()
                                                    DropdownMenuItem(
                                                        text = { Text("+ Add Custom Macro", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                                                        onClick = {
                                                            showHudMacrosMenu = false
                                                            showAddMacroDialog = true
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        item { ProKeyButton(if (showGamepadOverlay) "Hide Pad" else "Gamepad") { showGamepadOverlay = !showGamepadOverlay } }
                                        item { ProKeyButton(if (renderScale < 0.9f) "0.75x" else "1.0x") { onCycleRenderScale() } }
                                        item { ProKeyButton("Share") { onRefreshShareServer(); showShareDrawerDialog = true } }
                                        item { ProKeyButton("USB/Mic") { onRefreshUsbDevices(); showUsbMicDialog = true } }
                                        item { ProKeyButton("PiP") { onEnterPipMode() } }
                                        item { ProKeyButton(if (isExternalDisplayProjected) "Phone Disp" else "Ext Disp") { onToggleExternalDisplay() } }
                                        item { ProKeyButton("Warm Exit") { onWarmBootSaveExit() } }
                                        item { ProKeyButton("Paste") { onPasteClipboardToVm() } }
                                        item { ProKeyButton("Shot") { onQmpScreenshot() } }
                                        item { ProKeyButton("Reset") { onQmpReset() } }
                                        item {
                                            ProKeyButton("Boot Menu") {
                                                onSendVncKeyWithModifiers(0xFF1B, false, false, false, false)
                                                onSendVncKeyWithModifiers(0xFFC9, false, false, false, false)
                                            }
                                        }
                                        item {
                                            ProKeyButton("F2") {
                                                onSendVncKeyWithModifiers(0xFFBF, false, false, false, false)
                                            }
                                        }
                                        item { ProKeyButton("Run BG") { onMoveToBackground() } }
                                        item {
                                            ProKeyButton("TTY2") {
                                                onSendVncKeyWithModifiers(0xFFBF, true, true, false, false)
                                            }
                                        }
                                        item {
                                            ProKeyButton("Serial") {
                                                consoleSubTab = 0
                                                showDisplayView = false
                                            }
                                        }
                                        item {
                                            ProKeyButton("Inspector", testTag = "hud_inspector_button") {
                                                onRefreshLiveInspector()
                                                showInspectorDialog = true
                                            }
                                        }
                                        item {
                                            ProKeyButton(
                                                if (combinedRuntimeErrors.isNotEmpty()) "Errors (${combinedRuntimeErrors.size})" else "Errors"
                                            ) {
                                                showLiveErrorWindow = !showLiveErrorWindow
                                                if (!showLiveErrorWindow) dismissedErrorCount = combinedRuntimeErrors.size
                                            }
                                        }
                                        item {
                                            ProKeyButton("Logcat") {
                                                onToggleFullscreen(false)
                                                consoleSubTab = 1
                                                showDisplayView = false
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { pointerCoroutineScope.launch { hudListState.animateScrollBy(240f) } },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Slide HUD right",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { hudExpanded = false },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("fullscreen_hud_collapse_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Dock to Screen Edge",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                    }

                    if (serialHasPrompt) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 12.dp, bottom = 14.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xB809141C))
                                .border(1.dp, Color(0xFF00E676).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                                .clickable {
                                    consoleSubTab = 0
                                    showDisplayView = false
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("fullscreen_serial_ready_pill"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E676))
                            )
                            Text(
                                text = "Serial Ready (ttyAMA0)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Invisible Live-IME Input Proxy
                BasicTextField(
                    value = liveImeFieldValue,
                    onValueChange = { updated ->
                        val prevText = liveImeFieldValue.text
                        val newText = updated.text
                        when {
                            newText.length < prevText.length -> {
                                onSendVncKeyWithModifiers(0xFF08, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                            }
                            newText.length > prevText.length -> {
                                val added = if (newText.startsWith(prevText)) {
                                    newText.substring(prevText.length)
                                } else {
                                    newText.trimStart(' ')
                                }
                                added.forEach { ch ->
                                    if (ch == '\n') {
                                        onSendVncKeyWithModifiers(0xFF0D, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                    } else if (stickyCtrl || stickyAlt || stickySuper) {
                                        val sym = KeySymMap.unicodeToKeysym(ch.code)
                                        onSendVncKeyWithModifiers(sym, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                    } else {
                                        onSendVncText(ch.toString())
                                    }
                                }
                            }
                        }
                        liveImeFieldValue = TextFieldValue(" ", TextRange(1))
                    },
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            onSendVncKeyWithModifiers(0xFF0D, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                        }
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(1.dp)
                        .alpha(0f)
                        .focusRequester(imeFocusRequester)
                        .testTag("vm_live_soft_keyboard_proxy")
                )

                // Full-Width Performance HUD Bar that expands to cover the entire VM container screen
                if (showPerfHud && (hasActiveFrame || perfHudFullContainer)) {
                    com.example.ui.components.CornerPerfHudOverlay(
                        activePid = activePid,
                        allocatedCores = activeVm?.cpuCores ?: 2,
                        vncFps = vncCurrentFps,
                        thermalTempC = thermalThrottleStatus.currentTempC,
                        batterySnapshot = batterySnapshot,
                        vmName = activeVm?.name ?: "Virtual Machine",
                        allocatedRamMb = activeVm?.ramLimitMb ?: 2048,
                        targetFps = vncTargetFps,
                        isThrottled = thermalThrottleStatus.isThrottled,
                        expandedFullContainer = perfHudFullContainer,
                        onExpandedChange = { perfHudFullContainer = it },
                        onHideHud = {
                            perfHudFullContainer = false
                            showPerfHud = false
                        },
                        modifier = if (perfHudFullContainer) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .align(Alignment.TopCenter)
                                .then(if (isImmersiveFullscreen && hudExpanded) Modifier.padding(top = 56.dp) else Modifier)
                        }
                    )
                }

                // Live MP4 Recording Timer Badge
                if (isRecordingVm) {
                    com.example.ui.components.RecordingTimerBadge(
                        elapsedSec = recordingElapsedSeconds,
                        onStopClick = onToggleRecording,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = if (isImmersiveFullscreen) 56.dp else 8.dp, start = 8.dp)
                    )
                }

                // Live Webcam MJPEG Bridge Pill
                if (webcamState.isStreaming) {
                    com.example.ui.components.WebcamBridgeStatusPill(
                        state = webcamState,
                        onSwitchCamera = onSwitchWebcamCamera,
                        onStopWebcam = onToggleWebcam,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 12.dp, end = 10.dp)
                    )
                }

                // Collapsible Floating Quick-Combo Bar (Ctrl+Alt+Del, Win, Win+R, Alt+Tab, Alt+F4, Esc, F1-F12)
                com.example.ui.components.QuickComboFloatingBar(
                    visible = showQuickComboBar && !kioskModeLocked,
                    onSendCtrlAltDel = {
                        if (hapticsEnabled) onTriggerKeyHaptic()
                        onSendCtrlAltDel()
                    },
                    onSendCombo = { sym, c, a, s, w ->
                        if (hapticsEnabled) onTriggerKeyHaptic()
                        onSendVncKeyWithModifiers(sym, c, a, s, w)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                )

                // Kiosk Mode Unlock Pill
                if (kioskModeLocked) {
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xCC991B1B),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, bottom = 10.dp)
                            .clickable {
                                kioskPinInput = ""
                                kioskPinError = false
                                showKioskUnlockDialog = true
                            }
                            .testTag("kiosk_unlock_pill")
                    ) {
                        Text(
                            text = "Kiosk Mode • Tap to Unlock",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                // Per-VM Floating Live Error Monitor Window with 1-Tap Crash Auto-Fix
                if (showLiveErrorWindow) {
                    com.example.ui.components.VmFloatingErrorWindow(
                        vmName = activeVm?.name ?: "Virtual Machine",
                        errors = combinedRuntimeErrors,
                        crashDiagnosis = crashDiagnosis,
                        onAutoFixAndRelaunch = if (crashDiagnosis != null) {
                            {
                                showLiveErrorWindow = false
                                onAutoFixAndRelaunch()
                            }
                        } else null,
                        onClearErrors = {
                            onClearVmErrors()
                            dismissedErrorCount = 0
                        },
                        onOpenFullLog = {
                            onToggleFullscreen(false)
                            consoleSubTab = 1
                            showDisplayView = false
                            showLiveErrorWindow = false
                        },
                        onCopyReport = onCopyLogs,
                        onDismiss = {
                            dismissedErrorCount = combinedRuntimeErrors.size
                            showLiveErrorWindow = false
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = if (isImmersiveFullscreen) 56.dp else 10.dp, end = 10.dp)
                    )
                }

                // Editable Virtual Gamepad Overlay (Play / Edit Drag Layout + Tactile Haptics)
                if (showGamepadOverlay) {
                    com.example.ui.components.EditableTouchGamepadOverlay(
                        initialConfig = gamepadConfig,
                        onSendKeyRaw = { sym, down ->
                            if (down && hapticsEnabled) onTriggerGamepadHaptic()
                            onSendVncKeyRaw(sym, down)
                        },
                        onSendCombo = { sym, c, a, s, w ->
                            if (hapticsEnabled) onTriggerGamepadHaptic()
                            onSendVncKeyWithModifiers(sym, c, a, s, w)
                        },
                        onSaveConfig = onSaveGamepadConfig,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Pro Virtual Keyboard Toolbar (Smooth LazyRow + Chevron Nudges)
            AnimatedVisibility(visible = showProKeyboardToolbar) {
                val proKeyListState = rememberLazyListState()
                val fnKeyListState = rememberLazyListState()
                val tokens = LocalSnapVmThemeTokens.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (isImmersiveFullscreen) 0.dp else tokens.cardTopCornerRadius))
                        .background(tokens.surfaceColor.copy(alpha = if (isImmersiveFullscreen) 0.94f else 1f))
                        .border(
                            1.dp,
                            tokens.borderColor.copy(alpha = 0.65f),
                            RoundedCornerShape(if (isImmersiveFullscreen) 0.dp else tokens.cardTopCornerRadius)
                        )
                        .padding(8.dp)
                        .testTag("pro_virtual_keyboard_toolbar"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { pointerCoroutineScope.launch { proKeyListState.animateScrollBy(-220f) } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Slide keyboard bar left", tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                        }
                        LazyRow(
                            state = proKeyListState,
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                ProKeyButton("Type Clipboard", testTag = "quick_type_clipboard_button") {
                                    onTypeClipboardViaQmp()
                                }
                            }
                            item {
                                Box {
                                    ProKeyButton("Macros ▾", testTag = "quick_macros_button") {
                                        showQuickMacrosMenu = true
                                    }
                                    DropdownMenu(
                                        expanded = showQuickMacrosMenu,
                                        onDismissRequest = { showQuickMacrosMenu = false }
                                    ) {
                                        QmpClient.MacroCombo.entries.forEach { macro ->
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(macro.label, fontWeight = FontWeight.Bold)
                                                        Text(
                                                            macro.description,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    showQuickMacrosMenu = false
                                                    onSendMacro(macro)
                                                },
                                                modifier = Modifier.testTag("quick_macro_${macro.id}")
                                            )
                                        }
                                        if (customMacros.isNotEmpty()) {
                                            HorizontalDivider()
                                            customMacros.forEach { cm ->
                                                DropdownMenuItem(
                                                    text = { Text("${cm.label} (${cm.qcodes.joinToString("+")})", fontWeight = FontWeight.SemiBold) },
                                                    trailingIcon = {
                                                        IconButton(
                                                            onClick = { onDeleteCustomMacro(cm.id) },
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Delete macro", modifier = Modifier.size(16.dp))
                                                        }
                                                    },
                                                    onClick = {
                                                        showQuickMacrosMenu = false
                                                        onSendCustomMacro(cm)
                                                    }
                                                )
                                            }
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("+ New Custom Macro", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                                            onClick = {
                                                showQuickMacrosMenu = false
                                                showAddMacroDialog = true
                                            }
                                        )
                                    }
                                }
                            }
                            item {
                                ProKeyButton(cursorMode.label, testTag = "quick_cursor_mode_toggle") {
                                    onToggleCursorMode()
                                }
                            }
                            item {
                                ProKeyButton("Boot Key", testTag = "pro_key_boot_any") {
                                    onSendBootAnyKey()
                                }
                            }
                            item {
                                ProKeyButton("Space", testTag = "pro_key_space") {
                                    onSendVncKeyWithModifiers(0x0020, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("Enter", testTag = "pro_key_enter") {
                                    onSendVncKeyWithModifiers(0xFF0D, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("Esc", testTag = "pro_key_esc") {
                                    onSendVncKeyWithModifiers(0xFF1B, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("Tab") {
                                    onSendVncKeyWithModifiers(0xFF09, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item { StickyModifierChip("Ctrl", stickyCtrl) { stickyCtrl = !stickyCtrl } }
                            item { StickyModifierChip("Alt", stickyAlt) { stickyAlt = !stickyAlt } }
                            item { StickyModifierChip("Shift", stickyShift) { stickyShift = !stickyShift } }
                            item { StickyModifierChip("Win", stickySuper) { stickySuper = !stickySuper } }
                            item {
                                ProKeyButton("Bksp") {
                                    onSendVncKeyWithModifiers(0xFF08, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("←") {
                                    onSendVncKeyWithModifiers(0xFF51, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("↑") {
                                    onSendVncKeyWithModifiers(0xFF52, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("↓") {
                                    onSendVncKeyWithModifiers(0xFF54, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                ProKeyButton("→") {
                                    onSendVncKeyWithModifiers(0xFF53, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                            item {
                                StickyModifierChip("F1-F12", showFunctionKeysRow) {
                                    showFunctionKeysRow = !showFunctionKeysRow
                                }
                            }
                            item {
                                ProKeyButton("Ctrl+Alt+Del") {
                                    onSendCtrlAltDel()
                                }
                            }
                        }
                        IconButton(
                            onClick = { pointerCoroutineScope.launch { proKeyListState.animateScrollBy(220f) } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Slide keyboard bar right", tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                        }
                    }

                    AnimatedVisibility(visible = showFunctionKeysRow) {
                        LazyRow(
                            state = fnKeyListState,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items((1..12).toList()) { fn ->
                                val keysym = 0xFFBE + (fn - 1)
                                ProKeyButton("F$fn") {
                                    onSendVncKeyWithModifiers(keysym, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (cursorMode == CursorInputMode.TRACKPAD_RELATIVE) {
                            ProKeyButton("L-Click") {
                                onSendVncPointer(1, trackpadX.toInt(), trackpadY.toInt())
                                onSendVncPointer(0, trackpadX.toInt(), trackpadY.toInt())
                            }
                            ProKeyButton("R-Click") {
                                onSendVncPointer(4, trackpadX.toInt(), trackpadY.toInt())
                                onSendVncPointer(0, trackpadX.toInt(), trackpadY.toInt())
                            }
                        }

                        val submitTextOrEnter: () -> Unit = {
                            if (textToSend.isNotEmpty()) {
                                onSendVncText(textToSend)
                                textToSend = ""
                            } else {
                                onSendVncKeyWithModifiers(0xFF0D, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                            }
                        }

                        OutlinedTextField(
                            value = textToSend,
                            onValueChange = { textToSend = it },
                            singleLine = true,
                            label = { Text("Type text / command to guest") },
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (textToSend.isNotEmpty()) {
                                        onSendVncText(textToSend + "\n")
                                        textToSend = ""
                                    } else {
                                        onSendVncKeyWithModifiers(0xFF0D, stickyCtrl, stickyAlt, stickyShift, stickySuper)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vnc_keyboard_input")
                        )
                        IconButton(
                            onClick = submitTextOrEnter,
                            modifier = Modifier.testTag("vnc_keyboard_send_button")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Send Keys or Enter", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } else {
            // Live Serial Console (ttyAMA0) OR QEMU Process stdout / stderr / QMP Console (works in fullscreen too)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF06090F))
                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        ProKeyButton(
                            label = if (consoleSubTab == 0) "[Serial ttyAMA0]" else "Serial ttyAMA0",
                            testTag = "subtab_serial_tty"
                        ) { consoleSubTab = 0 }
                        ProKeyButton(
                            label = if (consoleSubTab == 1) "[Logcat / HMP]" else "Logcat / HMP",
                            testTag = "subtab_qemu_logcat"
                        ) { consoleSubTab = 1 }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isImmersiveFullscreen) {
                            OutlinedButton(
                                onClick = { showDisplayView = true },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Back to Display", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Button(
                            onClick = onShareLogs,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("export_crash_logs_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export Log", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (consoleSubTab == 0) {
                    val serialScrollState = rememberScrollState()
                    LaunchedEffect(serialConsoleText.length) {
                        serialScrollState.animateScrollTo(serialScrollState.maxValue)
                    }
                    Text(
                        text = "Interactive Guest Serial UART (ttyAMA0) • Cloud/ARM64 Linux login & systemd output streams here in real time",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF020408))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .verticalScroll(serialScrollState)
                    ) {
                        Text(
                            text = serialConsoleText.ifEmpty {
                                "Waiting for guest serial UART output (ttyAMA0)...\nTip: Linux ARM64 cloud/virt images (Debian NoCloud, Alpine, Ubuntu Server) send systemd boot progress and their login prompt here even if VGA pauses on make-ssl-cert."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (serialConsoleText.isNotEmpty()) Color(0xFF80FFEA) else Color(0xFF94A3B8)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProKeyButton("Enter") { onSendSerialText("\r") }
                        ProKeyButton("root") { onSendSerialText("root\r") }
                        ProKeyButton("Space") { onSendSerialText(" ") }
                        ProKeyButton("Tab") { onSendSerialText("\t") }
                        ProKeyButton("Ctrl+C") { onSendSerialText("\u0003") }
                        ProKeyButton("Ctrl+D") { onSendSerialText("\u0004") }
                        ProKeyButton("systemctl status") { onSendSerialText("systemctl --failed\r") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = serialCommandText,
                            onValueChange = { serialCommandText = it },
                            singleLine = true,
                            label = { Text("Send command to Serial ttyAMA0 (e.g. root, ls, ip a)") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    onSendSerialText(serialCommandText + "\r")
                                    serialCommandText = ""
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("serial_console_command_input")
                        )
                        IconButton(
                            onClick = {
                                onSendSerialText(serialCommandText + "\r")
                                serialCommandText = ""
                            },
                            modifier = Modifier.testTag("serial_console_send_button")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Send Serial Command", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    if (activeCommandLine.isNotBlank()) {
                        Text(
                            text = "$ $activeCommandLine",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val virglDiagnostics = consoleLogs.filter { it.stream == "VIRGL" || it.stream == "EGL_ERR" }
                    if (virglDiagnostics.isNotEmpty()) {
                        val hasEglErr = virglDiagnostics.any { it.stream == "EGL_ERR" }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasEglErr) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else Color(0xFF00E5FF).copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (hasEglErr) MaterialTheme.colorScheme.error.copy(alpha = 0.7f) else Color(0xFF00E5FF).copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (hasEglErr) "EGL / VirGL 3D Init Error Detected" else "EGL / VirGL 3D Pipeline Active",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasEglErr) MaterialTheme.colorScheme.error else Color(0xFF00E5FF)
                                )
                                virglDiagnostics.takeLast(4).forEach { diag ->
                                    Text(
                                        text = "[${diag.stream}] ${diag.text}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (diag.stream == "EGL_ERR") MaterialTheme.colorScheme.error else Color(0xFFE2E8F0)
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = logListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("qemu_logcat_list"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(consoleLogs) { line ->
                            val lineColor = when (line.stream) {
                                "STDERR", "EGL_ERR" -> MaterialTheme.colorScheme.error
                                "VIRGL" -> Color(0xFF00E5FF)
                                "CMD" -> MaterialTheme.colorScheme.primary
                                "QMP" -> Color(0xFFB388FF)
                                "PREFLIGHT" -> MaterialTheme.colorScheme.secondary
                                "SYSTEM" -> Color(0xFFFFAB00)
                                else -> Color(0xFFE2E8F0)
                            }
                            Text(
                                text = "[${line.timestamp}] [${line.stream}] ${line.text}",
                                style = MaterialTheme.typography.labelSmall,
                                color = lineColor
                            )
                        }
                    }

                    // Live QMP / HMP Monitor Interactive Command Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("info status", "info block", "info network", "info usb", "info qtree").forEach { quickCmd ->
                            ProKeyButton(quickCmd) { onRunCustomHmpCommand(quickCmd) }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = hmpCommandText,
                            onValueChange = { hmpCommandText = it },
                            singleLine = true,
                            label = { Text("Live QEMU HMP Monitor Command (e.g. info kvm, info cpus)") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qmp_hmp_command_input")
                        )
                        IconButton(
                            onClick = {
                                if (hmpCommandText.isNotBlank()) {
                                    onRunCustomHmpCommand(hmpCommandText)
                                    hmpCommandText = ""
                                }
                            },
                            modifier = Modifier.testTag("qmp_hmp_command_send_button")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Run HMP Command", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }

    if (showSnapshotsDialog) {
        val vmSnapshots = snapshots.filter { it.vmId == activeVm?.id }
        AlertDialog(
            onDismissRequest = { showSnapshotsDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Snapshots",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Live VM Snapshots (QMP)")
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Instantly freeze or restore QCOW2 virtual machine state via QMP savevm / loadvm commands.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = newSnapshotTag,
                        onValueChange = { newSnapshotTag = it.replace(" ", "_") },
                        label = { Text("New Snapshot Tag") },
                        placeholder = { Text("e.g. clean_install_point") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("snapshot_tag_input")
                    )

                    Button(
                        onClick = {
                            val tag = newSnapshotTag.ifBlank { "snap_${System.currentTimeMillis() / 1000}" }
                            onSaveSnapshot(tag)
                            newSnapshotTag = ""
                            showSnapshotsDialog = false
                        },
                        enabled = processState == QemuProcessState.RUNNING || processState == QemuProcessState.PAUSED,
                        modifier = Modifier.fillMaxWidth().testTag("take_snapshot_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Freeze Live State (savevm)")
                    }

                    Text(
                        text = "Existing Snapshots (${vmSnapshots.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (vmSnapshots.isEmpty()) {
                        Text(
                            text = "No saved snapshots for this VM yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        vmSnapshots.forEach { snap ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = snap.tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = snap.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            onLoadSnapshot(snap)
                                            showSnapshotsDialog = false
                                        },
                                        modifier = Modifier.testTag("restore_snap_${snap.tag}")
                                    ) {
                                        Text("Load", style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(
                                        onClick = { onDeleteSnapshot(snap) },
                                        modifier = Modifier.size(32.dp).testTag("delete_snap_${snap.tag}")
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSnapshotsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showInspectorDialog) {
        AlertDialog(
            onDismissRequest = { showInspectorDialog = false },
            title = { Text("QEMU Live QMP Inspector", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("qmp_inspector_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (liveInspector == null) {
                        Text(
                            text = "No active QMP snapshot loaded. Start a VM and tap Refresh to query QEMU runtime telemetry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "QEMU ${liveInspector.qemuVersion} • State: ${liveInspector.status}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "KVM Accel: ${if (liveInspector.kvmEnabled) "Enabled" else if (liveInspector.kvmPresent) "Present (Off)" else "TCG Software"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        liveInspector.balloonActualMb?.let { mb ->
                            Text(
                                text = "VirtIO Balloon Actual RAM: $mb MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (liveInspector.blockDevices.isNotEmpty()) {
                            Text(
                                text = "Attached Block Devices (${liveInspector.blockDevices.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            liveInspector.blockDevices.forEach { dev ->
                                val target = dev.insertedFile?.substringAfterLast('/') ?: if (dev.trayOpen) "(tray open)" else "(empty)"
                                val roLabel = if (dev.readOnly) "RO" else "RW"
                                Text(
                                    text = "• ${dev.device} [$roLabel]: $target",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefreshLiveInspector,
                            modifier = Modifier.weight(1f).testTag("qmp_inspector_refresh")
                        ) {
                            Text("Refresh", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { onSetGuestNicLink(true) },
                            modifier = Modifier.weight(1f).testTag("qmp_nic_up_button")
                        ) {
                            Text("NIC Up", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { onSetGuestNicLink(false) },
                            modifier = Modifier.weight(1f).testTag("qmp_nic_down_button")
                        ) {
                            Text("NIC Down", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedButton(
                        onClick = onInjectGuestNmi,
                        modifier = Modifier.fillMaxWidth().testTag("qmp_inject_nmi_button")
                    ) {
                        Text("Inject Non-Maskable Interrupt (NMI)", style = MaterialTheme.typography.labelSmall)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPingGuestAgent,
                            modifier = Modifier.weight(1f).testTag("qga_ping_button")
                        ) {
                            Text("Ping QGA", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onSyncGuestClock,
                            modifier = Modifier.weight(1f).testTag("qga_sync_clock_button")
                        ) {
                            Text("Sync Clock", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedButton(
                        onClick = onExportCrashDump,
                        modifier = Modifier.fillMaxWidth().testTag("qmp_export_crash_dump_button")
                    ) {
                        Text("Export Windows Crash Dump (vmcoreinfo)", style = MaterialTheme.typography.labelSmall)
                    }

                    if (secondaryVmName != null) {
                        OutlinedButton(
                            onClick = onStopSlot2,
                            modifier = Modifier.fillMaxWidth().testTag("qmp_stop_slot2_button")
                        ) {
                            Text("Stop Dual-VM Slot 2 ($secondaryVmName • ${secondaryProcessState.name})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showInspectorDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showLanQrDialog) {
        com.example.ui.components.LanQrRemoteDialog(
            state = lanRemoteState,
            onToggleLanStream = onToggleLanStream,
            onDismiss = { showLanQrDialog = false }
        )
    }

    if (showAudioMixerDialog) {
        com.example.ui.components.AudioMixerModalDialog(
            audioStreaming = audioStreaming,
            audioMuted = audioMuted,
            audioVolume = audioVolume,
            latencyMode = audioLatencyMode,
            pttMicActive = pttMicActive,
            onToggleMute = onToggleAudioMute,
            onVolumeChange = onAudioVolumeChange,
            onSelectLatencyMode = onAudioLatencyModeChange,
            onPttMicStateChange = { active ->
                if (active) {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) onPttMicChange(true) else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    onPttMicChange(false)
                }
            },
            onDismiss = { showAudioMixerDialog = false }
        )
    }

    lastOcrResult?.let { ocr ->
        com.example.ui.components.GuestOcrResultDialog(
            result = ocr,
            onDismiss = onDismissOcr
        )
    }

    lastBenchmarkCard?.let { card ->
        com.example.ui.components.BenchmarkFlexCardDialog(
            cardResult = card,
            onDismiss = onDismissBenchmarkCard
        )
    }

    if (showShaderPickerDialog) {
        AlertDialog(
            onDismissRequest = { showShaderPickerDialog = false },
            title = { Text("Display Filter (AGSL Shaders)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            "Android 13+ AGSL RuntimeShader active. Choose an upscaling or retro CRT/phosphor filter:"
                        } else {
                            "AGSL shaders require Android 13+. Selections will safely render native frames on this OS."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.example.engine.DisplayShaderFilter.entries.forEach { filter ->
                        val selected = displayShaderFilter == filter
                        OutlinedButton(
                            onClick = {
                                onSelectDisplayShaderFilter(filter)
                                showShaderPickerDialog = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shader_filter_${filter.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = if (selected) "✓ ${filter.label}" else filter.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = filter.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showShaderPickerDialog = false }) { Text("Done") }
            }
        )
    }

    if (showKioskUnlockDialog) {
        AlertDialog(
            onDismissRequest = { showKioskUnlockDialog = false },
            title = { Text("Unlock Kiosk Mode", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your Kiosk PIN to restore SnapVM Studio controls.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = kioskPinInput,
                        onValueChange = {
                            kioskPinInput = it
                            kioskPinError = false
                        },
                        label = { Text("Kiosk PIN") },
                        singleLine = true,
                        isError = kioskPinError,
                        modifier = Modifier.fillMaxWidth().testTag("kiosk_unlock_pin_input")
                    )
                    if (kioskPinError) {
                        Text("Incorrect PIN.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onUnlockKiosk(kioskPinInput)) {
                            showKioskUnlockDialog = false
                        } else {
                            kioskPinError = true
                        }
                    },
                    modifier = Modifier.testTag("kiosk_unlock_confirm_btn")
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showKioskUnlockDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showShareDrawerDialog) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        AlertDialog(
            onDismissRequest = { showShareDrawerDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.FolderShared, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Host-to-Guest Share (HTTP + WebDAV)", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("share_drawer_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (shareServerRunning) {
                            "Active Root: $shareServerRootLabel\nGuest HTTP: $shareServerGuestUrl\nWindows Map Drive: $shareServerWebDavPath"
                        } else {
                            "Loopback 127.0.0.1 HTTP & WebDAV server. Start it to transfer files between Android and Windows/Linux (10.0.2.2) with zero drag or VirtIOFS bugs."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (shareServerRunning) onStopShareServer() else onStartShareServer() },
                            modifier = Modifier.weight(1f).testTag("share_drawer_toggle_button")
                        ) {
                            Text(if (shareServerRunning) "Stop Server" else "Start Server", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { shareUploadPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f).testTag("share_drawer_upload_button")
                        ) {
                            Text("Upload File", maxLines = 1, softWrap = false)
                        }
                    }
                    if (shareServerRunning && shareServerGuestUrl.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { cm?.setPrimaryClip(ClipData.newPlainText("Guest HTTP URL", shareServerGuestUrl)) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Copy HTTP URL", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { cm?.setPrimaryClip(ClipData.newPlainText("Guest WebDAV Path", shareServerWebDavPath)) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Copy Win Drive", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    HorizontalDivider()
                    Text("Shared Files (${shareServerFiles.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    if (shareServerFiles.isEmpty()) {
                        Text("No files in shared folder yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        shareServerFiles.take(15).forEach { f ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = f.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteShareServerFile(f.relativePath) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete shared file", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showShareDrawerDialog = false }) { Text("Close") } }
        )
    }

    if (showUsbMicDialog) {
        AlertDialog(
            onDismissRequest = { showUsbMicDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Usb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("USB OTG & Mic Bridge", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("usb_mic_drawer_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Host Microphone (16kHz PCM)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("Opt-in live mic bridge for guest audio input", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = micCapturing,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        onSetMicPassthrough(true)
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                } else {
                                    onSetMicPassthrough(false)
                                }
                            },
                            modifier = Modifier.testTag("usb_drawer_mic_switch")
                        )
                    }
                    if (micCapturing) {
                        LinearProgressIndicator(progress = { micLevel.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Connected USB OTG Devices (${usbDevices.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = onRefreshUsbDevices) { Text("Refresh", style = MaterialTheme.typography.labelSmall) }
                    }
                    if (usbDevices.isEmpty()) {
                        Text("Plug in a USB-C gamepad, flash drive, or DAC to enumerate OTG devices.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        usbDevices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.displayLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text("${dev.classLabel} • ${dev.interfaceCount} ifaces", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (dev.hasPermission) {
                                    Text("Authorized", style = MaterialTheme.typography.labelSmall, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                                } else {
                                    OutlinedButton(onClick = { onRequestUsbPermission(dev.deviceId) }) {
                                        Text("Allow", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showUsbMicDialog = false }) { Text("Done") } }
        )
    }

    if (showAddMacroDialog) {
        AlertDialog(
            onDismissRequest = { showAddMacroDialog = false },
            title = { Text("New Custom Key Macro", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMacroLabel,
                        onValueChange = { newMacroLabel = it },
                        label = { Text("Button Label (e.g. Task Mgr)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_macro_label_input")
                    )
                    OutlinedTextField(
                        value = newMacroCombo,
                        onValueChange = { newMacroCombo = it },
                        label = { Text("QEMU Key Combo (e.g. ctrl+shift+esc)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_macro_combo_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomMacro(newMacroLabel, newMacroCombo)
                        newMacroLabel = ""
                        showAddMacroDialog = false
                    },
                    enabled = newMacroLabel.isNotBlank() && newMacroCombo.isNotBlank(),
                    modifier = Modifier.testTag("save_new_macro_button")
                ) { Text("Save Macro") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddMacroDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QmpActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = LocalSnapVmThemeTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(tokens.buttonShape())
            .background(tokens.chipUnselectedContainerColor)
            .border(0.8.dp, tokens.borderColor.copy(alpha = 0.55f), tokens.buttonShape())
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = label, tint = tokens.primaryAccent, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun StickyModifierChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSnapVmThemeTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(tokens.buttonShape())
            .background(
                if (active) tokens.chipSelectedContainerColor
                else tokens.chipUnselectedContainerColor
            )
            .border(
                1.dp,
                if (active) tokens.primaryAccent else tokens.borderColor,
                tokens.buttonShape()
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tokens.chipSelectedLabelColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) tokens.chipSelectedLabelColor else tokens.textPrimary,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ProKeyButton(label: String, testTag: String? = null, onClick: () -> Unit) {
    val tokens = LocalSnapVmThemeTokens.current
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(tokens.buttonShape())
            .background(tokens.chipUnselectedContainerColor.copy(alpha = 0.85f))
            .border(1.dp, tokens.borderColor.copy(alpha = 0.65f), tokens.buttonShape())
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .let { base -> if (testTag != null) base.testTag(testTag) else base },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

internal fun computeDisplayViewport(
    canvasWidth: Float,
    canvasHeight: Float,
    fbWidth: Int,
    fbHeight: Int,
    scalingMode: ResolutionScalingMode
): Pair<IntOffset, IntSize> {
    val fw = fbWidth.toFloat().coerceAtLeast(1f)
    val fh = fbHeight.toFloat().coerceAtLeast(1f)
    return when (scalingMode) {
        ResolutionScalingMode.STRETCH_FILL -> {
            IntOffset.Zero to IntSize(canvasWidth.toInt().coerceAtLeast(1), canvasHeight.toInt().coerceAtLeast(1))
        }
        ResolutionScalingMode.INTEGER_1X -> {
            val ox = ((canvasWidth - fw) / 2f).toInt().coerceAtLeast(0)
            val oy = ((canvasHeight - fh) / 2f).toInt().coerceAtLeast(0)
            IntOffset(ox, oy) to IntSize(fw.toInt(), fh.toInt())
        }
        ResolutionScalingMode.FIT_ASPECT -> {
            val scale = min(canvasWidth / fw, canvasHeight / fh)
            val dw = (fw * scale).toInt().coerceAtLeast(1)
            val dh = (fh * scale).toInt().coerceAtLeast(1)
            val ox = ((canvasWidth - dw) / 2f).toInt()
            val oy = ((canvasHeight - dh) / 2f).toInt()
            IntOffset(ox, oy) to IntSize(dw, dh)
        }
    }
}

internal fun mapCanvasPointToFramebuffer(
    touchX: Float,
    touchY: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    fbWidth: Int,
    fbHeight: Int,
    scalingMode: ResolutionScalingMode
): Pair<Int, Int> {
    val (offset, size) = computeDisplayViewport(canvasWidth, canvasHeight, fbWidth, fbHeight, scalingMode)
    val normX = ((touchX - offset.x) / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    val normY = ((touchY - offset.y) / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    val maxFbX = (fbWidth - 1).coerceAtLeast(0)
    val maxFbY = (fbHeight - 1).coerceAtLeast(0)
    val vx = (normX * maxFbX).toInt().coerceIn(0, maxFbX)
    val vy = (normY * maxFbY).toInt().coerceIn(0, maxFbY)
    return vx to vy
}

/**
 * Hardware-isolated active VM display container.
 * Intentionally avoids reading MaterialTheme, LocalOsVisualTheme, or LocalSnapVmThemeTokens
 * and keeps the VM canvas strictly Color.Black so theme switches never recompose or drop FPS.
 */
@Composable
internal fun IsolatedVmDisplayCanvas(
    useNativeSurfaceRenderer: Boolean,
    vncClient: VncClient,
    vncTargetFps: Int,
    renderScale: Float = 1.0f,
    scalingMode: ResolutionScalingMode,
    cursorMode: CursorInputMode,
    trackpadX: Float,
    trackpadY: Float,
    trackpadDraggingButton: Boolean,
    vncActiveButtonMask: Int,
    displayShaderFilter: com.example.engine.DisplayShaderFilter = com.example.engine.DisplayShaderFilter.OFF,
    arrSyncEnabled: Boolean = true
) {
    val useAgslComposeBranch = displayShaderFilter != com.example.engine.DisplayShaderFilter.OFF &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("isolated_vm_display_canvas")
    ) {
        if (useNativeSurfaceRenderer && !useAgslComposeBranch) {
            AndroidView(
                factory = { ctx ->
                    NativeDisplaySurfaceView(ctx).apply {
                        attachClient(vncClient)
                        updateTargetRefreshRate(vncTargetFps, arrSyncEnabled)
                        updateRenderScale(renderScale)
                    }
                },
                update = { view ->
                    view.attachClient(vncClient)
                    view.updateTargetRefreshRate(vncTargetFps, arrSyncEnabled)
                    view.updateRenderScale(renderScale)
                    view.updateOverlayState(
                        scaling = scalingMode,
                        cursor = cursorMode,
                        cursorX = trackpadX,
                        cursorY = trackpadY,
                        dragging = trackpadDraggingButton,
                        buttonMask = vncActiveButtonMask
                    )
                },
                onRelease = { view ->
                    view.detachClient()
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("native_display_surface_view")
            )
        } else {
            ComposeVncFramebufferLayer(
                vncClient = vncClient,
                scalingMode = scalingMode,
                cursorMode = cursorMode,
                trackpadX = trackpadX,
                trackpadY = trackpadY,
                trackpadDraggingButton = trackpadDraggingButton,
                vncActiveButtonMask = vncActiveButtonMask,
                displayShaderFilter = displayShaderFilter
            )
        }
    }
}

/**
 * Isolated leaf composable for fallback Compose Canvas rendering.
 * Collecting `vncClient.framebuffer` here keeps per-frame invalidation strictly inside this
 * leaf instead of recomposing the parent screen or root Scaffold.
 */
@Composable
private fun ComposeVncFramebufferLayer(
    vncClient: VncClient,
    scalingMode: ResolutionScalingMode,
    cursorMode: CursorInputMode,
    trackpadX: Float,
    trackpadY: Float,
    trackpadDraggingButton: Boolean,
    vncActiveButtonMask: Int,
    displayShaderFilter: com.example.engine.DisplayShaderFilter = com.example.engine.DisplayShaderFilter.OFF
) {
    val frame by vncClient.framebuffer.collectAsStateWithLifecycle()
    val img = frame ?: return
    var canvasDims by remember { mutableStateOf(IntSize.Zero) }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { canvasDims = it }
            .applyDisplayShaderFilter(
                filter = displayShaderFilter,
                widthPx = canvasDims.width.toFloat().coerceAtLeast(1f),
                heightPx = canvasDims.height.toFloat().coerceAtLeast(1f)
            )
    ) {
        val cw = size.width
        val ch = size.height
        val fw = img.width.toFloat().coerceAtLeast(1f)
        val fh = img.height.toFloat().coerceAtLeast(1f)

        val (dstOffset, dstSize) = computeDisplayViewport(
            canvasWidth = cw,
            canvasHeight = ch,
            fbWidth = img.width,
            fbHeight = img.height,
            scalingMode = scalingMode
        )

        drawImage(
            image = img,
            dstOffset = dstOffset,
            dstSize = dstSize
        )

        if (cursorMode == CursorInputMode.TRACKPAD_RELATIVE || vncActiveButtonMask != 0) {
            val cx = dstOffset.x + (trackpadX / fw) * dstSize.width
            val cy = dstOffset.y + (trackpadY / fh) * dstSize.height
            val cursorCenter = Offset(cx, cy)
            val isLeftDown = trackpadDraggingButton || (vncActiveButtonMask and 1) != 0
            val isRightDown = (vncActiveButtonMask and 4) != 0
            val ringColor = when {
                isRightDown -> Color(0xFFFFAB00)
                isLeftDown -> Color(0xFF00E676)
                else -> Color(0xFF00E5FF)
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.6f),
                radius = 7.dp.toPx(),
                center = cursorCenter,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = ringColor,
                radius = 6.dp.toPx(),
                center = cursorCenter,
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawCircle(
                color = ringColor,
                radius = 2.dp.toPx(),
                center = cursorCenter
            )
        }
    }
}

@Composable
private fun VirtualGamepadOverlay(
    mapper: GamepadControllerMapper,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("virtual_gamepad_overlay"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC0A0F14),
        border = BorderStroke(1.dp, Color(0xFF00B4D8).copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GamepadHoldKeyButton("L1", GamepadControllerMapper.KEY_SHIFT_L, mapper)
                    GamepadHoldKeyButton("SELECT", GamepadControllerMapper.KEY_TAB, mapper)
                    GamepadHoldKeyButton("START", GamepadControllerMapper.KEY_ESC, mapper)
                    GamepadHoldKeyButton("R1", GamepadControllerMapper.KEY_ENTER, mapper)
                }
                OutlinedButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Close Pad", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GamepadHoldKeyButton("W / ↑", GamepadControllerMapper.KEY_W, mapper)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GamepadHoldKeyButton("A / ←", GamepadControllerMapper.KEY_A, mapper)
                        GamepadHoldKeyButton("S / ↓", GamepadControllerMapper.KEY_S, mapper)
                        GamepadHoldKeyButton("D / →", GamepadControllerMapper.KEY_D, mapper)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GamepadHoldKeyButton("Y (F)", GamepadControllerMapper.KEY_F, mapper)
                        GamepadHoldKeyButton("X (E)", GamepadControllerMapper.KEY_E, mapper)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GamepadHoldKeyButton("B (Ctrl)", GamepadControllerMapper.KEY_CTRL_L, mapper)
                        GamepadHoldKeyButton("A (Space)", GamepadControllerMapper.KEY_SPACE, mapper)
                    }
                }
            }
        }
    }
}

@Composable
private fun GamepadHoldKeyButton(
    label: String,
    keysym: Int,
    mapper: GamepadControllerMapper
) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF172230))
            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .pointerInput(keysym) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    mapper.setVirtualKeyState(keysym, true)
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) {
                            mapper.setVirtualKeyState(keysym, false)
                            break
                        }
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ExternalTouchpadModeSurface(
    activeVmName: String,
    externalDisplayName: String,
    onRelativeDelta: (Float, Float, Int) -> Unit,
    onMouseButton: (Int, Boolean) -> Unit,
    onReturnDisplayToPhone: () -> Unit
) {
    var pointerLocked by remember { mutableStateOf(false) }
    var captureHostView by remember { mutableStateOf<View?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F14))
            .padding(16.dp)
            .testTag("external_display_touchpad_surface"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Projected to $externalDisplayName",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$activeVmName • Phone Touchpad Active (${if (pointerLocked) "Mouse Locked" else "Touch Glide"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }
            OutlinedButton(
                onClick = onReturnDisplayToPhone,
                modifier = Modifier.testTag("return_display_to_phone_button")
            ) {
                Text("Return Screen", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF121A24))
                .border(1.dp, Color(0xFF00B4D8).copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val primary = ev.changes.firstOrNull { it.pressed }
                            if (primary != null) {
                                val delta = primary.positionChange()
                                if (delta != Offset.Zero) {
                                    onRelativeDelta(delta.x, delta.y, 0)
                                    primary.consume()
                                }
                            } else {
                                break
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    View(ctx).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setOnCapturedPointerListener { _, event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_MOVE -> {
                                        val dx = event.getAxisValue(MotionEvent.AXIS_X)
                                        val dy = event.getAxisValue(MotionEvent.AXIS_Y)
                                        onRelativeDelta(dx, dy, 0)
                                        true
                                    }
                                    MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_DOWN -> {
                                        onMouseButton(1, true)
                                        true
                                    }
                                    MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.ACTION_UP -> {
                                        onMouseButton(1, false)
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        captureHostView = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(36.dp))
                Text(
                    text = "Glide finger to move mouse on $externalDisplayName",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    OutlinedButton(
                        onClick = {
                            val v = captureHostView
                            if (v != null) {
                                v.requestFocus()
                                if (pointerLocked) {
                                    v.releasePointerCapture()
                                    pointerLocked = false
                                } else {
                                    v.requestPointerCapture()
                                    pointerLocked = true
                                }
                            }
                        },
                        modifier = Modifier.testTag("toggle_pointer_capture_button")
                    ) {
                        Text(if (pointerLocked) "Release Hardware Pointer Capture" else "Lock Hardware Mouse Pointer", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    onMouseButton(1, true)
                    onMouseButton(1, false)
                },
                modifier = Modifier.weight(1f).testTag("touchpad_left_click_button")
            ) { Text("Left Click") }
            OutlinedButton(
                onClick = {
                    onMouseButton(4, true)
                    onMouseButton(4, false)
                },
                modifier = Modifier.weight(1f).testTag("touchpad_right_click_button")
            ) { Text("Right Click", color = Color.White) }
        }
    }
}


