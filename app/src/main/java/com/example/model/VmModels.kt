package com.example.model

enum class VmArchitecture(
    val id: String,
    val label: String,
    val qemuBinary: String,
    val defaultMachine: String,
    val defaultCpu: String
) {
    AARCH64("aarch64", "ARM64 (aarch64)", "qemu-system-aarch64", "virt", "max"),
    X86_64("x86_64", "x86_64 (64-bit)", "qemu-system-x86_64", "q35", "Haswell-v4"),
    I386("i386", "i386 (32-bit)", "qemu-system-i386", "pc", "pentium3");

    companion object {
        fun fromId(id: String): VmArchitecture = entries.find { it.id == id } ?: AARCH64
    }
}

enum class GuestOsProfile(
    val id: String,
    val displayName: String,
    val defaultArch: VmArchitecture,
    val defaultCores: Int,
    val defaultRamMb: Int,
    val recommendedFirmwareId: String
) {
    WINDOWS_11("windows_11", "Windows 11 ARM64", VmArchitecture.AARCH64, 4, 4096, "edk2_aavmf_secboot"),
    WINDOWS_10("windows_10", "Windows 10", VmArchitecture.X86_64, 4, 4096, "edk2_ovmf_x64"),
    WINDOWS_7("windows_7", "Windows 7 Aero", VmArchitecture.X86_64, 2, 2048, "seabios_legacy"),
    UBUNTU("ubuntu", "Ubuntu Desktop", VmArchitecture.AARCH64, 4, 3072, "edk2_aavmf"),
    DEBIAN("debian", "Debian Bookworm", VmArchitecture.AARCH64, 2, 2048, "edk2_aavmf"),
    ALPINE("alpine", "Alpine Linux", VmArchitecture.X86_64, 2, 1024, "direct_kernel"),
    CUSTOM("custom", "Custom OS", VmArchitecture.AARCH64, 2, 2048, "edk2_aavmf");

    companion object {
        fun fromId(id: String): GuestOsProfile = entries.find { it.id == id } ?: CUSTOM
    }
}

enum class DisplayDriver(val id: String, val label: String, val qemuFlag: String) {
    VIRTIO_GPU_GL("virtio_gpu_gl", "VirtIO-GPU 3D (Aero/GL)", "virtio-gpu-gl-pci"),
    VIRTIO_VGA("virtio_vga", "VirtIO VGA", "virtio-vga"),
    RAMFB("ramfb", "UEFI RamFB", "ramfb"),
    QXL_SPICE("qxl_spice", "QXL SPICE Display", "qxl-vga"),
    STD_VGA("std_vga", "Standard VGA (Bochs)", "VGA");

    companion object {
        fun fromId(id: String): DisplayDriver = entries.find { it.id == id } ?: VIRTIO_GPU_GL
    }
}

enum class GpuRenderer(val id: String, val label: String, val backendFlag: String) {
    MESA_TURNIP("mesa_turnip", "Mesa Turnip Vulkan", "sdl,gl=es"),
    VIRGL_OPENGL("virgl_opengl", "VirGL OpenGL ES", "gtk,gl=on"),
    SDL2_SW("sdl2_sw", "SDL2 Software", "sdl,gl=off"),
    SPICE_REMOTE("spice", "SPICE Display Server", "spice,port=5900");

    companion object {
        fun fromId(id: String): GpuRenderer = entries.find { it.id == id } ?: MESA_TURNIP
    }
}

enum class AudioDevice(val id: String, val label: String, val qemuFlag: String) {
    INTEL_HDA_44100("hda_44100", "Intel HDA (44.1 kHz)", "intel-hda"),
    AC97("ac97", "AC97 Audio", "AC97"),
    NONE("none", "Disabled", "none");

    companion object {
        fun fromId(id: String): AudioDevice = entries.find { it.id == id } ?: INTEL_HDA_44100
    }
}

enum class DiskFormat(
    val ext: String,
    val label: String,
    val supportsSnapshots: Boolean,
    val description: String
) {
    QCOW2("qcow2", "QCOW2 v3", true, "Copy-on-write sparse format with snapshot & encryption support"),
    RAW("raw", "RAW Image", false, "Direct unbuffered raw block image for peak UFS I/O throughput"),
    VMDK("vmdk", "VMware VMDK", false, "Descriptor-backed virtual disk compatible with workstation tools"),
    VHDX("vhdx", "Hyper-V VHDX", false, "Modern 64 TB resilient virtual disk format for Windows guests"),
    VHD("vhd", "Legacy VHD", false, "Fixed/dynamic VHD container for Windows 7 & legacy guests"),
    VDI("vdi", "VirtualBox VDI", false, "Portable VirtualBox disk image container");

    companion object {
        fun fromExt(ext: String): DiskFormat =
            entries.find { it.ext.equals(ext, ignoreCase = true) } ?: QCOW2
    }
}

enum class StudioTheme(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean
) {
    SNAPVM_DARK("snapvm_dark", "SnapVM Dark", "Obsidian engine studio with cyan & emerald accents", true),
    WINDOWS_95("windows_95", "Windows 95", "Classic #008080 teal desktop & beveled 3D chrome", false),
    WINDOWS_XP_LUNA("windows_xp_luna", "Windows XP Luna", "Royal blue title bars & vibrant olive actions", false),
    WINDOWS_7_AERO("windows_7_aero", "Windows 7 Aero", "Translucent frosted glass borders & sky highlights", false),
    WINDOWS_11("windows_11", "Windows 11", "Mica slate surfaces with rounded Fluent geometry", true),
    MACOS("macos", "macOS", "Aqua frosted surfaces & traffic-light window chrome", false);

    companion object {
        fun fromId(id: String): StudioTheme = entries.find { it.id == id } ?: SNAPVM_DARK
    }
}

data class FirmwareRomEntry(
    val id: String,
    val name: String,
    val category: String,
    val architecture: VmArchitecture,
    val romFile: String,
    val bootloaderType: String,
    val supportsSecureBoot: Boolean,
    val description: String
)

data class VmPreset(
    val id: String,
    val name: String,
    val guestOs: GuestOsProfile,
    val architecture: VmArchitecture,
    val cpuCores: Int,
    val ramMb: Int,
    val displayDriver: DisplayDriver,
    val renderer: GpuRenderer,
    val audioDevice: AudioDevice,
    val firmwareId: String,
    val pinPerformanceCores: Boolean,
    val ufsDirectIo: Boolean,
    val tcgMultiThread: Boolean,
    val summary: String
)

data class CpuCoreTelemetry(
    val coreIndex: Int,
    val currentMhz: Int,
    val maxMhz: Int,
    val cluster: String
)

data class HostTelemetry(
    val deviceModel: String,
    val socName: String,
    val androidVersion: String,
    val sdkInt: Int,
    val primaryAbi: String,
    val pageSizeBytes: Long,
    val is16KbAligned: Boolean,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val totalStorageGb: Float,
    val availableStorageGb: Float,
    val logicalCores: Int,
    val cores: List<CpuCoreTelemetry>,
    val supportedRefreshRatesHz: List<Int> = listOf(60)
)
