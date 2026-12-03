package com.example.engine

import android.net.LocalSocket
import android.net.LocalSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

data class QmpResponse(
    val success: Boolean,
    val rawJson: String,
    val message: String
)

/**
 * Real QEMU Monitor Protocol (QMP) client communicating over a local AF_UNIX filesystem socket
 * (`-qmp unix:<path>,server,nowait`) to control a running QEMU process:
 * - `stop` (pause VM)
 * - `cont` (resume VM)
 * - `system_reset` (hard reset VM)
 * - `system_powerdown` (graceful ACPI shutdown)
 * - `quit` (terminate QEMU)
 * - `human-monitor-command` -> `savevm <tag>`, `loadvm <tag>`, `delvm <tag>`
 * - `blockdev-change-medium` -> hot-swap CD-ROM ISO image while running
 */
class QmpClient {

    suspend fun pauseVm(socketPath: String): QmpResponse =
        executeCommand(socketPath, """{"execute":"stop"}""", "VM Paused via QMP")

    suspend fun resumeVm(socketPath: String): QmpResponse =
        executeCommand(socketPath, """{"execute":"cont"}""", "VM Resumed via QMP")

    suspend fun resetVm(socketPath: String): QmpResponse =
        executeCommand(socketPath, """{"execute":"system_reset"}""", "System Reset dispatched via QMP")

    suspend fun powerdownVm(socketPath: String): QmpResponse =
        executeCommand(socketPath, """{"execute":"system_powerdown"}""", "ACPI Powerdown signal sent via QMP")

    suspend fun saveSnapshot(socketPath: String, tag: String): QmpResponse {
        val safeTag = sanitizeQmpString(tag)
        val payload = """{"execute":"human-monitor-command","arguments":{"command-line":"savevm $safeTag"}}"""
        return executeCommand(socketPath, payload, "Saved VM snapshot '$safeTag'")
    }

    suspend fun loadSnapshot(socketPath: String, tag: String): QmpResponse {
        val safeTag = sanitizeQmpString(tag)
        val payload = """{"execute":"human-monitor-command","arguments":{"command-line":"loadvm $safeTag"}}"""
        return executeCommand(socketPath, payload, "Restored VM snapshot '$safeTag'")
    }

    suspend fun deleteSnapshot(socketPath: String, tag: String): QmpResponse {
        val safeTag = sanitizeQmpString(tag)
        val payload = """{"execute":"human-monitor-command","arguments":{"command-line":"delvm $safeTag"}}"""
        return executeCommand(socketPath, payload, "Deleted VM snapshot '$safeTag'")
    }

    suspend fun hotSwapCdromIso(socketPath: String, newIsoFilePath: String): QmpResponse {
        val escapedPath = newIsoFilePath.replace("\\", "\\\\").replace("\"", "\\\"")
        val hmpCd0Res = runHumanMonitorCommand(socketPath, "change cd0 $newIsoFilePath")
        if (hmpCd0Res.success && !hmpCd0Res.rawJson.contains("not found", ignoreCase = true) && !hmpCd0Res.rawJson.contains("Device", ignoreCase = true)) {
            return hmpCd0Res.copy(message = "Hot-swapped CD-ROM (cd0) ISO to $newIsoFilePath")
        }
        val primaryPayload = """{"execute":"blockdev-change-medium","arguments":{"id":"scsi_cdrom0","filename":"$escapedPath","format":"raw","read-only-mode":"read-only"}}"""
        val res = executeCommand(socketPath, primaryPayload, "Hot-swapped CD-ROM ISO to $newIsoFilePath")
        if (res.success) return res
        val fallbackPayload = """{"execute":"blockdev-change-medium","arguments":{"device":"cdrom0","filename":"$escapedPath","format":"raw","read-only-mode":"read-only"}}"""
        return executeCommand(socketPath, fallbackPayload, "Hot-swapped CD-ROM ISO to $newIsoFilePath")
    }

    suspend fun ejectCdromIso(socketPath: String): QmpResponse {
        val hmpCd0Res = runHumanMonitorCommand(socketPath, "eject cd0")
        if (hmpCd0Res.success && !hmpCd0Res.rawJson.contains("not found", ignoreCase = true) && !hmpCd0Res.rawJson.contains("Device", ignoreCase = true)) {
            return hmpCd0Res.copy(message = "Ejected CD-ROM (cd0) via QMP")
        }
        val primaryPayload = """{"execute":"eject","arguments":{"id":"scsi_cdrom0","force":true}}"""
        val res = executeCommand(socketPath, primaryPayload, "Ejected CD-ROM medium via QMP")
        if (res.success) return res
        val fallbackPayload = """{"execute":"eject","arguments":{"device":"cdrom0","force":true}}"""
        return executeCommand(socketPath, fallbackPayload, "Ejected CD-ROM medium via QMP")
    }

    suspend fun captureScreenshot(socketPath: String, outputFilePath: String): QmpResponse {
        val escapedPath = outputFilePath.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"execute":"screendump","arguments":{"filename":"$escapedPath"}}"""
        return executeCommand(socketPath, payload, "Captured VM framebuffer screenshot to $outputFilePath")
    }

    suspend fun runHumanMonitorCommand(socketPath: String, hmpCommand: String): QmpResponse {
        val escapedCmd = hmpCommand.trim().replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"execute":"human-monitor-command","arguments":{"command-line":"$escapedCmd"}}"""
        return executeCommand(socketPath, payload, "HMP '$hmpCommand' executed")
    }

    suspend fun queryStatus(socketPath: String): QmpResponse {
        return executeCommand(socketPath, """{"execute":"query-status"}""", "Queried live QEMU VM status")
    }

    suspend fun setBalloonMemoryMb(socketPath: String, targetMb: Int): QmpResponse {
        val bytes = targetMb.coerceAtLeast(256).toLong() * 1024L * 1024L
        val payload = """{"execute":"balloon","arguments":{"value":$bytes}}"""
        return executeCommand(socketPath, payload, "Adjusted VirtIO Memory Balloon to ${targetMb}MB")
    }

    suspend fun queryBalloon(socketPath: String): QmpResponse {
        return executeCommand(socketPath, """{"execute":"query-balloon"}""", "Queried VirtIO balloon RAM")
    }

    suspend fun systemWakeup(socketPath: String): QmpResponse {
        return executeCommand(socketPath, """{"execute":"system_wakeup"}""", "Sent ACPI System Wakeup via QMP")
    }

    suspend fun queryCpusFast(socketPath: String): QmpResponse {
        return executeCommand(socketPath, """{"execute":"query-cpus-fast"}""", "Queried active vCPU threads")
    }

    suspend fun sendKeys(
        socketPath: String,
        qcodes: List<String>,
        holdTimeMs: Int = 150
    ): QmpResponse {
        val payload = buildSendKeyJson(qcodes, holdTimeMs)
        return executeCommand(socketPath, payload, "Sent QMP key pulse: ${qcodes.joinToString("+")}")
    }

    companion object {
        fun buildSendKeyJson(qcodes: List<String>, holdTimeMs: Int = 150): String {
            val safeHold = holdTimeMs.coerceIn(20, 2000)
            val keyEntries = qcodes.joinToString(",") { raw ->
                val clean = raw.trim().replace("\"", "")
                """{"type":"qcode","data":"$clean"}"""
            }
            return """{"execute":"send-key","arguments":{"keys":[$keyEntries],"hold-time":$safeHold}}"""
        }
    }

    suspend fun executeCommand(
        socketPath: String,
        jsonCommand: String,
        successLabel: String
    ): QmpResponse = withContext(Dispatchers.IO) {
        val socketFile = File(socketPath)
        if (!socketFile.exists()) {
            return@withContext QmpResponse(
                success = false,
                rawJson = "",
                message = "QMP Unix socket not active at $socketPath (ensure VM is running)"
            )
        }

        val localSocket = LocalSocket()
        try {
            localSocket.connect(
                LocalSocketAddress(socketPath, LocalSocketAddress.Namespace.FILESYSTEM)
            )
            localSocket.soTimeout = 3000

            val reader = BufferedReader(InputStreamReader(localSocket.inputStream, StandardCharsets.UTF_8))
            val writer = OutputStreamWriter(localSocket.outputStream, StandardCharsets.UTF_8)

            // 1. Read QMP greeting banner: {"QMP": {"version": ...}}
            val greeting = reader.readLine() ?: ""
            if (!greeting.contains("QMP")) {
                return@withContext QmpResponse(
                    success = false,
                    rawJson = greeting,
                    message = "Unexpected QMP greeting: $greeting"
                )
            }

            // 2. Negotiate qmp_capabilities
            writer.write("""{"execute":"qmp_capabilities"}""" + "\n")
            writer.flush()
            reader.readLine() // {"return": {}}

            // 3. Send requested QMP command
            writer.write(jsonCommand + "\n")
            writer.flush()

            var replyLine = reader.readLine() ?: ""
            // Skip asynchronous QMP timestamp events until we read the command return/error
            var attempts = 0
            while (replyLine.contains("\"event\"") && attempts < 5) {
                replyLine = reader.readLine() ?: ""
                attempts++
            }

            val isOk = replyLine.contains("\"return\"") && !replyLine.contains("\"error\"")
            QmpResponse(
                success = isOk,
                rawJson = replyLine,
                message = if (isOk) successLabel else "QMP Error: $replyLine"
            )
        } catch (e: Exception) {
            QmpResponse(
                success = false,
                rawJson = "",
                message = "QMP socket error: ${e.message ?: e.javaClass.simpleName}"
            )
        } finally {
            try {
                localSocket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun sanitizeQmpString(input: String): String {
        return input.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "snap_01" }
    }
}
