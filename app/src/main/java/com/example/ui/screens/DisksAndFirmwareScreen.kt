package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.FirmwareCatalog
import com.example.data.VirtualDiskEntity
import com.example.model.DiskFormat
import com.example.model.VmArchitecture
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioWindowCard
import com.example.ui.theme.LocalStudioChrome
import java.io.File
import kotlin.math.roundToInt

@Composable
fun DisksAndFirmwareScreen(
    disks: List<VirtualDiskEntity>,
    onCreateDisk: (String, DiskFormat, Int, Boolean, String?) -> Unit,
    onImportDocument: (Uri) -> Unit,
    onResizeDisk: (VirtualDiskEntity, Int) -> Unit,
    onConvertDisk: (VirtualDiskEntity, DiskFormat) -> Unit,
    onEncryptDisk: (VirtualDiskEntity, String) -> Unit,
    onVerifyPassphrase: (VirtualDiskEntity, String) -> Boolean,
    onDeleteDisk: (VirtualDiskEntity) -> Unit,
    getDiskFile: (VirtualDiskEntity) -> File,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val chrome = LocalStudioChrome.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var resizeTarget by remember { mutableStateOf<VirtualDiskEntity?>(null) }
    var convertTarget by remember { mutableStateOf<VirtualDiskEntity?>(null) }
    var luksTarget by remember { mutableStateOf<VirtualDiskEntity?>(null) }
    var exportSourceDisk by remember { mutableStateOf<VirtualDiskEntity?>(null) }
    var firmwareArchFilter by remember { mutableStateOf<VmArchitecture?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportDocument(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val disk = exportSourceDisk
        if (uri != null && disk != null) {
            val file = getDiskFile(disk)
            if (file.exists()) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
            }
        }
        exportSourceDisk = null
    }

    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_virtual_disks")
            ) {
                Text("Virtual Disks (${disks.size})")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_firmware_roms")
            ) {
                Text("Firmware ROMs (${FirmwareCatalog.firmwareRoms.size})")
            }
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_disk_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Disk")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_disk_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import Image")
                        }
                    }
                }

                if (disks.isEmpty()) {
                    item {
                        StudioWindowCard(
                            title = "Storage Pool Empty",
                            subtitle = "6 Formats Supported • LUKS AES-256"
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = "Empty storage pool",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "Create sparse .qcow2, .raw, .vmdk, .vhdx, .vhd, or .vdi images with optional LUKS AES-256 encryption, or import existing ISO/IMG files.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(disks, key = { it.id }) { disk ->
                        val fmt = DiskFormat.fromExt(disk.format)
                        val actualKb = (disk.actualBytes / 1024L).coerceAtLeast(1L)
                        StudioWindowCard(
                            title = disk.name,
                            subtitle = "${disk.fileName} • ${fmt.label}",
                            trailingAction = {
                                if (disk.isEncryptedLuks) {
                                    StudioBadge(
                                        text = "LUKS AES-256",
                                        containerColor = chrome.accentSuccess.copy(alpha = 0.2f),
                                        contentColor = chrome.accentSuccess
                                    )
                                } else {
                                    StudioBadge(text = disk.format.uppercase())
                                }
                            }
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioBadge(text = "Virtual: ${disk.virtualSizeGb} GB")
                                StudioBadge(text = "On-Disk: ${actualKb} KB")
                                if (disk.importedUri != null) {
                                    StudioBadge(text = "SAF External")
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = fmt.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { resizeTarget = disk },
                                    modifier = Modifier.testTag("resize_disk_${disk.id}")
                                ) {
                                    Text("Resize")
                                }
                                OutlinedButton(
                                    onClick = { convertTarget = disk },
                                    modifier = Modifier.testTag("convert_disk_${disk.id}")
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Convert")
                                }
                                OutlinedButton(
                                    onClick = { luksTarget = disk },
                                    modifier = Modifier.testTag("luks_disk_${disk.id}")
                                ) {
                                    Icon(
                                        imageVector = if (disk.isEncryptedLuks) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (disk.isEncryptedLuks) "Verify LUKS" else "Encrypt")
                                }
                                if (disk.importedUri == null) {
                                    OutlinedButton(
                                        onClick = {
                                            exportSourceDisk = disk
                                            exportLauncher.launch(disk.fileName)
                                        },
                                        modifier = Modifier.testTag("export_disk_${disk.id}")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Export")
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteDisk(disk) },
                                    modifier = Modifier.testTag("delete_disk_${disk.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete disk",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filteredRoms = remember(firmwareArchFilter) {
                if (firmwareArchFilter == null) FirmwareCatalog.firmwareRoms
                else FirmwareCatalog.firmwareRoms.filter { it.architecture == firmwareArchFilter }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = firmwareArchFilter == null,
                            onClick = { firmwareArchFilter = null },
                            label = { Text("All ROMs (${FirmwareCatalog.firmwareRoms.size})") }
                        )
                        VmArchitecture.entries.forEach { arch ->
                            FilterChip(
                                selected = firmwareArchFilter == arch,
                                onClick = { firmwareArchFilter = arch },
                                label = { Text(arch.id.uppercase()) }
                            )
                        }
                    }
                }
                items(filteredRoms, key = { it.id }) { rom ->
                    StudioWindowCard(
                        title = rom.name,
                        subtitle = "${rom.romFile} • ${rom.bootloaderType}",
                        trailingAction = {
                            StudioBadge(text = rom.architecture.id.uppercase())
                        }
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioBadge(text = rom.category)
                            if (rom.supportsSecureBoot) {
                                StudioBadge(
                                    text = "Secure Boot",
                                    containerColor = chrome.accentSuccess.copy(alpha = 0.2f),
                                    contentColor = chrome.accentSuccess
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = rom.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var diskName by remember { mutableStateOf("win11_system") }
        var selectedFormat by remember { mutableStateOf(DiskFormat.QCOW2) }
        var sizeGb by remember { mutableFloatStateOf(32f) }
        var encryptLuks by remember { mutableStateOf(false) }
        var passphrase by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Virtual Disk") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = diskName,
                        onValueChange = { diskName = it },
                        label = { Text("Disk Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_disk_name_input")
                    )
                    Text("Container Format", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiskFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(".${fmt.ext}") }
                            )
                        }
                    }
                    Text("Virtual Capacity: ${sizeGb.roundToInt()} GB", fontWeight = FontWeight.Medium)
                    Slider(
                        value = sizeGb,
                        onValueChange = { sizeGb = it },
                        valueRange = 4f..256f
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = encryptLuks,
                            onCheckedChange = { encryptLuks = it },
                            modifier = Modifier.testTag("create_disk_luks_checkbox")
                        )
                        Text("LUKS2 AES-256 Encryption")
                    }
                    if (encryptLuks) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("LUKS Passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDisk(
                            diskName,
                            selectedFormat,
                            sizeGb.roundToInt(),
                            encryptLuks && passphrase.isNotBlank(),
                            passphrase.takeIf { encryptLuks && it.isNotBlank() }
                        )
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_disk_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    resizeTarget?.let { disk ->
        var newSize by remember(disk) { mutableFloatStateOf(disk.virtualSizeGb.toFloat()) }
        AlertDialog(
            onDismissRequest = { resizeTarget = null },
            title = { Text("Resize ${disk.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New Virtual Capacity: ${newSize.roundToInt()} GB")
                    Slider(
                        value = newSize,
                        onValueChange = { newSize = it },
                        valueRange = 4f..512f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onResizeDisk(disk, newSize.roundToInt())
                    resizeTarget = null
                }) {
                    Text("Apply Resize")
                }
            },
            dismissButton = {
                TextButton(onClick = { resizeTarget = null }) { Text("Cancel") }
            }
        )
    }

    convertTarget?.let { disk ->
        var targetFormat by remember(disk) {
            mutableStateOf(DiskFormat.entries.first { it.ext != disk.format })
        }
        AlertDialog(
            onDismissRequest = { convertTarget = null },
            title = { Text("Convert ${disk.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Target Format:")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiskFormat.entries.filter { it.ext != disk.format }.forEach { fmt ->
                            FilterChip(
                                selected = targetFormat == fmt,
                                onClick = { targetFormat = fmt },
                                label = { Text(".${fmt.ext}") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onConvertDisk(disk, targetFormat)
                    convertTarget = null
                }) {
                    Text("Convert")
                }
            },
            dismissButton = {
                TextButton(onClick = { convertTarget = null }) { Text("Cancel") }
            }
        )
    }

    luksTarget?.let { disk ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { luksTarget = null },
            title = { Text(if (disk.isEncryptedLuks) "Verify LUKS Key Slot" else "Encrypt with LUKS2 AES-256") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pass.isNotBlank()) {
                            if (disk.isEncryptedLuks) {
                                onVerifyPassphrase(disk, pass)
                            } else {
                                onEncryptDisk(disk, pass)
                            }
                            luksTarget = null
                        }
                    }
                ) {
                    Text(if (disk.isEncryptedLuks) "Verify" else "Encrypt")
                }
            },
            dismissButton = {
                TextButton(onClick = { luksTarget = null }) { Text("Cancel") }
            }
        )
    }
}
