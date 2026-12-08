package com.example.data

import com.example.model.DiskFormat
import com.example.model.VmPreset
import kotlinx.coroutines.flow.Flow

class SnapVmRepository(
    private val db: SnapVmDatabase,
    private val diskEngine: DiskImageEngine
) {
    val machinesFlow: Flow<List<VirtualMachineEntity>> = db.vmDao().observeAll()
    val disksFlow: Flow<List<VirtualDiskEntity>> = db.diskDao().observeAll()
    val snapshotsFlow: Flow<List<VmSnapshotEntity>> = db.snapshotDao().observeAll()

    suspend fun getVmById(id: Long): VirtualMachineEntity? = db.vmDao().getById(id)

    suspend fun saveVm(vm: VirtualMachineEntity): Long {
        return if (vm.id == 0L) {
            db.vmDao().insert(vm)
        } else {
            db.vmDao().update(vm)
            vm.id
        }
    }

    suspend fun createVmFromPreset(
        preset: VmPreset,
        pinPerformanceCores: Boolean,
        ufsDirectIo: Boolean,
        tcgMultiThread: Boolean
    ): Long {
        val vm = VirtualMachineEntity(
            name = preset.name,
            guestOs = preset.guestOs.id,
            architecture = preset.architecture.id,
            machineType = preset.architecture.defaultMachine,
            cpuModel = preset.architecture.defaultCpu,
            cpuCores = preset.cpuCores,
            ramMb = preset.ramMb,
            displayDriver = preset.displayDriver.id,
            renderer = preset.renderer.id,
            audioDevice = preset.audioDevice.id,
            firmwareId = preset.firmwareId,
            pinPerformanceCores = pinPerformanceCores,
            ufsDirectIo = ufsDirectIo,
            tcgMultiThread = tcgMultiThread
        )
        return db.vmDao().insert(vm)
    }

    suspend fun cloneVm(vm: VirtualMachineEntity): Long {
        val copy = vm.copy(
            id = 0,
            name = "${vm.name} (Clone)",
            bootCount = 0,
            lastBootedAt = null,
            createdAt = System.currentTimeMillis()
        )
        return db.vmDao().insert(copy)
    }

    suspend fun recordVmBoot(vm: VirtualMachineEntity) {
        db.vmDao().update(
            vm.copy(
                bootCount = vm.bootCount + 1,
                lastBootedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteVm(vm: VirtualMachineEntity) {
        db.vmDao().delete(vm)
    }

    suspend fun createDisk(
        name: String,
        format: DiskFormat,
        sizeGb: Int,
        encryptLuks: Boolean,
        passphrase: String?
    ): Long {
        val result = diskEngine.createDiskImage(name, format, sizeGb, encryptLuks, passphrase)
        val entity = VirtualDiskEntity(
            name = name.ifBlank { "Virtual Disk" },
            fileName = result.fileName,
            format = format.ext,
            virtualSizeGb = sizeGb,
            actualBytes = result.actualBytes,
            isEncryptedLuks = encryptLuks && result.luksKeyHash != null,
            luksKeyHash = result.luksKeyHash,
            luksSaltHex = result.luksSaltHex
        )
        return db.diskDao().insert(entity)
    }

    suspend fun importExternalDisk(
        displayName: String,
        format: DiskFormat,
        sizeGb: Int,
        actualBytes: Long,
        uriString: String
    ): Long {
        val entity = VirtualDiskEntity(
            name = displayName,
            fileName = displayName,
            format = format.ext,
            virtualSizeGb = sizeGb.coerceAtLeast(1),
            actualBytes = actualBytes,
            importedUri = uriString
        )
        return db.diskDao().insert(entity)
    }

    suspend fun resizeDisk(disk: VirtualDiskEntity, newSizeGb: Int) {
        val format = DiskFormat.fromExt(disk.format)
        val newBytes = if (disk.importedUri == null) {
            diskEngine.resizeDisk(
                disk.fileName,
                format,
                newSizeGb,
                disk.isEncryptedLuks,
                disk.luksSaltHex
            )
        } else {
            disk.actualBytes
        }
        db.diskDao().update(
            disk.copy(
                virtualSizeGb = newSizeGb,
                actualBytes = newBytes
            )
        )
    }

    suspend fun convertDisk(disk: VirtualDiskEntity, targetFormat: DiskFormat): Long {
        val newName = "${disk.name} (${targetFormat.ext.uppercase()})"
        val result = diskEngine.convertDiskFormat(
            sourceFileName = disk.fileName,
            newBaseName = disk.name,
            targetFormat = targetFormat,
            virtualSizeGb = disk.virtualSizeGb,
            encryptLuks = disk.isEncryptedLuks,
            luksKeyHash = disk.luksKeyHash,
            luksSaltHex = disk.luksSaltHex
        )
        return db.diskDao().insert(
            VirtualDiskEntity(
                name = newName,
                fileName = result.fileName,
                format = targetFormat.ext,
                virtualSizeGb = disk.virtualSizeGb,
                actualBytes = result.actualBytes,
                isEncryptedLuks = disk.isEncryptedLuks,
                luksKeyHash = result.luksKeyHash,
                luksSaltHex = result.luksSaltHex
            )
        )
    }

    suspend fun encryptDiskLuks(disk: VirtualDiskEntity, passphrase: String) {
        val (hash, salt) = diskEngine.encryptExistingDisk(disk.fileName, passphrase)
        db.diskDao().update(
            disk.copy(
                isEncryptedLuks = true,
                luksKeyHash = hash,
                luksSaltHex = salt
            )
        )
    }

    fun verifyLuksPassphrase(disk: VirtualDiskEntity, passphrase: String): Boolean {
        val hash = disk.luksKeyHash ?: return false
        val salt = disk.luksSaltHex ?: return false
        return diskEngine.verifyLuksPassphrase(passphrase, hash, salt)
    }

    suspend fun deleteDisk(disk: VirtualDiskEntity) {
        db.vmDao().detachDisk(disk.id)
        if (disk.importedUri == null) {
            diskEngine.deleteDiskFile(disk.fileName)
        }
        db.diskDao().delete(disk)
    }

    suspend fun createSnapshot(vm: VirtualMachineEntity, label: String): Long {
        return db.snapshotDao().insert(
            VmSnapshotEntity(
                vmId = vm.id,
                label = label.ifBlank { "Snapshot #${System.currentTimeMillis() % 10000}" },
                ramStateMb = vm.ramMb,
                firmwareId = vm.firmwareId
            )
        )
    }

    suspend fun deleteSnapshot(snapshot: VmSnapshotEntity) {
        db.snapshotDao().delete(snapshot)
    }

    fun getDiskFile(disk: VirtualDiskEntity) = diskEngine.getDiskFile(disk.fileName)
}
