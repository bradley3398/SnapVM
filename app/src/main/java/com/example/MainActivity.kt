package com.example

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.VirtualMachineEntity
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.DisksAndFirmwareScreen
import com.example.ui.screens.MachinesScreen
import com.example.ui.screens.TelemetryAndThemesScreen
import com.example.ui.screens.VmArchitectScreen
import com.example.ui.theme.SnapVmTheme
import com.example.ui.viewmodel.ConsolePowerState
import com.example.ui.viewmodel.SnapVmViewModel

object SnapVmRoutes {
    const val MACHINES = "machines"
    const val CONSOLE = "console"
    const val DISKS = "disks"
    const val TELEMETRY = "telemetry"
    const val ARCHITECT = "architect"
}

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SnapVmApp()
        }
    }
}

@Composable
fun SnapVmApp(viewModel: SnapVmViewModel = viewModel()) {
    val machines by viewModel.machines.collectAsStateWithLifecycle()
    val disks by viewModel.disks.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val studioPrefs by viewModel.studioPrefs.collectAsStateWithLifecycle()
    val telemetry by viewModel.hostTelemetry.collectAsStateWithLifecycle()
    val consoleState by viewModel.consoleState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val isVmActive = consoleState.powerState == ConsolePowerState.RUNNING ||
        consoleState.powerState == ConsolePowerState.BOOTING

    LaunchedEffect(studioPrefs.keepScreenOn, isVmActive, studioPrefs.sustainedPerformanceMode) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        if (studioPrefs.keepScreenOn && isVmActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        window.setSustainedPerformanceMode(studioPrefs.sustainedPerformanceMode)
    }

    var editingVm by remember { mutableStateOf<VirtualMachineEntity?>(null) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: SnapVmRoutes.MACHINES

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val destinations = remember {
        listOf(
            TopDestination(
                route = SnapVmRoutes.MACHINES,
                labelRes = R.string.nav_machines,
                selectedIcon = Icons.Filled.DesktopWindows,
                unselectedIcon = Icons.Outlined.DesktopWindows,
                tag = "nav_machines"
            ),
            TopDestination(
                route = SnapVmRoutes.CONSOLE,
                labelRes = R.string.nav_console,
                selectedIcon = Icons.Filled.Terminal,
                unselectedIcon = Icons.Outlined.Terminal,
                tag = "nav_console"
            ),
            TopDestination(
                route = SnapVmRoutes.DISKS,
                labelRes = R.string.nav_disks,
                selectedIcon = Icons.Filled.Storage,
                unselectedIcon = Icons.Outlined.Storage,
                tag = "nav_disks"
            ),
            TopDestination(
                route = SnapVmRoutes.TELEMETRY,
                labelRes = R.string.nav_telemetry,
                selectedIcon = Icons.Filled.Memory,
                unselectedIcon = Icons.Outlined.Memory,
                tag = "nav_telemetry"
            )
        )
    }

    fun navigateTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    SnapVmTheme(studioTheme = studioPrefs.theme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 680.dp
            val showTopLevelNav = currentRoute != SnapVmRoutes.ARCHITECT

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showTopLevelNav && !useNavigationRail) {
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTop(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showTopLevelNav && useNavigationRail) {
                        NavigationRail {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTop(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.tag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = SnapVmRoutes.MACHINES,
                            modifier = Modifier.widthIn(max = 900.dp)
                        ) {
                            composable(SnapVmRoutes.MACHINES) {
                                val runningId = if (
                                    consoleState.powerState == ConsolePowerState.RUNNING ||
                                    consoleState.powerState == ConsolePowerState.BOOTING
                                ) {
                                    consoleState.activeVm?.id
                                } else null

                                MachinesScreen(
                                    machines = machines,
                                    disks = disks,
                                    snapshots = snapshots,
                                    telemetry = telemetry,
                                    activeRunningVmId = runningId,
                                    onCreateNewVm = {
                                        editingVm = null
                                        navController.navigate(SnapVmRoutes.ARCHITECT)
                                    },
                                    onCreateFromPreset = { preset ->
                                        viewModel.createFromPreset(preset)
                                    },
                                    onBootVm = { vm ->
                                        if (consoleState.activeVm?.id != vm.id ||
                                            consoleState.powerState == ConsolePowerState.OFF
                                        ) {
                                            viewModel.bootVmInConsole(vm)
                                        }
                                        navigateTop(SnapVmRoutes.CONSOLE)
                                    },
                                    onEditVm = { vm ->
                                        editingVm = vm
                                        navController.navigate(SnapVmRoutes.ARCHITECT)
                                    },
                                    onCloneVm = { vm -> viewModel.cloneVm(vm) },
                                    onDeleteVm = { vm -> viewModel.deleteVm(vm) },
                                    onCreateSnapshot = { vm, label -> viewModel.createSnapshot(vm, label) },
                                    onDeleteSnapshot = { snap -> viewModel.deleteSnapshot(snap) }
                                )
                            }

                            composable(SnapVmRoutes.CONSOLE) {
                                ConsoleScreen(
                                    consoleState = consoleState,
                                    machines = machines,
                                    onBootVm = { vm -> viewModel.bootVmInConsole(vm) },
                                    onTogglePause = { viewModel.togglePauseConsole() },
                                    onReset = { viewModel.resetConsole() },
                                    onPowerOff = { viewModel.powerOffConsole() },
                                    onToggleAudio = { viewModel.toggleAudioMute() },
                                    onTogglePointerCapture = { viewModel.togglePointerCapture() },
                                    onSendKeyCombo = { combo -> viewModel.sendKeyCombo(combo) },
                                    onSendCommand = { cmd -> viewModel.sendConsoleCommand(cmd) },
                                    onCaptureSnapshot = { vm -> viewModel.createSnapshot(vm, "Live Console") }
                                )
                            }

                            composable(SnapVmRoutes.DISKS) {
                                DisksAndFirmwareScreen(
                                    disks = disks,
                                    onCreateDisk = { name, fmt, gb, luks, pass ->
                                        viewModel.createDisk(name, fmt, gb, luks, pass)
                                    },
                                    onImportDocument = { uri -> viewModel.importDocumentAsDisk(uri) },
                                    onResizeDisk = { disk, gb -> viewModel.resizeDisk(disk, gb) },
                                    onConvertDisk = { disk, fmt -> viewModel.convertDisk(disk, fmt) },
                                    onEncryptDisk = { disk, pass -> viewModel.encryptDiskLuks(disk, pass) },
                                    onVerifyPassphrase = { disk, pass -> viewModel.verifyDiskPassphrase(disk, pass) },
                                    onDeleteDisk = { disk -> viewModel.deleteDisk(disk) },
                                    getDiskFile = { disk -> viewModel.getDiskFile(disk) }
                                )
                            }

                            composable(SnapVmRoutes.TELEMETRY) {
                                TelemetryAndThemesScreen(
                                    telemetry = telemetry,
                                    studioPrefs = studioPrefs,
                                    onSelectTheme = { theme -> viewModel.setTheme(theme) },
                                    onToggleDefaultBigLittle = { viewModel.setDefaultBigLittlePinning(it) },
                                    onToggleDefaultUfs = { viewModel.setDefaultUfsDirectIo(it) },
                                    onToggleDefaultTcg = { viewModel.setDefaultTcgMultiThread(it) },
                                    onSelectTargetFps = { viewModel.setTargetRefreshFps(it) },
                                    onToggleTurboRgb565 = { viewModel.setTurboRgb565(it) },
                                    onToggleKeepScreenOn = { viewModel.setKeepScreenOn(it) },
                                    onToggleSustainedPerf = { viewModel.setSustainedPerformanceMode(it) }
                                )
                            }

                            composable(SnapVmRoutes.ARCHITECT) {
                                VmArchitectScreen(
                                    existingVm = editingVm,
                                    disks = disks,
                                    telemetry = telemetry,
                                    studioPrefs = studioPrefs,
                                    onSaveVm = { vm ->
                                        viewModel.saveVm(vm) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
