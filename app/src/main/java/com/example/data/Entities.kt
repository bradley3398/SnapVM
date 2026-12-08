package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "virtual_machines")
data class VirtualMachineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val guestOs: String,
    val architecture: String,
    val machineType: String,
    val cpuModel: String,
    val cpuCores: Int,
    val ramMb: Int,
    val displayDriver: String,
    val renderer: String,
    val audioDevice: String,
    val firmwareId: String,
    val attachedDiskId: Long? = null,
    val isoUri: String? = null,
    val isoDisplayName: String? = null,
    val pinPerformanceCores: Boolean = true,
    val ufsDirectIo: Boolean = true,
    val tcgMultiThread: Boolean = true,
    val bootCount: Int = 0,
    val lastBootedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "virtual_disks")
data class VirtualDiskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val fileName: String,
    val format: String,
    val virtualSizeGb: Int,
    val actualBytes: Long,
    val isEncryptedLuks: Boolean = false,
    val luksKeyHash: String? = null,
    val luksSaltHex: String? = null,
    val importedUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vm_snapshots")
data class VmSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vmId: Long,
    val label: String,
    val ramStateMb: Int,
    val firmwareId: String,
    val createdAt: Long = System.currentTimeMillis()
)
