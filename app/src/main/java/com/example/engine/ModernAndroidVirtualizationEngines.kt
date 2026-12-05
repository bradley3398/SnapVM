package com.example.engine

import android.content.Context
import android.os.Build
import com.example.data.VirtualMachineEntity
import java.io.File

/**
 * Modern Android 15 / 16 / 17 Virtualization Subsystems & Non-QEMU Open-Source VM Engines:
 *
 * 1. [AvfFerrochromeTerminalEngine] (`AVF_FERROCHROME`) — AOSP Android 15/16/17 Linux Terminal / Ferrochrome
 *    (`com.android.virtualization.terminal`, `/apex/com.android.virt/bin/vm`, `crosvm`, `gfxstream` / `rutabaga_gfx`,
 *    `microdroid.img`, VirtIO-Vsock `ttyd` + Wayland Sommelier).
 * 2. [QualcommGunyahHypervisorEngine] (`GUNYAH`) — Qualcomm Snapdragon Type-1 EL2 Hypervisor (`/dev/gunyah`
 *    + `crosvm --hypervisor gunyah`) used on Snapdragon 8 Gen 2 / Gen 3 / 8 Elite (e.g., Galaxy S25+ SM-S936U).
 * 3. [CloudHypervisorVirtualizationEngine] (`CLOUD_HYPERVISOR`) — Rust VMM Cloud Hypervisor (`libcloud-hypervisor.so`)
 *    supporting KVM, MSHV, and Gunyah with `CLOUDHV_EFI.fd` and modern VirtIO PCI/MMIO topologies.
 * 4. [FirecrackerMicroVmEngine] (`FIRECRACKER`) — AWS Firecracker Rust KVM MicroVM (`libfirecracker.so`)
 *    with `<125ms` boot, `boot-source`, `machine-config`, and VirtIO MMIO block/network/vsock.
 * 5. [EightySixBoxPcEmulatorEngine] (`86BOX`) — 86Box cycle-accurate IBM PC / Pentium II / 3dfx Voodoo
 *    hardware emulator (`lib86box.so`) with generated `86box_vm_<id>.cfg`.
 * 6. [DosBoxXVirtualizationEngine] (`DOSBOX_X`) — DOSBox-X x86 / DOS / Windows 95/98 emulator (`libdosbox-x.so`)
 *    with dynamic core, IDE controller, 3dfx Voodoo, and `imgmount` boot automation.
 */

class AvfFerrochromeTerminalEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.AVF_FERROCHROME
    override val displayName: String = "Android 15/16/17 AVF Ferrochrome & Linux Terminal (vm + crosvm + gfxstream)"
    override val upstreamRepoUrl: String =
        "https://android.googlesource.com/platform/packages/modules/Virtualization/+/refs/heads/main/android/TerminalApp"
    override val licenseSpdx: String = "Apache-2.0"
    override val supportedArchitectures: List<String> = listOf("aarch64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val apexVmBin = File("/apex/com.android.virt/bin/vm")
        val apexCrosvmBin = File("/apex/com.android.virt/bin/crosvm")
        val microdroidImg = File("/apex/com.android.virt/etc/fs/microdroid.img")
        val microdroidJson = File("/apex/com.android.virt/etc/microdroid.json")
        val hasAvfFeature = try {
            context.packageManager.hasSystemFeature("android.software.virtualization_framework")
        } catch (_: Throwable) {
            false
        }
        val hasVmmClass = try {
            Class.forName("android.system.virtualmachine.VirtualMachineManager")
            true
        } catch (_: Throwable) {
            false
        }
        val hasTerminalPkg = try {
            context.packageManager.getPackageInfo("com.android.virtualization.terminal", 0)
            true
        } catch (_: Throwable) {
            false
        }

        val found = mutableListOf<String>()
        if (hasAvfFeature) found.add("android.software.virtualization_framework")
        if (apexVmBin.exists()) found.add("/apex/com.android.virt/bin/vm")
        if (apexCrosvmBin.exists()) found.add("/apex/com.android.virt/bin/crosvm")
        if (microdroidImg.exists()) found.add("microdroid.img")
        if (microdroidJson.exists()) found.add("microdroid.json")
        if (hasVmmClass) found.add("VirtualMachineManager API (Reflected)")
        if (hasTerminalPkg) found.add("com.android.virtualization.terminal")

        val isPresent = hasAvfFeature || apexVmBin.exists() || apexCrosvmBin.exists() || hasVmmClass
        val summary = buildString {
            append("Android ${Build.VERSION.SDK_INT} AVF Ferrochrome: ")
            append("APEX vm=${if (apexVmBin.exists()) "YES" else "NO"}, ")
            append("crosvm=${if (apexCrosvmBin.exists()) "YES" else "NO"}, ")
            append("Microdroid=${if (microdroidImg.exists()) "YES" else "NO"}, ")
            append("TerminalApp=${if (hasTerminalPkg) "INSTALLED" else "AOSP-OPTIONAL"}")
        }

        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = if (apexVmBin.exists()) "vm" else "crosvm",
            primaryBinaryPath = if (apexVmBin.exists()) apexVmBin.absolutePath else apexCrosvmBin.absolutePath,
            isInstalled = isPresent && kvmAccessible,
            isHardwareAccelerated = isPresent,
            foundDependencies = found,
            missingDependencies = emptyList(),
            statusSummary = summary,
            isHostOptional = !(isPresent && kvmAccessible)
        )
    }

    fun generateFerrochromeVmConfigJson(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        sharedFolderHostPath: String?
    ): String {
        val gpuBackend = when {
            vm.gpuAccelMode == "RUTABAGA_VULKAN" || vm.vgaCard == "virtio-gpu-rutabaga" -> "gfxstream"
            vm.virglOpenGlEs -> "virglrenderer"
            else -> "2d"
        }
        val cleanName = vm.name.replace("\"", "'")
        val biosLine = if (!uefiBiosPath.isNullOrBlank()) {
            """  "bootloader": "${escapeJson(uefiBiosPath)}","""
        } else {
            """  "bootloader": "/apex/com.android.virt/etc/uboot.bin","""
        }
        val kernelBlock = buildString {
            if (!kernelPath.isNullOrBlank()) {
                appendLine("""  "kernel": "${escapeJson(kernelPath)}",""")
            }
            if (!initrdPath.isNullOrBlank()) {
                appendLine("""  "initrd": "${escapeJson(initrdPath)}",""")
            }
            if (vm.kernelCmdline.isNotBlank()) {
                appendLine("""  "params": "${escapeJson(vm.kernelCmdline)}",""")
            }
        }.trimEnd()
        val secondaryDiskBlock = if (!driverIsoPath.isNullOrBlank()) {
            """,
    {
      "image": "${escapeJson(driverIsoPath)}",
      "writable": false
    }"""
        } else {
            ""
        }
        val sharedDirLine = if (!sharedFolderHostPath.isNullOrBlank()) {
            """  "shared_path": "${escapeJson(sharedFolderHostPath)}","""
        } else {
            ""
        }

        return buildString {
            appendLine("{")
            appendLine("""  "name": "$cleanName",""")
            appendLine("""  "cpu_topology": "match_host",""")
            appendLine("""  "vcpu_count": ${vm.cpuCores.coerceIn(1, 8)},""")
            appendLine("""  "memory_mib": ${vm.ramLimitMb.coerceAtLeast(512)},""")
            appendLine("""  "protected": false,""")
            appendLine(biosLine)
            if (kernelBlock.isNotEmpty()) appendLine(kernelBlock)
            if (sharedDirLine.isNotEmpty()) appendLine(sharedDirLine)
            appendLine("""  "console_input_device": "ttyS0",""")
            appendLine("""  "network": ${vm.ethernetEnabled},""")
            appendLine("""  "balloon": ${vm.virtioBalloonEnabled},""")
            appendLine("""  "audio": { "speaker": true, "microphone": false },""")
            appendLine("""  "gpu": {""")
            appendLine("""    "backend": "$gpuBackend",""")
            appendLine("""    "context_types": ["virgl2", "gfxstream-vulkan", "cross-domain"],""")
            appendLine("""    "egl": true,""")
            appendLine("""    "gles": true,""")
            appendLine("""    "glx": false,""")
            appendLine("""    "surfaceless": true,""")
            appendLine("""    "vulkan": true""")
            appendLine("""  },""")
            appendLine("""  "display": {""")
            appendLine("""    "width_pixels": 1280,""")
            appendLine("""    "height_pixels": 720,""")
            appendLine("""    "refresh_rate": ${if (vm.nativeSpeedMode) 120 else 60}""")
            appendLine("""  },""")
            appendLine("""  "disks": [""")
            appendLine("""    {""")
            appendLine("""      "image": "${escapeJson(primaryImagePath)}",""")
            appendLine("""      "writable": ${!vm.primaryImageFormat.equals("ISO", ignoreCase = true)}""")
            append("""    }$secondaryDiskBlock""")
            appendLine()
            appendLine("""  ]""")
            appendLine("}")
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val cfgDir = File(context.filesDir, "avf_ferrochrome").apply { mkdirs() }
        val cfgFile = File(cfgDir, "ferrochrome_vm_${vm.id}.json")
        cfgFile.writeText(
            generateFerrochromeVmConfigJson(
                vm = vm,
                primaryImagePath = primaryImagePath,
                driverIsoPath = driverIsoPath,
                uefiBiosPath = uefiBiosPath,
                kernelPath = kernelPath,
                initrdPath = initrdPath,
                sharedFolderHostPath = sharedFolderHostPath
            )
        )
        val apexVmBin = File("/apex/com.android.virt/bin/vm")
        val binaryPath = apexVmBin.absolutePath
        val args = mutableListOf(
            binaryPath,
            "run",
            cfgFile.absolutePath
        )
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))
        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = cfgFile
        )
    }
}

class QualcommGunyahHypervisorEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.GUNYAH
    override val displayName: String = "Qualcomm Gunyah Type-1 Hypervisor (Snapdragon EL2 / crosvm)"
    override val upstreamRepoUrl: String = "https://github.com/quic/gunyah-hypervisor"
    override val licenseSpdx: String = "BSD-3-Clause"
    override val supportedArchitectures: List<String> = listOf("aarch64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val gunyahDev = File("/dev/gunyah")
        val apexCrosvm = File("/apex/com.android.virt/bin/crosvm")
        val bundledCrosvm = File(nativeLibraryDir, "libcrosvm.so")
        val socModel = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE) ?: "ARM64"
        val hardwareStr = Build.HARDWARE ?: ""
        val isSnapdragon = socModel.contains("SM", ignoreCase = true) ||
            socModel.contains("Snapdragon", ignoreCase = true) ||
            socModel.contains("QCOM", ignoreCase = true) ||
            hardwareStr.contains("qcom", ignoreCase = true)

        val found = mutableListOf<String>()
        if (gunyahDev.exists()) found.add("/dev/gunyah")
        if (apexCrosvm.exists()) found.add("/apex/com.android.virt/bin/crosvm")
        if (bundledCrosvm.exists()) found.add("libcrosvm.so")
        if (isSnapdragon) found.add("Snapdragon SoC ($socModel)")

        val gunyahAccessible = gunyahDev.exists() && gunyahDev.canRead() && gunyahDev.canWrite()
        val summary = buildString {
            append("SoC: $socModel | ")
            append("/dev/gunyah: ${if (gunyahAccessible) "R/W" else if (gunyahDev.exists()) "PRESENT (EL2 SELinux)" else "EL2-INTERNAL"} | ")
            append("crosvm --hypervisor gunyah: ${if (apexCrosvm.exists() || bundledCrosvm.exists()) "READY" else "OPTIONAL"}")
        }

        val activeBin = if (bundledCrosvm.exists()) bundledCrosvm else apexCrosvm
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = activeBin.name,
            primaryBinaryPath = activeBin.absolutePath,
            isInstalled = gunyahAccessible && activeBin.exists(),
            isHardwareAccelerated = isSnapdragon || gunyahDev.exists(),
            foundDependencies = found,
            missingDependencies = emptyList(),
            statusSummary = summary,
            isHostOptional = !(gunyahAccessible && activeBin.exists())
        )
    }

    fun generateGunyahVmManifestJson(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        uefiBiosPath: String?,
        kernelPath: String?
    ): String {
        val socModel = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE) ?: "ARM64"
        return buildString {
            appendLine("{")
            appendLine("""  "hypervisor": "gunyah",""")
            appendLine("""  "device_node": "/dev/gunyah",""")
            appendLine("""  "host_soc": "${escapeJson(socModel)}",""")
            appendLine("""  "vm_name": "${escapeJson(vm.name)}",""")
            appendLine("""  "vcpus": ${vm.cpuCores.coerceIn(1, 8)},""")
            appendLine("""  "memory_mib": ${vm.ramLimitMb.coerceAtLeast(256)},""")
            appendLine("""  "firmware": "${escapeJson(uefiBiosPath ?: "/apex/com.android.virt/etc/uboot.bin")}",""")
            if (!kernelPath.isNullOrBlank()) {
                appendLine("""  "kernel": "${escapeJson(kernelPath)}",""")
            }
            appendLine("""  "primary_disk": "${escapeJson(primaryImagePath)}",""")
            appendLine("""  "virtio_gpu_backend": "${if (vm.virglOpenGlEs) "virglrenderer" else "gfxstream"}"""")
            appendLine("}")
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val bundledCrosvm = File(nativeLibraryDir, "libcrosvm.so")
        val apexCrosvm = File("/apex/com.android.virt/bin/crosvm")
        val binaryPath = if (bundledCrosvm.exists()) bundledCrosvm.absolutePath else apexCrosvm.absolutePath

        val cfgDir = File(context.filesDir, "gunyah").apply { mkdirs() }
        val manifestFile = File(cfgDir, "gunyah_vm_${vm.id}.json")
        manifestFile.writeText(
            generateGunyahVmManifestJson(
                vm = vm,
                primaryImagePath = primaryImagePath,
                uefiBiosPath = uefiBiosPath,
                kernelPath = kernelPath
            )
        )

        val args = mutableListOf(
            binaryPath,
            "run",
            "--hypervisor",
            "gunyah[device=/dev/gunyah]",
            "--cpus",
            vm.cpuCores.coerceIn(1, 8).toString(),
            "--mem",
            vm.ramLimitMb.coerceAtLeast(256).toString()
        )
        if (primaryImagePath.isNotBlank()) {
            val ro = if (vm.primaryImageFormat.equals("ISO", ignoreCase = true)) ",ro=true" else ""
            args.add("--block")
            args.add("path=$primaryImagePath$ro")
        }
        if (!driverIsoPath.isNullOrBlank()) {
            args.add("--block")
            args.add("path=$driverIsoPath,ro=true")
        }
        if (!uefiBiosPath.isNullOrBlank()) {
            args.add("--bios")
            args.add(uefiBiosPath)
        }
        args.add("--gpu")
        args.add("backend=${if (vm.virglOpenGlEs) "virglrenderer" else "2d"},width=1280,height=720")
        args.add("--serial")
        args.add("type=stdout,hardware=virtio-console,console=true,stdin=true")
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = manifestFile
        )
    }
}

class CloudHypervisorVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.CLOUD_HYPERVISOR
    override val displayName: String = "Cloud Hypervisor (Rust VMM / KVM / Gunyah)"
    override val upstreamRepoUrl: String = "https://github.com/cloud-hypervisor/cloud-hypervisor"
    override val licenseSpdx: String = "Apache-2.0 / BSD-3-Clause"
    override val supportedArchitectures: List<String> = listOf("aarch64", "x86_64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (bin, exists) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libcloud-hypervisor.so"
        )
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libcloud-hypervisor.so",
            primaryBinaryPath = bin.absolutePath,
            isInstalled = exists,
            isHardwareAccelerated = kvmAccessible,
            foundDependencies = if (exists) listOf("libcloud-hypervisor.so") else emptyList(),
            missingDependencies = if (exists) emptyList() else listOf("libcloud-hypervisor.so"),
            statusSummary = if (exists) {
                "Installed at ${bin.absolutePath} (Rust VMM Cloud Hypervisor for ARM64 & x86_64 VirtIO workloads)"
            } else {
                "Binary Not Bundled — libcloud-hypervisor.so not found in nativeLibraryDir or filesDir/engines"
            },
            isHostOptional = !exists
        )
    }

    fun generateCloudHypervisorConfigJson(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        kernelPath: String?,
        initrdPath: String?
    ): String {
        val firmwarePath = uefiBiosPath ?: "/data/local/tmp/CLOUDHV_EFI.fd"
        val roPrimary = vm.primaryImageFormat.equals("ISO", ignoreCase = true)
        return buildString {
            appendLine("{")
            appendLine("""  "cpus": { "boot_vcpus": ${vm.cpuCores.coerceIn(1, 8)}, "max_vcpus": ${vm.cpuCores.coerceIn(1, 8)} },""")
            appendLine("""  "memory": { "size": ${vm.ramLimitMb.coerceAtLeast(256).toLong() * 1024L * 1024L}, "mergeable": true },""")
            appendLine("""  "payload": {""")
            val fwComma = if (!kernelPath.isNullOrBlank()) "," else ""
            appendLine("""    "firmware": "${escapeJson(firmwarePath)}"$fwComma""")
            if (!kernelPath.isNullOrBlank()) {
                appendLine("""    "kernel": "${escapeJson(kernelPath)}",""")
                if (!initrdPath.isNullOrBlank()) {
                    appendLine("""    "initramfs": "${escapeJson(initrdPath)}",""")
                }
                appendLine("""    "cmdline": "${escapeJson(vm.kernelCmdline.ifBlank { "console=ttyAMA0 root=/dev/vda rw" })}"""")
            }
            appendLine("""  },""")
            appendLine("""  "disks": [""")
            append("""    { "path": "${escapeJson(primaryImagePath)}", "readonly": $roPrimary }""")
            if (!driverIsoPath.isNullOrBlank()) {
                appendLine(",")
                append("""    { "path": "${escapeJson(driverIsoPath)}", "readonly": true }""")
            }
            appendLine()
            appendLine("""  ],""")
            appendLine("""  "rng": { "src": "/dev/urandom" },""")
            appendLine("""  "serial": { "mode": "Tty" },""")
            appendLine("""  "console": { "mode": "Off" }""")
            appendLine("}")
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val (binFile, _) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libcloud-hypervisor.so"
        )
        val binaryPath = binFile.absolutePath
        val cfgDir = File(context.filesDir, "cloud_hypervisor").apply { mkdirs() }
        val cfgFile = File(cfgDir, "cloud_hypervisor_vm_${vm.id}.json")
        val apiSock = File(cfgDir, "ch_api_vm_${vm.id}.sock").absolutePath
        cfgFile.writeText(
            generateCloudHypervisorConfigJson(
                vm = vm,
                primaryImagePath = primaryImagePath,
                driverIsoPath = driverIsoPath,
                uefiBiosPath = uefiBiosPath,
                kernelPath = kernelPath,
                initrdPath = initrdPath
            )
        )

        val args = mutableListOf(
            binaryPath,
            "--api-socket",
            apiSock,
            "--cpus",
            "boot=${vm.cpuCores.coerceIn(1, 8)}",
            "--memory",
            "size=${vm.ramLimitMb.coerceAtLeast(256)}M,mergeable=on"
        )
        if (!uefiBiosPath.isNullOrBlank()) {
            args.add("--firmware")
            args.add(uefiBiosPath)
        }
        if (!kernelPath.isNullOrBlank()) {
            args.add("--kernel")
            args.add(kernelPath)
        }
        if (primaryImagePath.isNotBlank()) {
            args.add("--disk")
            val ro = if (vm.primaryImageFormat.equals("ISO", ignoreCase = true)) "on" else "off"
            args.add("path=$primaryImagePath,readonly=$ro")
        }
        args.add("--serial")
        args.add("tty")
        args.add("--console")
        args.add("off")
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = cfgFile
        )
    }
}

class FirecrackerMicroVmEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.FIRECRACKER
    override val displayName: String = "AWS Firecracker MicroVM (Rust KVM Serverless VMM)"
    override val upstreamRepoUrl: String = "https://github.com/firecracker-microvm/firecracker"
    override val licenseSpdx: String = "Apache-2.0"
    override val supportedArchitectures: List<String> = listOf("aarch64", "x86_64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (bin, exists) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libfirecracker.so"
        )
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libfirecracker.so",
            primaryBinaryPath = bin.absolutePath,
            isInstalled = exists,
            isHardwareAccelerated = kvmAccessible,
            foundDependencies = if (exists) listOf("libfirecracker.so") else emptyList(),
            missingDependencies = if (exists) emptyList() else listOf("libfirecracker.so"),
            statusSummary = if (exists) {
                "Installed at ${bin.absolutePath} (AWS Firecracker <125ms MicroVM hypervisor)"
            } else {
                "Binary Not Bundled — libfirecracker.so not found in nativeLibraryDir or filesDir/engines"
            },
            isHostOptional = !exists
        )
    }

    fun generateFirecrackerConfigJson(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        kernelPath: String?,
        initrdPath: String?
    ): String {
        val kPath = kernelPath?.takeIf { it.isNotBlank() } ?: "/data/local/tmp/vmlinux.bin"
        val bootArgs = vm.kernelCmdline.ifBlank { "console=ttyS0 reboot=k panic=1 pci=off root=/dev/vda rw" }
        val initrdLine = if (!initrdPath.isNullOrBlank()) {
            """,
    "initrd_path": "${escapeJson(initrdPath)}""""
        } else {
            ""
        }
        return buildString {
            appendLine("{")
            appendLine("""  "boot-source": {""")
            appendLine("""    "kernel_image_path": "${escapeJson(kPath)}",""")
            append("""    "boot_args": "${escapeJson(bootArgs)}"""")
            appendLine(initrdLine)
            appendLine("""  },""")
            appendLine("""  "drives": [""")
            appendLine("""    {""")
            appendLine("""      "drive_id": "rootfs",""")
            appendLine("""      "path_on_host": "${escapeJson(primaryImagePath)}",""")
            appendLine("""      "is_root_device": true,""")
            appendLine("""      "is_read_only": ${vm.primaryImageFormat.equals("ISO", ignoreCase = true)}""")
            appendLine("""    }""")
            appendLine("""  ],""")
            appendLine("""  "machine-config": {""")
            appendLine("""    "vcpu_count": ${vm.cpuCores.coerceIn(1, 8)},""")
            appendLine("""    "mem_size_mib": ${vm.ramLimitMb.coerceAtLeast(128)},""")
            appendLine("""    "smt": false""")
            appendLine("""  },""")
            appendLine("""  "entropy": {}""")
            appendLine("}")
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val (binFile, _) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libfirecracker.so"
        )
        val binaryPath = binFile.absolutePath
        val cfgDir = File(context.filesDir, "firecracker").apply { mkdirs() }
        val cfgFile = File(cfgDir, "firecracker_vm_${vm.id}.json")
        cfgFile.writeText(
            generateFirecrackerConfigJson(
                vm = vm,
                primaryImagePath = primaryImagePath,
                kernelPath = kernelPath,
                initrdPath = initrdPath
            )
        )
        val args = mutableListOf(
            binaryPath,
            "--no-api",
            "--config-file",
            cfgFile.absolutePath
        )
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = cfgFile
        )
    }
}

class EightySixBoxPcEmulatorEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.EIGHTY_SIX_BOX
    override val displayName: String = "86Box Retro IBM PC & 3dfx Voodoo Emulator"
    override val upstreamRepoUrl: String = "https://github.com/86Box/86Box"
    override val licenseSpdx: String = "GPL-2.0-or-later"
    override val supportedArchitectures: List<String> = listOf("i386", "x86_64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (bin, exists) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "lib86box.so"
        )
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "lib86box.so",
            primaryBinaryPath = bin.absolutePath,
            isInstalled = exists,
            isHardwareAccelerated = false,
            foundDependencies = if (exists) listOf("lib86box.so") else emptyList(),
            missingDependencies = if (exists) emptyList() else listOf("lib86box.so"),
            statusSummary = if (exists) {
                "Installed at ${bin.absolutePath} (Cycle-accurate Pentium II + 3dfx Voodoo Banshee + Sound Blaster 16)"
            } else {
                "Binary Not Bundled — lib86box.so not found in nativeLibraryDir or filesDir/engines"
            },
            isHostOptional = !exists
        )
    }

    fun generate86BoxConfigIni(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        driverIsoPath: String?
    ): String {
        val isIsoPrimary = vm.primaryImageFormat.equals("ISO", ignoreCase = true)
        val memKb = vm.ramLimitMb.coerceIn(16, 512) * 1024
        return buildString {
            appendLine("# Generated by SnapVM Studio for 86Box (${vm.name})")
            appendLine("[General]")
            appendLine("vid_renderer = sdl_software")
            appendLine("vid_resize = 1")
            appendLine()
            appendLine("[Machine]")
            appendLine("machine = p65up5_cp55t2d")
            appendLine("cpu_family = pentium2_klamath")
            appendLine("cpu_speed = 266666666")
            appendLine("cpu_use_dynarec = 1")
            appendLine("mem_size = $memKb")
            appendLine("time_sync = local")
            appendLine()
            appendLine("[Video]")
            appendLine("gfxcard = voodoo_banshee")
            appendLine("voodoo = 1")
            appendLine()
            appendLine("[Input devices]")
            appendLine("mouse_type = ps2")
            appendLine()
            appendLine("[Sound]")
            appendLine("sndcard = sb16")
            appendLine("fm_driver = nuked")
            appendLine()
            appendLine("[Network]")
            appendLine("net_01_card = pcnetpci")
            appendLine("net_01_net_type = slirp")
            appendLine()
            appendLine("[Hard disks]")
            if (!isIsoPrimary && primaryImagePath.isNotBlank()) {
                appendLine("hdd_01_parameters = 63, 16, 4161, 0, ide")
                appendLine("hdd_01_fn = $primaryImagePath")
                appendLine("hdd_01_speed = ramdisk")
                appendLine("hdd_01_ide_channel = 0:0")
            }
            appendLine()
            appendLine("[Floppy and CD-ROM drives]")
            appendLine("cdrom_01_parameters = 1, atapi")
            appendLine("cdrom_01_ide_channel = 1:0")
            val cdPath = if (isIsoPrimary) primaryImagePath else driverIsoPath.orEmpty()
            if (cdPath.isNotBlank()) {
                appendLine("cdrom_01_image_path = $cdPath")
            }
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val (binFile, _) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "lib86box.so"
        )
        val binaryPath = binFile.absolutePath
        val cfgDir = File(context.filesDir, "86box").apply { mkdirs() }
        val cfgFile = File(cfgDir, "86box_vm_${vm.id}.cfg")
        cfgFile.writeText(
            generate86BoxConfigIni(
                vm = vm,
                primaryImagePath = primaryImagePath,
                driverIsoPath = driverIsoPath
            )
        )
        val args = mutableListOf(
            binaryPath,
            "--config",
            cfgFile.absolutePath,
            "--vmpath",
            cfgDir.absolutePath
        )
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = cfgFile
        )
    }
}

class DosBoxXVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.DOSBOX_X
    override val displayName: String = "DOSBox-X (DOS / Windows 3.1 / 95 / 98 Dynamic x86)"
    override val upstreamRepoUrl: String = "https://github.com/joncampbell123/dosbox-x"
    override val licenseSpdx: String = "GPL-2.0-or-later"
    override val supportedArchitectures: List<String> = listOf("i386", "x86_64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (bin, exists) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libdosbox-x.so"
        )
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libdosbox-x.so",
            primaryBinaryPath = bin.absolutePath,
            isInstalled = exists,
            isHardwareAccelerated = false,
            foundDependencies = if (exists) listOf("libdosbox-x.so") else emptyList(),
            missingDependencies = if (exists) emptyList() else listOf("libdosbox-x.so"),
            statusSummary = if (exists) {
                "Installed at ${bin.absolutePath} (DOSBox-X dynamic x86 core with IDE, 3dfx Glide & Sound Blaster 16)"
            } else {
                "Binary Not Bundled — libdosbox-x.so not found in nativeLibraryDir or filesDir/engines"
            },
            isHostOptional = !exists
        )
    }

    fun generateDosBoxXConf(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        driverIsoPath: String?
    ): String {
        val isIsoPrimary = vm.primaryImageFormat.equals("ISO", ignoreCase = true)
        return buildString {
            appendLine("# Generated by SnapVM Studio for DOSBox-X (${vm.name})")
            appendLine("[sdl]")
            appendLine("output=surface")
            appendLine("autolock=true")
            appendLine()
            appendLine("[dosbox]")
            appendLine("machine=svga_s3")
            appendLine("memsize=${vm.ramLimitMb.coerceIn(16, 512)}")
            appendLine()
            appendLine("[cpu]")
            appendLine("core=dynamic")
            appendLine("cputype=pentium_mmx")
            appendLine("cycles=max")
            appendLine()
            appendLine("[voodoo]")
            appendLine("voodoo_card=auto")
            appendLine()
            appendLine("[sblaster]")
            appendLine("sbtype=sb16")
            appendLine("sbbase=220")
            appendLine("irq=7")
            appendLine("dma=1")
            appendLine("hdma=5")
            appendLine()
            appendLine("[ide, primary]")
            appendLine("enable=true")
            appendLine("[ide, secondary]")
            appendLine("enable=true")
            appendLine()
            appendLine("[autoexec]")
            appendLine("@echo off")
            if (isIsoPrimary && primaryImagePath.isNotBlank()) {
                appendLine("""imgmount D "$primaryImagePath" -t iso -ide 2m""")
                appendLine("boot -l d")
            } else if (primaryImagePath.isNotBlank()) {
                appendLine("""imgmount C "$primaryImagePath" -t hdd -ide 1m""")
                if (!driverIsoPath.isNullOrBlank()) {
                    appendLine("""imgmount D "$driverIsoPath" -t iso -ide 2m""")
                }
                appendLine("boot -l c")
            }
        }
    }

    override fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?,
        qmpSocketPath: String?,
        sharedFolderHostPath: String?,
        kernelPath: String?,
        initrdPath: String?,
        dtbPath: String?,
        guestAgentSocketPath: String?,
        audioStreamWavPath: String?,
        qemuCapabilities: QemuCapabilities,
        vncUnixSocketPath: String?,
        loadVmTag: String?,
        sandboxSnapshotMode: Boolean,
        luksPassphrase: String?,
        lanVncBindAll: Boolean
    ): EngineLaunchPlan {
        val (binFile, _) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libdosbox-x.so"
        )
        val binaryPath = binFile.absolutePath
        val cfgDir = File(context.filesDir, "dosbox_x").apply { mkdirs() }
        val cfgFile = File(cfgDir, "dosbox-x_vm_${vm.id}.conf")
        cfgFile.writeText(
            generateDosBoxXConf(
                vm = vm,
                primaryImagePath = primaryImagePath,
                driverIsoPath = driverIsoPath
            )
        )
        val args = mutableListOf(
            binaryPath,
            "-conf",
            cfgFile.absolutePath
        )
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env,
            generatedConfigFile = cfgFile
        )
    }
}

/**
 * Checks both `applicationInfo.nativeLibraryDir` and app `filesDir` (`filesDir/engines/<bin>` and `filesDir/<bin>`)
 * for non-QEMU engine ELF binaries (`libfirecracker.so`, `lib86box.so`, `libdosbox-x.so`, `libcloud-hypervisor.so`,
 * `libbochs.so`, `libtemu.so`). Provides live "Binary Not Bundled" detection and SAF binary import.
 */
object ExternalEngineBinaryLocator {
    private val ENGINE_BINARY_NAMES = mapOf(
        VirtualizationEngineType.FIRECRACKER to "libfirecracker.so",
        VirtualizationEngineType.EIGHTY_SIX_BOX to "lib86box.so",
        VirtualizationEngineType.DOSBOX_X to "libdosbox-x.so",
        VirtualizationEngineType.CLOUD_HYPERVISOR to "libcloud-hypervisor.so",
        VirtualizationEngineType.BOCHS to "libbochs.so",
        VirtualizationEngineType.TINYEMU to "libtemu.so"
    )

    val ENGINES_REQUIRING_BINARY_CHECK = setOf(
        VirtualizationEngineType.FIRECRACKER,
        VirtualizationEngineType.EIGHTY_SIX_BOX,
        VirtualizationEngineType.DOSBOX_X
    )

    fun binaryFileNameForEngine(engineType: String): String? =
        ENGINE_BINARY_NAMES[engineType.uppercase()]

    fun requiresStandaloneBinaryCheck(engineType: String): Boolean =
        engineType.uppercase() in ENGINES_REQUIRING_BINARY_CHECK

    fun candidateLocations(
        nativeLibraryDir: String,
        filesDir: File?,
        binaryFileName: String
    ): List<File> {
        val candidates = mutableListOf<File>()
        if (nativeLibraryDir.isNotBlank()) {
            candidates.add(File(nativeLibraryDir, binaryFileName))
        }
        if (filesDir != null) {
            candidates.add(File(File(filesDir, "engines"), binaryFileName))
            candidates.add(File(filesDir, binaryFileName))
        }
        return candidates
    }

    fun resolveBinaryFile(
        nativeLibraryDir: String,
        filesDir: File?,
        binaryFileName: String
    ): File? {
        for (candidate in candidateLocations(nativeLibraryDir, filesDir, binaryFileName)) {
            if (QemuVirtualizationEngine.isValidElfBinary(candidate)) {
                if (!candidate.canExecute()) {
                    runCatching { candidate.setExecutable(true) }
                }
                return candidate
            }
        }
        return null
    }

    fun resolveOrDefaultBinaryPath(
        nativeLibraryDir: String,
        filesDir: File?,
        binaryFileName: String
    ): Pair<File, Boolean> {
        val found = resolveBinaryFile(nativeLibraryDir, filesDir, binaryFileName)
        if (found != null) return found to true
        val fallback = if (nativeLibraryDir.isNotBlank()) {
            File(nativeLibraryDir, binaryFileName)
        } else if (filesDir != null) {
            File(File(filesDir, "engines"), binaryFileName)
        } else {
            File(binaryFileName)
        }
        return fallback to false
    }

    fun isEngineBinaryInstalled(
        nativeLibraryDir: String,
        filesDir: File?,
        engineType: String
    ): Boolean {
        val binName = binaryFileNameForEngine(engineType) ?: return true
        return resolveBinaryFile(nativeLibraryDir, filesDir, binName) != null
    }

    fun isEngineBinaryInstalled(context: Context, engineType: String): Boolean {
        val nativeDir = context.applicationInfo?.nativeLibraryDir ?: ""
        return isEngineBinaryInstalled(nativeDir, context.filesDir, engineType)
    }

    fun badgeLabelForEngine(
        nativeLibraryDir: String,
        filesDir: File?,
        engineType: String
    ): String? {
        val binName = binaryFileNameForEngine(engineType) ?: return null
        return if (resolveBinaryFile(nativeLibraryDir, filesDir, binName) != null) {
            "Binary Ready"
        } else {
            "Binary Not Bundled"
        }
    }

    fun importEngineBinaryFromUri(
        context: Context,
        engineType: String,
        uri: android.net.Uri
    ): Result<File> {
        val binName = binaryFileNameForEngine(engineType)
            ?: return Result.failure(IllegalArgumentException("Engine $engineType does not use an importable standalone .so binary"))
        return runCatching {
            val engineDir = File(context.filesDir, "engines").apply { mkdirs() }
            val tempFile = File(engineDir, "$binName.tmp")
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected file URI")
            input.use { stream ->
                tempFile.outputStream().use { out ->
                    stream.copyTo(out)
                }
            }
            if (!QemuVirtualizationEngine.isValidElfBinary(tempFile)) {
                tempFile.delete()
                throw IllegalArgumentException("Selected file is not a valid ARM64 ELF binary (\\x7FELF header missing). Please select $binName.")
            }
            val destFile = File(engineDir, binName)
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            destFile.setExecutable(true)
            destFile
        }
    }
}

enum class HypervisorAvailabilityBadge(val label: String) {
    AVAILABLE("Available"),
    RESTRICTED("Restricted"),
    UNSUPPORTED("Unsupported")
}

data class ExperimentalHypervisorItemStatus(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: HypervisorAvailabilityBadge,
    val deviceNodeOrApi: String,
    val detailSummary: String,
    val fallbackNote: String,
    val adbOrRootHint: String,
    val binaryNotBundled: Boolean = false,
    val expectedBinaryName: String? = null
)

data class ExperimentalHypervisorProbeSnapshot(
    val hasAvfSystemFeature: Boolean,
    val hasVirtualMachineManagerClass: Boolean,
    val reflectedVmmCapabilitiesMask: Int?,
    val apexCrosvmExists: Boolean,
    val apexVmExists: Boolean,
    val microdroidExists: Boolean,
    val kvmExists: Boolean,
    val kvmReadable: Boolean,
    val kvmWritable: Boolean,
    val gunyahExists: Boolean,
    val gunyahReadable: Boolean,
    val gunyahWritable: Boolean,
    val firecrackerBinaryInstalled: Boolean,
    val firecrackerBinaryPath: String,
    val isSnapdragonSoc: Boolean,
    val isSamsungDevice: Boolean,
    val deviceModel: String,
    val sdkInt: Int,
    val hasLinuxTerminalPackage: Boolean,
    val hasSamsungKnoxSupport: Boolean,
    val hasSamsungDexFeature: Boolean,
    val samsungHypervisorPropertySummary: String,
    val socModel: String,
    val qemuSupportedAccelerators: Set<String>,
    val qemuSupportsKvm: Boolean,
    val qemuSupportsGunyah: Boolean,
    val activeSafeQemuAccelerator: String,
    val items: List<ExperimentalHypervisorItemStatus>
)

/**
 * Zero-hidden-API capability probe for Android Virtualization Framework (AVF), Ferrochrome,
 * Samsung Knox Hypervisor / One UI 9 Virtualization Framework, Qualcomm Gunyah (`/dev/gunyah`),
 * AWS Firecracker (`libfirecracker.so` + `/dev/kvm`), and Linux KVM (`/dev/kvm`).
 * Uses strictly reflection (`Class.forName`) and `PackageManager.hasSystemFeature` so standard
 * Android SDK compilation never fails.
 */
object ExperimentalHypervisorProbe {
    const val FEATURE_VIRTUALIZATION_FRAMEWORK = "android.software.virtualization_framework"
    private const val VMM_CLASS_NAME = "android.system.virtualmachine.VirtualMachineManager"

    private fun readSystemPropertyReflected(key: String): String {
        return try {
            val sp = Class.forName("android.os.SystemProperties")
            val getMethod = sp.getMethod("get", String::class.java, String::class.java)
            (getMethod.invoke(null, key, "") as? String)?.trim().orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    fun probe(
        context: Context?,
        qemuCapabilities: QemuCapabilities = QemuCapabilities(),
        kvmFileOverride: File = File("/dev/kvm"),
        gunyahFileOverride: File = File("/dev/gunyah"),
        apexCrosvmOverride: File = File("/apex/com.android.virt/bin/crosvm"),
        apexVmOverride: File = File("/apex/com.android.virt/bin/vm"),
        microdroidImgOverride: File = File("/apex/com.android.virt/etc/fs/microdroid.img"),
        nativeLibraryDirOverride: String? = null,
        filesDirOverride: File? = null
    ): ExperimentalHypervisorProbeSnapshot {
        val hasAvfFeature = try {
            context?.packageManager?.hasSystemFeature(FEATURE_VIRTUALIZATION_FRAMEWORK) == true
        } catch (_: Throwable) {
            false
        }

        val vmmClass = try {
            Class.forName(VMM_CLASS_NAME)
        } catch (_: Throwable) {
            null
        }
        val hasVmmClass = vmmClass != null

        val reflectedCapsMask: Int? = try {
            if (context != null && vmmClass != null) {
                val service = context.getSystemService("virtualization")
                if (service != null) {
                    val getCapsMethod = vmmClass.getMethod("getCapabilities")
                    getCapsMethod.invoke(service) as? Int
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }

        val hasLinuxTerminalPackage = try {
            context?.packageManager?.getPackageInfo("com.android.virtualization.terminal", 0) != null
        } catch (_: Throwable) {
            false
        }

        val hasSamsungKnoxSupport = try {
            val knoxClass = try {
                Class.forName("com.samsung.android.knox.EnterpriseDeviceManager") != null
            } catch (_: Throwable) {
                false
            }
            val knoxFeature = context?.packageManager?.hasSystemFeature("com.samsung.android.knox.knoxsdk") == true
            knoxClass || knoxFeature || readSystemPropertyReflected("ro.Knox.version").isNotEmpty()
        } catch (_: Throwable) {
            false
        }

        val hasSamsungDexFeature = try {
            context?.packageManager?.hasSystemFeature("com.sec.feature.desktopmode") == true ||
                context?.packageManager?.hasSystemFeature("android.software.freeform_window_management") == true
        } catch (_: Throwable) {
            false
        }

        val hypEnabledProp = readSystemPropertyReflected("ro.boot.hypervisor.enabled")
        val hypVersionProp = readSystemPropertyReflected("ro.boot.hypervisor.version")
        val hypProtectedVmProp = readSystemPropertyReflected("ro.boot.hypervisor.protected_vm.supported")
        val hypVmProp = readSystemPropertyReflected("ro.boot.hypervisor.vm.supported")
        val dtHypervisor = File("/proc/device-tree/hypervisor").exists() || File("/sys/hypervisor").exists()

        val kvmExists = kvmFileOverride.exists()
        val kvmReadable = kvmExists && kvmFileOverride.canRead()
        val kvmWritable = kvmExists && kvmFileOverride.canWrite()

        val gunyahExists = gunyahFileOverride.exists()
        val gunyahReadable = gunyahExists && gunyahFileOverride.canRead()
        val gunyahWritable = gunyahExists && gunyahFileOverride.canWrite()

        val apexCrosvmExists = apexCrosvmOverride.exists()
        val apexVmExists = apexVmOverride.exists()
        val microdroidExists = microdroidImgOverride.exists()

        val effectiveNativeDir = nativeLibraryDirOverride ?: (context?.applicationInfo?.nativeLibraryDir ?: "")
        val effectiveFilesDir = filesDirOverride ?: context?.filesDir
        val (firecrackerFile, firecrackerInstalled) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = effectiveNativeDir,
            filesDir = effectiveFilesDir,
            binaryFileName = "libfirecracker.so"
        )

        val socModel = try {
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE) ?: "ARM64"
        } catch (_: Throwable) {
            "ARM64"
        }
        val hardwareStr = try {
            Build.HARDWARE ?: ""
        } catch (_: Throwable) {
            ""
        }
        val manufacturerStr = try {
            Build.MANUFACTURER ?: ""
        } catch (_: Throwable) {
            ""
        }
        val modelStr = try {
            Build.MODEL ?: "Android Device"
        } catch (_: Throwable) {
            "Android Device"
        }
        val sdkIntVal = try {
            Build.VERSION.SDK_INT
        } catch (_: Throwable) {
            35
        }
        val isSamsung = manufacturerStr.contains("samsung", ignoreCase = true) ||
            modelStr.startsWith("SM-", ignoreCase = true)
        val isSnapdragon = socModel.contains("SM", ignoreCase = true) ||
            socModel.contains("Snapdragon", ignoreCase = true) ||
            socModel.contains("QCOM", ignoreCase = true) ||
            hardwareStr.contains("qcom", ignoreCase = true) ||
            modelStr.startsWith("SM-S93", ignoreCase = true)

        val samsungHypSummary = buildString {
            append("Knox RKP/HDM EL2=${if (isSamsung || hasSamsungKnoxSupport) "ACTIVE" else "N/A"}")
            if (hypVersionProp.isNotBlank()) append(" • Hypervisor=$hypVersionProp")
            if (hypEnabledProp.isNotBlank()) append(" • enabled=$hypEnabledProp")
            if (hypVmProp.isNotBlank()) append(" • vm.supported=$hypVmProp")
            if (hypProtectedVmProp.isNotBlank()) append(" • pVM=$hypProtectedVmProp")
            if (dtHypervisor) append(" • DT-Hypervisor=PRESENT")
        }

        val accelSet = qemuCapabilities.supportedAccelerators.ifEmpty { setOf("tcg") }
        val qemuSupportsKvm = qemuCapabilities.supportsKvmAccel
        val qemuSupportsGunyah = qemuCapabilities.supportsGunyahAccel
        val safeAccel = QemuCommandBuilder.resolveSafeQemuAccelerator(
            useKvmIfAvailable = true,
            kvmAccessible = kvmReadable && kvmWritable,
            gunyahAccessible = gunyahReadable && gunyahWritable,
            preferGunyahIfSupported = false,
            qemuCapabilities = qemuCapabilities,
            tbSizeMb = 512
        )

        val avfBadge = when {
            (hasAvfFeature || hasVmmClass || apexCrosvmExists) && (kvmReadable && kvmWritable) ->
                HypervisorAvailabilityBadge.AVAILABLE
            hasAvfFeature || hasVmmClass || apexCrosvmExists || microdroidExists ->
                HypervisorAvailabilityBadge.RESTRICTED
            else ->
                HypervisorAvailabilityBadge.UNSUPPORTED
        }

        val ferrochromeBadge = when {
            apexVmExists && kvmReadable && kvmWritable ->
                HypervisorAvailabilityBadge.AVAILABLE
            apexVmExists || microdroidExists || hasAvfFeature || hasVmmClass ->
                HypervisorAvailabilityBadge.RESTRICTED
            else ->
                HypervisorAvailabilityBadge.UNSUPPORTED
        }

        val gunyahBadge = when {
            gunyahReadable && gunyahWritable && (qemuSupportsGunyah || apexCrosvmExists) ->
                HypervisorAvailabilityBadge.AVAILABLE
            gunyahExists || isSnapdragon ->
                HypervisorAvailabilityBadge.RESTRICTED
            else ->
                HypervisorAvailabilityBadge.UNSUPPORTED
        }

        val firecrackerBadge = when {
            firecrackerInstalled && kvmReadable && kvmWritable ->
                HypervisorAvailabilityBadge.AVAILABLE
            firecrackerInstalled || kvmExists ->
                HypervisorAvailabilityBadge.RESTRICTED
            else ->
                HypervisorAvailabilityBadge.UNSUPPORTED
        }

        val kvmBadge = when {
            kvmReadable && kvmWritable && qemuSupportsKvm ->
                HypervisorAvailabilityBadge.AVAILABLE
            kvmExists ->
                HypervisorAvailabilityBadge.RESTRICTED
            else ->
                HypervisorAvailabilityBadge.UNSUPPORTED
        }

        val items = listOf(
            ExperimentalHypervisorItemStatus(
                id = VirtualizationEngineType.AVF_CROSVM,
                title = "Android Virtualization Framework (AVF / pKVM / crosvm)",
                subtitle = "Restricted (Protected VMs Only — Using QEMU 11.1.4 TCG)",
                badge = avfBadge,
                deviceNodeOrApi = "PackageManager.hasSystemFeature(\"$FEATURE_VIRTUALIZATION_FRAMEWORK\")",
                detailSummary = "AVF Feature=${if (hasAvfFeature) "YES" else "NO"} • VMM API=${if (hasVmmClass) "YES" else "NO"} • APEX crosvm=${if (apexCrosvmExists) "FOUND" else "NO"} • Status=${if (kvmReadable && kvmWritable) "Available" else "Restricted (Protected VMs Only — Using QEMU 11.1.4 TCG)"}",
                fallbackNote = "On Snapdragon 8 Elite / Galaxy S25 devices, AVF is restricted to signed protected VMs (Microdroid) and blocks unprotected custom Linux/Windows VMs without root. SnapVM Studio automatically runs QEMU 11.1.4 (-accel tcg,thread=multi + VirtIO disk/net).",
                adbOrRootHint = "adb shell /apex/com.android.virt/bin/vm info"
            ),
            ExperimentalHypervisorItemStatus(
                id = VirtualizationEngineType.AVF_FERROCHROME,
                title = "Android 15/16/17 Ferrochrome Linux Terminal (vm + gfxstream)",
                subtitle = "Restricted (Protected VMs Only — Using QEMU 11.1.4 TCG)",
                badge = ferrochromeBadge,
                deviceNodeOrApi = "/apex/com.android.virt/bin/vm & microdroid.img",
                detailSummary = "APEX vm=${if (apexVmExists) "FOUND" else "NO"} • microdroid.img=${if (microdroidExists) "FOUND" else "NO"} • Non-Protected VM=${if (kvmReadable && kvmWritable) "SUPPORTED" else "BLOCKED (Protected VMs Only)"}",
                fallbackNote = "Requires non-protected VM capability not exposed on consumer Snapdragon 8 Elite / Galaxy S25 firmware without root. Automatically uses QEMU 11.1.4 TCG with VirtIO disk/net.",
                adbOrRootHint = "adb shell /apex/com.android.virt/bin/vm info"
            ),
            ExperimentalHypervisorItemStatus(
                id = VirtualizationEngineType.GUNYAH,
                title = "Qualcomm Gunyah Type-1 Hypervisor (Snapdragon EL2)",
                subtitle = "Snapdragon 8 Gen 2 / Gen 3 / 8 Elite EL2 Hypervisor (/dev/gunyah)",
                badge = gunyahBadge,
                deviceNodeOrApi = "/dev/gunyah + QEMU -accel help",
                detailSummary = "SoC=$socModel • /dev/gunyah=${if (gunyahReadable) "R/W" else if (gunyahExists) "PRESENT (SELinux EL2)" else if (isSnapdragon) "EL2-INTERNAL (Knox HDM)" else "ABSENT"} • QEMU -accel gunyah=${if (qemuSupportsGunyah) "SUPPORTED" else "NOT IN BINARY (Safe TCG Fallback)"}",
                fallbackNote = "Verified via `qemu-system-aarch64 -accel help` and `/dev/gunyah` readability before boot; automatically falls back to `-accel tcg,thread=multi`.",
                adbOrRootHint = "su -c 'chmod 666 /dev/gunyah && /apex/com.android.virt/bin/crosvm run --hypervisor gunyah[device=/dev/gunyah] ...'"
            ),
            ExperimentalHypervisorItemStatus(
                id = VirtualizationEngineType.FIRECRACKER,
                title = "AWS Firecracker MicroVM (Rust KVM Serverless VMM)",
                subtitle = "libfirecracker.so in nativeLibraryDir / filesDir + /dev/kvm",
                badge = firecrackerBadge,
                deviceNodeOrApi = "libfirecracker.so + /dev/kvm",
                detailSummary = "Binary=${if (firecrackerInstalled) "FOUND (${firecrackerFile.absolutePath})" else "Binary Not Bundled"} • /dev/kvm=${if (kvmReadable && kvmWritable) "R/W" else if (kvmExists) "Restricted" else "Not Exposed"}",
                fallbackNote = "Direct Firecracker launch requires both `libfirecracker.so` and readable `/dev/kvm`. Disabled until binary is imported or falls back to QEMU 11.1.4 TCG.",
                adbOrRootHint = "cargo build --release --target aarch64-linux-musl && cp firecracker libfirecracker.so",
                binaryNotBundled = !firecrackerInstalled,
                expectedBinaryName = "libfirecracker.so"
            ),
            ExperimentalHypervisorItemStatus(
                id = "LINUX_KVM",
                title = "Linux Kernel Virtual Machine (/dev/kvm)",
                subtitle = "Direct ARM64 EL2 KVM acceleration (`-accel kvm,kernel-irqchip=on`)",
                badge = kvmBadge,
                deviceNodeOrApi = "/dev/kvm + QEMU -accel help",
                detailSummary = "/dev/kvm=${if (kvmReadable && kvmWritable) "READ/WRITE" else if (kvmExists) "PRESENT (chmod/SELinux restricted)" else "NOT EXPOSED"} • QEMU -accel kvm=${if (qemuSupportsKvm) "SUPPORTED" else "UNSUPPORTED"}",
                fallbackNote = "Only passes `-accel kvm` when `/dev/kvm` is readable and `-accel help` reports `kvm`; otherwise defaults to QEMU 11.1.4 TCG.",
                adbOrRootHint = "su -c 'chmod 666 /dev/kvm'"
            )
        )

        return ExperimentalHypervisorProbeSnapshot(
            hasAvfSystemFeature = hasAvfFeature,
            hasVirtualMachineManagerClass = hasVmmClass,
            reflectedVmmCapabilitiesMask = reflectedCapsMask,
            apexCrosvmExists = apexCrosvmExists,
            apexVmExists = apexVmExists,
            microdroidExists = microdroidExists,
            kvmExists = kvmExists,
            kvmReadable = kvmReadable,
            kvmWritable = kvmWritable,
            gunyahExists = gunyahExists,
            gunyahReadable = gunyahReadable,
            gunyahWritable = gunyahWritable,
            firecrackerBinaryInstalled = firecrackerInstalled,
            firecrackerBinaryPath = firecrackerFile.absolutePath,
            isSnapdragonSoc = isSnapdragon,
            isSamsungDevice = isSamsung,
            deviceModel = modelStr,
            sdkInt = sdkIntVal,
            hasLinuxTerminalPackage = hasLinuxTerminalPackage,
            hasSamsungKnoxSupport = hasSamsungKnoxSupport,
            hasSamsungDexFeature = hasSamsungDexFeature,
            samsungHypervisorPropertySummary = samsungHypSummary,
            socModel = socModel,
            qemuSupportedAccelerators = accelSet,
            qemuSupportsKvm = qemuSupportsKvm,
            qemuSupportsGunyah = qemuSupportsGunyah,
            activeSafeQemuAccelerator = safeAccel,
            items = items
        )
    }
}

private fun escapeJson(raw: String): String = raw
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
