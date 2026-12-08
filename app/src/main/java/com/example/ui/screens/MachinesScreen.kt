package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FirmwareCatalog
import com.example.data.VirtualDiskEntity
import com.example.data.VirtualMachineEntity
import com.example.data.VmSnapshotEntity
import com.example.model.GuestOsProfile
import com.example.model.HostTelemetry
import com.example.model.VmArchitecture
import com.example.model.VmPreset
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioWindowCard
import com.example.ui.theme.LocalStudioChrome
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MachinesScreen(
    machines: List<VirtualMachineEntity>,
    disks: List<VirtualDiskEntity>,
    snapshots: List<VmSnapshotEntity>,
    telemetry: HostTelemetry,
    activeRunningVmId: Long?,
    onCreateNewVm: () -> Unit,
    onCreateFromPreset: (VmPreset) -> Unit,
    onBootVm: (VirtualMachineEntity) -> Unit,
    onEditVm: (VirtualMachineEntity) -> Unit,
    onCloneVm: (VirtualMachineEntity) -> Unit,
    onDeleteVm: (VirtualMachineEntity) -> Unit,
    onCreateSnapshot: (VirtualMachineEntity, String) -> Unit,
    onDeleteSnapshot: (VmSnapshotEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalStudioChrome.current
    var snapshotSheetVm by remember { mutableStateOf<VirtualMachineEntity?>(null) }
    var vmPendingDelete by remember { mutableStateOf<VirtualMachineEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(chrome.cornerRadius),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_banner),
                        contentDescription = "SnapVM Studio workspace banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xAA0B1220),
                                        Color(0xEE0B1220)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SnapVM Studio",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "${telemetry.socName} • ${telemetry.logicalCores} Cores • ${telemetry.availableRamMb} MB Free",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StudioBadge(
                                text = if (telemetry.is16KbAligned) "16 KB Aligned" else "4 KB Page",
                                containerColor = if (telemetry.is16KbAligned) Color(0xFF064E3B) else Color(0xFF1E293B),
                                contentColor = if (telemetry.is16KbAligned) Color(0xFF6EE7B7) else Color(0xFF93C5FD)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${machines.size} VMs • ${disks.size} Disks",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE2E8F0)
                            )
                            Button(
                                onClick = onCreateNewVm,
                                modifier = Modifier.testTag("create_new_vm_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_new_vm))
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick-Start OS Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(FirmwareCatalog.presets, key = { it.id }) { preset ->
                        Card(
                            modifier = Modifier
                                .width(236.dp)
                                .testTag("preset_card_${preset.id}"),
                            shape = RoundedCornerShape(chrome.cornerRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StudioBadge(text = preset.architecture.id)
                                }
                                Text(
                                    text = preset.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FilledTonalButton(
                                    onClick = { onCreateFromPreset(preset) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_preset_${preset.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Deploy Profile")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (machines.isEmpty()) {
            item {
                StudioWindowCard(
                    title = stringResource(R.string.empty_vms_title),
                    subtitle = "VM Architect Ready"
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DesktopWindows,
                            contentDescription = "Empty virtual machines icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_vms_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onCreateNewVm,
                            modifier = Modifier.testTag("empty_create_vm_button")
                        ) {
                            Text("Open VM Architect")
                        }
                    }
                }
            }
        } else {
            items(machines, key = { it.id }) { vm ->
                val arch = VmArchitecture.fromId(vm.architecture)
                val os = GuestOsProfile.fromId(vm.guestOs)
                val firmware = FirmwareCatalog.findById(vm.firmwareId)
                val disk = disks.find { it.id == vm.attachedDiskId }
                val vmSnapshots = snapshots.filter { it.vmId == vm.id }
                val isRunning = activeRunningVmId == vm.id

                StudioWindowCard(
                    title = vm.name,
                    subtitle = "${os.displayName} • ${arch.qemuBinary}",
                    modifier = Modifier.testTag("vm_card_${vm.id}"),
                    trailingAction = {
                        StudioBadge(
                            text = if (isRunning) "RUNNING" else arch.id.uppercase(),
                            containerColor = if (isRunning) chrome.accentSuccess else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (isRunning) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioBadge(text = "${vm.cpuCores} vCPU")
                        StudioBadge(text = "${vm.ramMb} MB RAM")
                        if (vm.pinPerformanceCores) {
                            StudioBadge(text = "big.LITTLE")
                        }
                        if (vm.ufsDirectIo) {
                            StudioBadge(text = "UFS Direct")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Firmware: ${firmware?.name ?: vm.firmwareId}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (disk != null) {
                            "Storage: ${disk.name} (${disk.format.uppercase()}, ${disk.virtualSizeGb} GB)"
                        } else {
                            "Storage: No virtual disk attached"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!vm.isoDisplayName.isNullOrBlank()) {
                        Text(
                            text = "Optical ISO: ${vm.isoDisplayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onBootVm(vm) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("boot_vm_${vm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isRunning) "Open Console" else stringResource(R.string.action_boot_vm))
                        }

                        OutlinedButton(
                            onClick = { onEditVm(vm) },
                            modifier = Modifier.testTag("edit_vm_${vm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Configure VM",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_configure_vm))
                        }

                        IconButton(
                            onClick = { snapshotSheetVm = vm },
                            modifier = Modifier.testTag("snapshots_vm_${vm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "VM Snapshots (${vmSnapshots.size})"
                            )
                        }

                        IconButton(
                            onClick = { onCloneVm(vm) },
                            modifier = Modifier.testTag("clone_vm_${vm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Clone VM"
                            )
                        }

                        IconButton(
                            onClick = { vmPendingDelete = vm },
                            modifier = Modifier.testTag("delete_vm_${vm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete VM",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    snapshotSheetVm?.let { targetVm ->
        val vmSnaps = snapshots.filter { it.vmId == targetVm.id }
        var newSnapLabel by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { snapshotSheetVm = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Snapshots • ${targetVm.name}",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSnapLabel,
                        onValueChange = { newSnapLabel = it },
                        label = { Text("Snapshot label") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("snapshot_label_input")
                    )
                    Button(
                        onClick = {
                            onCreateSnapshot(targetVm, newSnapLabel.ifBlank { "State ${vmSnaps.size + 1}" })
                            newSnapLabel = ""
                        },
                        modifier = Modifier.testTag("save_snapshot_button")
                    ) {
                        Text("Save")
                    }
                }

                if (vmSnaps.isEmpty()) {
                    Text(
                        text = "No snapshots captured yet for this machine.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
                    vmSnaps.forEach { snap ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${snap.ramStateMb} MB RAM • ${fmt.format(Date(snap.createdAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteSnapshot(snap) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete snapshot"
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    vmPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { vmPendingDelete = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("This removes the VM configuration and its saved snapshots. Attached virtual disks remain in your storage pool.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteVm(target)
                        vmPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { vmPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
