package com.example.engine

import com.example.data.VirtualMachineEntity
import com.example.ui.theme.OsVisualTheme
import java.io.File

data class QemuCapabilities(
    val supportedDisplayBackends: Set<String> = emptySet(),
    val supportedAudioBackends: Set<String> = emptySet(),
    val supportedAccelerators: Set<String> = emptySet(),
    val probedBinaryName: String = "",
    val probeSucceeded: Boolean = false
) {
    val supportsNativeSdl: Boolean get() = "sdl" in supportedDisplayBackends
    val supportsEglHeadless: Boolean get() = "egl-headless" in supportedDisplayBackends
    val supportsSpiceDisplay: Boolean get() = "spice-app" in supportedDisplayBackends || "spice" in supportedDisplayBackends
    val supportsSpiceAudio: Boolean get() = "spice" in supportedAudioBackends
    val supportsPulseAudio: Boolean get() = "pa" in supportedAudioBackends
    val supportsWavAudio: Boolean get() = "wav" in supportedAudioBackends
    val supportsTcgAccel: Boolean get() = supportedAccelerators.isEmpty() || "tcg" in supportedAccelerators
    val supportsKvmAccel: Boolean
        get() = if (supportedAccelerators.isNotEmpty()) {
            "kvm" in supportedAccelerators
        } else {
            !probeSucceeded
        }
    val supportsGunyahAccel: Boolean get() = "gunyah" in supportedAccelerators
    val isFullNonHeadlessBuild: Boolean get() = supportsNativeSdl
}

data class QemuPreFlightStatus(
    val nativeLibraryDir: String,
    val aarch64BinaryPath: String,
    val aarch64BinaryExists: Boolean,
    val aarch64BinaryExecutable: Boolean,
    val x8664BinaryPath: String,
    val x8664BinaryExists: Boolean,
    val x8664BinaryExecutable: Boolean,
    val i386BinaryPath: String,
    val i386BinaryExists: Boolean,
    val i386BinaryExecutable: Boolean,
    val qemuImgBinaryPath: String,
    val qemuImgBinaryExists: Boolean,
    val kvmDeviceExists: Boolean,
    val kvmAccessible: Boolean,
    val recommendedAccel: String,
    val gunyahDeviceExists: Boolean = false,
    val gunyahAccessible: Boolean = false,
    val avfSupported: Boolean = false,
    val avfStatusSummary: String = "",
    val installedNativeSoFiles: List<String> = emptyList(),
    val missingTermuxSharedLibs: List<String> = emptyList(),
    val engineReports: List<EngineAvailabilityReport> = emptyList(),
    val bundledRomCount: Int = 0,
    val qemuShareDir: String = "",
    val virglServerExists: Boolean = false,
    val capabilities: QemuCapabilities = QemuCapabilities()
)

/**
 * Ready-to-use VM Configuration Presets tuned for Snapdragon ARM64 and multi-architecture guests.
 */
data class VmConfigurationPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultVmName: String,
    val osFamily: String,
    val recommendedOsTheme: OsVisualTheme,
    val engineType: String,
    val architecture: String,
    val recommendedCores: Int,
    val recommendedRamMb: Int,
    val recommendedDiskSizeGb: Int,
    val displayBackend: String,
    val virglOpenGlEs: Boolean,
    val turnipZinkEnabled: Boolean,
    val vGpuEnabled: Boolean,
    val gpuAccelMode: String,
    val bootloaderMode: String,
    val performancePreset: String,
    val tcgTbSizeMb: Int,
    val diskCacheMode: String,
    val diskAioMode: String,
    val ioThreadEnabled: Boolean,
    val virtioMultiQueue: Boolean,
    val virtioRngEnabled: Boolean,
    val virtioBalloonEnabled: Boolean,
    val cpuExtraFlags: String,
    val customCliFlags: String,
    val vgaCard: String = "virtio-gpu-pci",
    val enable3dAcceleration: Boolean = true,
    val nicModel: String = "virtio-net-pci",
    val storageController: String = "virtio-blk",
    val usbController: String = "qemu-xhci",
    val hidDeviceMode: String = "VIRTIO_AND_USB",
    val cpuModel: String = "AUTO_FAST",
    val audioDevice: String = "intel-hda",
    val audioBackend: String = "android_live",
    val displayResolution: String = "1280x720",
    val recommendedL2CacheMb: Int = 0,
    val recommendedPortForwardRules: String = "tcp::2222-:22,tcp::8080-:80"
)

object QemuCommandBuilder {

    const val ARCH_AARCH64 = "aarch64"
    const val ARCH_X86_64 = "x86_64"
    const val ARCH_I386 = "i386"

    const val DISPLAY_SDL2 = "SDL2"
    const val DISPLAY_SDL_NATIVE = "SDL_NATIVE"
    const val DISPLAY_SPICE = "SPICE"
    const val DISPLAY_VNC = "VNC"
    const val DISPLAY_RDP = "RDP"

    val DISPLAY_BACKEND_OPTIONS = listOf(
        DISPLAY_SDL2 to "Native SurfaceView (Triple-Buffered VNC 60/120Hz)",
        DISPLAY_SDL_NATIVE to "QEMU SDL + GL (Termux-X11 DISPLAY=:0 VirGL 3D)",
        DISPLAY_SPICE to "SPICE 60Hz + Live Preview (QXL/aSPICE)",
        DISPLAY_RDP to "RDP 60 FPS + Win7 Aero (Port 3389)",
        DISPLAY_VNC to "VNC Standard (In-App / External VNC)"
    )

    fun availableDisplayBackendOptions(supportsNativeSdl: Boolean): List<Pair<String, String>> {
        return if (supportsNativeSdl) {
            DISPLAY_BACKEND_OPTIONS
        } else {
            DISPLAY_BACKEND_OPTIONS.filterNot { it.first == DISPLAY_SDL_NATIVE }
        }
    }

    /**
     * Parses the stdout/stderr output of `qemu-system-* -display help`, `-audiodev help`, or `-accel help`
     * into a normalized lowercase set of supported backend/accelerator identifiers.
     */
    fun parseQemuHelpListOutput(rawOutput: String): Set<String> {
        if (rawOutput.isBlank()) return emptySet()
        return rawOutput.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.endsWith(":") &&
                    !line.contains(" ") &&
                    !line.startsWith("-") &&
                    line.all { ch -> ch.isLetterOrDigit() || ch == '-' || ch == '_' }
            }
            .map { it.lowercase() }
            .toSet()
    }

    /**
     * Verifies both QEMU `-accel help` binary support and host `/dev/gunyah` or `/dev/kvm` readability
     * before selecting `-accel gunyah` or `-accel kvm`. Always falls back to Multi-Threaded TCG
     * (`tcg,thread=multi,tb-size=<tbSizeMb>`) if the accelerator is unsupported or the device node is unreadable.
     */
    fun resolveSafeQemuAccelerator(
        useKvmIfAvailable: Boolean,
        kvmAccessible: Boolean,
        gunyahAccessible: Boolean = false,
        preferGunyahIfSupported: Boolean = false,
        qemuCapabilities: QemuCapabilities = QemuCapabilities(),
        tbSizeMb: Int = 512
    ): String {
        val safeTb = tbSizeMb.coerceIn(128, 2048)
        return when {
            preferGunyahIfSupported && gunyahAccessible && qemuCapabilities.supportsGunyahAccel ->
                "gunyah"
            useKvmIfAvailable && kvmAccessible && qemuCapabilities.supportsKvmAccel ->
                "kvm,kernel-irqchip=on"
            else ->
                "tcg,thread=multi,tb-size=$safeTb"
        }
    }

    /**
     * Strips any custom `-accel gunyah` or `-accel kvm` flags from user custom CLI flags
     * when the QEMU binary does not support that accelerator or the device node is unreadable,
     * preventing fatal startup crashes and preserving the safe TCG fallback.
     */
    fun sanitizeCustomAccelFlags(
        tokens: List<String>,
        kvmAccessible: Boolean,
        gunyahAccessible: Boolean,
        qemuCapabilities: QemuCapabilities
    ): List<String> {
        if (tokens.isEmpty()) return tokens
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok == "-accel" && i + 1 < tokens.size) {
                val accelSpec = tokens[i + 1].lowercase()
                val isGunyah = accelSpec.startsWith("gunyah")
                val isKvm = accelSpec.startsWith("kvm")
                val allowed = when {
                    isGunyah -> gunyahAccessible && qemuCapabilities.supportsGunyahAccel
                    isKvm -> kvmAccessible && qemuCapabilities.supportsKvmAccel
                    else -> true
                }
                if (allowed) {
                    out.add(tok)
                    out.add(tokens[i + 1])
                }
                i += 2
            } else if (tok.startsWith("-accel=")) {
                val accelSpec = tok.substringAfter("-accel=").lowercase()
                val isGunyah = accelSpec.startsWith("gunyah")
                val isKvm = accelSpec.startsWith("kvm")
                val allowed = when {
                    isGunyah -> gunyahAccessible && qemuCapabilities.supportsGunyahAccel
                    isKvm -> kvmAccessible && qemuCapabilities.supportsKvmAccel
                    else -> true
                }
                if (allowed) {
                    out.add(tok)
                }
                i++
            } else {
                out.add(tok)
                i++
            }
        }
        return out
    }

    fun spicePortForDisplayPort(displayPort: Int): Int {
        val base = displayPort.coerceIn(5900, 65500)
        return if (base >= 5930) base else (base + 30).coerceAtMost(65535)
    }

    fun rdpHostPortForDisplayPort(displayPort: Int): Int {
        val offset = (displayPort - 5900).coerceIn(0, 100)
        return 3389 + offset
    }

    val SUPPORTED_QEMU_AUDIO_BACKENDS = setOf("android_live", "none", "pa", "alsa", "wav", "spice", "jack")

    val AUDIO_BACKEND_OPTIONS = listOf(
        "android_live" to "Live Android Speakers / Bluetooth (44.1kHz Stereo)",
        "spice" to "SPICE Audio Stream (Zero-Drop with aSPICE)",
        "pa" to "PulseAudio Server (Termux / TCP 4713)",
        "none" to "Silent / Disabled (Max CPU Speed)"
    )

    val GPU_ACCEL_MODES = listOf(
        "VIRGL_OPENGL_ES" to "Standard VirGL 3D (Linux Mesa + Win11 viogpu3d/Triton)",
        "VIRGL_HOST_BLOBS" to "OpenGL 4.6 Host Blobs (hostmem=2G, blob)",
        "VULKAN_VENUS" to "Experimental Venus Vulkan 3D (hostmem=2G, blob, venus)",
        "VIRTIO_2D" to "2D High-Res (Win7/Win11 viogpudo)",
        "AERO_WDDM_3D" to "Win7 QXL 128MB High-Res + Mesa3D (OpenGL/D3D Apps)",
        "ZINK_TURNIP" to "Mesa Turnip + Zink (Adreno Vulkan -> GL)",
        "RUTABAGA_VULKAN" to "Rutabaga GFXStream Vulkan"
    )

    val VGA_CARD_OPTIONS = listOf(
        "virtio-gpu-pci" to "VirtIO-GPU PCI — 2D High-Res (Win7/Win11 viogpudo)",
        "virtio-vga" to "VirtIO VGA — 2D High-Res (Win7/Win11 viogpudo)",
        "virtio-vga-gl" to "VirtIO VGA-GL — VirGL 3D (Linux Mesa + Win11 viogpu3d/Triton)",
        "virtio-gpu-gl-pci" to "VirtIO-GPU-GL PCI — VirGL 3D (Linux Mesa + Win11 viogpu3d/Triton)",
        "virtio-vga-venus" to "VirtIO VGA Vulkan Venus 3D (hostmem=2G + blob + zero-copy)",
        "virtio-gpu-gl-venus" to "VirtIO-GPU Vulkan Venus 3D (ARM64/x64 hostmem=2G + blob)",
        "virtio-gpu-rutabaga" to "VirtIO-GPU Rutabaga GFXStream Vulkan (Cross-Domain)",
        "qxl-vga" to "QXL 128MB (Win7 XDDM 2D / Win8-11 WDDM-DOD — No Code 43)",
        "qxl" to "QXL Secondary Display (Multi-Monitor / Paravirtual)",
        "intel-hd-graphics" to "Intel HD Graphics (Bochs-DRM / WDDM 128MB — Win7/10/11)",
        "intel-gvt-vgpu" to "Intel HD Graphics GVT-g / VirGL 3D (OpenGL/Aero)",
        "vmware-svga" to "VMware SVGA-II (2D XPDM only — WDDM 3D = Code 43)",
        "bochs-display" to "Bochs DRM / UEFI Display",
        "secondary-vga" to "Secondary Bochs VGA (Multi-Head Display)",
        "std" to "Standard VBE VGA (64MB VRAM)",
        "cirrus-vga" to "Cirrus Logic GD5446 (Retro)",
        "ati-vga" to "ATI Rage128 Pro (Default ati-vga)",
        "ati-rage128" to "ATI Rage128 Pro AGP (ati-vga model=rage128p)",
        "ati-rv100" to "ATI Radeon 7000 / RV100 (ati-vga model=rv100)",
        "ramfb" to "ARM64 UEFI RamFB"
    )

    data class GpuFirmwareDriverProfile(
        val vgaCard: String,
        val romFileName: String,
        val driverStackLabel: String,
        val supportsHardware3d: Boolean
    )

    /**
     * Maps every supported GPU adapter to its exact bundled QEMU VGA/EFI Option ROM firmware
     * (`assets/qemu/vgabios-*.bin`) and matching guest OS driver stack.
     */
    fun gpuFirmwareDriverProfile(
        vgaCard: String,
        bootloaderMode: String = ""
    ): GpuFirmwareDriverProfile {
        val isUefi = bootloaderMode.startsWith("UEFI", ignoreCase = true)
        return when (vgaCard) {
            "virtio-vga-gl" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "VirGL 3D (Linux Mesa + Win11 viogpu3d/Triton)",
                supportsHardware3d = true
            )
            "virtio-gpu-gl-pci" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "VirGL 3D (Linux Mesa + Win11 viogpu3d/Triton)",
                supportsHardware3d = true
            )
            "virtio-vga-venus", "virtio-gpu-gl-venus" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "Vulkan Venus 3D + VirGL Blob (Mesa Turnip/Zink + DXVK)",
                supportsHardware3d = true
            )
            "virtio-gpu-rutabaga" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "Rutabaga GFXStream Vulkan + Wayland/Surface Cross-Domain",
                supportsHardware3d = true
            )
            "virtio-vga" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "2D High-Res (Win7/Win11 viogpudo + VirtIO-Win)",
                supportsHardware3d = false
            )
            "virtio-gpu-pci" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-virtio.bin",
                driverStackLabel = "2D High-Res (Win7/Win11 viogpudo + VirtIO-Win)",
                supportsHardware3d = false
            )
            "qxl-vga", "qxl" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-qxl.bin",
                driverStackLabel = "QXL-WDDM-DOD + SPICE Guest Tools (+ SoftGPU/Mesa3D)",
                supportsHardware3d = false
            )
            "intel-hd-graphics" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = if (isUefi) "vgabios-bochs-display.bin" else "vgabios-stdvga.bin",
                driverStackLabel = "Intel HD Graphics 15.40/15.33 + Mesa3D WDDM",
                supportsHardware3d = false
            )
            "intel-gvt-vgpu" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-qxl.bin",
                driverStackLabel = "Intel HD GVT-g / QXL-WDDM + Mesa3D DirectX/OpenGL",
                supportsHardware3d = true
            )
            "vmware-svga" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-vmware.bin",
                driverStackLabel = "VMware Tools SVGA-II 2D XPDM (+ SoftGPU 3D)",
                supportsHardware3d = false
            )
            "bochs-display", "secondary-vga" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-bochs-display.bin",
                driverStackLabel = "Bochs DRM / UEFI GOP (+ SoftGPU / Mesa3D)",
                supportsHardware3d = false
            )
            "std" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-stdvga.bin",
                driverStackLabel = "Standard VBE VGA 64MB (+ SoftGPU / Mesa3D)",
                supportsHardware3d = false
            )
            "cirrus-vga" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-cirrus.bin",
                driverStackLabel = "Cirrus Logic GD5446 Inbox (+ SoftGPU)",
                supportsHardware3d = false
            )
            "ati-vga", "ati-rage128", "ati-rv100" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-ati.bin",
                driverStackLabel = "ATI Rage128 Pro / Radeon RV100 (+ SoftGPU)",
                supportsHardware3d = false
            )
            "ramfb" -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-ramfb.bin",
                driverStackLabel = "ARM64 UEFI RamFB Linear Framebuffer",
                supportsHardware3d = false
            )
            else -> GpuFirmwareDriverProfile(
                vgaCard = vgaCard,
                romFileName = "vgabios-stdvga.bin",
                driverStackLabel = "Standard VBE / VirtIO Display",
                supportsHardware3d = false
            )
        }
    }

    val SOUND_CARD_OPTIONS = listOf(
        "intel-hda" to "Intel HD Audio (Windows/macOS/Linux)",
        "ich9-intel-hda" to "ICH9 Intel HD Audio (Q35/Win7+)",
        "hda-micro" to "Intel HDA Micro Codec (Low-Overhead Stereo)",
        "virtio-sound-pci" to "VirtIO Sound PCI (Low Latency)",
        "AC97" to "Intel 82801AA AC'97 (XP/Win7/Linux)",
        "es1370" to "Creative AudioPCI ES1370 (Retro PCI)",
        "sb16" to "Creative Sound Blaster 16 (ISA/DOS)",
        "gus" to "Gravis UltraSound GF1 (ISA Retro DOS MIDI)",
        "adlib" to "Yamaha YM3812 AdLib OPL2",
        "cs4231a" to "Crystal CS4231A Audio",
        "usb-audio" to "USB Audio Class 2.0 (xHCI)",
        "none" to "Disabled (Max CPU Speed)"
    )

    val NIC_MODEL_OPTIONS = listOf(
        "virtio-net-pci" to "VirtIO-Net Gigabit (NetKVM Fastest)",
        "e1000e" to "Intel 82574L e1000e PCIe (Win7/10/11)",
        "e1000" to "Intel 82540EM PRO/1000 MT (Universal)",
        "e1000-82545em" to "Intel 82545EM Server Gigabit (Win7/2008)",
        "rtl8139" to "Realtek RTL8139C+ Fast Ethernet (XP/7)",
        "vmxnet3" to "VMware Paravirtual VMXNET3 10GbE",
        "i82550" to "Intel 82550 PRO/100+ Ethernet (Legacy Win/BSD/DOS)",
        "i82557b" to "Intel 82557B EtherExpress PRO/100B",
        "sungem" to "Sun GEM Gigabit Ethernet (Linux/BSD/Darwin)",
        "pcnet" to "AMD PCnet-FAST III (Am79C973)",
        "tulip" to "DEC 21143 Tulip 100Mbps PCI",
        "usb-net" to "USB RNDIS / CDC Ethernet Adapter",
        "ne2k_pci" to "Realtek RTL8029AS NE2000 PCI (DOS/98)"
    )

    val STORAGE_CONTROLLER_OPTIONS = listOf(
        "virtio-blk" to "VirtIO-Block IOThread (viostor Fastest)",
        "nvme" to "PCIe NVMe 1.4 SSD (stornvme Win7KB/10/11)",
        "ahci" to "Intel ICH9 SATA / AHCI 6Gbps (msahci Win7/Vista)",
        "pvscsi" to "VMware Paravirtual SCSI HBA (ESXi/Linux/Win)",
        "lsi-scsi" to "LSI Logic 53C895A Ultra2 SCSI (Win7/XP/2000)",
        "lsi53c810" to "LSI Logic 53C810A Fast-SCSI (Legacy NT/DOS/BSD)",
        "megasas" to "LSI MegaRAID SAS 1078 (megasas Win7/Server)",
        "megasas-gen2" to "LSI MegaRAID SAS 2108 Gen2 RAID (Win7+)",
        "am53c974" to "AMD PCscsi AM53C974 (NT/98/2000/XP)",
        "dc390" to "Tekram DC-390 PCI Fast SCSI",
        "virtio-scsi" to "VirtIO-SCSI Multi-Queue + TRIM (vioscsi)",
        "ide" to "Intel PIIX4 Dual-Channel IDE / PATA",
        "ufs" to "QEMU 11.1 UFS 4.1 Flash Storage (Write Booster)",
        "sdhci-pci" to "SDHCI PCI SD/eMMC Card Reader",
        "usb-storage" to "USB 3.0 Mass Storage Bot/UASP"
    )

    val USB_CONTROLLER_OPTIONS = listOf(
        "qemu-xhci" to "QEMU USB 3.0 xHCI (Fastest Modern)",
        "nec-usb-xhci" to "Renesas/NEC uPD720200 USB 3.0 xHCI (Win7/macOS)",
        "usb-ehci" to "Intel ICH9 USB 2.0 EHCI (Win7/Vista/Linux)",
        "piix3-usb-uhci" to "Intel PIIX3 USB 1.1 UHCI (In-Box Win7/XP)",
        "vt82c686b-usb-uhci" to "VIA VT82C686B USB 1.1 UHCI",
        "pci-ohci" to "Apple/CMD PCI USB 1.1 OHCI",
        "none" to "Disabled (Bare-Metal Speed)"
    )

    val HID_DEVICE_MODES = listOf(
        "VIRTIO_AND_USB" to "VirtIO HID + USB Tablet (Best All-Round)",
        "USB_TABLET_KBD" to "USB Absolute Wacom Tablet + Keyboard",
        "USB_MOUSE_KBD" to "USB Relative Gaming Mouse + Keyboard",
        "VIRTIO_ONLY" to "Pure VirtIO Keyboard + Tablet (Zero Polling)",
        "VIRTIO_MMIO_ARM64" to "VirtIO MMIO Keyboard + Tablet (ARM64 virt)",
        "PS2_LEGACY" to "Standard i8042 PS/2 Keyboard & Mouse"
    )

    val CPU_MODEL_OPTIONS = listOf(
        "SNAPDRAGON_X2_ELITE" to "Qualcomm Snapdragon X2 Elite (Oryon Gen 3 • Win11 ARM)",
        "SNAPDRAGON_8_ELITE_GEN2" to "Qualcomm Snapdragon 8 Elite Gen 2 (SM8850 • 4.74GHz Oryon)",
        "SNAPDRAGON_8_ELITE" to "Qualcomm Snapdragon 8 Elite (SM8750 • Oryon Mobile)",
        "SNAPDRAGON_8_GEN3" to "Qualcomm Snapdragon 8 Gen 3 (SM8650 • Kryo ARMv9)",
        "SNAPDRAGON_X_ELITE_84" to "Qualcomm Snapdragon X Elite X1E-84-100 (4.2GHz • Win11 ARM)",
        "SNAPDRAGON_X_ELITE_80" to "Qualcomm Snapdragon X Elite X1E-80-100 (4.0GHz • Win11 ARM)",
        "SNAPDRAGON_X_ELITE_78" to "Qualcomm Snapdragon X Elite X1E-78-100 (3.4GHz • Win11 ARM)",
        "SNAPDRAGON_X_PLUS" to "Qualcomm Snapdragon X Plus X1P-64-100 (Oryon • Win11 ARM)",
        "SNAPDRAGON_8CX_GEN3" to "Qualcomm Snapdragon 8cx Gen 3 (SC8280XP • ARMv9 Kryo)",
        "SNAPDRAGON_8CX_GEN2_SQ2" to "Qualcomm Snapdragon 8cx Gen 2 / SQ2 (Kryo 495 • Fastest TCG)",
        "RENEGADE_SDM845" to "Project Renegade Snapdragon 845 (SDM845 • WoA EDK2)",
        "RENEGADE_SM8250_865" to "Project Renegade Snapdragon 865/888 (WoA EDK2/ACPI)",
        "AMPERE_ALTRA" to "Ampere Altra Max M128 (Neoverse-N1 ARM64 Server)",
        "X86_ARM64_DYNAREC" to "x86_64 / i386 -> ARM64 JIT Translator (MTTCG Turbo)",
        "AUTO_FAST" to "Native Speed Auto (KVM host / ARM64 pauth-impdef)",
        "cortex-a78ae" to "ARM Cortex-A78AE (ARMv8.2 High-Efficiency)",
        "cortex-a76" to "ARM Cortex-A76 (Fast ARMv8.2 Native)",
        "cortex-a72" to "ARM Cortex-A72 (Raspberry Pi 4 / Fast ARM64)",
        "cortex-a710" to "ARM Cortex-A710 (ARMv9 Performance)",
        "cortex-a57" to "ARM Cortex-A57 (ARMv8.0 Baseline)",
        "cortex-a55" to "ARM Cortex-A55 (Little Core In-Order)",
        "cortex-a53" to "ARM Cortex-A53 (Raspberry Pi / Embedded)",
        "neoverse-v1" to "ARM Neoverse-V1 (Server SVE ARM64)",
        "neoverse-n2" to "ARM Neoverse-N2 (ARMv9 Server)",
        "neoverse-n1" to "ARM Neoverse-N1 (ARMv8.2 Server)",
        "a64fx" to "Fujitsu A64FX (ARMv8.2 SVE High-Throughput)",
        "max" to "QEMU Max ISA Features",
        "max-v9" to "ARM64 Max ARMv9 ISA (SVE2 / PAuth)",
        "max-v8" to "ARM64 Max ARMv8 Compat (No SVE/SME — Legacy/32-bit Safe)",
        "GraniteRapids" to "Intel Xeon Granite Rapids (x86_64 AVX-512 Workstation)",
        "SapphireRapids" to "Intel Xeon Sapphire Rapids (x86_64 Server/Desktop)",
        "Icelake-Client" to "Intel Core Ice Lake-Client (x86_64 AVX2)",
        "Skylake-Client" to "Intel Core Skylake-Client (x86_64 Desktop)",
        "Broadwell" to "Intel Core Broadwell (x86_64 Balanced)",
        "Haswell" to "Intel Core Haswell (x86_64 Fast AVX2)",
        "EPYC-Genoa" to "AMD EPYC Genoa Zen 4 (x86_64 Flagship)",
        "EPYC-Milan" to "AMD EPYC Milan Zen 3 (x86_64 Workstation)",
        "EPYC-Rome" to "AMD EPYC Rome Zen 2 (x86_64 Server)",
        "core2duo" to "Intel Core 2 Duo T7700 (WinXP/7/macOS Classic)",
        "athlon" to "AMD Athlon XP (Legacy 32-bit/64-bit)",
        "pentium3" to "Intel Pentium III (Win98/2000/XP Retro)",
        "qemu64" to "QEMU64 (Compatible x86_64)",
        "qemu32" to "QEMU32 (Compatible 32-bit x86)",
        "host" to "Host Silicon Passthrough (Requires /dev/kvm)"
    )

    val BOOTLOADER_MODES = listOf(
        "UEFI_EDK2" to "UEFI EDK2 (ARM64 / x86_64 OVMF Fast RAM)",
        "UEFI_EDK2_NVRAM" to "UEFI EDK2 + Persistent NVRAM (pflash vars.fd)",
        "UEFI_QUBE_EDK2" to "QubeVM EDK2 UEFI (QUBE_ARM / x86 EFI)",
        "UEFI_EDK2_SECURE" to "UEFI Secure Boot (EDK2 x64 Win11)",
        "UEFI_I386_32BIT" to "UEFI 32-bit (EDK2 i386)",
        "UEFI_I386_SECURE" to "UEFI 32-bit Secure Boot (EDK2 i386)",
        "UEFI_ARM32" to "UEFI ARM32 (EDK2 ARM)",
        "SEABIOS_LEGACY" to "SeaBIOS 256K Modern Legacy (ACPI/NVMe)",
        "SEABIOS_CLASSIC_128K" to "SeaBIOS 128K Classic Retro (DOS/Win9x/XP)",
        "SEABIOS_MICROVM" to "SeaBIOS MicroVM (Lightweight Fast BIOS)",
        "QBOOT_FAST" to "QBoot Ultra-Fast BIOS (x86 <1s Boot)",
        "LINUXBOOT_DMA" to "LinuxBoot DMA Fast Boot (linuxboot_dma.bin)",
        "MULTIBOOT_DMA" to "Multiboot DMA (GRUB / OSDev ELF Kernel)",
        "PVH_DIRECT" to "PVH Direct Kernel Boot (pvh.bin)",
        "PXE_NETWORK_BOOT" to "iPXE / Network Boot (PXE/EFI NIC ROM)",
        "UBOOT" to "U-Boot Embedded Firmware",
        "OPENSBI_RISCV64" to "OpenSBI RISC-V 64-bit Firmware",
        "DIRECT_LINUX_KERNEL" to "Direct Linux Kernel (-kernel/-initrd)",
        "OPENCORE_EFI" to "OpenCore EFI (macOS Darwin)"
    )

    fun vgaCardOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "virtio-gpu-pci", "virtio-gpu-gl-pci", "virtio-gpu-gl-venus",
                "virtio-gpu-rutabaga", "ramfb", "bochs-display", "intel-gvt-vgpu"
            )
            ARCH_I386 -> setOf(
                "std", "qxl-vga", "qxl", "vmware-svga", "cirrus-vga",
                "ati-vga", "ati-rage128", "ati-rv100", "virtio-vga",
                "bochs-display", "secondary-vga", "intel-hd-graphics"
            )
            else -> setOf(
                "virtio-vga", "virtio-vga-gl", "virtio-vga-venus",
                "virtio-gpu-pci", "virtio-gpu-gl-pci", "virtio-gpu-gl-venus",
                "virtio-gpu-rutabaga", "qxl-vga", "qxl", "intel-hd-graphics",
                "intel-gvt-vgpu", "vmware-svga", "bochs-display", "secondary-vga",
                "std", "cirrus-vga", "ati-vga", "ati-rage128", "ati-rv100"
            )
        }
        return VGA_CARD_OPTIONS.filter { it.first in allowed }
    }

    fun cpuModelOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "SNAPDRAGON_X2_ELITE", "SNAPDRAGON_8_ELITE_GEN2", "SNAPDRAGON_8_ELITE",
                "SNAPDRAGON_8_GEN3", "SNAPDRAGON_X_ELITE_84", "SNAPDRAGON_X_ELITE_80",
                "SNAPDRAGON_X_ELITE_78", "SNAPDRAGON_X_PLUS", "SNAPDRAGON_8CX_GEN3",
                "SNAPDRAGON_8CX_GEN2_SQ2", "RENEGADE_SDM845", "RENEGADE_SM8250_865",
                "AMPERE_ALTRA", "AUTO_FAST", "cortex-a78ae", "cortex-a76", "cortex-a72",
                "cortex-a710", "cortex-a57", "cortex-a55", "cortex-a53", "neoverse-v1",
                "neoverse-n2", "neoverse-n1", "a64fx", "max", "max-v9", "max-v8", "host"
            )
            ARCH_I386 -> setOf(
                "AUTO_FAST", "X86_ARM64_DYNAREC", "max", "pentium3",
                "athlon", "core2duo", "qemu32", "host"
            )
            else -> setOf(
                "AUTO_FAST", "X86_ARM64_DYNAREC", "max", "GraniteRapids",
                "SapphireRapids", "Icelake-Client", "Skylake-Client", "Broadwell",
                "Haswell", "EPYC-Genoa", "EPYC-Milan", "EPYC-Rome",
                "core2duo", "athlon", "pentium3", "qemu64", "host"
            )
        }
        return CPU_MODEL_OPTIONS.filter { it.first in allowed }
    }

    fun soundCardOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "ich9-intel-hda", "intel-hda", "hda-micro", "virtio-sound-pci",
                "AC97", "es1370", "usb-audio", "none"
            )
            else -> SOUND_CARD_OPTIONS.map { it.first }.toSet()
        }
        return SOUND_CARD_OPTIONS.filter { it.first in allowed }
    }

    fun nicModelOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "virtio-net-pci", "e1000e", "e1000", "e1000-82545em",
                "rtl8139", "vmxnet3", "sungem", "usb-net"
            )
            else -> NIC_MODEL_OPTIONS.map { it.first }.toSet()
        }
        return NIC_MODEL_OPTIONS.filter { it.first in allowed }
    }

    fun storageControllerOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "nvme", "virtio-blk", "virtio-scsi", "pvscsi",
                "ufs", "usb-storage", "sdhci-pci"
            )
            else -> STORAGE_CONTROLLER_OPTIONS.map { it.first }.toSet()
        }
        return STORAGE_CONTROLLER_OPTIONS.filter { it.first in allowed }
    }

    fun usbControllerOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf("qemu-xhci", "nec-usb-xhci", "usb-ehci", "pci-ohci", "none")
            else -> USB_CONTROLLER_OPTIONS.map { it.first }.toSet()
        }
        return USB_CONTROLLER_OPTIONS.filter { it.first in allowed }
    }

    fun hidDeviceModeOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf("VIRTIO_AND_USB", "USB_TABLET_KBD", "USB_MOUSE_KBD", "VIRTIO_ONLY", "VIRTIO_MMIO_ARM64")
            else -> setOf("VIRTIO_AND_USB", "USB_TABLET_KBD", "USB_MOUSE_KBD", "VIRTIO_ONLY", "PS2_LEGACY")
        }
        return HID_DEVICE_MODES.filter { it.first in allowed }
    }

    fun bootloaderOptionsForArch(architecture: String): List<Pair<String, String>> {
        val allowed = when (architecture) {
            ARCH_AARCH64 -> setOf(
                "UEFI_EDK2", "UEFI_EDK2_NVRAM", "UEFI_QUBE_EDK2",
                "PXE_NETWORK_BOOT", "UBOOT", "DIRECT_LINUX_KERNEL"
            )
            ARCH_I386 -> setOf(
                "SEABIOS_LEGACY", "SEABIOS_CLASSIC_128K", "SEABIOS_MICROVM",
                "QBOOT_FAST", "UEFI_I386_32BIT", "UEFI_I386_SECURE",
                "LINUXBOOT_DMA", "MULTIBOOT_DMA", "PVH_DIRECT",
                "PXE_NETWORK_BOOT", "DIRECT_LINUX_KERNEL"
            )
            else -> setOf(
                "UEFI_EDK2", "UEFI_EDK2_NVRAM", "UEFI_EDK2_SECURE", "UEFI_QUBE_EDK2",
                "SEABIOS_LEGACY", "SEABIOS_CLASSIC_128K", "SEABIOS_MICROVM",
                "QBOOT_FAST", "LINUXBOOT_DMA", "MULTIBOOT_DMA", "PVH_DIRECT",
                "PXE_NETWORK_BOOT", "DIRECT_LINUX_KERNEL", "OPENCORE_EFI"
            )
        }
        return BOOTLOADER_MODES.filter { it.first in allowed }
    }

    fun coerceOptionForArch(current: String, allowedOptions: List<Pair<String, String>>): String {
        return if (allowedOptions.any { it.first == current }) {
            current
        } else {
            allowedOptions.firstOrNull()?.first ?: current
        }
    }

    fun coerceVmHardwareForArch(
        vm: VirtualMachineEntity,
        targetArch: String
    ): VirtualMachineEntity {
        val safeArch = targetArch.ifBlank { ARCH_AARCH64 }
        return vm.copy(
            architecture = safeArch,
            vgaCard = coerceOptionForArch(vm.vgaCard, vgaCardOptionsForArch(safeArch)),
            cpuModel = coerceOptionForArch(vm.cpuModel, cpuModelOptionsForArch(safeArch)),
            audioDevice = coerceOptionForArch(vm.audioDevice, soundCardOptionsForArch(safeArch)),
            nicModel = coerceOptionForArch(vm.nicModel, nicModelOptionsForArch(safeArch)),
            storageController = coerceOptionForArch(vm.storageController, storageControllerOptionsForArch(safeArch)),
            usbController = coerceOptionForArch(vm.usbController, usbControllerOptionsForArch(safeArch)),
            hidDeviceMode = coerceOptionForArch(vm.hidDeviceMode, hidDeviceModeOptionsForArch(safeArch)),
            bootloaderMode = coerceOptionForArch(vm.bootloaderMode, bootloaderOptionsForArch(safeArch))
        )
    }

    val VM_PRESETS: List<VmConfigurationPreset> = listOf(
        VmConfigurationPreset(
            id = "YOUTUBE_MEDIA_TURBO",
            title = "YouTube & Video Streaming (60 FPS + Live Audio)",
            subtitle = "Snapdragon X2 Elite • 960x540 Turbo RGB565 • Live 44.1kHz Stereo Speakers • VirGL 3D",
            defaultVmName = "YouTube Media ARM64 VM",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = false,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "none",
            hidDeviceMode = "VIRTIO_ONLY",
            cpuModel = "cortex-a76",
            audioDevice = "virtio-sound-pci",
            audioBackend = "android_live",
            displayResolution = "960x540"
        ),
        VmConfigurationPreset(
            id = "X86_TO_ARM64_TRANSLATOR",
            title = "x86_64 / i386 -> ARM64 Binary Translator",
            subtitle = "Direct User-Mode ARM64 Translation (libqemu-x86_64 / libqemu-i386) • 10x Faster than Full PC",
            defaultVmName = "x86_64 to ARM64 Translator",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.BOX64_FEX,
            architecture = ARCH_X86_64,
            recommendedCores = 6,
            recommendedRamMb = 2048,
            recommendedDiskSizeGb = 16,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = true,
            turnipZinkEnabled = true,
            vGpuEnabled = true,
            gpuAccelMode = "ZINK_TURNIP",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 512,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = true,
            cpuExtraFlags = "",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = true,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "qemu-xhci",
            hidDeviceMode = "VIRTIO_AND_USB",
            cpuModel = "X86_ARM64_DYNAREC",
            audioDevice = "intel-hda",
            audioBackend = "android_live",
            displayResolution = "960x540"
        ),
        VmConfigurationPreset(
            id = "WIN11_ARM64_TURBO",
            title = "Windows 11 ARM64 (Snapdragon X2 / X Elite)",
            subtitle = "Snapdragon X2 Elite • ACPI UEFI EDK2 • 3D VirGL • PCIe NVMe • Intel e1000e",
            defaultVmName = "Windows 11 ARM64 X2 Elite",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 64,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "ramfb",
            enable3dAcceleration = false,
            nicModel = "e1000e",
            storageController = "nvme",
            usbController = "qemu-xhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "SNAPDRAGON_X2_ELITE",
            audioDevice = "intel-hda",
            recommendedL2CacheMb = -1
        ),
        VmConfigurationPreset(
            id = "RENEGADE_WOA_SNAPDRAGON",
            title = "Project Renegade WoA (EDK2 + ACPI + SimpleFB)",
            subtitle = "Renegade EDK2 Profile • Snapdragon 8cx/845/865 • RamFB/VirtIO • Fast TCG",
            defaultVmName = "Renegade Windows on ARM",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 64,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "ramfb",
            enable3dAcceleration = false,
            nicModel = "e1000e",
            storageController = "nvme",
            usbController = "qemu-xhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "RENEGADE_SM8250_865",
            audioDevice = "intel-hda"
        ),
        VmConfigurationPreset(
            id = "UBUNTU_ARM64_DESKTOP_3D",
            title = "Ubuntu / Debian ARM64 Desktop",
            subtitle = "Cortex-A76 • VirtIO-Blk IOThread • Zero-Polling VirtIO HID • Fast TCG",
            defaultVmName = "Ubuntu 24.04 ARM64 Desktop",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.UBUNTU_YARU,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = false,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "none",
            hidDeviceMode = "VIRTIO_ONLY",
            cpuModel = "cortex-a76",
            audioDevice = "virtio-sound-pci"
        ),
        VmConfigurationPreset(
            id = "KALI_LINUX_SECURITY_ARM64",
            title = "Kali Linux ARM64 Pentest",
            subtitle = "Cortex-A76 • VirtIO-Net • SSH 2222 • Zero-Polling VirtIO HID",
            defaultVmName = "Kali Linux ARM64 Rolling",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.KALI_MATRIX,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 40,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = false,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "none",
            hidDeviceMode = "VIRTIO_ONLY",
            cpuModel = "cortex-a76",
            audioDevice = "virtio-sound-pci"
        ),
        VmConfigurationPreset(
            id = "WIN10_X86_64_MTTCG_EXTREME",
            title = "Windows 10 / 11 x86_64 MTTCG Turbo",
            subtitle = "Full Hyper-V Enlightenments • Q35 • VirtIO-VGA 3D • Intel e1000e",
            defaultVmName = "Windows 10 x86_64 LTSC",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 6,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 48,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = true,
            turnipZinkEnabled = true,
            vGpuEnabled = true,
            gpuAccelMode = "VIRGL_OPENGL_ES",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 512,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = true,
            cpuExtraFlags = "+topoext,+invtsc",
            customCliFlags = "",
            vgaCard = "virtio-vga",
            enable3dAcceleration = true,
            nicModel = "e1000e",
            storageController = "nvme",
            usbController = "qemu-xhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "AUTO_FAST",
            audioDevice = "intel-hda",
            recommendedL2CacheMb = -1
        ),
        VmConfigurationPreset(
            id = "WIN7_AERO_3D_X64",
            title = "Windows 7 Ultimate x64 (Aero Glass 3D Accelerator)",
            subtitle = "SeaBIOS • VMware SVGA-II 3D 128MB VRAM / VirGL • Intel SATA AHCI • USB UHCI • e1000 • AC97",
            defaultVmName = "Windows 7 Aero Glass 3D x64",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 4,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = true,
            turnipZinkEnabled = true,
            vGpuEnabled = true,
            gpuAccelMode = "AERO_WDDM_3D",
            bootloaderMode = "SEABIOS_LEGACY",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 512,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = false,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "+topoext",
            customCliFlags = "",
            vgaCard = "vmware-svga",
            enable3dAcceleration = true,
            nicModel = "e1000",
            storageController = "ahci",
            usbController = "piix3-usb-uhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "AUTO_FAST",
            audioDevice = "AC97",
            recommendedPortForwardRules = "tcp::2222-:22,tcp::8080-:80,tcp::3389-:3389"
        ),
        VmConfigurationPreset(
            id = "WIN7_CLASSIC_X64",
            title = "Windows 7 / Vista x64 Classic (SATA AHCI • UHCI)",
            subtitle = "SeaBIOS • Intel SATA AHCI • USB UHCI Tablet • Standard VGA • e1000 • AC97",
            defaultVmName = "Windows 7 Ultimate x64",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 4,
            recommendedRamMb = 2048,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "SEABIOS_LEGACY",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = false,
            virtioRngEnabled = false,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "+topoext",
            customCliFlags = "",
            vgaCard = "std",
            enable3dAcceleration = false,
            nicModel = "e1000",
            storageController = "ahci",
            usbController = "piix3-usb-uhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "AUTO_FAST",
            audioDevice = "AC97",
            recommendedPortForwardRules = "tcp::2222-:22,tcp::8080-:80,tcp::3389-:3389"
        ),
        VmConfigurationPreset(
            id = "WINXP_I386_RETRO_GAMING",
            title = "Windows XP / 98 i386 Retro PC",
            subtitle = "Bundled QEMU i386 + SeaBIOS • Cirrus/VMware VGA • AC97/SB16 • RTL8139",
            defaultVmName = "Windows XP SP3 Retro",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_I386,
            recommendedCores = 2,
            recommendedRamMb = 1024,
            recommendedDiskSizeGb = 16,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "SEABIOS_LEGACY",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 256,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = false,
            virtioMultiQueue = false,
            virtioRngEnabled = false,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "",
            customCliFlags = "",
            vgaCard = "vmware-svga",
            enable3dAcceleration = false,
            nicModel = "rtl8139",
            storageController = "ide",
            usbController = "piix3-usb-uhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "AUTO_FAST",
            audioDevice = "AC97"
        ),
        VmConfigurationPreset(
            id = "WINXP_X64_EDITION",
            title = "Windows XP Professional x64 Edition (AMD64)",
            subtitle = "SeaBIOS • i440FX PC + Dual IDE • Core 2 Duo • Std VGA • RTL8139 • AC97 • USB UHCI",
            defaultVmName = "Windows XP Professional x64",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 2,
            recommendedRamMb = 2048,
            recommendedDiskSizeGb = 24,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "SEABIOS_LEGACY",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = false,
            virtioMultiQueue = false,
            virtioRngEnabled = false,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "",
            customCliFlags = "",
            vgaCard = "std",
            enable3dAcceleration = false,
            nicModel = "rtl8139",
            storageController = "ide",
            usbController = "piix3-usb-uhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "core2duo",
            audioDevice = "AC97",
            displayResolution = "1024x768"
        ),
        VmConfigurationPreset(
            id = "ALPINE_FAST_SERVER",
            title = "Alpine Linux Ultra-Fast MicroVM",
            subtitle = "Sub-3s ARM64 Boot • Cortex-A76 • VirtIO-Blk + RNG • Minimal RAM",
            defaultVmName = "Alpine Linux Fast Server",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 1024,
            recommendedDiskSizeGb = 8,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 256,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = true,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = false,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "none",
            hidDeviceMode = "VIRTIO_ONLY",
            cpuModel = "cortex-a76",
            audioDevice = "none"
        ),
        VmConfigurationPreset(
            id = "MACOS_DARWIN_OPENCORE",
            title = "macOS Darwin OpenCore Profile",
            subtitle = "Q35 + OpenCore EFI • AHCI/NVMe • Intel e1000e • NEC USB 3.0 xHCI",
            defaultVmName = "macOS Darwin Workstation",
            osFamily = "macOS",
            recommendedOsTheme = OsVisualTheme.MACOS_AQUA,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 6,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 64,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "OPENCORE_EFI",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 512,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "+invtsc",
            customCliFlags = "-smbios type=2",
            vgaCard = "vmware-svga",
            enable3dAcceleration = false,
            nicModel = "e1000e",
            storageController = "ahci",
            usbController = "nec-usb-xhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "AUTO_FAST",
            audioDevice = "intel-hda"
        ),
        VmConfigurationPreset(
            id = "WIN11_X64_GAMING_VENUS",
            title = "Windows 11 x64 Gaming (Vulkan Venus 3D • 144 Hz)",
            subtitle = "EPYC Genoa • VirtIO VGA Venus (2GB Blob) • NVMe SSD • VirtIO Sound + NetKVM",
            defaultVmName = "Windows 11 x64 Venus Gaming",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_X86_64,
            recommendedCores = 6,
            recommendedRamMb = 4096,
            recommendedDiskSizeGb = 64,
            displayBackend = DISPLAY_SDL2,
            virglOpenGlEs = true,
            turnipZinkEnabled = true,
            vGpuEnabled = true,
            gpuAccelMode = "VULKAN_VENUS",
            bootloaderMode = "UEFI_EDK2_NVRAM",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 768,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "",
            customCliFlags = "",
            vgaCard = "virtio-vga-venus",
            enable3dAcceleration = true,
            nicModel = "virtio-net-pci",
            storageController = "nvme",
            usbController = "qemu-xhci",
            hidDeviceMode = "VIRTIO_AND_USB",
            cpuModel = "EPYC-Genoa",
            audioDevice = "virtio-sound-pci",
            audioBackend = "android_live",
            displayResolution = "1280x720",
            recommendedL2CacheMb = -1
        ),
        VmConfigurationPreset(
            id = "ALMALINUX_9_ARM64_WORKSTATION",
            title = "AlmaLinux 9 ARM64 Workstation (Ampere Altra)",
            subtitle = "Neoverse-N1 Server Silicon • VirGL 3D • PVSCSI / VirtIO-Blk • 144Hz Ready",
            defaultVmName = "AlmaLinux 9 ARM64",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 6,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = true,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRGL_OPENGL_ES",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 512,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = true,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-gl-pci",
            enable3dAcceleration = true,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "qemu-xhci",
            hidDeviceMode = "VIRTIO_AND_USB",
            cpuModel = "AMPERE_ALTRA",
            audioDevice = "virtio-sound-pci",
            audioBackend = "android_live",
            displayResolution = "1280x720"
        ),
        VmConfigurationPreset(
            id = "FREEBSD_14_DESKTOP",
            title = "FreeBSD 14 Desktop (UEFI • e1000e + VirtIO-GPU)",
            subtitle = "BSD Unix Workstation • ARM64 UEFI • PVSCSI/VirtIO • Intel HDA Audio",
            defaultVmName = "FreeBSD 14 ARM64",
            osFamily = "Unix",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 4,
            recommendedRamMb = 2048,
            recommendedDiskSizeGb = 24,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 384,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-pci",
            enable3dAcceleration = false,
            nicModel = "e1000e",
            storageController = "virtio-blk",
            usbController = "qemu-xhci",
            hidDeviceMode = "USB_TABLET_KBD",
            cpuModel = "cortex-a76",
            audioDevice = "ich9-intel-hda",
            audioBackend = "android_live",
            displayResolution = "1280x720"
        ),
        VmConfigurationPreset(
            id = "DOS_WIN98_GUS_RETRO",
            title = "MS-DOS 6.22 / Win98SE Retro (Gravis GUS + ATI Rage128)",
            subtitle = "Pentium III • Classic 128K SeaBIOS • IDE + i82550 Ethernet • GUS Wavetable Audio",
            defaultVmName = "Win98SE / DOS Retro PC",
            osFamily = "Windows",
            recommendedOsTheme = OsVisualTheme.WINDOWS_11_FLUENT,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_I386,
            recommendedCores = 1,
            recommendedRamMb = 512,
            recommendedDiskSizeGb = 8,
            displayBackend = DISPLAY_VNC,
            virglOpenGlEs = false,
            turnipZinkEnabled = false,
            vGpuEnabled = true,
            gpuAccelMode = "VIRTIO_2D",
            bootloaderMode = "SEABIOS_CLASSIC_128K",
            performancePreset = "BALANCED",
            tcgTbSizeMb = 256,
            diskCacheMode = "writeback",
            diskAioMode = "threads",
            ioThreadEnabled = false,
            virtioMultiQueue = false,
            virtioRngEnabled = false,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "",
            customCliFlags = "",
            vgaCard = "ati-rage128",
            enable3dAcceleration = false,
            nicModel = "i82550",
            storageController = "ide",
            usbController = "piix3-usb-uhci",
            hidDeviceMode = "PS2_LEGACY",
            cpuModel = "pentium3",
            audioDevice = "gus",
            audioBackend = "android_live",
            displayResolution = "1024x768"
        ),
        VmConfigurationPreset(
            id = "ULTRA_REFRESH_144HZ_MEDIA",
            title = "Ultra-Smooth 144Hz Desktop (Rutabaga/Venus + SDL2)",
            subtitle = "Snapdragon 8 Elite Gen 2 • 144Hz Native SurfaceView • Turbo RGB565 + VirtIO Audio",
            defaultVmName = "144Hz Turbo Desktop ARM64",
            osFamily = "Linux",
            recommendedOsTheme = OsVisualTheme.SNAPVM_CYBER,
            engineType = VirtualizationEngineType.QEMU,
            architecture = ARCH_AARCH64,
            recommendedCores = 6,
            recommendedRamMb = 3072,
            recommendedDiskSizeGb = 32,
            displayBackend = DISPLAY_SDL2,
            virglOpenGlEs = true,
            turnipZinkEnabled = true,
            vGpuEnabled = true,
            gpuAccelMode = "VULKAN_VENUS",
            bootloaderMode = "UEFI_EDK2",
            performancePreset = "TURBO_MAX",
            tcgTbSizeMb = 768,
            diskCacheMode = "unsafe",
            diskAioMode = "threads",
            ioThreadEnabled = true,
            virtioMultiQueue = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = false,
            cpuExtraFlags = "pmu=off",
            customCliFlags = "",
            vgaCard = "virtio-gpu-gl-venus",
            enable3dAcceleration = true,
            nicModel = "virtio-net-pci",
            storageController = "virtio-blk",
            usbController = "none",
            hidDeviceMode = "VIRTIO_ONLY",
            cpuModel = "SNAPDRAGON_8_ELITE_GEN2",
            audioDevice = "virtio-sound-pci",
            audioBackend = "android_live",
            displayResolution = "1280x720"
        )
    )

    fun binaryFileNameForArch(architecture: String): String {
        return when (architecture) {
            ARCH_X86_64 -> "libqemu-system-x86_64.so"
            ARCH_I386 -> "libqemu-system-i386.so"
            else -> "libqemu-system-aarch64.so"
        }
    }

    fun parseResolution(resolution: String): Pair<Int, Int> {
        val parts = resolution.lowercase().split("x")
        val w = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(640, 3840) ?: 1280
        val h = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(360, 2160) ?: 720
        return w to h
    }

    /**
     * Dynamically constructs the complete QEMU CLI argument list with:
     * - `-L <qemuShareDir>` so all 78+ bundled ROMs, BIOSes, UEFI Secure Boot, VGABIOSes, EFI NIC ROMs & keymaps resolve cleanly
     * - Native-speed KVM auto-selection OR ARM64 `pauth-impdef=on` (5x-10x TCG speedup) + x86/i386 -> ARM64 MTTCG JIT tuning
     * - Real-time Android stereo speaker audio via `-audiodev wav,id=snd0,path=...,frequency=44100,channels=2`
     * - Full virtual hardware devices: Graphics + 3D Acceleration (VirGL/Turnip/Zink) + EDID,
     *   Sound Cards, Network NICs, HID Input Devices, 12 BIOS/UEFI modes, Storage I/O Controllers, and USB Controllers
     */
    fun buildCommand(
        vm: VirtualMachineEntity,
        nativeLibraryDir: String,
        kvmAccessible: Boolean,
        primaryImagePath: String,
        driverIsoPath: String? = null,
        uefiBiosPath: String? = null,
        uefiVarsPath: String? = null,
        qmpSocketPath: String? = null,
        sharedFolderHostPath: String? = null,
        kernelPath: String? = null,
        initrdPath: String? = null,
        dtbPath: String? = null,
        guestAgentSocketPath: String? = null,
        qemuShareDirPath: String? = null,
        availableHostRamMb: Int? = null,
        qemuBinarySupportsEglGl: Boolean = false,
        audioStreamWavPath: String? = null,
        qemuCapabilities: QemuCapabilities = QemuCapabilities(),
        vncUnixSocketPath: String? = null,
        loadVmTag: String? = null,
        sandboxSnapshotMode: Boolean = false,
        luksPassphrase: String? = null,
        lanVncBindAll: Boolean = false,
        pcapOutputPath: String? = null,
        adBlockDnsPort: Int? = null
    ): List<String> {
        val binaryPath = File(nativeLibraryDir, binaryFileNameForArch(vm.architecture)).absolutePath
        val args = mutableListOf<String>()
        args.add(binaryPath)

        // Point QEMU directly at our extracted 73-file ROM/BIOS/VGABIOS/EFI/keymap directory
        if (!qemuShareDirPath.isNullOrBlank()) {
            args.add("-L")
            args.add(qemuShareDirPath)
        }

        // OOM-Safe dynamic RAM & TCG translation buffer governor so Android lmkd never kills the VM
        val safeRamMb = if (availableHostRamMb != null && availableHostRamMb > 768) {
            val maxSafeGuest = ((availableHostRamMb * 0.72).toInt()).coerceAtLeast(512)
            vm.ramLimitMb.coerceIn(256, maxSafeGuest)
        } else {
            vm.ramLimitMb.coerceAtLeast(256)
        }

        val maxSafeTbMb = if (availableHostRamMb != null && availableHostRamMb > 768) {
            val ceiling = when {
                availableHostRamMb >= 10240 -> 1536
                availableHostRamMb >= 8192 -> 1024
                availableHostRamMb >= 6144 -> 768
                else -> 512
            }
            ((availableHostRamMb * 0.18).toInt()).coerceIn(256, ceiling)
        } else {
            1024
        }
        val requestedTbMb = if (vm.nativeSpeedMode) vm.tcgTbSizeMb.coerceAtLeast(384) else vm.tcgTbSizeMb
        val tbSize = requestedTbMb.coerceIn(128, maxSafeTbMb)

        val gunyahNodeReadable = try {
            val gFile = File("/dev/gunyah")
            gFile.exists() && gFile.canRead()
        } catch (_: Exception) {
            false
        }
        val resolvedAccel = resolveSafeQemuAccelerator(
            useKvmIfAvailable = vm.useKvmIfAvailable,
            kvmAccessible = kvmAccessible,
            gunyahAccessible = gunyahNodeReadable,
            preferGunyahIfSupported = vm.engineType.equals(VirtualizationEngineType.GUNYAH, ignoreCase = true),
            qemuCapabilities = qemuCapabilities,
            tbSizeMb = tbSize
        )
        val useKvm = resolvedAccel.startsWith("kvm")
        val isArm64 = vm.architecture == ARCH_AARCH64
        val isX86Family = vm.architecture == ARCH_X86_64 || vm.architecture == ARCH_I386
        val isWindowsArm64 = isArm64 && (
            vm.osFamily.equals("Windows", ignoreCase = true) ||
                vm.name.contains("win", ignoreCase = true) ||
                (driverIsoPath?.contains("win", ignoreCase = true) == true) ||
                primaryImagePath.contains("win", ignoreCase = true)
            )

        args.add("-no-user-config")
        if (!vm.customCliFlags.contains("-overcommit")) {
            args.add("-overcommit")
            args.add("mem-lock=off")
        }

        args.add("-accel")
        args.add(resolvedAccel)

        val effectiveGpuMode = when {
            !vm.vGpuEnabled -> "NONE"
            vm.vgaCard in setOf("virtio-vga-venus", "virtio-gpu-gl-venus") -> "VULKAN_VENUS"
            vm.vgaCard == "virtio-gpu-rutabaga" -> "RUTABAGA_VULKAN"
            vm.enable3dAcceleration && vm.gpuAccelMode == "VIRTIO_2D" -> "VIRGL_OPENGL_ES"
            vm.gpuAccelMode != "VIRTIO_2D" -> vm.gpuAccelMode
            vm.virglOpenGlEs -> "VIRGL_OPENGL_ES"
            else -> "VIRTIO_2D"
        }
        val effectiveSupportsEglGl = qemuBinarySupportsEglGl || qemuCapabilities.supportsEglHeadless
        val isExplicitVirglCard = vm.vgaCard in setOf(
            "virtio-gpu-gl-pci", "virtio-vga-gl", "virtio-vga-venus",
            "virtio-gpu-gl-venus", "virtio-gpu-rutabaga"
        )
        val usesHardwareGlInQemu = effectiveSupportsEglGl &&
            (effectiveGpuMode == "VIRGL_OPENGL_ES" ||
                effectiveGpuMode == "VIRGL_HOST_BLOBS" ||
                effectiveGpuMode == "AERO_WDDM_3D" ||
                effectiveGpuMode == "VULKAN_VENUS" ||
                effectiveGpuMode == "ZINK_TURNIP" ||
                effectiveGpuMode == "RUTABAGA_VULKAN")
        val usesMemfdBacking = vm.useMemfdBackend ||
            (isExplicitVirglCard && (effectiveGpuMode == "VIRGL_HOST_BLOBS" || effectiveGpuMode == "VULKAN_VENUS" || effectiveGpuMode == "RUTABAGA_VULKAN")) ||
            (effectiveSupportsEglGl && (effectiveGpuMode == "VIRGL_HOST_BLOBS" || effectiveGpuMode == "VULKAN_VENUS" || effectiveGpuMode == "RUTABAGA_VULKAN"))

        // Native-Speed CPU Model Selection + Qualcomm Snapdragon ARM PC Hardware Profiles
        // Under TCG (!useKvm), ARMv8.2 `cortex-a76` (with LSE atomics, FP16, DotProd) avoids
        // QEMU 11 `-cpu max` ARMv9 MTE/BTI/NV2 software trap overhead and boots 2x-3x faster
        // while SMBIOS Type 1 & Type 4 still present Qualcomm Snapdragon X2 / X Elite silicon.
        data class SnapdragonSmbiosProfile(
            val product: String,
            val cpuVersion: String,
            val maxSpeedMhz: Int,
            val currentSpeedMhz: Int,
            val tcgCpuModel: String,
            val supportsPauthImpdef: Boolean
        )
        val snapdragonProfile: SnapdragonSmbiosProfile? = if (isArm64) {
            when (vm.cpuModel) {
                "SNAPDRAGON_X2_ELITE" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon X2 Elite Compute PC",
                    cpuVersion = "Snapdragon X2 Elite Qualcomm Oryon Gen 3 CPU",
                    maxSpeedMhz = 4400,
                    currentSpeedMhz = 4000,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_X_ELITE_84" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon X Elite CRD X1E-84-100",
                    cpuVersion = "Snapdragon X Elite X1E-84-100 Qualcomm Oryon CPU",
                    maxSpeedMhz = 4200,
                    currentSpeedMhz = 3800,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_X_ELITE", "SNAPDRAGON_X_ELITE_80" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon X Elite CRD X1E-80-100",
                    cpuVersion = "Snapdragon X Elite X1E-80-100 Qualcomm Oryon CPU",
                    maxSpeedMhz = 4000,
                    currentSpeedMhz = 3400,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_X_ELITE_78" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon X Elite PC X1E-78-100",
                    cpuVersion = "Snapdragon X Elite X1E-78-100 Qualcomm Oryon CPU",
                    maxSpeedMhz = 3400,
                    currentSpeedMhz = 3400,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_X_PLUS" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon X Plus PC",
                    cpuVersion = "Snapdragon X Plus X1P-64-100 Qualcomm Oryon CPU",
                    maxSpeedMhz = 3400,
                    currentSpeedMhz = 3200,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_8CX_GEN3" -> SnapdragonSmbiosProfile(
                    product = "Snapdragon 8cx Gen 3 Compute Platform",
                    cpuVersion = "Qualcomm Snapdragon 8cx Gen 3 SC8280XP",
                    maxSpeedMhz = 3000,
                    currentSpeedMhz = 3000,
                    tcgCpuModel = "cortex-a710",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_8CX_GEN2_SQ2" -> SnapdragonSmbiosProfile(
                    product = "Surface Pro X SQ2 / Snapdragon 8cx Gen 2",
                    cpuVersion = "Qualcomm Snapdragon 8cx Gen 2 5G / Microsoft SQ2",
                    maxSpeedMhz = 3150,
                    currentSpeedMhz = 3000,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "RENEGADE_SDM845" -> SnapdragonSmbiosProfile(
                    product = "Project Renegade SDM845 UEFI Platform",
                    cpuVersion = "Qualcomm Snapdragon 845 SDM845 Kryo 385",
                    maxSpeedMhz = 2800,
                    currentSpeedMhz = 2800,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "RENEGADE_SM8250_865" -> SnapdragonSmbiosProfile(
                    product = "Project Renegade SM8250/8350 WoA UEFI Platform",
                    cpuVersion = "Qualcomm Snapdragon 865 / 888 Kryo 585",
                    maxSpeedMhz = 2840,
                    currentSpeedMhz = 2840,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_8_ELITE_GEN2" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon 8 Elite Gen 2 Compute PC",
                    cpuVersion = "Snapdragon 8 Elite Gen 2 SM8850 Oryon CPU",
                    maxSpeedMhz = 4740,
                    currentSpeedMhz = 4200,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_8_ELITE" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon 8 Elite Compute Device",
                    cpuVersion = "Qualcomm Snapdragon 8 Elite SM8750 Oryon",
                    maxSpeedMhz = 4320,
                    currentSpeedMhz = 3530,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "SNAPDRAGON_8_GEN3" -> SnapdragonSmbiosProfile(
                    product = "Qualcomm Snapdragon 8 Gen 3 Compute Platform",
                    cpuVersion = "Qualcomm Snapdragon 8 Gen 3 SM8650 Kryo",
                    maxSpeedMhz = 3300,
                    currentSpeedMhz = 3150,
                    tcgCpuModel = "cortex-a76",
                    supportsPauthImpdef = false
                )
                "AMPERE_ALTRA" -> SnapdragonSmbiosProfile(
                    product = "Ampere Altra Max M128 ARM64 Workstation",
                    cpuVersion = "Ampere Altra Max Neoverse-N1",
                    maxSpeedMhz = 3000,
                    currentSpeedMhz = 3000,
                    tcgCpuModel = "neoverse-n1",
                    supportsPauthImpdef = false
                )
                else -> null
            }
        } else {
            null
        }

        val arm64VectorFlag = if (isArm64 && !useKvm && !vm.arm64Aarch64Off) {
            when (vm.arm64VectorMode.uppercase()) {
                "SVE_128" -> "sve=on,sve128=on"
                "SVE_256" -> "sve=on,sve256=on"
                "SME_FP8" -> "sve=on,sme=on,fp8=on"
                else -> ""
            }
        } else {
            ""
        }

        val resolvedBaseCpu = when {
            isArm64 && !useKvm && vm.arm64Aarch64Off -> "max"
            isArm64 && !useKvm && arm64VectorFlag.isNotEmpty() -> "max"
            isArm64 && (vm.cpuModel == "max-v9" || vm.cpuModel == "max-v8") -> "max"
            isWindowsArm64 && !useKvm -> "max"
            useKvm && (vm.cpuModel == "AUTO_FAST" || vm.cpuModel == "host" || snapdragonProfile != null) -> "host"
            snapdragonProfile != null -> snapdragonProfile.tcgCpuModel
            vm.cpuModel == "X86_ARM64_DYNAREC" -> "max"
            vm.cpuModel == "host" && !useKvm -> if (isArm64) "cortex-a76" else "max"
            vm.cpuModel == "AUTO_FAST" -> if (isArm64) "cortex-a76" else "max"
            isArm64 && vm.cpuModel in setOf(
                "cortex-a78ae", "cortex-a76", "cortex-a710", "cortex-a55", "cortex-a53", "cortex-a35",
                "neoverse-v1", "neoverse-n2", "neoverse-n1", "cortex-a72", "cortex-a57", "a64fx", "max"
            ) -> vm.cpuModel
            isX86Family && vm.cpuModel in setOf(
                "max", "qemu64", "qemu32", "GraniteRapids", "SapphireRapids", "Icelake-Client",
                "Skylake-Client", "Haswell", "Broadwell", "Nehalem", "core2duo",
                "EPYC-Genoa", "EPYC-Milan", "EPYC-Rome", "EPYC", "athlon", "pentium3"
            ) -> vm.cpuModel
            else -> if (isArm64) "cortex-a76" else "max"
        }

        val cleanExtraCpuFlags = vm.cpuExtraFlags.trim().trim(',')
        // On ARM64 TCG: Windows 11 ARM64 uses `-cpu max,pauth-impdef=on` (skips slow crypto PAC traps).
        // For Linux / other ARM64 guests with `-cpu max`, disable PAuth/SVE/SME for maximum TCG speed
        // unless explicit ARM64 SVE/SME/FP8 vector mode is requested.
        val arm64FastFlag = when {
            isArm64 && !useKvm && vm.arm64Aarch64Off -> "aarch64=off"
            isArm64 && !useKvm && arm64VectorFlag.isNotEmpty() -> "pauth-impdef=on,$arm64VectorFlag"
            isArm64 && !useKvm && vm.cpuModel == "max-v8" -> "pauth=off,sve=off,sme=off,lpa2=off"
            isArm64 && !useKvm && vm.cpuModel == "max-v9" -> "pauth-impdef=on"
            isWindowsArm64 && !useKvm -> "pauth-impdef=on,sve=off,sme=off,lpa2=off"
            isArm64 && !useKvm && resolvedBaseCpu == "max" && vm.nativeSpeedMode && !cleanExtraCpuFlags.contains("pauth") ->
                "pauth=off,sve=off,sme=off,lpa2=off"
            isArm64 && !useKvm && resolvedBaseCpu in setOf("cortex-a76", "cortex-a72", "cortex-a57") &&
                vm.nativeSpeedMode && !cleanExtraCpuFlags.contains("pmu") ->
                "pmu=off"
            else -> ""
        }

        // On x86_64 / i386 translated to ARM64 via MTTCG JIT, enable L3 cache modeling & non-migratable
        // full host-translated SIMD/vector extensions for significantly faster x86/i386 -> ARM64 performance
        val x86ToArm64JitFlags = if (isX86Family && !useKvm && (vm.nativeSpeedMode || vm.cpuModel == "X86_ARM64_DYNAREC") &&
            resolvedBaseCpu == "max" && !cleanExtraCpuFlags.contains("l3-cache")
        ) {
            "l3-cache=on,migratable=off"
        } else {
            ""
        }

        val safeExtraCpuFlags = when {
            isArm64 && (cleanExtraCpuFlags.contains("+topoext") || cleanExtraCpuFlags.contains("+invtsc")) -> "pmu=off"
            isX86Family && cleanExtraCpuFlags == "pmu=off" -> ""
            isX86Family && !useKvm -> cleanExtraCpuFlags
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("+topoext", ignoreCase = true) && !it.equals("+invtsc", ignoreCase = true) }
                .joinToString(",")
            isArm64 && resolvedBaseCpu in setOf("cortex-a76", "cortex-a72", "cortex-a57") && cleanExtraCpuFlags == "pmu=off" -> "pmu=off"
            else -> cleanExtraCpuFlags
        }

        val vmHintLower = "${vm.name} ${primaryImagePath} ${driverIsoPath.orEmpty()}".lowercase()
        val isPreVistaWindows = vm.osFamily.equals("Windows", ignoreCase = true) && listOf(
            "winxp", "win xp", "windows xp", "windows_xp", "xp x64", "xpx64", "xp64",
            "server 2003", "server2003", "win2003", "win 2003", "windows 2003",
            "armpx", "crmpx", "armsx", "crmsx", "win2000", "win 2000", "windows 2000",
            "win98", "win 98", "windows 98"
        ).any { vmHintLower.contains(it) }

        val hyperVFlags = if (vm.architecture == ARCH_X86_64 &&
            vm.osFamily.equals("Windows", ignoreCase = true) &&
            vm.hyperVEnlightenments &&
            !isPreVistaWindows &&
            !safeExtraCpuFlags.contains("hv-time") &&
            !safeExtraCpuFlags.contains("hv_time")
        ) {
            "hv-relaxed,hv-spinlocks=0x1fff,hv-vapic,hv-time,hv-vpindex,hv-synic,hv-stimer,hv-frequencies,hv-tlbflush,hv-ipi,hv-vendor-id=SnapVM"
        } else {
            ""
        }
        val cpuArg = buildList {
            add(resolvedBaseCpu)
            val seenKeys = linkedSetOf<String>()
            listOf(arm64FastFlag, x86ToArm64JitFlags, safeExtraCpuFlags, hyperVFlags)
                .filter { it.isNotEmpty() }
                .flatMap { it.split(",") }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { token ->
                    val key = token.substringBefore('=').lowercase()
                    if (seenKeys.add(key)) {
                        add(token)
                    }
                }
        }.joinToString(",")

        // Resolve effective storage controller up front so legacy IDE on x86_64 selects i440FX (`pc`)
        // and ARM64 EDK2 (which lacks an AHCI/SATA DXE driver) never attaches an invisible `ich9-ahci` disk.
        val preStorageCtrl = when {
            isWindowsArm64 && (
                vm.storageController.isBlank() ||
                    vm.storageController in setOf("virtio-blk", "virtio-scsi", "ahci", "ide")
                ) -> "nvme"
            isArm64 && vm.storageController in setOf("ide", "ahci") -> "virtio-blk"
            else -> vm.storageController.ifBlank { "virtio-blk" }
        }
        val useLegacyPcMachine = (vm.architecture == ARCH_I386) ||
            (vm.architecture == ARCH_X86_64 && preStorageCtrl == "ide")

        when {
            vm.architecture == ARCH_X86_64 && !useLegacyPcMachine -> {
                val q35Opts = StringBuilder("q35")
                if (vm.noHpetOnX86) q35Opts.append(",hpet=off")
                if (usesMemfdBacking) q35Opts.append(",memory-backend=mem0")
                args.add("-machine")
                args.add(q35Opts.toString())
                args.add("-cpu")
                args.add(cpuArg)
                if (vm.nativeSpeedMode && !vm.customCliFlags.contains("ICH9-LPC.disable_s3")) {
                    args.add("-global")
                    args.add("ICH9-LPC.disable_s3=1")
                }
            }
            useLegacyPcMachine -> {
                val pcOpts = StringBuilder("pc")
                if (vm.noHpetOnX86) pcOpts.append(",hpet=off")
                if (usesMemfdBacking) pcOpts.append(",memory-backend=mem0")
                args.add("-machine")
                args.add(pcOpts.toString())
                args.add("-cpu")
                args.add(cpuArg)
                if (vm.nativeSpeedMode && !vm.customCliFlags.contains("PIIX4_PM.disable_s3")) {
                    args.add("-global")
                    args.add("PIIX4_PM.disable_s3=1")
                }
            }
            else -> {
                val gic = when {
                    isWindowsArm64 -> 3
                    vm.experimentalGicV5 -> 5
                    else -> vm.gicVersion.coerceIn(2, 3)
                }
                val virtOpts = StringBuilder("virt,gic-version=$gic,highmem=on")
                if (gic == 3 && !isWindowsArm64) {
                    virtOpts.append(",its=on")
                }
                if (!isWindowsArm64 && (vm.bootloaderMode == "UEFI_EDK2" ||
                    vm.bootloaderMode == "UEFI_QUBE_EDK2" ||
                    vm.bootloaderMode == "UEFI_EDK2_SECURE" ||
                    vm.osFamily.equals("Windows", ignoreCase = true))
                ) {
                    virtOpts.append(",acpi=on")
                }
                if (usesMemfdBacking) {
                    virtOpts.append(",memory-backend=mem0")
                }
                args.add(if (isWindowsArm64) "-M" else "-machine")
                args.add(virtOpts.toString())
                args.add("-cpu")
                args.add(cpuArg)
            }
        }

        // Inject real Qualcomm Snapdragon ARM PC SMBIOS Type 1 & Type 4 tables for Windows on ARM
        if (snapdragonProfile != null && !vm.customCliFlags.contains("-smbios")) {
            args.add("-smbios")
            args.add("type=1,manufacturer=Qualcomm,product=${snapdragonProfile.product},version=SnapVM")
            args.add("-smbios")
            args.add(
                "type=4,manufacturer=Qualcomm Technologies Inc,version=${snapdragonProfile.cpuVersion},max-speed=${snapdragonProfile.maxSpeedMhz},current-speed=${snapdragonProfile.currentSpeedMhz}"
            )
        }

        val cores = vm.cpuCores.coerceAtLeast(1)
        args.add("-smp")
        args.add("$cores,sockets=1,cores=$cores,threads=1")

        args.add("-m")
        args.add("${safeRamMb}M")

        if (vm.ramPreallocEnabled) {
            args.add("-mem-prealloc")
        }

        if (usesMemfdBacking) {
            args.add("-object")
            args.add("memory-backend-memfd,id=mem0,size=${safeRamMb}M")
        }

        // BIOS / UEFI / QBoot / U-Boot / OpenCore Bootloader Firmware
        // On ARM64 with nativeSpeedMode, boot EDK2 directly in RAM via `-bios` (EmuVariableFvbRuntimeDxe)
        // to avoid 128 MiB (64 MiB code + 64 MiB vars) of slow emulated CFI NOR flash MMIO block erases
        // and synchronous fdatasync() stalls during UEFI boot.
        if (!uefiBiosPath.isNullOrBlank() && !vm.biosFirmwareOption.equals("NONE", ignoreCase = true)) {
            val codeFile = File(uefiBiosPath)
            val varsFile = uefiVarsPath?.let { File(it) }
            val forceNvramPflash = vm.bootloaderMode == "UEFI_EDK2_NVRAM"
            val canUseArm64Pflash = isArm64 &&
                (forceNvramPflash || isWindowsArm64 || !vm.nativeSpeedMode) &&
                varsFile != null &&
                codeFile.exists() &&
                varsFile.exists()
            val canUseX86Pflash = isX86Family &&
                !vm.bootloaderMode.startsWith("SEABIOS_") &&
                vm.bootloaderMode !in setOf("QBOOT_FAST", "LINUXBOOT_DMA", "MULTIBOOT_DMA", "PVH_DIRECT") &&
                varsFile != null &&
                codeFile.exists() && codeFile.length() in setOf(2_097_152L, 3_653_632L, 4_194_304L) &&
                varsFile.exists() && varsFile.length() == 540_672L
            if (canUseArm64Pflash || canUseX86Pflash) {
                val unit0 = if (isX86Family) "unit=0," else ""
                val unit1 = if (isX86Family) "unit=1," else ""
                args.add("-drive")
                args.add("if=pflash,format=raw,${unit0}readonly=on,file=${escapeQemuOpt(uefiBiosPath)}")
                args.add("-drive")
                args.add("if=pflash,format=raw,${unit1}file=${escapeQemuOpt(varsFile.absolutePath)}")
            } else {
                args.add("-bios")
                args.add(uefiBiosPath)
            }
        }

        // Bootloader Boot Order & Interactive Boot Menu
        val safeBootOrder = if (vm.bootloaderMode == "PXE_NETWORK_BOOT") {
            "ncd"
        } else {
            vm.bootOrder.ifBlank { "dc" }.lowercase()
        }
        val isLegacyBiosMode = vm.bootloaderMode.startsWith("SEABIOS_") ||
            vm.bootloaderMode in setOf("QBOOT_FAST", "LINUXBOOT_DMA", "MULTIBOOT_DMA", "PVH_DIRECT", "PXE_NETWORK_BOOT")
        if (vm.nativeSpeedMode &&
            !isLegacyBiosMode &&
            !isPreVistaWindows &&
            vm.hidDeviceMode != "PS2_LEGACY" &&
            !vm.customCliFlags.contains("-nodefaults")
        ) {
            args.add("-nodefaults")
        }
        val splashPath = vm.bootSplashImagePath?.trim()?.takeIf { it.isNotEmpty() }
        val splashSuffix = if (splashPath != null) ",splash=${escapeQemuOpt(splashPath)}" else ""
        if (isX86Family || isLegacyBiosMode) {
            args.add("-boot")
            val splashTimeMs = if (vm.bootloaderMode.startsWith("UEFI", ignoreCase = true) || splashPath != null) 5000 else 3000
            args.add(
                if (vm.bootMenuEnabled) "order=$safeBootOrder,menu=on,splash-time=$splashTimeMs$splashSuffix"
                else "order=$safeBootOrder$splashSuffix"
            )
        } else if (safeBootOrder != "dc" || vm.bootMenuEnabled || splashPath != null) {
            args.add("-boot")
            args.add(
                if (vm.bootMenuEnabled) "order=$safeBootOrder,menu=on,splash-time=5000$splashSuffix"
                else "order=$safeBootOrder$splashSuffix"
            )
        }
        val shimPath = vm.arm64ShimPath?.trim()?.takeIf { it.isNotEmpty() }
        if (isArm64 && shimPath != null) {
            args.add("-shim")
            args.add(shimPath)
        }

        // Direct Linux Kernel Bootloader (-kernel / -initrd / -dtb / -append)
        if (!kernelPath.isNullOrBlank()) {
            args.add("-kernel")
            args.add(kernelPath)
            if (!initrdPath.isNullOrBlank()) {
                args.add("-initrd")
                args.add(initrdPath)
            }
            if (!dtbPath.isNullOrBlank()) {
                args.add("-dtb")
                args.add(dtbPath)
            }
            if (vm.kernelCmdline.isNotBlank()) {
                args.add("-append")
                args.add(vm.kernelCmdline.trim())
            }
        }

        // OpenCore macOS Darwin SMBIOS baseline if not explicitly overridden
        if (vm.bootloaderMode == "OPENCORE_EFI" && isX86Family && !vm.customCliFlags.contains("-smbios")) {
            args.add("-smbios")
            args.add("type=2")
        }

        // Dedicated Asynchronous I/O Thread for zero-lock block/SCSI data-plane throughput
        if (vm.ioThreadEnabled) {
            args.add("-object")
            args.add("iothread,id=iothread0")
        }

        // USB Controller (must be created BEFORE usb-storage / usb-audio / usb-tablet / usb-kbd devices)
        // Windows 7 / Vista / 2008 / XP lack inbox USB 3.0 xHCI drivers (`qemu-xhci`), which breaks
        // `usb-tablet` and forces relative PS/2 cursor drift. Automatically route default `qemu-xhci` to
        // `piix3-usb-uhci` unless the user explicitly selected `nec-usb-xhci`, `usb-ehci`, `pci-ohci`, or `none`.
        val isLegacyWindowsX86 = isX86Family && vm.osFamily.equals("Windows", ignoreCase = true) &&
            (isPreVistaWindows || listOf("win7", "win 7", "windows 7", "windows7", "vista", "server 2008", "2008")
                .any { vmHintLower.contains(it) })
        val effectiveUsbController = when {
            isWindowsArm64 -> "qemu-xhci" // Windows 11 ARM64 uses in-box usbxhci.sys for USB CD-ROM + keyboard + mouse
            !vm.usbXhciEnabled && vm.usbController == "qemu-xhci" -> "none"
            isLegacyWindowsX86 && vm.usbController == "qemu-xhci" -> "piix3-usb-uhci"
            isArm64 && vm.usbController in setOf("piix3-usb-uhci", "vt82c686b-usb-uhci") -> "qemu-xhci"
            else -> vm.usbController.ifBlank { "qemu-xhci" }
        }
        val usbBusName: String? = when (effectiveUsbController) {
            "qemu-xhci" -> {
                args.add("-device")
                args.add("qemu-xhci,id=xhci")
                "xhci.0"
            }
            "nec-usb-xhci" -> {
                args.add("-device")
                args.add("nec-usb-xhci,id=xhci")
                "xhci.0"
            }
            "usb-ehci" -> {
                args.add("-device")
                args.add("usb-ehci,id=ehci")
                "ehci.0"
            }
            "piix3-usb-uhci" -> {
                args.add("-device")
                args.add("piix3-usb-uhci,id=uhci")
                "uhci.0"
            }
            "vt82c686b-usb-uhci" -> {
                args.add("-device")
                args.add("vt82c686b-usb-uhci,id=uhci")
                "uhci.0"
            }
            "pci-ohci" -> {
                args.add("-device")
                args.add("pci-ohci,id=ohci")
                "ohci.0"
            }
            else -> null
        }

        // SCSI Controller for CD-ROM ISO drives (supports QMP blockdev-change-medium hot-swap via id=scsi_cdrom0)
        args.add("-device")
        val scsiBuilder = StringBuilder("virtio-scsi-pci,id=scsi0")
        if (vm.ioThreadEnabled) {
            scsiBuilder.append(",iothread=iothread0")
        }
        if (vm.virtioMultiQueue && cores > 1) {
            scsiBuilder.append(",num_queues=${cores.coerceAtMost(4)}")
        }
        args.add(scsiBuilder.toString())

        val safeCacheMode = vm.diskCacheMode.ifBlank { "writeback" }.lowercase()
        val safeAioMode = vm.diskAioMode.ifBlank { "threads" }.lowercase()

        // Primary Disk Image or Boot ISO with selectable Storage I/O Controller
        // Windows 11 ARM64 ships with in-box NVMe (stornvme.sys) but NOT VirtIO-Blk (viostor.sys),
        // so automatically upgrade default virtio-blk to nvme for Windows ARM64 VMs.
        val effectiveStorageCtrl = when {
            preStorageCtrl == "usb-storage" && usbBusName == null -> "virtio-blk"
            else -> preStorageCtrl
        }

        // Pre-instantiate selected classic SCSI, SATA/AHCI, or SDHCI HBA controllers so both HDD & CD-ROM can bind cleanly
        when (effectiveStorageCtrl) {
            "ahci" -> {
                args.add("-device")
                args.add("ich9-ahci,id=ahci0")
            }
            "pvscsi" -> {
                args.add("-device")
                args.add("pvscsi,id=pvscsi0")
            }
            "lsi-scsi" -> {
                args.add("-device")
                args.add("lsi53c895a,id=lsi0")
            }
            "lsi53c810" -> {
                args.add("-device")
                args.add("lsi53c810,id=lsi810")
            }
            "megasas" -> {
                args.add("-device")
                args.add("megasas,id=mega0")
            }
            "megasas-gen2" -> {
                args.add("-device")
                args.add("megasas-gen2,id=mega0")
            }
            "am53c974" -> {
                args.add("-device")
                args.add("am53c974,id=amdscsi0")
            }
            "dc390" -> {
                args.add("-device")
                args.add("dc390,id=dcscsi0")
            }
            "ufs" -> {
                args.add("-device")
                args.add("ufs,id=ufs0")
            }
            "sdhci-pci" -> {
                args.add("-device")
                args.add("sdhci-pci,id=sdhci0")
            }
        }

        val cdBootIdx = if (safeBootOrder.startsWith("d")) 1 else 2
        val diskBootIdx = if (safeBootOrder.startsWith("d")) 2 else 1
        val remoteIsoJsonSpec = vm.remoteIsoUrl
            ?.takeIf { RemoteHttpIsoValidator.isValidHttpOrHttpsUrl(it) }
            ?.let { RemoteHttpIsoValidator.buildQemuJsonBlockSpec(it) }
        val effectivePrimaryPath = if (primaryImagePath.isBlank() && remoteIsoJsonSpec != null) {
            remoteIsoJsonSpec
        } else {
            primaryImagePath
        }
        val effectivePrimaryFormat = if (primaryImagePath.isBlank() && remoteIsoJsonSpec != null) {
            "ISO"
        } else {
            vm.primaryImageFormat
        }
        val primaryIsIso = effectivePrimaryPath.isNotBlank() && effectivePrimaryFormat.equals("ISO", ignoreCase = true)

        if (effectivePrimaryPath.isNotBlank()) {
            val safePrimaryPath = escapeQemuOpt(effectivePrimaryPath)
            when (effectivePrimaryFormat.uppercase()) {
                "ISO" -> {
                    args.add("-drive")
                    args.add("file=$safePrimaryPath,media=cdrom,readonly=on,if=none,id=cd0")
                    args.add("-device")
                    when {
                        isWindowsArm64 && usbBusName != null ->
                            args.add("usb-storage,drive=cd0,bus=$usbBusName,removable=on,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "ahci" ->
                            args.add("ide-cd,drive=cd0,bus=ahci0.0,bootindex=$cdBootIdx")
                        isX86Family && effectiveStorageCtrl == "ide" ->
                            args.add("ide-cd,drive=cd0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "pvscsi" ->
                            args.add("scsi-cd,drive=cd0,bus=pvscsi0.0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "lsi-scsi" ->
                            args.add("scsi-cd,drive=cd0,bus=lsi0.0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "lsi53c810" ->
                            args.add("scsi-cd,drive=cd0,bus=lsi810.0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl in setOf("megasas", "megasas-gen2") ->
                            args.add("scsi-cd,drive=cd0,bus=mega0.0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "am53c974" ->
                            args.add("scsi-cd,drive=cd0,bus=amdscsi0.0,bootindex=$cdBootIdx")
                        effectiveStorageCtrl == "dc390" ->
                            args.add("scsi-cd,drive=cd0,bus=dcscsi0.0,bootindex=$cdBootIdx")
                        else ->
                            args.add("scsi-cd,drive=cd0,bus=scsi0.0,bootindex=$cdBootIdx")
                    }
                }
                else -> {
                    val fmt = when (vm.primaryImageFormat.uppercase()) {
                        "QCOW2" -> "qcow2"
                        "VMDK" -> "vmdk"
                        "VHDX" -> "vhdx"
                        "VHD", "VPC" -> "vpc"
                        "VDI" -> "vdi"
                        else -> "raw"
                    }
                    val trimSuffix = if (vm.fastTrimDiscard) ",discard=unmap,detect-zeroes=unmap" else ""
                    val qcow2CacheSuffix = if (fmt == "qcow2") {
                        resolveQcow2CacheOpts(vm, availableHostRamMb)
                    } else {
                        ""
                    }
                    // Stability Lock: when QCOW2 L2/refcount caching is active, force writeback + threads
                    // (never cache=none or aio=native) so Android VFS/SAF FDs stay crash-proof.
                    val effectiveDriveCache = if (fmt == "qcow2" && qcow2CacheSuffix.isNotEmpty()) {
                        "writeback"
                    } else {
                        safeCacheMode
                    }
                    val effectiveDriveAio = if (fmt == "qcow2" && qcow2CacheSuffix.isNotEmpty()) {
                        "threads"
                    } else {
                        safeAioMode
                    }
                    val usesLuksSecret = fmt == "qcow2" && vm.luksEncrypted && !luksPassphrase.isNullOrBlank()
                    if (usesLuksSecret) {
                        args.add("-object")
                        args.add("secret,id=disksec0,data=${escapeQemuOpt(luksPassphrase!!)}")
                    }
                    val luksSuffix = if (usesLuksSecret) ",encrypt.key-secret=disksec0" else ""
                    args.add("-drive")
                    if (isWindowsArm64 && effectiveStorageCtrl == "nvme") {
                        args.add("file=$safePrimaryPath,if=none,id=nvme0,format=$fmt,cache=$effectiveDriveCache,aio=$effectiveDriveAio$trimSuffix$qcow2CacheSuffix$luksSuffix")
                    } else {
                        args.add("file=$safePrimaryPath,format=$fmt,if=none,id=drive0,cache=$effectiveDriveCache,aio=$effectiveDriveAio$trimSuffix$qcow2CacheSuffix$luksSuffix")
                    }

                    when (effectiveStorageCtrl) {
                        "nvme" -> {
                            if (isWindowsArm64) {
                                args.add("-device")
                                args.add("nvme,drive=nvme0,serial=SNAPVM01")
                            } else {
                                args.add("-device")
                                args.add("nvme,serial=SNAPVMNVME01,id=nvme0")
                                args.add("-device")
                                args.add("nvme-ns,drive=drive0,bus=nvme0,bootindex=$diskBootIdx")
                            }
                        }
                        "ufs" -> {
                            args.add("-device")
                            val wbOpt = if (vm.ufsWriteBoosterEnabled) ",write-booster=on" else ""
                            val hidOpt = if (vm.ufsHidEnabled) ",hid=on" else ""
                            args.add("ufs-lu,drive=drive0,bus=ufs0,lun=0$wbOpt$hidOpt")
                        }
                        "virtio-scsi" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=scsi0.0,bootindex=$diskBootIdx")
                        }
                        "pvscsi" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=pvscsi0.0,bootindex=$diskBootIdx")
                        }
                        "lsi-scsi" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=lsi0.0,bootindex=$diskBootIdx")
                        }
                        "lsi53c810" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=lsi810.0,bootindex=$diskBootIdx")
                        }
                        "megasas", "megasas-gen2" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=mega0.0,bootindex=$diskBootIdx")
                        }
                        "am53c974" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=amdscsi0.0,bootindex=$diskBootIdx")
                        }
                        "dc390" -> {
                            args.add("-device")
                            args.add("scsi-hd,drive=drive0,bus=dcscsi0.0,bootindex=$diskBootIdx")
                        }
                        "sdhci-pci" -> {
                            args.add("-device")
                            args.add("sd-card,drive=drive0,bootindex=$diskBootIdx")
                        }
                        "ahci" -> {
                            args.add("-device")
                            args.add("ide-hd,drive=drive0,bus=ahci0.0,bootindex=$diskBootIdx")
                        }
                        "ide" -> {
                            args.add("-device")
                            args.add("ide-hd,drive=drive0,bootindex=$diskBootIdx")
                        }
                        "usb-storage" -> {
                            args.add("-device")
                            args.add("usb-storage,drive=drive0,bus=$usbBusName,bootindex=$diskBootIdx")
                        }
                        else -> { // virtio-blk
                            args.add("-device")
                            val blkBuilder = StringBuilder("virtio-blk-pci,drive=drive0,bootindex=$diskBootIdx")
                            if (vm.ioThreadEnabled) blkBuilder.append(",iothread=iothread0")
                            if (vm.virtioMultiQueue && cores > 1) blkBuilder.append(",num-queues=${cores.coerceAtMost(4)}")
                            args.add(blkBuilder.toString())
                        }
                    }
                }
            }
        }

        // Secondary / Bootable Hot-Swappable CD-ROM Drive (id=cdrom0, QMP device id=scsi_cdrom0)
        // Automatically matches SATA/AHCI, Legacy IDE, Classic SCSI, or USB for Windows ARM64 so older OS
        // installers (Win7/Vista/XP/2000/NT) always see the installer CD-ROM without missing VirtIO drivers.
        val secondaryCdBootIdx = if (primaryIsIso) 3 else cdBootIdx
        fun appendCdrom0DeviceArg(includeBootIndex: Boolean) {
            val bootIdxSuffix = if (includeBootIndex) ",bootindex=$secondaryCdBootIdx" else ""
            args.add("-device")
            when {
                isWindowsArm64 && usbBusName != null ->
                    args.add("usb-storage,drive=cdrom0,bus=$usbBusName,removable=on$bootIdxSuffix")
                effectiveStorageCtrl == "ahci" ->
                    args.add("ide-cd,drive=cdrom0,bus=ahci0.1,id=scsi_cdrom0$bootIdxSuffix")
                isX86Family && effectiveStorageCtrl == "ide" ->
                    args.add("ide-cd,drive=cdrom0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl == "pvscsi" ->
                    args.add("scsi-cd,drive=cdrom0,bus=pvscsi0.0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl == "lsi-scsi" ->
                    args.add("scsi-cd,drive=cdrom0,bus=lsi0.0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl == "lsi53c810" ->
                    args.add("scsi-cd,drive=cdrom0,bus=lsi810.0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl in setOf("megasas", "megasas-gen2") ->
                    args.add("scsi-cd,drive=cdrom0,bus=mega0.0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl == "am53c974" ->
                    args.add("scsi-cd,drive=cdrom0,bus=amdscsi0.0,id=scsi_cdrom0$bootIdxSuffix")
                effectiveStorageCtrl == "dc390" ->
                    args.add("scsi-cd,drive=cdrom0,bus=dcscsi0.0,id=scsi_cdrom0$bootIdxSuffix")
                else ->
                    args.add("scsi-cd,drive=cdrom0,bus=scsi0.0,id=scsi_cdrom0$bootIdxSuffix")
            }
        }
        val effectiveSecondaryIso = driverIsoPath?.takeIf { it.isNotBlank() }
            ?: if (primaryImagePath.isNotBlank()) remoteIsoJsonSpec else null
        if (!effectiveSecondaryIso.isNullOrBlank()) {
            val cdDriveId = if (isWindowsArm64) "cd0" else "cdrom0"
            args.add("-drive")
            args.add("file=${escapeQemuOpt(effectiveSecondaryIso)},if=none,id=$cdDriveId,media=cdrom,readonly=on")
            if (isWindowsArm64 && usbBusName != null) {
                args.add("-device")
                args.add("usb-storage,bus=$usbBusName,drive=$cdDriveId")
            } else {
                appendCdrom0DeviceArg(includeBootIndex = true)
            }
        } else if (!(isWindowsArm64 && primaryIsIso)) {
            args.add("-drive")
            args.add("media=cdrom,if=none,id=cdrom0")
            appendCdrom0DeviceArg(includeBootIndex = false)
        }

        // Auto-mount Windows Unattended Setup ISO & Linux Cloud-Init `cidata` ISO when generated
        val unattendPath = vm.unattendedIsoPath?.takeIf { it.isNotBlank() }
        if (unattendPath != null) {
            args.add("-drive")
            args.add("file=${escapeQemuOpt(unattendPath)},if=none,id=unattend_cd0,media=cdrom,readonly=on")
            args.add("-device")
            if (usbBusName != null) {
                args.add("usb-storage,bus=$usbBusName,drive=unattend_cd0,removable=on")
            } else if (isX86Family && effectiveStorageCtrl == "ide") {
                args.add("ide-cd,drive=unattend_cd0")
            } else {
                args.add("scsi-cd,drive=unattend_cd0,bus=scsi0.0")
            }
        }
        val cloudInitPath = vm.cloudInitIsoPath?.takeIf { it.isNotBlank() }
        if (cloudInitPath != null) {
            args.add("-drive")
            args.add("file=${escapeQemuOpt(cloudInitPath)},if=none,id=cidata0,media=cdrom,readonly=on")
            args.add("-device")
            if (isWindowsArm64 && usbBusName != null) {
                args.add("usb-storage,bus=$usbBusName,drive=cidata0,removable=on")
            } else if (isX86Family && effectiveStorageCtrl == "ide") {
                args.add("ide-cd,drive=cidata0")
            } else {
                args.add("scsi-cd,drive=cidata0,bus=scsi0.0")
            }
        }

        // Optional NFS Network Disk mount (`nfs://host/export/image.img`)
        val nfsUrl = vm.nfsDiskUrl?.trim()?.takeIf { it.startsWith("nfs://", ignoreCase = true) }
        if (nfsUrl != null) {
            args.add("-drive")
            args.add("file=${escapeQemuOpt(nfsUrl)},if=none,id=nfs0,format=raw,cache=writeback,aio=threads")
            args.add("-device")
            args.add("virtio-blk-pci,drive=nfs0")
        }

        // Virtual Graphics Adapter & 3D Acceleration Pipeline (Crash-Proof Architecture Matching)
        // CRITICAL for Windows 11 ARM64: Windows bootmgfw.efi / winload.efi / BasicDisplay.sys CANNOT
        // flush frames to virtio-gpu-pci after UEFI ExitBootServices() (causes permanent freeze on the
        // TianoCore splash screen). Always use linear framebuffer `ramfb` for Windows ARM64 VMs unless
        // another explicitly compatible card (e.g. bochs-display) was chosen.
        val (xres, yres) = parseResolution(vm.displayResolution)
        val requestedVga = vm.vgaCard.ifBlank { if (isWindowsArm64) "ramfb" else if (isArm64) "virtio-gpu-pci" else "virtio-vga" }
        val isAero3dActive = vm.enable3dAcceleration || vm.gpuAccelMode == "AERO_WDDM_3D"
        val isVirgl3dProfile = (isWindowsArm64 && vm.virglOpenGlEs) || isExplicitVirglCard ||
            (effectiveSupportsEglGl && (effectiveGpuMode == "VIRGL_HOST_BLOBS" || effectiveGpuMode == "VULKAN_VENUS"))
        val isVenusToggleActive = effectiveGpuMode == "VULKAN_VENUS"
        val isHostBlobsActive = effectiveGpuMode == "VIRGL_HOST_BLOBS"
        val gpuMaxOutputs = vm.virtualDisplayCount.coerceIn(1, 2)
        val multiOutOpt = if (gpuMaxOutputs > 1) ",max_outputs=$gpuMaxOutputs" else ""
        val nativeContextOpt = if (vm.nativeContextGpuEnabled) ",drm-native-context=on" else ""
        var emittedEglHeadlessDisplay = false

        if (isVirgl3dProfile) {
            // Always pass `-vga none` for VirGL / HostBlobs / Venus / Rutabaga 3D profiles so no secondary VGA scanout conflicts
            args.add("-vga")
            args.add("none")
            when {
                requestedVga == "virtio-gpu-rutabaga" || effectiveGpuMode == "RUTABAGA_VULKAN" -> {
                    args.add("-device")
                    args.add("virtio-gpu-rutabaga,gfxstream-vulkan=on,cross-domain=on,wsi=headless,xres=$xres,yres=$yres")
                }
                else -> {
                    val useVgaGlDevice = isX86Family && (requestedVga == "virtio-vga-gl" || requestedVga == "virtio-vga-venus")
                    val glDeviceBase = if (useVgaGlDevice) "virtio-vga-gl" else "virtio-gpu-gl-pci"
                    val glDeviceArg = when {
                        isVenusToggleActive ->
                            "$glDeviceBase,id=gpu0,hostmem=2G,blob=true,venus=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres"
                        isHostBlobsActive ->
                            "$glDeviceBase,id=gpu0,hostmem=2G,blob=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres"
                        vm.nativeContextGpuEnabled ->
                            "$glDeviceBase,id=gpu0,hostmem=2G,blob=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres"
                        else ->
                            "$glDeviceBase,id=gpu0$multiOutOpt,xres=$xres,yres=$yres"
                    }
                    args.add("-device")
                    args.add(glDeviceArg)
                }
            }
            args.add("-display")
            args.add("egl-headless,gl=on")
            emittedEglHeadlessDisplay = true
        } else if (usesHardwareGlInQemu && !isWindowsArm64) {
            args.add("-vga")
            args.add("none")
            when {
                isX86Family && (requestedVga == "virtio-vga-gl" || requestedVga == "virtio-vga-venus") -> {
                    val vgaGlArg = when {
                        isVenusToggleActive ->
                            "virtio-vga-gl,id=gpu0,hostmem=2G,blob=true,venus=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres"
                        isHostBlobsActive || vm.nativeContextGpuEnabled ->
                            "virtio-vga-gl,id=gpu0,hostmem=2G,blob=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres"
                        else ->
                            "virtio-vga-gl,id=gpu0$multiOutOpt,xres=$xres,yres=$yres"
                    }
                    args.add("-device")
                    args.add(vgaGlArg)
                }
                requestedVga == "virtio-gpu-rutabaga" || effectiveGpuMode == "RUTABAGA_VULKAN" -> {
                    args.add("-device")
                    args.add("virtio-gpu-rutabaga,gfxstream-vulkan=on,cross-domain=on,wsi=headless,xres=$xres,yres=$yres")
                }
                isVenusToggleActive -> {
                    args.add("-device")
                    args.add("virtio-gpu-gl-pci,id=gpu0,hostmem=2G,blob=true,venus=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres")
                }
                isHostBlobsActive || vm.nativeContextGpuEnabled -> {
                    args.add("-device")
                    args.add("virtio-gpu-gl-pci,id=gpu0,hostmem=2G,blob=true$nativeContextOpt$multiOutOpt,xres=$xres,yres=$yres")
                }
                else -> {
                    args.add("-device")
                    args.add("virtio-gpu-gl-pci,id=gpu0$multiOutOpt,xres=$xres,yres=$yres")
                }
            }
            args.add("-display")
            args.add("egl-headless,gl=on")
            emittedEglHeadlessDisplay = true
        } else if (vm.vGpuEnabled) {
            val safeCard = when {
                isWindowsArm64 && requestedVga != "bochs-display" -> "ramfb"
                isArm64 && requestedVga in setOf(
                    "std", "cirrus-vga", "vmware-svga", "qxl-vga", "qxl",
                    "virtio-vga", "virtio-vga-gl", "virtio-vga-venus",
                    "ati-vga", "ati-rage128", "ati-rv100", "secondary-vga"
                ) -> "virtio-gpu-pci"
                else -> requestedVga
            }
            // Prevent x86 Q35/PC from attaching a second default `-vga std` device on PCI 00:02.0
            // alongside any `-device` GPU (vmware-svga, qxl-vga, virtio-vga, cirrus-vga, ati-vga, etc.),
            // which otherwise pushes the GPU to PCI 00:04.0 and causes Windows Device Manager Code 43.
            if (isX86Family && safeCard != "std") {
                args.add("-vga")
                args.add("none")
            }
            when (safeCard) {
                "virtio-gpu-pci", "virtio-gpu-gl-venus", "virtio-gpu-rutabaga" -> {
                    args.add("-device")
                    args.add("virtio-gpu-pci,edid=on,max_outputs=$gpuMaxOutputs,xres=$xres,yres=$yres")
                }
                "virtio-vga", "virtio-vga-venus" -> {
                    args.add("-device")
                    args.add("virtio-vga,edid=on,max_outputs=$gpuMaxOutputs,xres=$xres,yres=$yres")
                }
                "ramfb" -> {
                    args.add("-device")
                    args.add("ramfb")
                }
                "bochs-display" -> {
                    args.add("-device")
                    args.add("bochs-display")
                }
                "secondary-vga" -> {
                    args.add("-device")
                    args.add("secondary-vga,edid=on,xres=$xres,yres=$yres")
                }
                "intel-hd-graphics" -> {
                    args.add("-device")
                    if (isX86Family && !vm.bootloaderMode.startsWith("UEFI")) {
                        // Legacy BIOS (Win7/Vista/XP): VGA-compatible PCI display with 64-128MB VRAM + EDID
                        args.add("VGA,vgamem_mb=${if (isAero3dActive) 128 else 64},edid=on,xres=$xres,yres=$yres")
                    } else if (isX86Family) {
                        args.add("bochs-display,edid=on,xres=$xres,yres=$yres")
                    } else {
                        args.add("virtio-gpu-pci,edid=on,max_outputs=1,xres=$xres,yres=$yres")
                    }
                }
                "intel-gvt-vgpu" -> {
                    args.add("-device")
                    if (isX86Family && usesHardwareGlInQemu) {
                        args.add("virtio-vga-gl,id=gpu0,xres=$xres,yres=$yres")
                    } else if (isX86Family) {
                        args.add("qxl-vga,vgamem_mb=64,ram_size_mb=128,vram_size_mb=128")
                    } else if (usesHardwareGlInQemu) {
                        args.add("virtio-gpu-gl-pci,id=gpu0,xres=$xres,yres=$yres")
                    } else {
                        args.add("virtio-gpu-pci,edid=on,max_outputs=1,xres=$xres,yres=$yres")
                    }
                }
                "vmware-svga" -> {
                    args.add("-device")
                    args.add(if (isAero3dActive) "vmware-svga,vgamem_mb=128" else "vmware-svga")
                }
                "qxl-vga" -> {
                    args.add("-global")
                    args.add("qxl-vga.ram_size_mb=64")
                    args.add("-global")
                    args.add("qxl-vga.vram_size_mb=64")
                    args.add("-global")
                    args.add("qxl-vga.vgamem_mb=64")
                    args.add("-device")
                    args.add(
                        if (isAero3dActive) {
                            "qxl-vga,vgamem_mb=64,ram_size_mb=128,vram_size_mb=128"
                        } else {
                            "qxl-vga,ram_size_mb=64,vram_size_mb=64,vgamem_mb=64"
                        }
                    )
                }
                "qxl" -> {
                    args.add("-device")
                    args.add("qxl,vgamem_mb=64,ram_size_mb=128,vram_size_mb=128")
                }
                "cirrus-vga" -> {
                    args.add("-device")
                    args.add("cirrus-vga")
                }
                "ati-vga" -> {
                    args.add("-device")
                    args.add("ati-vga")
                }
                "ati-rage128" -> {
                    args.add("-device")
                    args.add("ati-vga,model=rage128p")
                }
                "ati-rv100" -> {
                    args.add("-device")
                    args.add("ati-vga,model=rv100")
                }
                "std" -> {
                    args.add("-vga")
                    args.add("std")
                }
                else -> {
                    args.add("-device")
                    args.add("virtio-gpu-pci,xres=$xres,yres=$yres")
                }
            }
        } else {
            if (isArm64) {
                args.add("-device")
                args.add("ramfb")
            } else {
                args.add("-vga")
                args.add("std")
            }
        }

        // Display Backend:
        // - SDL_NATIVE: Full QEMU `-display sdl,gl=on` (Termux-X11 DISPLAY=:0) when `sdl` is supported by the binary;
        //   automatically falls back cleanly to triple-buffered VNC SurfaceView on headless binaries!
        // - SDL2: Hardware-accelerated Android Native SurfaceView (SDL-style direct GPU blit) over local unthrottled RFB
        // - SPICE: Real libspice-server 60Hz (QXL + streaming-video + max-refresh-rate=60) paired with live in-app VNC preview
        // - RDP: Live in-app Native SurfaceView + automatic TCP 3389 hostfwd for 60 FPS Windows RDP & Aero Desktop Composition
        // - VNC: Standard RFB server (compatible with in-app renderer + external VNC clients)
        val port = vm.displayPort.coerceIn(5900, 65535)
        val vncIdx = (port - 5900).coerceAtLeast(0)
        val backendUpper = vm.displayBackend.uppercase()
        val useNativeSdlGl = backendUpper == DISPLAY_SDL_NATIVE && qemuCapabilities.supportsNativeSdl

        if (useNativeSdlGl) {
            // Replace any earlier egl-headless display arg so QEMU uses SDL+GL directly on Termux-X11
            val eglIdx = args.indexOf("egl-headless,gl=on")
            if (eglIdx > 0 && args[eglIdx - 1] == "-display") {
                args[eglIdx] = "sdl,gl=on"
            } else {
                args.add("-display")
                args.add("sdl,gl=on")
            }
            emittedEglHeadlessDisplay = true
        } else if (usesHardwareGlInQemu && !emittedEglHeadlessDisplay) {
            args.add("-display")
            args.add("egl-headless,gl=on")
        }

        if (backendUpper == DISPLAY_SPICE) {
            val spicePort = spicePortForDisplayPort(port)
            args.add("-spice")
            args.add("port=$spicePort,addr=127.0.0.1,disable-ticketing=on,image-compression=off,streaming-video=all,playback-compression=off,max-refresh-rate=60")
        }

        val useUnixVnc = !lanVncBindAll && vm.useUnixSocketVnc && !vncUnixSocketPath.isNullOrBlank()
        val vncTarget = when {
            lanVncBindAll -> "0.0.0.0:$vncIdx"
            useUnixVnc -> "unix:${escapeQemuOpt(vncUnixSocketPath!!)}"
            else -> "127.0.0.1:$vncIdx"
        }
        val vncOptions = when {
            lanVncBindAll -> "$vncTarget,password=on,share=force-shared"
            backendUpper == DISPLAY_SDL2 || (backendUpper == DISPLAY_SDL_NATIVE && !useNativeSdlGl) ->
                "$vncTarget,share=force-shared,non-adaptive=on"
            backendUpper == DISPLAY_SPICE || backendUpper == DISPLAY_RDP ->
                "$vncTarget,share=force-shared"
            useUnixVnc ->
                "$vncTarget,share=force-shared,non-adaptive=on"
            else ->
                vncTarget
        }
        args.add("-vnc")
        args.add(vncOptions)
        if (!qemuShareDirPath.isNullOrBlank() && File(qemuShareDirPath, "keymaps/en-us").exists()) {
            args.add("-k")
            args.add("en-us")
        }

        // Emulated Network Interface (-netdev user,id=net0 + selectable NIC model with bundled EFI/PXE ROMs)
        // Explicitly enable IPv4 DHCP/NAT/DNS (10.0.2.0/24, gw=10.0.2.2, dns=10.0.2.3) and disable
        // SLIRP IPv6 SLAAC/DHCPv6 (`ipv6=off`) so Windows 7/10/11 never stalls on unreachable IPv6
        // DNS (fec0::3) or marks Ethernet as "No Internet access" in NCSI.
        if (vm.ethernetEnabled) {
            val netdevBuilder = StringBuilder("user,id=net0,ipv4=on,ipv6=off,net=10.0.2.0/24,host=10.0.2.2,dhcpstart=10.0.2.15,dns=10.0.2.3")
            if (vm.networkProfile.equals("AIR_GAPPED", ignoreCase = true)) {
                netdevBuilder.append(",restrict=on")
            }
            if (vm.adBlockDnsEnabled && adBlockDnsPort != null && adBlockDnsPort > 0) {
                netdevBuilder.append(",guestfwd=udp:10.0.2.53:53-tcp:127.0.0.1:$adBlockDnsPort")
            }
            val parsedForwards = parseHostForwardRules(vm.portForwardRules).toMutableList()
            val isWindowsVm = vm.osFamily.equals("Windows", ignoreCase = true) ||
                vm.name.contains("Win", ignoreCase = true)
            if (backendUpper == DISPLAY_RDP && parsedForwards.none { it.endsWith("-:3389") }) {
                val rdpHostPort = rdpHostPortForDisplayPort(port)
                parsedForwards.add("tcp:127.0.0.1:$rdpHostPort-:3389")
            } else if (isWindowsVm && parsedForwards.none { it.endsWith("-:3389") }) {
                parsedForwards.add("tcp::3389-:3389")
            }
            for (rule in parsedForwards) {
                netdevBuilder.append(",hostfwd=").append(rule)
            }
            if (!sharedFolderHostPath.isNullOrBlank() && vm.sharedFolderMode.equals("smb", ignoreCase = true)) {
                netdevBuilder.append(",smb=").append(sharedFolderHostPath)
            }
            args.add("-netdev")
            args.add(netdevBuilder.toString())

            val safeNic = when {
                isArm64 && vm.nicModel in setOf("ne2k_pci", "pcnet", "i82550", "i82557b") -> "virtio-net-pci"
                vm.nicModel == "usb-net" && usbBusName == null -> "virtio-net-pci"
                vm.nicModel in setOf(
                    "virtio-net-pci", "e1000e", "e1000", "e1000-82545em",
                    "rtl8139", "vmxnet3", "i82550", "i82557b", "sungem",
                    "pcnet", "tulip", "ne2k_pci", "usb-net"
                ) -> vm.nicModel
                else -> "virtio-net-pci"
            }
            args.add("-device")
            if (safeNic == "usb-net" && usbBusName != null) {
                args.add("usb-net,netdev=net0,bus=$usbBusName")
            } else {
                // Disable X64 PXE Option ROM loading on ARM64 UEFI so EDK2 doesn't stall with "Image type X64 can't be loaded"
                val romSuffix = if (isArm64 && safeNic != "virtio-net-pci") ",romfile=" else ""
                args.add("$safeNic,netdev=net0$romSuffix")
            }

            if (vm.pcapCaptureEnabled || !pcapOutputPath.isNullOrBlank()) {
                val pcapFile = pcapOutputPath?.takeIf { it.isNotBlank() } ?: "vm_${vm.id}_capture.pcap"
                args.add("-object")
                args.add("filter-dump,id=f0,netdev=net0,file=${escapeQemuOpt(pcapFile)}")
            }
        } else {
            args.add("-nic")
            args.add("none")
        }

        // Virtual VM-to-VM Multicast LAN Switch (`-netdev socket,mcast=230.0.0.1:1234`)
        if (vm.networkProfile.equals("VM_TO_VM_LAN", ignoreCase = true)) {
            args.add("-netdev")
            args.add("socket,id=vmlan0,mcast=230.0.0.1:1234")
            args.add("-device")
            args.add("virtio-net-pci,netdev=vmlan0")
        }

        // Shared Folder via VirtIO-9P (virtfs)
        val effectiveSharePath = when {
            !sharedFolderHostPath.isNullOrBlank() -> sharedFolderHostPath
            !vm.sharedFolderUri.isNullOrBlank() && vm.sharedFolderMode.equals("virtio-9p", ignoreCase = true) ->
                "/storage/emulated/0/Download/SnapVM_Share"
            else -> null
        }
        if (!effectiveSharePath.isNullOrBlank() && vm.sharedFolderMode.equals("virtio-9p", ignoreCase = true)) {
            args.add("-fsdev")
            args.add("local,id=fsdev0,path=${escapeQemuOpt(effectiveSharePath)},security_model=mapped-xattr")
            args.add("-device")
            args.add("virtio-9p-pci,id=fs0,fsdev=fsdev0,mount_tag=hostshare")
        }

        // Virtual Sound Card Hardware with SPICE, PulseAudio (`pa`), and Live Android Stereo Bridge (`wav`)
        val requestedSound = vm.audioDevice.ifBlank { "none" }
        if (requestedSound != "none") {
            val rawBackend = vm.audioBackend.trim().lowercase()
            val safeSoundCard = when {
                isArm64 && requestedSound in setOf("sb16", "gus", "adlib", "cs4231a") -> "ich9-intel-hda"
                requestedSound == "usb-audio" && usbBusName == null -> "virtio-sound-pci"
                else -> requestedSound
            }
            val resolvedAudioBackend = when {
                rawBackend == "spice" && backendUpper == DISPLAY_SPICE -> "spice"
                rawBackend == "pa" && (!qemuCapabilities.probeSucceeded || qemuCapabilities.supportsPulseAudio) -> "pa"
                (rawBackend == "android_live" || rawBackend == "wav") && !audioStreamWavPath.isNullOrBlank() -> "wav"
                rawBackend in SUPPORTED_QEMU_AUDIO_BACKENDS && rawBackend != "android_live" && rawBackend != "wav" && rawBackend != "spice" -> rawBackend
                rawBackend == "spice" && !audioStreamWavPath.isNullOrBlank() -> "wav"
                else -> "none"
            }
            args.add("-audiodev")
            if (resolvedAudioBackend == "wav" && !audioStreamWavPath.isNullOrBlank()) {
                args.add("wav,id=snd0,path=${escapeQemuOpt(audioStreamWavPath)},out.fixed-settings=on,out.frequency=44100,out.channels=2,out.format=s16")
            } else {
                args.add("$resolvedAudioBackend,id=snd0")
            }
            when (safeSoundCard) {
                "virtio-sound-pci", "virtio-sound" -> {
                    args.add("-device")
                    args.add("virtio-sound-pci,audiodev=snd0")
                }
                "intel-hda", "ich9-intel-hda" -> {
                    args.add("-global")
                    args.add("$safeSoundCard.msi=off")
                    args.add("-device")
                    args.add(safeSoundCard)
                    args.add("-device")
                    val hdaCodec = if (safeSoundCard == "ich9-intel-hda" || resolvedAudioBackend in setOf("spice", "pa")) {
                        "hda-duplex"
                    } else if (!audioStreamWavPath.isNullOrBlank()) {
                        "hda-output"
                    } else {
                        "hda-duplex"
                    }
                    args.add("$hdaCodec,audiodev=snd0")
                }
                "hda-micro" -> {
                    args.add("-global")
                    args.add("intel-hda.msi=off")
                    args.add("-device")
                    args.add("intel-hda")
                    args.add("-device")
                    args.add("hda-micro,audiodev=snd0")
                }
                "AC97" -> {
                    args.add("-device")
                    args.add("AC97,audiodev=snd0")
                }
                "es1370" -> {
                    args.add("-device")
                    args.add("es1370,audiodev=snd0")
                }
                "sb16" -> {
                    args.add("-device")
                    args.add("sb16,audiodev=snd0")
                }
                "gus" -> {
                    args.add("-device")
                    args.add("gus,audiodev=snd0")
                }
                "adlib" -> {
                    args.add("-device")
                    args.add("adlib,audiodev=snd0")
                }
                "cs4231a" -> {
                    args.add("-device")
                    args.add("cs4231a,audiodev=snd0")
                }
                "usb-audio" -> {
                    args.add("-device")
                    args.add("usb-audio,audiodev=snd0,bus=$usbBusName")
                }
            }
        }

        // VirtIO Hardware RNG Entropy Device (-device virtio-rng-pci)
        if (vm.virtioRngEnabled) {
            args.add("-object")
            args.add("rng-random,filename=/dev/urandom,id=rng0")
            args.add("-device")
            args.add("virtio-rng-pci,rng=rng0")
        }

        // VirtIO Dynamic Memory Balloon (-device virtio-balloon-pci)
        if (vm.virtioBalloonEnabled) {
            args.add("-device")
            args.add("virtio-balloon-pci")
        }

        // QEMU Guest Agent (QGA) & SPICE vdagent VirtIO Serial Channels (single shared vserial0 bus)
        var emittedVirtioSerial = false
        if (vm.guestAgentEnabled && !guestAgentSocketPath.isNullOrBlank()) {
            args.add("-device")
            args.add("virtio-serial-pci,id=vserial0")
            emittedVirtioSerial = true
            args.add("-chardev")
            args.add("socket,path=$guestAgentSocketPath,server=on,wait=off,id=qga0")
            args.add("-device")
            args.add("virtserialport,chardev=qga0,name=org.qemu.guest_agent.0")
        }

        // SPICE Bidirectional Clipboard / Auto-Resize (vdagent) & USB Redirection (libusbredirparser.so)
        if (backendUpper == DISPLAY_SPICE) {
            if (!emittedVirtioSerial) {
                args.add("-device")
                args.add("virtio-serial-pci,id=vserial0")
                emittedVirtioSerial = true
            }
            args.add("-chardev")
            args.add("spicevmc,id=vdagent,name=vdagent")
            args.add("-device")
            args.add("virtserialport,chardev=vdagent,name=com.redhat.spice.0")
            if (usbBusName != null) {
                args.add("-chardev")
                args.add("spicevmc,name=usbredir,id=usbredirchardev1")
                args.add("-device")
                args.add("usb-redir,chardev=usbredirchardev1,id=usbredirdev1,bus=$usbBusName")
            }
        }

        // HID Input Devices (Keyboard, Absolute Tablet, Relative Mouse, VirtIO HID, PS/2)
        // On Windows ARM64, use pure USB HID (usb-tablet + usb-kbd on qemu-xhci) and omit
        // virtio-keyboard-pci/virtio-tablet-pci so QEMU does not route VNC/QMP key events away
        // from usb-kbd (EDK2 UEFI has UsbKbDxe but no VirtIO input driver).
        val effectiveHidMode = if (isWindowsArm64 && usbBusName != null &&
            (vm.hidDeviceMode == "VIRTIO_AND_USB" || vm.hidDeviceMode == "VIRTIO_ONLY" || vm.hidDeviceMode == "PS2_LEGACY")
        ) {
            "USB_TABLET_KBD"
        } else {
            vm.hidDeviceMode.ifBlank { "VIRTIO_AND_USB" }
        }
        when (effectiveHidMode) {
            "VIRTIO_ONLY" -> {
                args.add("-device")
                args.add("virtio-keyboard-pci")
                args.add("-device")
                args.add("virtio-tablet-pci")
            }
            "VIRTIO_MMIO_ARM64" -> {
                if (isArm64) {
                    args.add("-device")
                    args.add("virtio-keyboard-device")
                    args.add("-device")
                    args.add("virtio-tablet-device")
                } else {
                    args.add("-device")
                    args.add("virtio-keyboard-pci")
                    args.add("-device")
                    args.add("virtio-tablet-pci")
                }
            }
            "USB_TABLET_KBD" -> {
                if (usbBusName != null) {
                    args.add("-device"); args.add("usb-tablet,bus=$usbBusName")
                    args.add("-device"); args.add("usb-kbd,bus=$usbBusName")
                }
            }
            "USB_MOUSE_KBD" -> {
                if (usbBusName != null) {
                    args.add("-device"); args.add("usb-mouse,bus=$usbBusName")
                    args.add("-device"); args.add("usb-kbd,bus=$usbBusName")
                }
            }
            "PS2_LEGACY" -> {
                // Standard PS/2 controller built into PC/Q35; on ARM64 attach virtio-keyboard/tablet fallback
                if (isArm64) {
                    args.add("-device"); args.add("virtio-keyboard-pci")
                    args.add("-device"); args.add("virtio-tablet-pci")
                }
            }
            else -> { // VIRTIO_AND_USB
                if (usbBusName != null) {
                    args.add("-device"); args.add("usb-tablet,bus=$usbBusName")
                    args.add("-device"); args.add("usb-kbd,bus=$usbBusName")
                }
                if (vm.virtioInputEnabled) {
                    args.add("-device"); args.add("virtio-keyboard-pci")
                    args.add("-device"); args.add("virtio-tablet-pci")
                }
            }
        }

        // Optional Guest Crash-Dump Metadata (`vmcoreinfo`) + Kernel Panic / BSOD QMP Detector (`pvpanic-pci`)
        if (vm.vmcoreinfoEnabled) {
            args.add("-device")
            args.add("vmcoreinfo")
            args.add("-device")
            args.add("pvpanic-pci")
        }

        // Host-synchronized RTC Clock (optional driftfix=slew for Windows/Linux clock skew immunity)
        if (vm.rtcHostClock && !vm.customCliFlags.contains("-rtc")) {
            args.add("-rtc")
            args.add(if (vm.rtcDriftfixSlew) "base=utc,clock=host,driftfix=slew" else "base=localtime,clock=host")
        }

        // QMP Local Unix Socket for live pause/resume/reset/powerdown/snapshots/ISO hot-swap/screendump
        if (!qmpSocketPath.isNullOrBlank()) {
            if (vm.dynamicMonitorQmpObject) {
                args.add("-chardev")
                args.add("socket,id=qmpchar0,path=$qmpSocketPath,server=on,wait=off")
                args.add("-object")
                args.add("monitor-qmp,id=qmp0,chardev=qmpchar0")
            } else {
                args.add("-qmp")
                args.add("unix:$qmpSocketPath,server,nowait")
            }
        }

        args.add("-serial")
        args.add("stdio")
        args.add("-monitor")
        args.add("none")

        // Append Power-User Custom CLI Flags (sanitizing unsupported -accel gunyah / -accel kvm flags)
        val customTokens = sanitizeCustomAccelFlags(
            tokens = tokenizeCustomFlags(vm.customCliFlags),
            kvmAccessible = kvmAccessible,
            gunyahAccessible = gunyahNodeReadable,
            qemuCapabilities = qemuCapabilities
        )
        args.addAll(customTokens)

        // Sandbox / No-Save Boot (-snapshot): writes go to a temporary overlay discarded at poweroff
        if (sandboxSnapshotMode && !args.contains("-snapshot")) {
            args.add("-snapshot")
        }

        // Instant Warm-Boot snapshot resume (-loadvm <tag>) when present and not bypassed
        val safeLoadTag = loadVmTag?.trim()?.replace(Regex("[^A-Za-z0-9_.-]"), "")
        if (!safeLoadTag.isNullOrBlank() && !sandboxSnapshotMode) {
            args.add("-loadvm")
            args.add(safeLoadTag)
        }

        return args
    }

    /**
     * Resolves QCOW2 L2 & Refcount RAM cache options so Windows 10/11 random 4K I/O
     * avoids metadata thrashing inside QCOW2 cluster tables.
     */
    fun resolveQcow2CacheOpts(vm: VirtualMachineEntity, availableHostRamMb: Int?): String {
        val rawMb = vm.l2CacheSizeMb
        if (rawMb == 0) return ""
        val l2Mb = if (rawMb < 0) {
            when {
                (availableHostRamMb ?: 0) >= 8192 -> 32
                (availableHostRamMb ?: 0) >= 4096 -> 16
                else -> 8
            }
        } else {
            rawMb.coerceIn(4, 64)
        }
        val refMb = (l2Mb / 4).coerceIn(2, 16)
        return ",l2-cache-size=${l2Mb}M,refcount-cache-size=${refMb}M,cache-clean-interval=900"
    }

    /** QEMU splits option values on ',', so literal commas in paths must be escaped as ',,'. */
    fun escapeQemuOpt(path: String): String = path.replace(",", ",,")

    fun parseHostForwardRules(rawRules: String): List<String> {
        if (rawRules.isBlank()) return emptyList()
        return rawRules.split(",", ";", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { token ->
                if (token.contains("::") || token.startsWith("tcp:") || token.startsWith("udp:")) {
                    token
                } else {
                    val parts = token.split(":")
                    if (parts.size == 2) {
                        "tcp::${parts[0].trim()}-:${parts[1].trim()}"
                    } else {
                        token
                    }
                }
            }
    }

    fun tokenizeCustomFlags(flags: String): List<String> {
        if (flags.isBlank()) return emptyList()
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var quoteChar = '"'

        for (c in flags.trim()) {
            when {
                (c == '"' || c == '\'') && !inQuotes -> {
                    inQuotes = true
                    quoteChar = c
                }
                c == quoteChar && inQuotes -> {
                    inQuotes = false
                }
                c.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(c)
            }
        }
        if (current.isNotEmpty()) {
            tokens.add(current.toString())
        }
        return tokens
    }

    /** Generates a clean, human-readable CLI preview for Create/Edit VM sheets. */
    fun generateCliPreview(
        vm: VirtualMachineEntity,
        primaryPath: String = vm.primaryImageName.ifBlank { "disk.qcow2" },
        driverIsoPath: String? = vm.driverIsoName,
        uefiBiosPath: String? = vm.uefiBiosName,
        qemuCapabilities: QemuCapabilities = QemuCapabilities()
    ): String {
        val sharePath = if (!vm.sharedFolderUri.isNullOrBlank() && vm.sharedFolderMode.equals("virtio-9p", ignoreCase = true)) {
            "/storage/emulated/0/Download/SnapVM_Share"
        } else null
        val cmd = buildCommand(
            vm = vm,
            nativeLibraryDir = "/data/app/lib/arm64",
            kvmAccessible = false,
            primaryImagePath = primaryPath,
            driverIsoPath = driverIsoPath,
            uefiBiosPath = uefiBiosPath,
            qmpSocketPath = "/data/user/0/com.aistudio.snapvmstudio/files/vm_${vm.id}/qmp.sock",
            sharedFolderHostPath = sharePath,
            qemuShareDirPath = "/data/user/0/com.aistudio.snapvmstudio/files/qemu-share",
            qemuCapabilities = qemuCapabilities
        )
        return cmd.joinToString(" ") { token ->
            if (token.contains(" ") || token.contains("\"")) "\"$token\"" else token
        }
    }
}
