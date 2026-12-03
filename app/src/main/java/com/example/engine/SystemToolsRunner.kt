package com.example.engine

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class QemuBinaryProbeResult(
    val binaryName: String,
    val exists: Boolean,
    val versionLine: String,
    val exitCode: Int
)

data class AppStorageBreakdown(
    val disksBytes: Long,
    val safCacheBytes: Long,
    val safCacheFileCount: Int,
    val qemuShareBytes: Long,
    val qemuShareFileCount: Int,
    val assetsBytes: Long,
    val tempAudioAndScreenshotsBytes: Long
) {
    val totalManagedBytes: Long
        get() = disksBytes + safCacheBytes + qemuShareBytes + assetsBytes + tempAudioAndScreenshotsBytes
}

data class LocalPortProbeResult(
    val port: Int,
    val isListening: Boolean,
    val latencyMs: Long
)

/**
 * Executes real native QEMU CLI probes, qemu-img disk inspection, storage breakdown audits,
 * cache cleanups, and loopback VNC/SPICE port checks. Zero mock data.
 */
object SystemToolsRunner {

    private val PROBE_TARGETS = listOf(
        "libqemu-system-aarch64.so",
        "libqemu-system-x86_64.so",
        "libqemu-system-i386.so",
        "libqemu-x86_64.so",
        "libqemu-i386.so",
        "libqemu-img.so"
    )

    fun probeAllQemuBinaries(context: Context): List<QemuBinaryProbeResult> {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return PROBE_TARGETS.map { binName ->
            val binFile = File(nativeDir, binName)
            if (!QemuVirtualizationEngine.isValidElfBinary(binFile)) {
                QemuBinaryProbeResult(
                    binaryName = binName,
                    exists = false,
                    versionLine = "Not bundled in nativeLibraryDir",
                    exitCode = -1
                )
            } else {
                try {
                    val pb = ProcessBuilder(binFile.absolutePath, "--version")
                    pb.redirectErrorStream(true)
                    pb.environment().putAll(env)
                    val proc = pb.start()
                    val finished = proc.waitFor(4, TimeUnit.SECONDS)
                    if (!finished) {
                        proc.destroyForcibly()
                        QemuBinaryProbeResult(binName, true, "Timed out waiting for --version", -2)
                    } else {
                        val out = proc.inputStream.bufferedReader().readText().trim()
                        val firstLine = out.lineSequence().firstOrNull { it.isNotBlank() } ?: "Exit ${proc.exitValue()}"
                        QemuBinaryProbeResult(binName, true, firstLine, proc.exitValue())
                    }
                } catch (e: Exception) {
                    QemuBinaryProbeResult(
                        binaryName = binName,
                        exists = true,
                        versionLine = "Exec error: ${e.message ?: e.javaClass.simpleName}",
                        exitCode = -3
                    )
                }
            }
        }
    }

    fun runQemuImgInfo(context: Context, imagePath: String): String {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val qemuImg = File(nativeDir, "libqemu-img.so")
        if (!QemuVirtualizationEngine.isValidElfBinary(qemuImg)) {
            return "libqemu-img.so is not present in nativeLibraryDir."
        }
        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return try {
            val pb = ProcessBuilder(qemuImg.absolutePath, "info", imagePath)
            pb.redirectErrorStream(true)
            pb.environment().putAll(env)
            val proc = pb.start()
            val finished = proc.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                "qemu-img info timed out after 8s."
            } else {
                proc.inputStream.bufferedReader().readText().trim()
                    .ifBlank { "qemu-img exited with code ${proc.exitValue()}" }
            }
        } catch (e: Exception) {
            "Failed to run qemu-img info: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun scanLocalDisplayPorts(ports: IntRange = 5900..5905): List<LocalPortProbeResult> {
        return ports.map { port ->
            val start = System.nanoTime()
            val listening = try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress("127.0.0.1", port), 150)
                    true
                }
            } catch (_: Exception) {
                false
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(0L)
            LocalPortProbeResult(port = port, isListening = listening, latencyMs = elapsedMs)
        }
    }

    fun computeAppStorageBreakdown(context: Context): AppStorageBreakdown {
        val disksDir = File(context.filesDir, "disks")
        val safDir = File(context.filesDir, "saf_cache")
        val shareDir = QemuFirmwareManager.getQemuShareDir(context)
        val assetsDir = File(context.filesDir, "assets")
        val audioDir = File(context.filesDir, "audio")
        val shotsDir = File(context.filesDir, "screenshots")

        val safFiles = if (safDir.exists()) safDir.walkTopDown().filter { it.isFile }.toList() else emptyList()
        val shareFiles = if (shareDir.exists()) shareDir.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.toList() else emptyList()

        return AppStorageBreakdown(
            disksBytes = dirSizeBytes(disksDir),
            safCacheBytes = safFiles.sumOf { it.length() },
            safCacheFileCount = safFiles.size,
            qemuShareBytes = shareFiles.sumOf { it.length() },
            qemuShareFileCount = shareFiles.size,
            assetsBytes = dirSizeBytes(assetsDir),
            tempAudioAndScreenshotsBytes = dirSizeBytes(audioDir) + dirSizeBytes(shotsDir)
        )
    }

    fun clearTempAudioAndScreenshots(context: Context): Pair<Int, Long> {
        var deleted = 0
        var freed = 0L
        listOf(File(context.filesDir, "audio"), File(context.filesDir, "screenshots")).forEach { dir ->
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile) {
                        val sz = f.length()
                        if (f.delete()) {
                            deleted++
                            freed += sz
                        }
                    }
                }
            }
        }
        return deleted to freed
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun inspectDiskSizesWithQemuImgJson(context: Context, diskPath: String): Qcow2DiskSizes? {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val qemuImg = File(nativeDir, "libqemu-img.so")
        val file = File(diskPath)
        val fileLen = if (file.exists()) file.length() else 0L

        if (QemuVirtualizationEngine.isValidElfBinary(qemuImg) && file.exists()) {
            try {
                val env = NativeProcessEnvironment.buildBaseEnvironment(nativeDir, context.cacheDir, context.filesDir)
                val pb = ProcessBuilder(qemuImg.absolutePath, "info", "--output=json", diskPath)
                pb.redirectErrorStream(true)
                pb.environment().putAll(env)
                val proc = pb.start()
                val finished = proc.waitFor(4, TimeUnit.SECONDS)
                if (finished && proc.exitValue() == 0) {
                    val output = proc.inputStream.bufferedReader().readText()
                    val json = JSONObject(output)
                    val virt = json.optLong("virtual-size", 0L)
                    val actual = json.optLong("actual-size", fileLen)
                    val fmt = json.optString("format", "qcow2")
                    if (virt > 0L) {
                        return Qcow2DiskSizes(
                            actualSizeBytes = if (actual > 0L) actual else fileLen,
                            virtualSizeBytes = virt,
                            format = fmt
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        // Direct header fallback if qemu-img is unavailable or image is local
        if (file.exists() && file.length() >= 32) {
            try {
                RandomAccessFile(file, "r").use { raf ->
                    val magic = raf.readInt()
                    if (magic == 0x514649FB) { // QCOW2 magic
                        raf.seek(24)
                        val virt = raf.readLong()
                        return Qcow2DiskSizes(
                            actualSizeBytes = file.length(),
                            virtualSizeBytes = virt,
                            format = "qcow2"
                        )
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }
}

data class Qcow2DiskSizes(
    val actualSizeBytes: Long,
    val virtualSizeBytes: Long,
    val format: String = "qcow2"
)
