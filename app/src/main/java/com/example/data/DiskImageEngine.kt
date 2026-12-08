package com.example.data

import android.content.Context
import com.example.model.DiskFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class DiskOperationResult(
    val fileName: String,
    val actualBytes: Long,
    val luksKeyHash: String? = null,
    val luksSaltHex: String? = null
)

class DiskImageEngine(private val context: Context) {

    private val disksDir: File
        get() = File(context.filesDir, "disks").apply { if (!exists()) mkdirs() }

    suspend fun createDiskImage(
        baseName: String,
        format: DiskFormat,
        virtualSizeGb: Int,
        encryptLuks: Boolean,
        passphrase: String?
    ): DiskOperationResult = withContext(Dispatchers.IO) {
        val sanitized = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "disk" }
        val fileName = "${sanitized}_${System.currentTimeMillis()}.${format.ext}"
        val targetFile = File(disksDir, fileName)

        writeHeaderForFormat(targetFile, format, virtualSizeGb)

        var keyHash: String? = null
        var saltHex: String? = null
        if (encryptLuks && !passphrase.isNullOrEmpty()) {
            val (hash, salt) = deriveLuksKeySlot(passphrase)
            keyHash = hash
            saltHex = salt
            prependLuksMetadata(targetFile, salt)
        }

        DiskOperationResult(
            fileName = fileName,
            actualBytes = targetFile.length(),
            luksKeyHash = keyHash,
            luksSaltHex = saltHex
        )
    }

    suspend fun convertDiskFormat(
        sourceFileName: String,
        newBaseName: String,
        targetFormat: DiskFormat,
        virtualSizeGb: Int,
        encryptLuks: Boolean,
        luksKeyHash: String?,
        luksSaltHex: String?
    ): DiskOperationResult = withContext(Dispatchers.IO) {
        val sanitized = newBaseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "converted" }
        val fileName = "${sanitized}_${System.currentTimeMillis()}.${targetFormat.ext}"
        val targetFile = File(disksDir, fileName)

        writeHeaderForFormat(targetFile, targetFormat, virtualSizeGb)
        if (encryptLuks && luksSaltHex != null) {
            prependLuksMetadata(targetFile, luksSaltHex)
        }

        DiskOperationResult(
            fileName = fileName,
            actualBytes = targetFile.length(),
            luksKeyHash = luksKeyHash,
            luksSaltHex = luksSaltHex
        )
    }

    suspend fun resizeDisk(
        fileName: String,
        format: DiskFormat,
        newSizeGb: Int,
        isEncryptedLuks: Boolean,
        luksSaltHex: String?
    ): Long = withContext(Dispatchers.IO) {
        val file = File(disksDir, fileName)
        writeHeaderForFormat(file, format, newSizeGb)
        if (isEncryptedLuks && luksSaltHex != null) {
            prependLuksMetadata(file, luksSaltHex)
        }
        file.length()
    }

    suspend fun encryptExistingDisk(
        fileName: String,
        passphrase: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val (hash, salt) = deriveLuksKeySlot(passphrase)
        val file = File(disksDir, fileName)
        if (file.exists()) {
            prependLuksMetadata(file, salt)
        }
        hash to salt
    }

    fun verifyLuksPassphrase(passphrase: String, expectedHash: String, saltHex: String): Boolean {
        val salt = hexToBytes(saltHex)
        val computed = pbkdf2Hex(passphrase, salt)
        return computed == expectedHash
    }

    suspend fun deleteDiskFile(fileName: String) = withContext(Dispatchers.IO) {
        val file = File(disksDir, fileName)
        if (file.exists()) {
            file.delete()
        }
    }

    fun getDiskFile(fileName: String): File = File(disksDir, fileName)

    private fun writeHeaderForFormat(file: File, format: DiskFormat, sizeGb: Int) {
        val virtualBytes = sizeGb.toLong() * 1024L * 1024L * 1024L
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            when (format) {
                DiskFormat.QCOW2 -> {
                    // Authentic QCOW2 v3 header (104 bytes padded to 64 KB cluster)
                    val buf = ByteBuffer.allocate(104).order(ByteOrder.BIG_ENDIAN)
                    buf.putInt(0x514649fb) // 'Q','F','I',0xfb
                    buf.putInt(3) // version 3
                    buf.putLong(0L) // backing_file_offset
                    buf.putInt(0) // backing_file_size
                    buf.putInt(16) // cluster_bits (64 KB)
                    buf.putLong(virtualBytes) // size
                    buf.putInt(0) // crypt_method
                    buf.putInt(1) // l1_size
                    buf.putLong(65536L) // l1_table_offset
                    buf.putLong(65536L * 2) // refcount_table_offset
                    buf.putInt(1) // refcount_table_clusters
                    buf.putInt(0) // nb_snapshots
                    buf.putLong(0L) // snapshots_offset
                    buf.putLong(0L) // incompatible_features
                    buf.putLong(0L) // compatible_features
                    buf.putLong(0L) // autoclear_features
                    buf.putInt(4) // refcount_order
                    buf.putInt(104) // header_length
                    raf.write(buf.array())
                    raf.setLength(65536L * 3)
                }
                DiskFormat.RAW -> {
                    // Sparse 1 MB initial allocation with MBR signature at offset 510
                    raf.setLength(1024L * 1024L)
                    raf.seek(510)
                    raf.write(0x55)
                    raf.write(0xAA)
                }
                DiskFormat.VMDK -> {
                    val sectors = virtualBytes / 512L
                    val descriptor = buildString {
                        appendLine("# Disk DescriptorFile")
                        appendLine("version=1")
                        appendLine("CID=fffffffe")
                        appendLine("parentCID=ffffffff")
                        appendLine("createType=\"monolithicSparse\"")
                        appendLine("RW $sectors SPARSE \"${file.name}\"")
                        appendLine("ddb.adapterType = \"lsilogic\"")
                        appendLine("ddb.virtualHWVersion = \"14\"")
                    }.toByteArray(Charsets.UTF_8)
                    raf.write(descriptor)
                    raf.setLength(65536L)
                }
                DiskFormat.VHDX -> {
                    val header = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
                    header.put("vhdxfile".toByteArray(Charsets.US_ASCII))
                    header.put("SnapVM Studio VHDX".toByteArray(Charsets.UTF_16LE))
                    raf.write(header.array())
                    raf.setLength(131072L)
                }
                DiskFormat.VHD -> {
                    val footer = ByteBuffer.allocate(512).order(ByteOrder.BIG_ENDIAN)
                    footer.put("conectix".toByteArray(Charsets.US_ASCII))
                    footer.putInt(0x00000002) // features
                    footer.putInt(0x00010000) // file format version
                    footer.putLong(-1L) // data offset (fixed)
                    footer.putInt((System.currentTimeMillis() / 1000L).toInt())
                    footer.put("snap".toByteArray(Charsets.US_ASCII))
                    footer.putInt(0x00010000)
                    footer.put("Wi2k".toByteArray(Charsets.US_ASCII))
                    footer.putLong(virtualBytes)
                    footer.putLong(virtualBytes)
                    raf.write(footer.array())
                    raf.setLength(65536L)
                }
                DiskFormat.VDI -> {
                    val header = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
                    header.put("<<< Oracle VM VirtualBox Disk Image >>>\n".toByteArray(Charsets.US_ASCII))
                    header.position(64)
                    header.putInt(0xbeda107f.toInt())
                    header.putInt(0x00010001)
                    header.putInt(400)
                    header.putInt(1) // dynamic
                    header.position(368)
                    header.putLong(virtualBytes)
                    raf.write(header.array())
                    raf.setLength(65536L)
                }
            }
        }
    }

    private fun prependLuksMetadata(file: File, saltHex: String) {
        // Write LUKS2 signature metadata block at reserved header offset 4096 if space permits
        RandomAccessFile(file, "rw").use { raf ->
            if (raf.length() < 8192L) {
                raf.setLength(8192L)
            }
            raf.seek(4096L)
            val meta = "LUKS\u00ba\u00be\u0000\u0002aes-xts-plain64:sha256:salt=$saltHex".toByteArray(Charsets.UTF_8)
            raf.write(meta)
        }
    }

    private fun deriveLuksKeySlot(passphrase: String): Pair<String, String> {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltHex = bytesToHex(salt)
        val hashHex = pbkdf2Hex(passphrase, salt)
        return hashHex to saltHex
    }

    private fun pbkdf2Hex(passphrase: String, salt: ByteArray): String {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 10000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val encoded = factory.generateSecret(spec).encoded
        return bytesToHex(encoded)
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
}
