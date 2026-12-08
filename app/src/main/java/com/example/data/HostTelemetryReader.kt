package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.system.Os
import android.system.OsConstants
import android.view.Display
import com.example.model.CpuCoreTelemetry
import com.example.model.HostTelemetry
import java.io.File

class HostTelemetryReader(private val context: Context) {

    fun readTelemetry(): HostTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(128L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()
        val availStorageGb = (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()

        val pageSize = try {
            Os.sysconf(OsConstants._SC_PAGESIZE)
        } catch (_: Throwable) {
            4096L
        }

        val logicalCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val coreList = (0 until logicalCores).map { index ->
            val maxKhz = readSysInt("/sys/devices/system/cpu/cpu$index/cpufreq/cpuinfo_max_freq") ?: 0
            val curKhz = readSysInt("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_cur_freq") ?: 0
            val cluster = when {
                maxKhz >= 2800000 -> "Prime"
                maxKhz >= 2100000 -> "Performance"
                maxKhz > 0 -> "Efficiency"
                index >= logicalCores / 2 -> "Performance"
                else -> "Efficiency"
            }
            CpuCoreTelemetry(
                coreIndex = index,
                currentMhz = curKhz / 1000,
                maxMhz = maxKhz / 1000,
                cluster = cluster
            )
        }

        val socName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshRates = display?.supportedModes
            ?.map { kotlin.math.round(it.refreshRate).toInt() }
            ?.distinct()
            ?.sorted()
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(60)

        return HostTelemetry(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            socName = socName,
            androidVersion = Build.VERSION.RELEASE ?: "15",
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            pageSizeBytes = pageSize,
            is16KbAligned = pageSize >= 16384L,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            totalStorageGb = totalStorageGb,
            availableStorageGb = availStorageGb,
            logicalCores = logicalCores,
            cores = coreList,
            supportedRefreshRatesHz = refreshRates
        )
    }

    private fun readSysInt(path: String): Int? {
        return try {
            val file = File(path)
            if (file.canRead()) {
                file.readText().trim().toIntOrNull()
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
