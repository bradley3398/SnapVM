package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ProcTelemetryReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SnapVM Studio", appName)
    }

    @Test
    fun `telemetry reader returns zero when no qemu process is running`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = ProcTelemetryReader(context)
        val snapshot = reader.sampleProcessTelemetry(pid = null, allocatedCores = 4, previousHistory = null)

        assertFalse(snapshot.isRunning)
        assertEquals(0f, snapshot.cpuPercent, 0.001f)
        assertEquals(0, snapshot.ramRssMb)
        assertEquals(0, snapshot.threadCount)
    }

    @Test
    fun `snapvm package zip export and import preserves config and vars fd nvram`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = com.example.data.VirtualMachineEntity(
            name = "Windows 11 ARM64 Turbo",
            osFamily = "Windows",
            engineType = com.example.engine.VirtualizationEngineType.QEMU,
            architecture = com.example.engine.QemuCommandBuilder.ARCH_AARCH64,
            cpuCores = 6,
            ramLimitMb = 4096,
            primaryImageUri = "/sdcard/win11.qcow2",
            primaryImageName = "win11.qcow2",
            primaryImageFormat = "QCOW2",
            primaryImageSizeBytes = 20_000_000_000L,
            tcgTbSizeMb = 512,
            cpuExtraFlags = "pmu=off,pauth-impdef=on",
            audioDevice = "ich9-intel-hda",
            audioBackend = "spice"
        )
        val fakeNvram = java.io.File(context.cacheDir, "vm_1_aarch64_vars.fd").apply {
            writeBytes(byteArrayOf(0x55, 0xAA.toByte(), 0x12, 0x34, 0x56, 0x78))
        }
        val restoredNvram = java.io.File(context.cacheDir, "restored_vars.fd")
        try {
            val zipOut = java.io.ByteArrayOutputStream()
            val includedNvram = com.example.engine.SnapVmPackageManager.writeSnapVmZip(zipOut, vm, fakeNvram)
            org.junit.Assert.assertTrue(includedNvram)

            val imported = com.example.engine.SnapVmPackageManager.readSnapVmZip(
                java.io.ByteArrayInputStream(zipOut.toByteArray()),
                restoredNvram
            )
            org.junit.Assert.assertTrue(imported.success)
            assertEquals(vm.name, imported.vm?.name)
            assertEquals(6, imported.vm?.cpuCores)
            assertEquals(512, imported.vm?.tcgTbSizeMb)
            assertEquals("spice", imported.vm?.audioBackend)
            org.junit.Assert.assertTrue(imported.restoredNvramTempFile?.exists() == true)
            assertEquals(6L, imported.restoredNvramTempFile?.length())
        } finally {
            fakeNvram.delete()
            restoredNvram.delete()
        }
    }

    @Test
    fun `qmp live inspector json parsers extract status version kvm balloon and block devices`() {
        val statusPair = com.example.engine.QmpClient.parseStatusJson(
            """{"return":{"running":true,"singlestep":false,"status":"running"}}"""
        )
        assertEquals(true to "running", statusPair)

        val version = com.example.engine.QmpClient.parseVersionJson(
            """{"return":{"qemu":{"micro":4,"minor":1,"major":11},"package":"termux-11.1.4"}}"""
        )
        assertEquals("11.1.4 (termux-11.1.4)", version)

        val kvm = com.example.engine.QmpClient.parseKvmJson(
            """{"return":{"enabled":false,"present":true}}"""
        )
        assertEquals(false to true, kvm)

        val balloonMb = com.example.engine.QmpClient.parseBalloonMbJson(
            """{"return":{"actual":2147483648}}"""
        )
        assertEquals(2048, balloonMb)

        val blocks = com.example.engine.QmpClient.parseBlockJson(
            """{"return":[{"device":"virtio0","removable":false,"tray_open":false,"inserted":{"file":"/sdcard/win11.qcow2","ro":false}},{"device":"cd0","removable":true,"tray_open":true}]}"""
        )
        assertEquals(2, blocks.size)
        assertEquals("virtio0", blocks[0].device)
        assertEquals("/sdcard/win11.qcow2", blocks[0].insertedFile)
        assertFalse(blocks[0].readOnly)
        assertEquals("cd0", blocks[1].device)
        org.junit.Assert.assertTrue(blocks[1].trayOpen)
    }

    @Test
    fun `gamepad overlay layout json and multi-vm cloud config backup round-trip preserve v2 fields`() {
        val gpCfg = com.example.engine.GamepadOverlayConfig(
            opacity = 0.85f,
            dpadAsWasd = false,
            dpadXFraction = 0.22f
        )
        val gpRoundTrip = com.example.engine.GamepadOverlayConfig.fromJson(gpCfg.toJson())
        assertEquals(0.85f, gpRoundTrip.opacity, 0.01f)
        assertFalse(gpRoundTrip.dpadAsWasd)
        assertEquals(0.22f, gpRoundTrip.dpadXFraction, 0.01f)

        val vm = com.example.data.VirtualMachineEntity(
            name = "Backup Test VM",
            osFamily = "Linux",
            engineType = com.example.engine.VirtualizationEngineType.QEMU,
            architecture = com.example.engine.QemuCommandBuilder.ARCH_AARCH64,
            cpuCores = 4,
            ramLimitMb = 2048,
            primaryImageUri = "/tmp/a.qcow2",
            primaryImageName = "a.qcow2",
            primaryImageFormat = "QCOW2",
            primaryImageSizeBytes = 1024L,
            vmFolderTag = "Work",
            biometricLocked = true,
            adBlockDnsEnabled = true,
            networkProfile = "AIR_GAPPED"
        )
        val backupJson = com.example.engine.SnapVmPackageManager.exportAllVmsConfigBackupJson(listOf(vm))
        val parsed = com.example.engine.SnapVmPackageManager.importAllVmsConfigBackupJson(backupJson)
        assertEquals(1, parsed.size)
        assertEquals("Backup Test VM", parsed[0].name)
        assertEquals("Work", parsed[0].vmFolderTag)
        org.junit.Assert.assertTrue(parsed[0].biometricLocked)
        org.junit.Assert.assertTrue(parsed[0].adBlockDnsEnabled)
        assertEquals("AIR_GAPPED", parsed[0].networkProfile)
    }
}

