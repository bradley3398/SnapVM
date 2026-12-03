package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.VirtualMachineEntity
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SnapVmExportResult(
    val success: Boolean,
    val fileName: String,
    val displayPath: String,
    val includedNvram: Boolean,
    val localShareFile: File? = null,
    val mediaStoreUri: Uri? = null,
    val error: String? = null
)

data class SnapVmImportResult(
    val success: Boolean,
    val vm: VirtualMachineEntity? = null,
    val restoredNvramTempFile: File? = null,
    val error: String? = null
)

/**
 * Exports and imports portable `.snapvm` VM configuration archives containing:
 * - `vm_config.json`: Complete [VirtualMachineEntity] hardware/boot/display/audio profile
 * - `vars.fd` (optional): Per-VM UEFI NVRAM variable store from `filesDir/nvram/`
 *
 * Exports are written to `/Download/SnapVM_Exports/` via Android's zero-permission
 * `MediaStore.Downloads` API (API 29+) with a local copy in `filesDir/exports/` for sharing.
 */
object SnapVmPackageManager {

    const val FORMAT_VERSION = 1
    const val ENTRY_CONFIG_JSON = "vm_config.json"
    const val ENTRY_NVRAM_VARS = "vars.fd"
    const val EXPORTS_SUBDIR = "SnapVM_Exports"

    fun sanitizeExportFileName(vmName: String): String {
        val cleaned = vmName
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .take(48)
            .ifBlank { "snapvm_profile" }
        return "$cleaned.snapvm"
    }

    fun serializeVmToJson(vm: VirtualMachineEntity): String {
        val obj = JSONObject()
        obj.put("snapvmFormatVersion", FORMAT_VERSION)
        obj.put("exportedAt", System.currentTimeMillis())
        obj.put("name", vm.name)
        obj.put("osFamily", vm.osFamily)
        obj.put("engineType", vm.engineType)
        obj.put("architecture", vm.architecture)
        obj.put("cpuCores", vm.cpuCores)
        obj.put("ramLimitMb", vm.ramLimitMb)
        obj.put("primaryImageUri", vm.primaryImageUri)
        obj.put("primaryImageName", vm.primaryImageName)
        obj.put("primaryImageFormat", vm.primaryImageFormat)
        obj.put("primaryImageSizeBytes", vm.primaryImageSizeBytes)
        obj.put("driverIsoUri", vm.driverIsoUri ?: JSONObject.NULL)
        obj.put("driverIsoName", vm.driverIsoName ?: JSONObject.NULL)
        obj.put("uefiBiosUri", vm.uefiBiosUri ?: JSONObject.NULL)
        obj.put("uefiBiosName", vm.uefiBiosName ?: JSONObject.NULL)
        obj.put("useKvmIfAvailable", vm.useKvmIfAvailable)
        obj.put("displayBackend", vm.displayBackend)
        obj.put("displayPort", vm.displayPort)
        obj.put("virglOpenGlEs", vm.virglOpenGlEs)
        obj.put("turnipZinkEnabled", vm.turnipZinkEnabled)
        obj.put("vGpuEnabled", vm.vGpuEnabled)
        obj.put("gpuAccelMode", vm.gpuAccelMode)
        obj.put("vulkanIcdMode", vm.vulkanIcdMode)
        obj.put("displayResolution", vm.displayResolution)
        obj.put("audioBackend", vm.audioBackend)
        obj.put("audioDevice", vm.audioDevice)
        obj.put("ethernetEnabled", vm.ethernetEnabled)
        obj.put("portForwardRules", vm.portForwardRules)
        obj.put("sharedFolderUri", vm.sharedFolderUri ?: JSONObject.NULL)
        obj.put("sharedFolderName", vm.sharedFolderName ?: JSONObject.NULL)
        obj.put("sharedFolderMode", vm.sharedFolderMode)
        obj.put("bootloaderMode", vm.bootloaderMode)
        obj.put("bootOrder", vm.bootOrder)
        obj.put("bootMenuEnabled", vm.bootMenuEnabled)
        obj.put("biosFirmwareOption", vm.biosFirmwareOption)
        obj.put("kernelUri", vm.kernelUri ?: JSONObject.NULL)
        obj.put("kernelName", vm.kernelName ?: JSONObject.NULL)
        obj.put("initrdUri", vm.initrdUri ?: JSONObject.NULL)
        obj.put("initrdName", vm.initrdName ?: JSONObject.NULL)
        obj.put("dtbUri", vm.dtbUri ?: JSONObject.NULL)
        obj.put("dtbName", vm.dtbName ?: JSONObject.NULL)
        obj.put("kernelCmdline", vm.kernelCmdline)
        obj.put("performancePreset", vm.performancePreset)
        obj.put("tcgTbSizeMb", vm.tcgTbSizeMb)
        obj.put("diskCacheMode", vm.diskCacheMode)
        obj.put("diskAioMode", vm.diskAioMode)
        obj.put("ioThreadEnabled", vm.ioThreadEnabled)
        obj.put("virtioMultiQueue", vm.virtioMultiQueue)
        obj.put("virtioRngEnabled", vm.virtioRngEnabled)
        obj.put("virtioBalloonEnabled", vm.virtioBalloonEnabled)
        obj.put("usbXhciEnabled", vm.usbXhciEnabled)
        obj.put("guestAgentEnabled", vm.guestAgentEnabled)
        obj.put("virtioInputEnabled", vm.virtioInputEnabled)
        obj.put("gicVersion", vm.gicVersion)
        obj.put("rtcHostClock", vm.rtcHostClock)
        obj.put("pinPerformanceCores", vm.pinPerformanceCores)
        obj.put("fastTrimDiscard", vm.fastTrimDiscard)
        obj.put("ramPreallocEnabled", vm.ramPreallocEnabled)
        obj.put("noHpetOnX86", vm.noHpetOnX86)
        obj.put("hyperVEnlightenments", vm.hyperVEnlightenments)
        obj.put("vgaCard", vm.vgaCard)
        obj.put("enable3dAcceleration", vm.enable3dAcceleration)
        obj.put("nicModel", vm.nicModel)
        obj.put("storageController", vm.storageController)
        obj.put("usbController", vm.usbController)
        obj.put("hidDeviceMode", vm.hidDeviceMode)
        obj.put("cpuModel", vm.cpuModel)
        obj.put("nativeSpeedMode", vm.nativeSpeedMode)
        obj.put("tpm2Enabled", vm.tpm2Enabled)
        obj.put("cpuExtraFlags", vm.cpuExtraFlags)
        obj.put("customCliFlags", vm.customCliFlags)
        return obj.toString(2)
    }

    fun deserializeVmFromJson(jsonText: String): VirtualMachineEntity {
        val obj = JSONObject(jsonText)
        fun optNullableString(key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            return obj.optString(key, "").takeIf { it.isNotBlank() }
        }
        val arch = obj.optString("architecture", QemuCommandBuilder.ARCH_AARCH64)
        val defaultVga = QemuCommandBuilder.vgaCardOptionsForArch(arch).firstOrNull()?.first ?: "virtio-gpu-pci"
        return VirtualMachineEntity(
            id = 0,
            name = obj.optString("name", "Imported SnapVM").ifBlank { "Imported SnapVM" },
            osFamily = obj.optString("osFamily", "Linux"),
            engineType = obj.optString("engineType", VirtualizationEngineType.QEMU),
            architecture = arch,
            cpuCores = obj.optInt("cpuCores", 4).coerceIn(1, 16),
            ramLimitMb = obj.optInt("ramLimitMb", 2048).coerceIn(256, 16384),
            primaryImageUri = obj.optString("primaryImageUri", ""),
            primaryImageName = obj.optString("primaryImageName", "disk.qcow2"),
            primaryImageFormat = obj.optString("primaryImageFormat", "QCOW2"),
            primaryImageSizeBytes = obj.optLong("primaryImageSizeBytes", 0L),
            driverIsoUri = optNullableString("driverIsoUri"),
            driverIsoName = optNullableString("driverIsoName"),
            uefiBiosUri = optNullableString("uefiBiosUri"),
            uefiBiosName = optNullableString("uefiBiosName"),
            useKvmIfAvailable = obj.optBoolean("useKvmIfAvailable", true),
            displayBackend = obj.optString("displayBackend", QemuCommandBuilder.DISPLAY_SDL2),
            displayPort = obj.optInt("displayPort", 5900),
            virglOpenGlEs = obj.optBoolean("virglOpenGlEs", false),
            turnipZinkEnabled = obj.optBoolean("turnipZinkEnabled", true),
            vGpuEnabled = obj.optBoolean("vGpuEnabled", true),
            gpuAccelMode = obj.optString("gpuAccelMode", "VIRTIO_2D"),
            vulkanIcdMode = obj.optString("vulkanIcdMode", "AUTO"),
            displayResolution = obj.optString("displayResolution", "1280x720"),
            audioBackend = obj.optString("audioBackend", "android_live"),
            audioDevice = obj.optString("audioDevice", "ich9-intel-hda"),
            ethernetEnabled = obj.optBoolean("ethernetEnabled", true),
            portForwardRules = obj.optString("portForwardRules", "tcp::2222-:22,tcp::8080-:80"),
            sharedFolderUri = optNullableString("sharedFolderUri"),
            sharedFolderName = optNullableString("sharedFolderName"),
            sharedFolderMode = obj.optString("sharedFolderMode", "virtio-9p"),
            bootloaderMode = obj.optString("bootloaderMode", "UEFI_EDK2"),
            bootOrder = obj.optString("bootOrder", "dc"),
            bootMenuEnabled = obj.optBoolean("bootMenuEnabled", true),
            biosFirmwareOption = obj.optString("biosFirmwareOption", "AUTO"),
            kernelUri = optNullableString("kernelUri"),
            kernelName = optNullableString("kernelName"),
            initrdUri = optNullableString("initrdUri"),
            initrdName = optNullableString("initrdName"),
            dtbUri = optNullableString("dtbUri"),
            dtbName = optNullableString("dtbName"),
            kernelCmdline = obj.optString("kernelCmdline", "console=ttyAMA0 root=/dev/vda1 rw"),
            performancePreset = obj.optString("performancePreset", "BALANCED"),
            tcgTbSizeMb = obj.optInt("tcgTbSizeMb", 256).coerceIn(128, 2048),
            diskCacheMode = obj.optString("diskCacheMode", "writeback"),
            diskAioMode = obj.optString("diskAioMode", "threads"),
            ioThreadEnabled = obj.optBoolean("ioThreadEnabled", true),
            virtioMultiQueue = obj.optBoolean("virtioMultiQueue", true),
            virtioRngEnabled = obj.optBoolean("virtioRngEnabled", true),
            virtioBalloonEnabled = obj.optBoolean("virtioBalloonEnabled", true),
            usbXhciEnabled = obj.optBoolean("usbXhciEnabled", true),
            guestAgentEnabled = obj.optBoolean("guestAgentEnabled", true),
            virtioInputEnabled = obj.optBoolean("virtioInputEnabled", true),
            gicVersion = obj.optInt("gicVersion", 3),
            rtcHostClock = obj.optBoolean("rtcHostClock", true),
            pinPerformanceCores = obj.optBoolean("pinPerformanceCores", true),
            fastTrimDiscard = obj.optBoolean("fastTrimDiscard", true),
            ramPreallocEnabled = obj.optBoolean("ramPreallocEnabled", false),
            noHpetOnX86 = obj.optBoolean("noHpetOnX86", true),
            hyperVEnlightenments = obj.optBoolean("hyperVEnlightenments", true),
            vgaCard = obj.optString("vgaCard", defaultVga),
            enable3dAcceleration = obj.optBoolean("enable3dAcceleration", false),
            nicModel = obj.optString("nicModel", "virtio-net-pci"),
            storageController = obj.optString("storageController", "virtio-blk"),
            usbController = obj.optString("usbController", "qemu-xhci"),
            hidDeviceMode = obj.optString("hidDeviceMode", "VIRTIO_AND_USB"),
            cpuModel = obj.optString("cpuModel", "AUTO_FAST"),
            nativeSpeedMode = obj.optBoolean("nativeSpeedMode", true),
            tpm2Enabled = obj.optBoolean("tpm2Enabled", false),
            cpuExtraFlags = obj.optString("cpuExtraFlags", "pmu=off"),
            customCliFlags = obj.optString("customCliFlags", ""),
            createdAt = System.currentTimeMillis()
        )
    }

    /**
     * Writes a `.snapvm` zip archive to [outputStream] containing `vm_config.json` and
     * optional per-VM `vars.fd` NVRAM image. Returns true if `vars.fd` was bundled.
     */
    fun writeSnapVmZip(
        outputStream: OutputStream,
        vm: VirtualMachineEntity,
        nvramVarsFile: File?
    ): Boolean {
        var includedNvram = false
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val jsonBytes = serializeVmToJson(vm).toByteArray(Charsets.UTF_8)
            zos.putNextEntry(ZipEntry(ENTRY_CONFIG_JSON))
            zos.write(jsonBytes)
            zos.closeEntry()

            if (nvramVarsFile != null && nvramVarsFile.exists() && nvramVarsFile.isFile && nvramVarsFile.length() > 0L) {
                zos.putNextEntry(ZipEntry(ENTRY_NVRAM_VARS))
                FileInputStream(nvramVarsFile).use { fis ->
                    fis.copyTo(zos, bufferSize = 64 * 1024)
                }
                zos.closeEntry()
                includedNvram = true
            }
            zos.finish()
        }
        return includedNvram
    }

    /**
     * Reads a `.snapvm` zip archive from [inputStream], deserializes `vm_config.json`, and
     * extracts optional `vars.fd` to [tempNvramOutFile].
     */
    fun readSnapVmZip(
        inputStream: InputStream,
        tempNvramOutFile: File
    ): SnapVmImportResult {
        var configJson: String? = null
        var extractedNvram: File? = null
        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val safeName = entry.name.substringAfterLast('/')
                when {
                    !entry.isDirectory && safeName.equals(ENTRY_CONFIG_JSON, ignoreCase = true) -> {
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        configJson = baos.toString(Charsets.UTF_8.name())
                    }
                    !entry.isDirectory && (safeName.equals(ENTRY_NVRAM_VARS, ignoreCase = true) || safeName.endsWith("_vars.fd", ignoreCase = true)) -> {
                        tempNvramOutFile.parentFile?.mkdirs()
                        FileOutputStream(tempNvramOutFile).use { fos ->
                            zis.copyTo(fos, bufferSize = 64 * 1024)
                        }
                        if (tempNvramOutFile.exists() && tempNvramOutFile.length() > 0L) {
                            extractedNvram = tempNvramOutFile
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val json = configJson ?: return SnapVmImportResult(
            success = false,
            error = "Invalid .snapvm archive: missing $ENTRY_CONFIG_JSON"
        )
        return try {
            val vm = deserializeVmFromJson(json)
            SnapVmImportResult(
                success = true,
                vm = vm,
                restoredNvramTempFile = extractedNvram
            )
        } catch (e: Exception) {
            SnapVmImportResult(
                success = false,
                error = "Failed to parse $ENTRY_CONFIG_JSON: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    fun findPerVmNvramFile(context: Context, vm: VirtualMachineEntity): File? {
        val nvramDir = File(context.filesDir, "nvram")
        val suffix = when (vm.architecture) {
            QemuCommandBuilder.ARCH_AARCH64 -> "aarch64"
            QemuCommandBuilder.ARCH_X86_64 -> "x86_64"
            QemuCommandBuilder.ARCH_I386 -> "i386"
            else -> vm.architecture
        }
        val exact = File(nvramDir, "vm_${vm.id}_${suffix}_vars.fd")
        if (exact.exists() && exact.length() > 0L) return exact
        // Fallback: resolve/locate any matching per-VM vars.fd
        return nvramDir.listFiles { f ->
            f.isFile && f.name.startsWith("vm_${vm.id}_") && f.name.endsWith("_vars.fd") && f.length() > 0L
        }?.firstOrNull()
    }

    fun restoreNvramFileForVm(
        context: Context,
        newVmId: Int,
        architecture: String,
        tempNvramFile: File?
    ): File? {
        if (tempNvramFile == null || !tempNvramFile.exists() || tempNvramFile.length() <= 0L) return null
        val suffix = when (architecture) {
            QemuCommandBuilder.ARCH_AARCH64 -> "aarch64"
            QemuCommandBuilder.ARCH_X86_64 -> "x86_64"
            QemuCommandBuilder.ARCH_I386 -> "i386"
            else -> architecture
        }
        val nvramDir = File(context.filesDir, "nvram").apply { mkdirs() }
        val target = File(nvramDir, "vm_${newVmId}_${suffix}_vars.fd")
        return try {
            tempNvramFile.copyTo(target, overwrite = true)
            tempNvramFile.delete()
            target
        } catch (_: Exception) {
            null
        }
    }

    fun exportVmPackage(context: Context, vm: VirtualMachineEntity): SnapVmExportResult {
        val fileName = sanitizeExportFileName(vm.name)
        val nvramFile = findPerVmNvramFile(context, vm)
        val localDir = File(context.filesDir, "exports").apply { mkdirs() }
        val localZip = File(localDir, fileName)

        return try {
            val includedNvram = FileOutputStream(localZip).use { fos ->
                writeSnapVmZip(fos, vm, nvramFile)
            }

            var exportedUri: Uri? = null
            var displayPath = "Download/$EXPORTS_SUBDIR/$fileName"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$EXPORTS_SUBDIR")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            FileInputStream(localZip).use { it.copyTo(out, 64 * 1024) }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        exportedUri = uri
                    } else {
                        displayPath = localZip.absolutePath
                    }
                } catch (_: Exception) {
                    displayPath = localZip.absolutePath
                }
            } else {
                try {
                    @Suppress("DEPRECATION")
                    val downloadsDir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        EXPORTS_SUBDIR
                    ).apply { mkdirs() }
                    val outFile = File(downloadsDir, fileName)
                    localZip.copyTo(outFile, overwrite = true)
                    displayPath = outFile.absolutePath
                } catch (_: Exception) {
                    displayPath = localZip.absolutePath
                }
            }

            SnapVmExportResult(
                success = true,
                fileName = fileName,
                displayPath = displayPath,
                includedNvram = includedNvram,
                localShareFile = localZip,
                mediaStoreUri = exportedUri
            )
        } catch (e: Exception) {
            SnapVmExportResult(
                success = false,
                fileName = fileName,
                displayPath = "",
                includedNvram = false,
                error = "Export failed: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    fun importVmPackageFromUri(context: Context, uri: Uri): SnapVmImportResult {
        return try {
            val tempNvram = File(context.cacheDir, "import_nvram_${System.currentTimeMillis()}.fd")
            context.contentResolver.openInputStream(uri)?.use { input ->
                readSnapVmZip(input, tempNvram)
            } ?: SnapVmImportResult(success = false, error = "Unable to open selected .snapvm archive")
        } catch (e: Exception) {
            SnapVmImportResult(
                success = false,
                error = "Import failed: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }
}
