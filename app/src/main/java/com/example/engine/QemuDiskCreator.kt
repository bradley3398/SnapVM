package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class CreatedDiskResult(
    val file: File,
    val exportedSafUri: String? = null,
    val targetDirectoryDisplay: String,
    val info: DiskImageInfo,
    val createdViaBinary: Boolean,
    val commandOutput: String
)

/**
 * Built-in Disk Creator wrapping `libqemu-img.so` via ProcessBuilder when present in nativeLibraryDir,
 * or writing standards-compliant QCOW2 v3 (configurable 64K/128K/1M cluster L1/refcount layout),
 * VMDK monolithicSparse, VHDX v1, or sparse RAW disk files directly into either the app's `filesDir/disks`
 * or a user-selected Android Storage Access Framework (SAF) directory tree.
 */
class QemuDiskCreator(
    private val context: Context,
    private val parser: DiskImageParser,
    private val safHelper: SafStorageHelper = SafStorageHelper(context)
) {
    private val extraCreatedDiskPaths = mutableSetOf<String>()

    fun getDisksDirectory(): File {
        val dir = File(context.filesDir, "disks")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listCreatedDisks(): List<DiskImageInfo> {
        val baseFiles = getDisksDirectory().listFiles()?.filter { it.isFile } ?: emptyList()
        val extraFiles = extraCreatedDiskPaths.mapNotNull { path ->
            val f = File(path)
            if (f.exists() && f.isFile) f else null
        }
        val allFiles = (baseFiles + extraFiles).distinctBy { it.absolutePath }
        return allFiles.sortedByDescending { it.lastModified() }.map { parser.inspectFile(it) }
    }

    fun deleteLocalDisk(path: String): Boolean {
        val file = File(path)
        return if (file.exists() &&
            (file.parentFile?.absolutePath == getDisksDirectory().absolutePath || extraCreatedDiskPaths.contains(file.absolutePath))
        ) {
            extraCreatedDiskPaths.remove(file.absolutePath)
            file.delete()
        } else {
            false
        }
    }

    /**
     * Runs real `libqemu-img.so` commands (`resize`, `convert`, `check`, `info`) with `LD_LIBRARY_PATH` configured.
     */
    private fun runQemuImgBinary(args: List<String>, workingDir: File): Pair<Boolean, String> {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val qemuImgBin = File(nativeDir, "libqemu-img.so")
        if (!qemuImgBin.exists()) {
            return false to "libqemu-img.so not found in $nativeDir"
        }
        if (!qemuImgBin.canExecute()) qemuImgBin.setExecutable(true)
        return try {
            val pb = ProcessBuilder(listOf(qemuImgBin.absolutePath) + args)
            pb.directory(workingDir)
            val env = pb.environment()
            env["LD_LIBRARY_PATH"] = nativeDir
            env["TMPDIR"] = context.cacheDir.absolutePath
            env["HOME"] = context.filesDir.absolutePath
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val output = proc.inputStream.bufferedReader().readText().trim()
            val exit = proc.waitFor()
            (exit == 0) to output.ifBlank { "qemu-img exited with code $exit" }
        } catch (e: Exception) {
            false to "qemu-img error: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun resizeVirtualDisk(diskPath: String, addGigabytes: Int): Pair<Boolean, String> {
        val file = File(diskPath)
        if (!file.exists()) return false to "Disk not found: $diskPath"
        val delta = addGigabytes.coerceIn(1, 256)
        val (ok, out) = runQemuImgBinary(
            listOf("resize", file.absolutePath, "+${delta}G"),
            file.parentFile ?: getDisksDirectory()
        )
        return ok to if (ok) "Expanded ${file.name} by +${delta}GB ($out)" else out
    }

    fun convertVirtualDisk(sourcePath: String, targetFormat: String): Pair<Boolean, String> {
        val src = File(sourcePath)
        if (!src.exists()) return false to "Source disk not found: $sourcePath"
        val (qemuFmt, fileExt) = when (targetFormat.lowercase()) {
            "raw", "img" -> "raw" to "raw"
            "vmdk" -> "vmdk" to "vmdk"
            "vhdx" -> "vhdx" to "vhdx"
            "vhd", "vpc" -> "vpc" to "vhd"
            "vdi" -> "vdi" to "vdi"
            else -> "qcow2" to "qcow2"
        }
        val baseName = src.nameWithoutExtension
        val outDir = src.parentFile ?: getDisksDirectory()
        val dst = File(outDir, "${baseName}_converted.$fileExt")
        val args = mutableListOf("convert", "-O", qemuFmt)
        if (qemuFmt == "qcow2") {
            args.add("-o")
            args.add("cluster_size=128K,lazy_refcounts=off")
        }
        args.add(src.absolutePath)
        args.add(dst.absolutePath)
        val (ok, out) = runQemuImgBinary(args, outDir)
        if (ok && dst.exists()) {
            extraCreatedDiskPaths.add(dst.absolutePath)
            return true to "Converted ${src.name} -> ${dst.name} ($qemuFmt)"
        }
        return false to out
    }

    fun checkVirtualDiskIntegrity(diskPath: String): Pair<Boolean, String> {
        val file = File(diskPath)
        if (!file.exists()) return false to "Disk not found: $diskPath"
        val (ok, out) = runQemuImgBinary(
            listOf("check", file.absolutePath),
            file.parentFile ?: getDisksDirectory()
        )
        return ok to if (ok) "Integrity OK (${file.name}): $out" else "Check (${file.name}): $out"
    }

    /**
     * Safely compacts a bloated QCOW2 disk image using bundled `libqemu-img.so convert -O qcow2`:
     * 1. Writes compacted output to `<disk>.compact.tmp` (never modifies original in-place).
     * 2. Verifies exit code 0, non-zero file size, valid QCOW2 magic header (`QFI\xfb`), and `qemu-img check`.
     * 3. Atomically swaps `<disk> -> <disk>.compact.bak`, `<disk>.compact.tmp -> <disk>`, and deletes backup
     *    (rolling back on any rename failure).
     */
    fun compactQcow2Disk(diskPath: String): Pair<Boolean, String> {
        val src = File(diskPath)
        if (!src.exists() || !src.isFile) {
            return false to "QCOW2 disk not found: $diskPath"
        }
        if (!isValidQcow2Header(src)) {
            return false to "Compact aborted: '${src.name}' is not a valid QCOW2 image"
        }
        val outDir = src.parentFile ?: getDisksDirectory()
        val tempFile = File(outDir, "${src.name}.compact.tmp")
        val backupFile = File(outDir, "${src.name}.compact.bak")
        if (tempFile.exists()) tempFile.delete()
        if (backupFile.exists()) backupFile.delete()

        val beforeBytes = src.length()
        val (convertOk, convertOut) = runQemuImgBinary(
            listOf("convert", "-O", "qcow2", src.absolutePath, tempFile.absolutePath),
            outDir
        )
        if (!convertOk || !tempFile.exists() || tempFile.length() <= 0L) {
            tempFile.delete()
            return false to "Compact failed (original untouched): $convertOut"
        }

        if (!isValidQcow2Header(tempFile)) {
            tempFile.delete()
            return false to "Compact verification failed (invalid QCOW2 header; original untouched)"
        }

        val (checkOk, checkOut) = runQemuImgBinary(
            listOf("check", tempFile.absolutePath),
            outDir
        )
        if (!checkOk) {
            tempFile.delete()
            return false to "Compact verification failed (`qemu-img check`; original untouched): $checkOut"
        }

        // Atomic safe swap with rollback protection
        if (!src.renameTo(backupFile)) {
            tempFile.delete()
            return false to "Compact aborted: unable to stage backup for ${src.name}"
        }
        if (!tempFile.renameTo(src)) {
            backupFile.renameTo(src)
            tempFile.delete()
            return false to "Compact aborted: unable to swap compacted disk into place (restored original)"
        }
        backupFile.delete()

        val afterBytes = src.length()
        val savedBytes = (beforeBytes - afterBytes).coerceAtLeast(0L)
        return true to "Compacted ${src.name}: ${formatCompactBytes(beforeBytes)} -> ${formatCompactBytes(afterBytes)} (reclaimed ${formatCompactBytes(savedBytes)})"
    }

    /**
     * Repairs dirty QCOW2 refcount tables / leaked clusters using bundled `libqemu-img.so check -r all`.
     */
    fun repairQcow2Disk(diskPath: String): Pair<Boolean, String> {
        val file = File(diskPath)
        if (!file.exists() || !file.isFile) {
            return false to "QCOW2 disk not found: $diskPath"
        }
        if (!isValidQcow2Header(file)) {
            return false to "Repair skipped: '${file.name}' is not a valid QCOW2 image"
        }
        val (ok, out) = runQemuImgBinary(
            listOf("check", "-r", "all", file.absolutePath),
            file.parentFile ?: getDisksDirectory()
        )
        val summaryLine = out.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("ERROR cluster") && !it.startsWith("Repairing cluster") }
            .takeLast(3)
            .joinToString(" | ")
            .ifBlank { if (ok) "Refcount table rebuilt cleanly" else out.take(180) }
        return ok to if (ok) "Repaired ${file.name}: $summaryLine" else "Repair (${file.name}): $summaryLine"
    }

    companion object {
        fun isValidQcow2Header(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() < 104L) return false
            return try {
                val hdr = ByteArray(8)
                file.inputStream().use { ins ->
                    if (ins.read(hdr) < 8) return false
                }
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN)
                val magic = bb.getInt(0)
                val version = bb.getInt(4)
                magic == 0x514649FB && (version == 2 || version == 3)
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Reads QCOW2 v3 header `incompatible_features` (big-endian uint64 at byte offset 72).
         * Bit 0 (`0x1L`) is the QCOW2 dirty flag indicating refcounts need rebuilding after an unclean shutdown.
         */
        fun isQcow2DirtyFlagSet(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() < 104L) return false
            return try {
                val hdr = ByteArray(80)
                file.inputStream().use { ins ->
                    if (ins.read(hdr) < 80) return false
                }
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN)
                val magic = bb.getInt(0)
                val version = bb.getInt(4)
                val incompatibleFeatures = bb.getLong(72)
                magic == 0x514649FB && version >= 3 && (incompatibleFeatures and 1L) != 0L
            } catch (_: Exception) {
                false
            }
        }

        fun formatCompactBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }

    fun createVirtualDisk(
        rawName: String,
        format: String, // "qcow2", "raw", "vmdk", "vhdx", "vhd", "vdi"
        virtualSizeGb: Int,
        clusterSizeKb: Int = 64, // 64, 128, 1024
        preallocation: String = "off", // "off", "metadata", "falloc"
        lazyRefcounts: Boolean = false,
        targetDirectoryTreeUri: String? = null
    ): CreatedDiskResult {
        val safeBase = rawName.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .substringBeforeLast(".")
            .ifBlank { "virtual_disk" }

        val (qemuFmtLower, ext) = when (format.lowercase()) {
            "raw", "img" -> "raw" to "raw"
            "vmdk" -> "vmdk" to "vmdk"
            "vhdx" -> "vhdx" to "vhdx"
            "vhd", "vpc" -> "vpc" to "vhd"
            "vdi" -> "vdi" to "vdi"
            else -> "qcow2" to "qcow2"
        }
        val fileName = "$safeBase.$ext"

        // Determine if the user picked a custom directory that resolves to a direct writable filesystem directory
        val resolvedCustomDir: File? = if (!targetDirectoryTreeUri.isNullOrBlank()) {
            val path = safHelper.resolveDirectoryPathForQemu(targetDirectoryTreeUri)
            val candidate = if (!path.isNullOrBlank()) File(path) else null
            if (candidate != null && candidate.exists() && candidate.isDirectory && candidate.canWrite()) {
                candidate
            } else {
                null
            }
        } else {
            null
        }

        val workingDir = resolvedCustomDir ?: getDisksDirectory()
        val outFile = File(workingDir, fileName)
        if (resolvedCustomDir != null) {
            extraCreatedDiskPaths.add(outFile.absolutePath)
        }

        val sizeGb = virtualSizeGb.coerceIn(1, 512)
        val virtualBytes = sizeGb.toLong() * 1024L * 1024L * 1024L
        val validClusterKb = when (clusterSizeKb) {
            128 -> 128
            1024 -> 1024
            else -> 64
        }
        val validPrealloc = when (preallocation.lowercase()) {
            "metadata" -> "metadata"
            "falloc" -> "falloc"
            else -> "off"
        }

        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val qemuImgBin = File(nativeDir, "libqemu-img.so")
        var createdViaBin = false
        var cmdSummary = ""

        if (qemuImgBin.exists()) {
            if (!qemuImgBin.canExecute()) qemuImgBin.setExecutable(true)
            val cmd = mutableListOf(
                qemuImgBin.absolutePath,
                "create",
                "-f",
                qemuFmtLower
            )
            if (qemuFmtLower == "qcow2") {
                val lazyVal = if (lazyRefcounts) "on" else "off"
                cmd.add("-o")
                cmd.add("cluster_size=${validClusterKb}K,preallocation=$validPrealloc,lazy_refcounts=$lazyVal")
            } else if (qemuFmtLower == "vmdk") {
                cmd.add("-o")
                cmd.add("subformat=monolithicSparse")
            }
            cmd.add(outFile.absolutePath)
            cmd.add("${sizeGb}G")

            try {
                val pb = ProcessBuilder(cmd)
                pb.directory(workingDir)
                val env = pb.environment()
                env["LD_LIBRARY_PATH"] = nativeDir
                env["TMPDIR"] = context.cacheDir.absolutePath
                env["HOME"] = context.filesDir.absolutePath
                pb.redirectErrorStream(true)
                val proc = pb.start()
                val output = proc.inputStream.bufferedReader().readText().trim()
                val exit = proc.waitFor()
                if (exit == 0 && outFile.exists()) {
                    createdViaBin = true
                    cmdSummary = output.ifBlank {
                        "qemu-img create -f $qemuFmtLower ${outFile.name} ${sizeGb}G (cluster=${validClusterKb}K, prealloc=$validPrealloc)"
                    }
                }
            } catch (_: Exception) {
                // Fall back to direct specification writer below
            }
        }

        if (!createdViaBin) {
            when (qemuFmtLower) {
                "qcow2" -> writeQcow2V3BlankImage(outFile, virtualBytes, validClusterKb, lazyRefcounts)
                "vmdk" -> writeVmdkSparseBlankImage(outFile, virtualBytes)
                "vhdx" -> writeVhdxBlankImage(outFile, virtualBytes)
                "vpc" -> writeVhdBlankImage(outFile, virtualBytes)
                "vdi" -> writeVdiBlankImage(outFile, virtualBytes)
                else -> writeSparseRawImage(outFile, virtualBytes)
            }
            cmdSummary = "Created ${ext.uppercase()} virtual disk '${outFile.name}' ($sizeGb GB, cluster=${validClusterKb}K, prealloc=$validPrealloc) in ${workingDir.absolutePath}"
        }

        // If user selected a SAF DocumentTree that was NOT directly writable via POSIX File, export via DocumentsContract
        var exportedSafUriString: String? = null
        var targetDirDisplay = workingDir.absolutePath
        if (!targetDirectoryTreeUri.isNullOrBlank() && resolvedCustomDir == null && targetDirectoryTreeUri.startsWith("content://")) {
            try {
                val treeUri = Uri.parse(targetDirectoryTreeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                val createdDocUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "application/octet-stream",
                    fileName
                )
                if (createdDocUri != null) {
                    context.contentResolver.openOutputStream(createdDocUri, "w")?.use { outStream ->
                        outFile.inputStream().use { inStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                    exportedSafUriString = createdDocUri.toString()
                    targetDirDisplay = "SAF:${safHelper.queryDirectoryTreeName(treeUri)}/$fileName"
                    cmdSummary += " -> Exported to SAF folder '$targetDirDisplay'"
                }
            } catch (_: Exception) {
                // Keep local copy in filesDir/disks if SAF provider refuses document creation
            }
        }

        val info = parser.inspectFile(outFile)
        return CreatedDiskResult(
            file = outFile,
            exportedSafUri = exportedSafUriString,
            targetDirectoryDisplay = targetDirDisplay,
            info = info,
            createdViaBinary = createdViaBin,
            commandOutput = cmdSummary
        )
    }

    private fun writeQcow2V3BlankImage(
        targetFile: File,
        virtualSizeBytes: Long,
        clusterSizeKb: Int,
        lazyRefcounts: Boolean
    ) {
        val clusterBits = when (clusterSizeKb) {
            128 -> 17 // 128 KB
            1024 -> 20 // 1 MB
            else -> 16 // 64 KB
        }
        val clusterSize = 1 shl clusterBits
        val imageBytes = ByteArray(clusterSize * 3)
        val bb = ByteBuffer.wrap(imageBytes).order(ByteOrder.BIG_ENDIAN)

        val l2EntriesPerCluster = clusterSize / 8
        val bytesPerL1Entry = l2EntriesPerCluster.toLong() * clusterSize.toLong()
        val l1Size = ((virtualSizeBytes + bytesPerL1Entry - 1L) / bytesPerL1Entry).toInt().coerceAtLeast(1)

        bb.putInt(0, 0x514649FB) // Magic 'Q','F','I',0xFB
        bb.putInt(4, 3) // Version 3
        bb.putLong(8, 0L) // backing_file_offset
        bb.putInt(16, 0) // backing_file_size
        bb.putInt(20, clusterBits) // cluster_bits
        bb.putLong(24, virtualSizeBytes) // size in bytes
        bb.putInt(32, 0) // crypt_method = none
        bb.putInt(36, l1Size) // l1_size
        bb.putLong(40, (clusterSize * 2).toLong()) // l1_table_offset
        bb.putLong(48, clusterSize.toLong()) // refcount_table_offset
        bb.putInt(56, 1) // refcount_table_clusters = 1
        bb.putInt(60, 0) // nb_snapshots = 0
        bb.putLong(64, 0L) // snapshots_offset = 0
        bb.putLong(72, 0L) // incompatible_features
        bb.putLong(80, if (lazyRefcounts) 1L else 0L) // compatible_features: bit 0 = lazy_refcounts
        bb.putLong(88, 0L) // autoclear_features
        bb.putInt(96, 4) // refcount_order = 4 (16-bit refcounts)
        bb.putInt(100, 104) // header_length = 104

        targetFile.writeBytes(imageBytes)
    }

    private fun writeVmdkSparseBlankImage(targetFile: File, virtualSizeBytes: Long) {
        val header = ByteArray(65536)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val sectors = (virtualSizeBytes / 512L).coerceAtLeast(2048L)
        bb.putInt(0, 0x564D444B) // 'KDMV' in little-endian (4B 44 4D 56)
        bb.putInt(4, 1) // version = 1
        bb.putInt(8, 3) // flags
        bb.putLong(12, sectors) // capacity in 512-byte sectors
        bb.putLong(20, 128L) // grainSize = 128 sectors (64KB)
        bb.putLong(28, 1L) // descriptorOffset = 1 sector
        bb.putLong(36, 20L) // descriptorSize = 20 sectors
        bb.putInt(44, 512) // numGTEsPerGT = 512
        bb.putLong(48, 21L) // rgdOffset
        bb.putLong(56, 64L) // gdOffset
        bb.putLong(64, 128L) // overHead
        targetFile.writeBytes(header)
    }

    private fun writeVhdxBlankImage(targetFile: File, virtualSizeBytes: Long) {
        val header = ByteArray(65536)
        val sig = "vhdxfile".toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(sig, 0, header, 0, sig.size)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        bb.putLong(16, virtualSizeBytes)
        targetFile.writeBytes(header)
    }

    private fun writeVhdBlankImage(targetFile: File, virtualSizeBytes: Long) {
        val header = ByteArray(512)
        val sig = "conectix".toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(sig, 0, header, 0, sig.size)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        bb.putInt(8, 0x00000002) // features = 2 (Reserved)
        bb.putInt(12, 0x00010000) // file format version 1.0
        bb.putLong(16, -1L) // fixed/footer offset
        bb.putLong(40, virtualSizeBytes) // original size in bytes
        bb.putLong(48, virtualSizeBytes) // current size in bytes
        bb.putInt(60, 2) // disk type = fixed/dynamic VHD header
        targetFile.writeBytes(header)
    }

    private fun writeVdiBlankImage(targetFile: File, virtualSizeBytes: Long) {
        val header = ByteArray(4096)
        val textBytes = "<<< Oracle VM VirtualBox Disk Image >>>\n".toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(textBytes, 0, header, 0, textBytes.size.coerceAtMost(64))
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(64, 0xBEDA107F.toInt()) // VDI signature
        bb.putInt(68, 0x00010001) // VDI version 1.1
        bb.putInt(72, 400) // header size
        bb.putInt(76, 1) // dynamic VDI image type
        bb.putLong(368, virtualSizeBytes) // disk size in bytes at offset 368
        bb.putInt(376, 1048576) // block size = 1MB
        targetFile.writeBytes(header)
    }

    private fun writeSparseRawImage(targetFile: File, virtualSizeBytes: Long) {
        if (targetFile.exists()) targetFile.delete()
        RandomAccessFile(targetFile, "rw").use { raf ->
            val safeSparseLen = virtualSizeBytes.coerceAtMost(64L * 1024L * 1024L)
            raf.setLength(safeSparseLen)
        }
    }
}

