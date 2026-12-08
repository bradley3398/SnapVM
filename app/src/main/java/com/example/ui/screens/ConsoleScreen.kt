package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.FirmwareCatalog
import com.example.data.VirtualMachineEntity
import com.example.model.DisplayDriver
import com.example.model.GpuRenderer
import com.example.ui.components.MetricBarRow
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioWindowCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioChrome
import com.example.ui.viewmodel.ConsolePowerState
import com.example.ui.viewmodel.ConsoleSessionState

@Composable
fun ConsoleScreen(
    consoleState: ConsoleSessionState,
    machines: List<VirtualMachineEntity>,
    onBootVm: (VirtualMachineEntity) -> Unit,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onPowerOff: () -> Unit,
    onToggleAudio: () -> Unit,
    onTogglePointerCapture: () -> Unit,
    onSendKeyCombo: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    onCaptureSnapshot: (VirtualMachineEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalStudioChrome.current
    val activeVm = consoleState.activeVm
    var commandInput by remember { mutableStateOf("") }
    val logListState = rememberLazyListState()

    LaunchedEffect(consoleState.terminalLines.size) {
        if (consoleState.terminalLines.isNotEmpty()) {
            logListState.animateScrollToItem(consoleState.terminalLines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeVm == null) {
            StudioWindowCard(
                title = "Live Display Console",
                subtitle = "No Active Guest Session"
            ) {
                Text(
                    text = if (machines.isEmpty()) {
                        "Create a virtual machine on the Machines tab, then boot it here to inspect the VirtIO display viewport and serial monitor."
                    } else {
                        "Select a configured machine below to boot its display and serial console:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                machines.forEach { vm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vm.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${vm.architecture} • ${vm.cpuCores} vCPU • ${vm.ramMb} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onBootVm(vm) },
                            modifier = Modifier.testTag("console_quick_boot_${vm.id}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Boot")
                        }
                    }
                }
            }
            return@Column
        }

        val display = DisplayDriver.fromId(activeVm.displayDriver)
        val renderer = GpuRenderer.fromId(activeVm.renderer)
        val fw = FirmwareCatalog.findById(activeVm.firmwareId)

        StudioWindowCard(
            title = "${activeVm.name} • Display Viewport",
            subtitle = "${display.label} (${renderer.label})",
            trailingAction = {
                val badgeColor = when (consoleState.powerState) {
                    ConsolePowerState.RUNNING -> chrome.accentSuccess
                    ConsolePowerState.BOOTING -> chrome.accentWarning
                    ConsolePowerState.PAUSED -> MaterialTheme.colorScheme.tertiary
                    ConsolePowerState.OFF -> MaterialTheme.colorScheme.error
                }
                StudioBadge(
                    text = consoleState.powerState.name,
                    containerColor = badgeColor,
                    contentColor = Color.White
                )
            }
        ) {
            // Toolbar controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = {
                        if (consoleState.powerState == ConsolePowerState.OFF) {
                            onBootVm(activeVm)
                        } else {
                            onTogglePause()
                        }
                    },
                    modifier = Modifier.testTag("console_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (consoleState.powerState == ConsolePowerState.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (consoleState.powerState == ConsolePowerState.RUNNING) "Pause VM" else "Resume or Boot VM"
                    )
                }

                FilledTonalIconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("console_reset_button")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset VM")
                }

                FilledTonalIconButton(
                    onClick = onPowerOff,
                    modifier = Modifier.testTag("console_poweroff_button")
                ) {
                    Icon(
                        Icons.Default.PowerSettingsNew,
                        contentDescription = "ACPI Power Off",
                        tint = MaterialTheme.colorScheme.error
                    )
                }

                FilledTonalIconButton(
                    onClick = onToggleAudio,
                    modifier = Modifier.testTag("console_audio_button")
                ) {
                    Icon(
                        imageVector = if (consoleState.audioMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Toggle 44.1 kHz Guest Audio"
                    )
                }

                FilledTonalIconButton(
                    onClick = onTogglePointerCapture,
                    modifier = Modifier.testTag("console_pointer_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mouse,
                        contentDescription = "Toggle Pointer Capture",
                        tint = if (consoleState.pointerCapture) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = { onCaptureSnapshot(activeVm) },
                    modifier = Modifier.testTag("console_snapshot_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Snapshot")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    MetricBarRow(
                        label = "vCPU Load (${activeVm.cpuCores}c)",
                        valueText = "${consoleState.simulatedCpuLoadPct}%",
                        fraction = consoleState.simulatedCpuLoadPct / 100f
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    MetricBarRow(
                        label = "Guest RAM",
                        valueText = "${consoleState.simulatedRamUsedMb} / ${activeVm.ramMb} MB",
                        fraction = consoleState.simulatedRamUsedMb.toFloat() / activeVm.ramMb.coerceAtLeast(1),
                        barColor = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Firmware: ${fw?.name ?: activeVm.firmwareId} • Uptime: ${consoleState.uptimeSeconds}s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Serial Terminal & Framebuffer Monitor
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(chrome.cornerRadius)),
            color = chrome.terminalBackground
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                LazyColumn(
                    state = logListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(consoleState.terminalLines) { line ->
                        Text(
                            text = line,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = chrome.terminalText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Quick HID shortcut keys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Ctrl+Alt+Del", "Win / Super", "Esc", "Alt+Tab", "F2 (UEFI)", "F12 (Boot)").forEach { combo ->
                        AssistChip(
                            onClick = { onSendKeyCombo(combo) },
                            label = { Text(combo, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        placeholder = { Text("Enter console command (help, uname -a, lscpu, lsblk)...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            onSendCommand(commandInput)
                            commandInput = ""
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("console_command_input")
                    )
                    IconButton(
                        onClick = {
                            onSendCommand(commandInput)
                            commandInput = ""
                        },
                        modifier = Modifier.testTag("console_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send console command",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
