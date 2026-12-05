package com.example.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.VirtualMachineEntity
import java.io.File

/**
 * Identifiers for all supported open-source virtualization and binary translation engines in SnapVM Studio.
 */
object VirtualizationEngineType {
    const val QEMU = "QEMU"
    const val AVF_CROSVM = "AVF_CROSVM"
    const val AVF_FERROCHROME = "AVF_FERROCHROME"
    const val GUNYAH = "GUNYAH"
    const val CLOUD_HYPERVISOR = "CLOUD_HYPERVISOR"
    const val FIRECRACKER = "FIRECRACKER"
    const val BOCHS = "BOCHS"
    const val EIGHTY_SIX_BOX = "86BOX"
    const val DOSBOX_X = "DOSBOX_X"
    const val TINYEMU = "TINYEMU"
    const val BOX64_FEX = "BOX64_FEX"

    val ALL = listOf(
        QEMU,
        AVF_CROSVM,
        AVF_FERROCHROME,
        GUNYAH,
        CLOUD_HYPERVISOR,
        FIRECRACKER,
        BOCHS,
        EIGHTY_SIX_BOX,
        DOSBOX_X,
        TINYEMU,
        BOX64_FEX
    )
}

/**
 * Detailed probe result for an individual engine and its native binaries/runtime dependencies.
 */
data class EngineAvailabilityReport(
    val engineId: String,
    val displayName: String,
    val upstreamRepoUrl: String,
    val licenseSpdx: String,
    val supportedArchitectures: List<String>,
    val primaryBinaryName: String,
    val primaryBinaryPath: String,
    val isInstalled: Boolean,
    val isHardwareAccelerated: Boolean,
    val foundDependencies: List<String>,
    val missingDependencies: List<String>,
    val statusSummary: String,
    val isHostOptional: Boolean = false
)

/**
 * Generated launch specification returned by a VirtualizationEngine adapter.
 */
data class EngineLaunchPlan(
    val engineId: String,
    val binaryPath: String,
    val commandArgs: List<String>,
    val environmentVars: Map<String, String>,
    val generatedConfigFile: File? = null,
    val qmpSocketPath: String? = null
)

/**
 * Modular interface for open-source Android ARM64 virtualization & translation backends.
 */
interface VirtualizationEngine {
    val engineId: String
    val displayName: String
    val upstreamRepoUrl: String
    val licenseSpdx: String
    val supportedArchitectures: List<String>

    fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport

    fun prepareLaunchPlan(
        context: Context,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String? = null,
        uefiBiosPath: String? = null,
        qmpSocketPath: String? = null,
        sharedFolderHostPath: String? = null,
        kernelPath: String? = null,
        initrdPath: String? = null,
        dtbPath: String? = null,
        guestAgentSocketPath: String? = null,
        audioStreamWavPath: String? = null,
        qemuCapabilities: QemuCapabilities = QemuCapabilities(),
        vncUnixSocketPath: String? = null,
        loadVmTag: String? = null,
        sandboxSnapshotMode: Boolean = false,
        luksPassphrase: String? = null,
        lanVncBindAll: Boolean = false
    ): EngineLaunchPlan
}

/**
 * Builds the baseline environment variables required when executing native Termux/NDK binaries
 * from Android's `nativeLibraryDir`.
 */
object NativeProcessEnvironment {
    fun buildBaseEnvironment(
        nativeLibraryDir: String,
        cacheDir: File,
        filesDir: File
    ): MutableMap<String, String> {
        cacheDir.mkdirs()
        filesDir.mkdirs()
        return mutableMapOf(
            "LD_LIBRARY_PATH" to nativeLibraryDir,
            "VIRGL_RENDER_SERVER_PATH" to File(nativeLibraryDir, "libvirgl_render_server.so").absolutePath,
            "TMPDIR" to cacheDir.absolutePath,
            "HOME" to filesDir.absolutePath,
            "PATH" to "$nativeLibraryDir:/apex/com.android.virt/bin:/system/bin:/vendor/bin",
            "TERM" to "xterm-256color"
        )
    }

    fun applyGpuAndVulkanEnv(
        env: MutableMap<String, String>,
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        cacheDir: File? = null,
        context: Context? = null
    ) {
        val gpuMode = vm.gpuAccelMode
        val renderServerPath = File(nativeLibraryDir, "libvirgl_render_server.so").absolutePath
        env["LD_LIBRARY_PATH"] = nativeLibraryDir
        env["VIRGL_RENDER_SERVER_PATH"] = renderServerPath

        val shaderRoot = cacheDir ?: env["TMPDIR"]?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (shaderRoot != null) {
            val mesaCacheDir = File(shaderRoot, "mesa_shaders").apply { mkdirs() }
            env["MESA_SHADER_CACHE_DIR"] = mesaCacheDir.absolutePath
        }
        env["MESA_SHADER_CACHE_DISABLE"] = "0"
        env["MESA_GLSL_CACHE_ENABLE"] = "1"
        env["MESA_DISK_CACHE_SINGLE_FILE"] = "1"
        env["MESA_SHADER_CACHE_MAX_SIZE"] = "256M"

        if (gpuMode == "ZINK_TURNIP" || vm.turnipZinkEnabled || vm.useCustomTurnipDriver) {
            env["MESA_LOADER_DRIVER_OVERRIDE"] = "zink"
            env["GALLIUM_DRIVER"] = "zink"
            env["ZINK_DESCRIPTORS"] = "lazy"
            env["TU_DEBUG"] = "noconform"
        }
        if (gpuMode == "VULKAN_VENUS" || gpuMode == "RUTABAGA_VULKAN" || gpuMode == "ZINK_TURNIP" || vm.useCustomTurnipDriver) {
            env["MESA_VK_WSI_PRESENT_MODE"] = "mailbox"
            val freedrenoIcd = File(nativeLibraryDir, "freedreno_icd.aarch64.json")
            val vendorAdrenoJson = File("/vendor/etc/vulkan/icd.d/adreno_icd.json")
            when (vm.vulkanIcdMode) {
                "ADRENO_TURNIP" -> {
                    if (freedrenoIcd.exists()) env["VK_ICD_FILENAMES"] = freedrenoIcd.absolutePath
                }
                "ANDROID_SYSTEM" -> {
                    if (vendorAdrenoJson.exists()) env["VK_ICD_FILENAMES"] = vendorAdrenoJson.absolutePath
                }
                else -> {
                    if (freedrenoIcd.exists()) env["VK_ICD_FILENAMES"] = freedrenoIcd.absolutePath
                }
            }
        }
        if (gpuMode == "VIRGL_OPENGL_ES" || gpuMode == "VIRGL_HOST_BLOBS" || gpuMode == "VULKAN_VENUS" || gpuMode == "ZINK_TURNIP" ||
            vm.virglOpenGlEs || vm.vgaCard == "virtio-gpu-gl-pci" || vm.vgaCard == "virtio-vga-gl"
        ) {
            env["MESA_GL_VERSION_OVERRIDE"] = "4.6"
            env["MESA_GLES_VERSION_OVERRIDE"] = "3.2"
            env["LIBGL_ALWAYS_SOFTWARE"] = "0"
            env["VIRGL_DEBUG"] = "verbose"
        }
        if (context != null && vm.useCustomTurnipDriver) {
            val turnipEnv = VulkanDriverManager.buildCustomDriverLaunchEnv(
                context = context,
                nativeLibraryDir = nativeLibraryDir,
                useCustomTurnip = true
            )
            env.putAll(turnipEnv)
        }
    }
}

/**
 * 1. QEMU (ARM64 / x86_64 / i386) Engine Adapter
 * Upstream: https://gitlab.com/qemu-project/qemu & https://github.com/termux/termux-packages
 * Executes pre-built open-source Termux ARM64 binaries (libqemu-system-aarch64.so,
 * libqemu-system-x86_64.so, libqemu-system-i386.so) with SDL2, SPICE, and VNC display backends.
 */
class QemuVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.QEMU
    override val displayName: String = "QEMU Full-System (Termux ARM64)"
    override val upstreamRepoUrl: String = "https://gitlab.com/qemu-project/qemu"
    override val licenseSpdx: String = "GPL-2.0-only"
    override val supportedArchitectures: List<String> = listOf("aarch64", "x86_64", "i386")

    companion object {
        val REQUIRED_TERMUX_SHARED_LIBS = listOf(
            "libglib-2.0.so",
            "libpixman-1.so",
            "libslirp.so",
            "libz.so",
            "libzstd.so",
            "libffi.so",
            "libpcre2-8.so",
            "libiconv.so",
            "libandroid-support.so",
            "libandroid-shmem.so"
        )

        fun isValidElfBinary(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() < 64L) return false
            return try {
                file.inputStream().use { input ->
                    val magic = ByteArray(4)
                    val read = input.read(magic)
                    read == 4 &&
                        magic[0] == 0x7F.toByte() &&
                        magic[1] == 'E'.code.toByte() &&
                        magic[2] == 'L'.code.toByte() &&
                        magic[3] == 'F'.code.toByte()
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val aarch64Bin = File(nativeLibraryDir, "libqemu-system-aarch64.so")
        val x8664Bin = File(nativeLibraryDir, "libqemu-system-x86_64.so")
        val i386Bin = File(nativeLibraryDir, "libqemu-system-i386.so")
        val qemuImgBin = File(nativeLibraryDir, "libqemu-img.so")

        val dirFiles = File(nativeLibraryDir)
            .listFiles { f -> isValidElfBinary(f) }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
        val foundDeps = mutableListOf<String>()
        val missingDeps = mutableListOf<String>()

        val engineBinaries = listOf(
            "libqemu-system-aarch64.so" to isValidElfBinary(aarch64Bin),
            "libqemu-system-x86_64.so" to isValidElfBinary(x8664Bin),
            "libqemu-img.so" to isValidElfBinary(qemuImgBin)
        )
        for ((name, exists) in engineBinaries) {
            if (exists) foundDeps.add(name) else missingDeps.add(name)
        }
        if (isValidElfBinary(i386Bin)) {
            foundDeps.add("libqemu-system-i386.so")
        }

        for (soName in REQUIRED_TERMUX_SHARED_LIBS) {
            val basePrefix = soName.removeSuffix(".so")
            val present = dirFiles.any {
                it == soName ||
                    it.startsWith("$soName.") ||
                    (it.startsWith("${basePrefix}_") && it.endsWith(".so"))
            }
            if (present) {
                foundDeps.add(soName)
            } else {
                missingDeps.add(soName)
            }
        }

        val anyQemuInstalled = isValidElfBinary(aarch64Bin) || isValidElfBinary(x8664Bin) || isValidElfBinary(i386Bin)
        val summary = if (anyQemuInstalled) {
            "Installed (${dirFiles.size} ARM64 ELF binaries & shared libs verified; ${if (kvmAccessible) "KVM Hardware Accel" else "MTTCG JIT"})"
        } else {
            "Awaiting Termux ARM64 ELF .so bundle via GitHub Actions workflow (.github/workflows/build-apk.yml)"
        }

        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libqemu-system-aarch64.so",
            primaryBinaryPath = aarch64Bin.absolutePath,
            isInstalled = anyQemuInstalled,
            isHardwareAccelerated = kvmAccessible,
            foundDependencies = foundDeps,
            missingDependencies = missingDeps,
            statusSummary = summary
        )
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
        val qemuShareDir = QemuFirmwareManager.ensureFirmwareExtracted(context)
        val resolvedFirmwarePath = QemuFirmwareManager.resolveFirmwarePath(
            context = context,
            architecture = vm.architecture,
            bootloaderMode = vm.bootloaderMode,
            biosFirmwareOption = vm.biosFirmwareOption,
            explicitBiosPath = uefiBiosPath
        )
        val isWindowsGuest = vm.osFamily.equals("Windows", ignoreCase = true) ||
            vm.name.contains("win", ignoreCase = true) ||
            primaryImagePath.contains("win", ignoreCase = true) ||
            (driverIsoPath?.contains("win", ignoreCase = true) == true)
        val resolvedUefiVarsPath = QemuFirmwareManager.resolvePerVmNvramVarsPath(
            context = context,
            vmId = vm.id,
            architecture = vm.architecture,
            bootloaderMode = vm.bootloaderMode,
            isWindows = isWindowsGuest
        )

        val availableHostRamMb = try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val availMb = (mi.availMem / (1024L * 1024L)).toInt()
            if (availMb > 256) availMb else null
        } catch (_: Exception) {
            null
        }

        val pcapPath = if (vm.pcapCaptureEnabled) {
            File(File(context.filesDir, "pcap").apply { mkdirs() }, "vm_${vm.id}_capture.pcap").absolutePath
        } else {
            null
        }

        val hasInstallerIso = vm.primaryImageFormat.equals("ISO", ignoreCase = true) ||
            !driverIsoPath.isNullOrBlank()
        val effectiveVm = if (isWindowsGuest && vm.tpm2Enabled && vm.unattendedIsoPath.isNullOrBlank() && hasInstallerIso) {
            try {
                val generated = WindowsUnattendedIsoGenerator.generateIsoForVm(
                    context = context,
                    vmTag = "vm_${vm.id}_tpm_bypass",
                    config = WindowsUnattendedConfig(
                        architecture = vm.architecture,
                        bypassMicrosoftAccountOobe = true,
                        bypassTpmRamSecureBoot = true,
                        autoLoadVirtioDrivers = true
                    )
                )
                vm.copy(unattendedIsoPath = generated.isoFile.absolutePath)
            } catch (_: Exception) {
                vm
            }
        } else {
            vm
        }

        val args = QemuCommandBuilder.buildCommand(
            vm = effectiveVm,
            nativeLibraryDir = nativeLibraryDir,
            kvmAccessible = kvmAccessible,
            primaryImagePath = primaryImagePath,
            driverIsoPath = driverIsoPath,
            uefiBiosPath = resolvedFirmwarePath,
            uefiVarsPath = resolvedUefiVarsPath,
            qmpSocketPath = qmpSocketPath,
            sharedFolderHostPath = sharedFolderHostPath,
            kernelPath = kernelPath,
            initrdPath = initrdPath,
            dtbPath = dtbPath,
            guestAgentSocketPath = guestAgentSocketPath,
            qemuShareDirPath = qemuShareDir.absolutePath,
            availableHostRamMb = availableHostRamMb,
            qemuBinarySupportsEglGl = qemuCapabilities.supportsEglHeadless,
            audioStreamWavPath = audioStreamWavPath,
            qemuCapabilities = qemuCapabilities,
            vncUnixSocketPath = vncUnixSocketPath,
            loadVmTag = loadVmTag,
            sandboxSnapshotMode = sandboxSnapshotMode,
            luksPassphrase = luksPassphrase,
            lanVncBindAll = lanVncBindAll,
            pcapOutputPath = pcapPath
        )
        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir
        )
        NativeProcessEnvironment.applyGpuAndVulkanEnv(env, vm, nativeLibraryDir, context.cacheDir, context)
        if (args.any { it.startsWith("sdl") && it.contains("gl=on") }) {
            env.putIfAbsent("DISPLAY", ":0")
            env.putIfAbsent("XDG_RUNTIME_DIR", context.cacheDir.absolutePath)
            env.putIfAbsent("SDL_VIDEODRIVER", "x11")
        }
        if (args.any { it.startsWith("pa,id=") }) {
            env.putIfAbsent("PULSE_SERVER", "127.0.0.1:4713")
        }
        if (args.any { it.contains("virtio-gpu-gl") || it.contains("virtio-gpu-rutabaga") }) {
            val virglSock = File(File(context.filesDir, "virgl").apply { mkdirs() }, "virgl_vm_${vm.id}.sock")
            env["VTEST_SOCKET_NAME"] = virglSock.absolutePath
            env["VTEST_USE_EGL_SURFACE"] = "1"
            env["GALLIUM_DRIVER"] = "virpipe"
        }
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = args.first(),
            commandArgs = args,
            environmentVars = env,
            qmpSocketPath = qmpSocketPath
        )
    }
}

/**
 * 2. Android Virtualization Framework (AVF / AOSP crosvm / pKVM) Engine Adapter
 * Upstream: https://android.googlesource.com/platform/packages/modules/Virtualization
 * & https://chromium.googlesource.com/crosvm/crosvm
 * Probes host phone support for Android 14/15/16+ AVF (`android.software.virtualization_framework`,
 * `android.system.virtualmachine.VirtualMachineManager`, `/apex/com.android.virt/bin/crosvm`,
 * or bundled `libcrosvm.so`) and constructs near-native ARM64 `crosvm run` commands.
 */
data class AvfDeviceCapability(
    val sdkInt: Int,
    val hasSystemFeatureAvf: Boolean,
    val hasVirtualMachineManagerClass: Boolean,
    val apexCrosvmExists: Boolean,
    val bundledCrosvmExists: Boolean,
    val kvmDeviceExists: Boolean,
    val kvmAccessible: Boolean,
    val pkvmSysfsDetected: Boolean
) {
    val isSupported: Boolean
        get() = (hasSystemFeatureAvf || hasVirtualMachineManagerClass || apexCrosvmExists || bundledCrosvmExists) &&
            (kvmDeviceExists || pkvmSysfsDetected)

    fun toHumanReadableReport(): String {
        return buildString {
            append("SDK $sdkInt | ")
            append("AVF Feature: ${if (hasSystemFeatureAvf) "YES" else "NO"} | ")
            append("VirtualMachineManager API: ${if (hasVirtualMachineManagerClass) "YES" else "NO"} | ")
            append("APEX crosvm: ${if (apexCrosvmExists) "FOUND" else "NO"} | ")
            append("/dev/kvm: ${if (kvmAccessible) "R/W" else if (kvmDeviceExists) "PRESENT (restricted)" else "NO"}")
        }
    }
}

class AvfCrosvmVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.AVF_CROSVM
    override val displayName: String = "Android Virtualization Framework (AVF / crosvm)"
    override val upstreamRepoUrl: String = "https://android.googlesource.com/platform/packages/modules/Virtualization"
    override val licenseSpdx: String = "Apache-2.0 / BSD-3-Clause"
    override val supportedArchitectures: List<String> = listOf("aarch64")

    fun inspectHostAvfCapability(context: Context?, nativeLibraryDir: String, kvmAccessible: Boolean): AvfDeviceCapability {
        val sdk = Build.VERSION.SDK_INT
        val hasFeature = try {
            context?.packageManager?.hasSystemFeature("android.software.virtualization_framework") == true
        } catch (_: Exception) {
            false
        }
        val hasVmmClass = try {
            Class.forName("android.system.virtualmachine.VirtualMachineManager")
            true
        } catch (_: Throwable) {
            false
        }
        val apexCrosvm = File("/apex/com.android.virt/bin/crosvm")
        val bundledCrosvm = File(nativeLibraryDir, "libcrosvm.so")
        val kvmFile = File("/dev/kvm")
        val pkvmDir = File("/sys/hypervisor")

        return AvfDeviceCapability(
            sdkInt = sdk,
            hasSystemFeatureAvf = hasFeature,
            hasVirtualMachineManagerClass = hasVmmClass,
            apexCrosvmExists = apexCrosvm.exists(),
            bundledCrosvmExists = bundledCrosvm.exists(),
            kvmDeviceExists = kvmFile.exists(),
            kvmAccessible = kvmAccessible,
            pkvmSysfsDetected = pkvmDir.exists() || kvmFile.exists()
        )
    }

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val cap = inspectHostAvfCapability(context, nativeLibraryDir, kvmAccessible)
        val apexCrosvm = File("/apex/com.android.virt/bin/crosvm")
        val bundledCrosvm = File(nativeLibraryDir, "libcrosvm.so")
        val activeBin = if (bundledCrosvm.exists()) bundledCrosvm else apexCrosvm

        val found = mutableListOf<String>()
        if (cap.apexCrosvmExists) found.add("/apex/com.android.virt/bin/crosvm")
        if (cap.bundledCrosvmExists) found.add("libcrosvm.so")
        if (cap.hasVirtualMachineManagerClass) found.add("VirtualMachineManager API")
        if (cap.hasSystemFeatureAvf) found.add("virtualization_framework")
        if (cap.kvmAccessible) found.add("/dev/kvm (R/W)")

        val installedOrReady = cap.isSupported
        val statusText = if (installedOrReady) {
            cap.toHumanReadableReport()
        } else {
            "Host ROM/kernel does not expose /dev/kvm or pKVM to apps — QEMU MTTCG ARM64 engine is active instead."
        }

        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = if (cap.bundledCrosvmExists) bundledCrosvm.name else "VirtualMachineManager",
            primaryBinaryPath = if (cap.bundledCrosvmExists) bundledCrosvm.absolutePath else "/apex/com.android.virt/bin/crosvm",
            isInstalled = installedOrReady,
            isHardwareAccelerated = cap.isSupported,
            foundDependencies = found,
            missingDependencies = emptyList(),
            statusSummary = statusText,
            isHostOptional = !installedOrReady
        )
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
        val controlSock = File(context.filesDir, "crosvm_vm_${vm.id}.sock").absolutePath

        val args = mutableListOf<String>()
        args.add(binaryPath)
        args.add("run")
        args.add("--cpus")
        args.add(vm.cpuCores.coerceAtLeast(1).toString())
        args.add("--mem")
        args.add(vm.ramLimitMb.coerceAtLeast(256).toString())
        args.add("--socket")
        args.add(controlSock)

        if (!vm.useKvmIfAvailable) {
            args.add("--disable-sandbox")
        }

        if (primaryImagePath.isNotBlank()) {
            val roSuffix = if (vm.primaryImageFormat.equals("ISO", ignoreCase = true)) ",ro=true" else ""
            args.add("--block")
            args.add("path=$primaryImagePath$roSuffix")
        }

        if (!driverIsoPath.isNullOrBlank()) {
            args.add("--block")
            args.add("path=$driverIsoPath,ro=true")
        }

        if (!uefiBiosPath.isNullOrBlank()) {
            args.add("--bios")
            args.add(uefiBiosPath)
        }

        if (vm.vGpuEnabled) {
            val backendMode = if (vm.virglOpenGlEs) "virglrenderer" else "2d"
            args.add("--gpu")
            args.add("backend=$backendMode,width=1280,height=720")
        }

        if (!sharedFolderHostPath.isNullOrBlank()) {
            args.add("--shared-dir")
            args.add("$sharedFolderHostPath:hostshare:type=fs")
        }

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
            environmentVars = env
        )
    }
}

/**
 * 3. Bochs IA-32 / x86-64 PC Emulator Adapter
 * Upstream: https://github.com/bochs-emu/Bochs
 * Generates a real `bochsrc.txt` configuration file for legacy x86/DOS/Windows 95/98/XP images
 * and runs `libbochs.so -q -f <bochsrc>`.
 */
class BochsVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.BOCHS
    override val displayName: String = "Bochs IA-32 / x86-64 PC Emulator"
    override val upstreamRepoUrl: String = "https://github.com/bochs-emu/Bochs"
    override val licenseSpdx: String = "LGPL-2.1-or-later"
    override val supportedArchitectures: List<String> = listOf("i386", "x86_64")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (bochsBin, isInstalled) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libbochs.so"
        )
        val found = if (isInstalled) listOf("libbochs.so") else emptyList()
        val missing = if (isInstalled) emptyList() else listOf("libbochs.so")
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libbochs.so",
            primaryBinaryPath = bochsBin.absolutePath,
            isInstalled = isInstalled,
            isHardwareAccelerated = false,
            foundDependencies = found,
            missingDependencies = missing,
            statusSummary = if (isInstalled) {
                "Installed (Cycle-accurate x86/IA-32 interpreter with RFB/VNC server)"
            } else {
                "Binary Not Bundled — libbochs.so not found in nativeLibraryDir or filesDir/engines"
            }
        )
    }

    fun generateBochsrcContent(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        driverIsoPath: String?,
        uefiBiosPath: String?
    ): String {
        val isIsoBoot = vm.primaryImageFormat.equals("ISO", ignoreCase = true)
        val displayLib = if (vm.displayBackend.equals("SDL2", ignoreCase = true)) {
            "display_library: sdl2"
        } else {
            "display_library: rfb, options=\"port=${vm.displayPort.coerceIn(5900, 65535)}\""
        }
        return buildString {
            appendLine("# Generated by SnapVM Studio for Bochs (${vm.name})")
            appendLine("megs: ${vm.ramLimitMb.coerceIn(32, 2048)}")
            appendLine("cpu: count=${vm.cpuCores.coerceIn(1, 8)}, ips=50000000")
            appendLine(displayLib)
            appendLine("vga: extension=vbe, update_freq=30")
            if (!uefiBiosPath.isNullOrBlank()) {
                appendLine("romimage: file=\"$uefiBiosPath\"")
            }
            appendLine("ata0: enabled=1, ioaddr1=0x1f0, ioaddr2=0x3f0, irq=14")
            appendLine("ata1: enabled=1, ioaddr1=0x170, ioaddr2=0x370, irq=15")
            if (isIsoBoot) {
                appendLine("ata0-master: type=cdrom, path=\"$primaryImagePath\", status=inserted")
                appendLine("boot: cdrom")
            } else {
                appendLine("ata0-master: type=disk, path=\"$primaryImagePath\", mode=flat")
                if (!driverIsoPath.isNullOrBlank()) {
                    appendLine("ata1-master: type=cdrom, path=\"$driverIsoPath\", status=inserted")
                }
                appendLine("boot: disk")
            }
            appendLine("mouse: enabled=1, type=imps2")
            appendLine("sound: driver=default")
            appendLine("log: -")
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
        val binaryPath = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libbochs.so"
        ).first.absolutePath
        val configDir = File(context.filesDir, "bochs").apply { mkdirs() }
        val bochsrcFile = File(configDir, "bochsrc_vm_${vm.id}.txt")
        val content = generateBochsrcContent(
            vm = vm,
            primaryImagePath = primaryImagePath,
            driverIsoPath = driverIsoPath,
            uefiBiosPath = uefiBiosPath
        )
        bochsrcFile.writeText(content)

        val args = mutableListOf(
            binaryPath,
            "-q",
            "-f",
            bochsrcFile.absolutePath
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
            generatedConfigFile = bochsrcFile
        )
    }
}

/**
 * 4. TinyEMU (Fabrice Bellard) Lightweight RISC-V & x86 System Emulator Adapter
 * Upstream: https://bellard.org/tinyemu/ & https://github.com/ConfirmSolutions/TinyEMU
 * Generates a TinyEMU configuration file (`temu_vm_<id>.cfg`) with VirtIO block, 9P host share,
 * and framebuffer configuration, then executes `libtemu.so`.
 */
class TinyEmuVirtualizationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.TINYEMU
    override val displayName: String = "TinyEMU (Fabrice Bellard RISC-V / x86)"
    override val upstreamRepoUrl: String = "https://bellard.org/tinyemu/"
    override val licenseSpdx: String = "MIT"
    override val supportedArchitectures: List<String> = listOf("riscv64", "x86_64", "i386")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val (temuBin, isInstalled) = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libtemu.so"
        )
        val found = if (isInstalled) listOf("libtemu.so") else emptyList()
        val missing = if (isInstalled) emptyList() else listOf("libtemu.so")
        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = "libtemu.so",
            primaryBinaryPath = temuBin.absolutePath,
            isInstalled = isInstalled,
            isHardwareAccelerated = false,
            foundDependencies = found,
            missingDependencies = missing,
            statusSummary = if (isInstalled) {
                "Installed (Zero-dependency NDK C emulator for RISC-V & x86 VirtIO guests)"
            } else {
                "Binary Not Bundled — libtemu.so not found in nativeLibraryDir or filesDir/engines"
            }
        )
    }

    fun generateTinyEmuConfig(
        vm: VirtualMachineEntity,
        primaryImagePath: String,
        uefiBiosPath: String?,
        sharedFolderHostPath: String?
    ): String {
        val machineClass = when (vm.architecture) {
            "x86_64", "i386" -> "pc"
            else -> "riscv64"
        }
        return buildString {
            appendLine("{")
            appendLine("  version: 1,")
            appendLine("  machine: \"$machineClass\",")
            appendLine("  memory_size: ${vm.ramLimitMb.coerceIn(64, 4096)},")
            if (!uefiBiosPath.isNullOrBlank()) {
                appendLine("  bios: \"$uefiBiosPath\",")
            }
            if (primaryImagePath.isNotBlank()) {
                appendLine("  drive0: { file: \"$primaryImagePath\" },")
            }
            if (!sharedFolderHostPath.isNullOrBlank()) {
                appendLine("  fs0: { tag: \"hostshare\", file: \"$sharedFolderHostPath\" },")
            }
            if (vm.ethernetEnabled) {
                appendLine("  eth0: { driver: \"user\" },")
            }
            appendLine("  display0: { device: \"simplefb\", width: 1024, height: 768 }")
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
        val binaryPath = ExternalEngineBinaryLocator.resolveOrDefaultBinaryPath(
            nativeLibraryDir = nativeLibraryDir,
            filesDir = context.filesDir,
            binaryFileName = "libtemu.so"
        ).first.absolutePath
        val cfgDir = File(context.filesDir, "tinyemu").apply { mkdirs() }
        val cfgFile = File(cfgDir, "temu_vm_${vm.id}.cfg")
        cfgFile.writeText(
            generateTinyEmuConfig(
                vm = vm,
                primaryImagePath = primaryImagePath,
                uefiBiosPath = uefiBiosPath,
                sharedFolderHostPath = sharedFolderHostPath
            )
        )

        val args = mutableListOf(
            binaryPath,
            "-m",
            vm.ramLimitMb.coerceIn(64, 4096).toString(),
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
 * 5. Box64 / FEX-Emu + Mesa Turnip/Zink User-Space x86_64 Translation Adapter
 * Upstream: https://github.com/ptitSeb/box64, https://github.com/FEX-Emu/FEX,
 * & https://gitlab.freedesktop.org/mesa/mesa
 * Configures Box64 Dynarec and Qualcomm Snapdragon Adreno Turnip Vulkan + Zink OpenGL-over-Vulkan
 * environment variables (`MESA_LOADER_DRIVER_OVERRIDE=zink`, `TU_DEBUG=noconform`,
 * `BOX64_DYNAREC=1`, `BOX64_DYNAREC_BIGBLOCK=2`, `BOX64_DYNAREC_STRONGMEM=1`).
 */
class Box64FexTranslationEngine : VirtualizationEngine {
    override val engineId: String = VirtualizationEngineType.BOX64_FEX
    override val displayName: String = "x86_64 / i386 -> ARM64 Binary Translator (QEMU-User / Box64)"
    override val upstreamRepoUrl: String = "https://gitlab.com/qemu-project/qemu"
    override val licenseSpdx: String = "GPL-2.0-only / MIT"
    override val supportedArchitectures: List<String> = listOf("x86_64", "i386")

    override fun probeAvailability(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): EngineAvailabilityReport {
        val qemuUserX64 = File(nativeLibraryDir, "libqemu-x86_64.so")
        val qemuUserI386 = File(nativeLibraryDir, "libqemu-i386.so")
        val box64Bin = File(nativeLibraryDir, "libbox64.so")
        val fexBin = File(nativeLibraryDir, "libfex_emu.so")
        val turnipIcd = File(nativeLibraryDir, "libvulkan_freedreno.so")

        val found = mutableListOf<String>()
        val missing = mutableListOf<String>()
        if (QemuVirtualizationEngine.isValidElfBinary(qemuUserX64)) found.add("libqemu-x86_64.so") else missing.add("libqemu-x86_64.so")
        if (QemuVirtualizationEngine.isValidElfBinary(qemuUserI386)) found.add("libqemu-i386.so") else missing.add("libqemu-i386.so")
        if (QemuVirtualizationEngine.isValidElfBinary(box64Bin)) found.add("libbox64.so")
        if (QemuVirtualizationEngine.isValidElfBinary(fexBin)) found.add("libfex_emu.so")
        if (turnipIcd.exists()) found.add("libvulkan_freedreno.so")

        val activeBin = when {
            QemuVirtualizationEngine.isValidElfBinary(box64Bin) -> box64Bin
            QemuVirtualizationEngine.isValidElfBinary(qemuUserX64) -> qemuUserX64
            QemuVirtualizationEngine.isValidElfBinary(qemuUserI386) -> qemuUserI386
            else -> qemuUserX64
        }
        val installed = QemuVirtualizationEngine.isValidElfBinary(qemuUserX64) ||
            QemuVirtualizationEngine.isValidElfBinary(qemuUserI386) ||
            QemuVirtualizationEngine.isValidElfBinary(box64Bin) ||
            QemuVirtualizationEngine.isValidElfBinary(fexBin)

        return EngineAvailabilityReport(
            engineId = engineId,
            displayName = displayName,
            upstreamRepoUrl = upstreamRepoUrl,
            licenseSpdx = licenseSpdx,
            supportedArchitectures = supportedArchitectures,
            primaryBinaryName = activeBin.name,
            primaryBinaryPath = activeBin.absolutePath,
            isInstalled = installed,
            isHardwareAccelerated = true,
            foundDependencies = found,
            missingDependencies = missing,
            statusSummary = if (installed) {
                "Installed (Real x86_64 & i386 -> ARM64 JIT translators bundled + Mesa Turnip/Zink pipeline)"
            } else {
                "Translator binaries missing from nativeLibraryDir"
            }
        )
    }

    fun buildTurnipZinkBox64Env(
        nativeLibraryDir: String,
        cacheDir: File,
        filesDir: File,
        enableTurnipZink: Boolean
    ): Map<String, String> {
        val env = NativeProcessEnvironment.buildBaseEnvironment(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = cacheDir,
            filesDir = filesDir
        )
        // QEMU User-Mode & Box64 x86/i386 -> ARM64 Dynarec JIT tuning
        env["QEMU_CPU"] = "max"
        env["QEMU_STRACE"] = "0"
        env["BOX64_DYNAREC"] = "1"
        env["BOX64_MMAP32"] = "1"
        env["BOX64_DYNAREC_BIGBLOCK"] = "2"
        env["BOX64_DYNAREC_STRONGMEM"] = "1"
        env["BOX64_DYNAREC_FASTNAN"] = "1"
        env["BOX64_DYNAREC_FASTROUND"] = "1"
        env["BOX64_DYNAREC_SAFEFLAGS"] = "1"
        env["BOX64_DYNAREC_FORWARD"] = "512"
        env["BOX64_DYNAREC_CALLRET"] = "1"
        env["BOX64_DYNAREC_ALIGNED_ATOMICS"] = "0"
        env["BOX64_LOG"] = "1"
        env["BOX64_NOBANNER"] = "0"

        val mesaCacheDir = File(cacheDir, "mesa_shaders").apply { mkdirs() }
        env["MESA_SHADER_CACHE_DIR"] = mesaCacheDir.absolutePath
        env["MESA_SHADER_CACHE_DISABLE"] = "0"
        env["MESA_GLSL_CACHE_ENABLE"] = "1"
        env["MESA_DISK_CACHE_SINGLE_FILE"] = "1"
        env["MESA_SHADER_CACHE_MAX_SIZE"] = "256M"

        if (enableTurnipZink) {
            // Mesa Turnip Vulkan + Zink OpenGL-over-Vulkan for Qualcomm Snapdragon Adreno GPUs
            env["MESA_LOADER_DRIVER_OVERRIDE"] = "zink"
            env["GALLIUM_DRIVER"] = "zink"
            env["TU_DEBUG"] = "noconform"
            env["MESA_VK_WSI_PRESENT_MODE"] = "mailbox"
            env["ZINK_DESCRIPTORS"] = "lazy"
            val freedrenoIcd = File(nativeLibraryDir, "freedreno_icd.aarch64.json")
            if (freedrenoIcd.exists()) {
                env["VK_ICD_FILENAMES"] = freedrenoIcd.absolutePath
            }
        }
        return env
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
        val isI386 = vm.architecture.equals(QemuCommandBuilder.ARCH_I386, ignoreCase = true)
        val qemuUserX64 = File(nativeLibraryDir, "libqemu-x86_64.so")
        val qemuUserI386 = File(nativeLibraryDir, "libqemu-i386.so")
        val box64Bin = File(nativeLibraryDir, "libbox64.so")
        val fexBin = File(nativeLibraryDir, "libfex_emu.so")

        val binaryPath = when {
            isI386 && QemuVirtualizationEngine.isValidElfBinary(qemuUserI386) -> qemuUserI386.absolutePath
            !isI386 && QemuVirtualizationEngine.isValidElfBinary(box64Bin) -> box64Bin.absolutePath
            !isI386 && QemuVirtualizationEngine.isValidElfBinary(qemuUserX64) -> qemuUserX64.absolutePath
            QemuVirtualizationEngine.isValidElfBinary(fexBin) -> fexBin.absolutePath
            else -> if (isI386) qemuUserI386.absolutePath else qemuUserX64.absolutePath
        }

        val isQemuUser = binaryPath.endsWith("libqemu-x86_64.so") || binaryPath.endsWith("libqemu-i386.so")
        val args = mutableListOf(binaryPath)
        if (isQemuUser) {
            args.add("-cpu")
            args.add("max")
            if (!sharedFolderHostPath.isNullOrBlank()) {
                args.add("-L")
                args.add(sharedFolderHostPath)
            }
        }
        if (primaryImagePath.isNotBlank()) {
            args.add(primaryImagePath)
        }
        args.addAll(QemuCommandBuilder.tokenizeCustomFlags(vm.customCliFlags))

        val env = buildTurnipZinkBox64Env(
            nativeLibraryDir = nativeLibraryDir,
            cacheDir = context.cacheDir,
            filesDir = context.filesDir,
            enableTurnipZink = vm.turnipZinkEnabled
        )
        return EngineLaunchPlan(
            engineId = engineId,
            binaryPath = binaryPath,
            commandArgs = args,
            environmentVars = env
        )
    }
}

/**
 * Central Registry of all open-source VirtualizationEngine implementations.
 */
object VirtualizationEngineRegistry {
    val qemuEngine = QemuVirtualizationEngine()
    val avfCrosvmEngine = AvfCrosvmVirtualizationEngine()
    val avfFerrochromeEngine = AvfFerrochromeTerminalEngine()
    val gunyahEngine = QualcommGunyahHypervisorEngine()
    val cloudHypervisorEngine = CloudHypervisorVirtualizationEngine()
    val firecrackerEngine = FirecrackerMicroVmEngine()
    val bochsEngine = BochsVirtualizationEngine()
    val eightySixBoxEngine = EightySixBoxPcEmulatorEngine()
    val dosBoxXEngine = DosBoxXVirtualizationEngine()
    val tinyEmuEngine = TinyEmuVirtualizationEngine()
    val box64FexEngine = Box64FexTranslationEngine()

    val allEngines: List<VirtualizationEngine> = listOf(
        qemuEngine,
        avfCrosvmEngine,
        avfFerrochromeEngine,
        gunyahEngine,
        cloudHypervisorEngine,
        firecrackerEngine,
        bochsEngine,
        eightySixBoxEngine,
        dosBoxXEngine,
        tinyEmuEngine,
        box64FexEngine
    )

    /**
     * Probes all bundled and modern Android 15/16/17 / non-QEMU virtualization engines so users
     * can inspect live availability, upstream repositories, and generated configurations in Setup & Native Engines.
     */
    fun probeUiEngines(
        context: Context,
        nativeLibraryDir: String,
        kvmAccessible: Boolean
    ): List<EngineAvailabilityReport> {
        val reports = mutableListOf<EngineAvailabilityReport>()
        reports.add(qemuEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))

        val virglBin = File(nativeLibraryDir, "libvirgl_test_server.so")
        val virglRenderer = File(nativeLibraryDir, "libvirglrenderer.so")
        val virglInstalled = QemuVirtualizationEngine.isValidElfBinary(virglBin)
        if (virglInstalled) {
            val foundVirgl = buildList {
                add("libvirgl_test_server.so")
                if (QemuVirtualizationEngine.isValidElfBinary(virglRenderer)) add("libvirglrenderer.so")
                val renderSrv = File(nativeLibraryDir, "libvirgl_render_server.so")
                if (QemuVirtualizationEngine.isValidElfBinary(renderSrv)) add("libvirgl_render_server.so")
            }
            reports.add(
                EngineAvailabilityReport(
                    engineId = "VIRGL_3D",
                    displayName = "VirGL / OpenGL ES 3D Acceleration Server",
                    upstreamRepoUrl = "https://gitlab.freedesktop.org/virgl/virglrenderer",
                    licenseSpdx = "MIT",
                    supportedArchitectures = listOf("aarch64", "x86_64"),
                    primaryBinaryName = "libvirgl_test_server.so",
                    primaryBinaryPath = virglBin.absolutePath,
                    isInstalled = true,
                    isHardwareAccelerated = true,
                    foundDependencies = foundVirgl,
                    missingDependencies = emptyList(),
                    statusSummary = "Installed (${foundVirgl.joinToString(", ")} verified in nativeLibraryDir for VirtIO-GPU 3D acceleration)"
                )
            )
        }

        reports.add(box64FexEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(avfCrosvmEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(avfFerrochromeEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(gunyahEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(cloudHypervisorEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(firecrackerEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(bochsEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(eightySixBoxEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(dosBoxXEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        reports.add(tinyEmuEngine.probeAvailability(context, nativeLibraryDir, kvmAccessible))
        return reports
    }

    fun getEngine(engineType: String): VirtualizationEngine {
        return allEngines.firstOrNull { it.engineId.equals(engineType, ignoreCase = true) }
            ?: qemuEngine
    }
}
