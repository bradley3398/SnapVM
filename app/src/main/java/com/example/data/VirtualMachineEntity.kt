package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "virtual_machines")
data class VirtualMachineEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val osFamily: String, // "Linux", "Windows", "macOS", "Other"
    val engineType: String = "QEMU", // "QEMU", "AVF_CROSVM", "BOCHS", "TINYEMU", "BOX64_FEX"
    val architecture: String, // "aarch64", "x86_64", "i386", "riscv64"
    val cpuCores: Int,
    val ramLimitMb: Int,
    val primaryImageUri: String,
    val primaryImageName: String,
    val primaryImageFormat: String, // "QCOW2", "ISO", "IMG", "VMDK", "VHDX", "RAW"
    val primaryImageSizeBytes: Long,
    val driverIsoUri: String? = null,
    val driverIsoName: String? = null,
    val uefiBiosUri: String? = null,
    val uefiBiosName: String? = null,
    val useKvmIfAvailable: Boolean = true,
    val displayBackend: String = "VNC", // "SDL2", "SPICE", "VNC"
    val displayPort: Int = 5900,
    val virglOpenGlEs: Boolean = false, // virtio-gpu-gl-pci vs virtio-gpu-pci
    val turnipZinkEnabled: Boolean = true, // Mesa Turnip Adreno Vulkan + Zink OpenGL-over-Vulkan
    val vGpuEnabled: Boolean = true,
    val gpuAccelMode: String = "VIRTIO_2D", // "VIRTIO_2D", "VIRGL_OPENGL_ES", "VULKAN_VENUS", "RUTABAGA_VULKAN", "ZINK_TURNIP"
    val vulkanIcdMode: String = "AUTO", // "AUTO", "ADRENO_TURNIP", "ANDROID_SYSTEM"
    val displayResolution: String = "1280x720", // "640x360", "800x600", "960x540", "1024x768", "1280x720", "1920x1080"
    val audioBackend: String = "android_live", // "android_live", "none", "sdl", "pa", "alsa", "oss", "wav"
    val audioDevice: String = "intel-hda", // "intel-hda", "virtio-sound-pci", "AC97", "es1370", "sb16", "usb-audio", "none"
    val ethernetEnabled: Boolean = true,
    val portForwardRules: String = "tcp::2222-:22,tcp::8080-:80", // comma-separated hostfwd rules
    val sharedFolderUri: String? = null,
    val sharedFolderName: String? = null,
    val sharedFolderMode: String = "virtio-9p", // "virtio-9p" or "smb"
    // Bootloader & BIOS Configuration Fields
    val bootloaderMode: String = "UEFI_EDK2", // "UEFI_EDK2", "SEABIOS_LEGACY", "UBOOT", "DIRECT_LINUX_KERNEL", "OPENCORE_EFI"
    val bootOrder: String = "dc", // "dc" (CD then Disk), "cd" (Disk then CD), "c", "d", "n"
    val bootMenuEnabled: Boolean = true,
    val biosFirmwareOption: String = "AUTO", // "AUTO", "CUSTOM_SAF", "NONE"
    val kernelUri: String? = null,
    val kernelName: String? = null,
    val initrdUri: String? = null,
    val initrdName: String? = null,
    val dtbUri: String? = null,
    val dtbName: String? = null,
    val kernelCmdline: String = "console=ttyAMA0 root=/dev/vda1 rw",
    // Super-Fast Turbo Hypervisor Performance & Extended QEMU Features
    val performancePreset: String = "TURBO_MAX", // "TURBO_MAX", "BALANCED", "LOW_LATENCY_3D"
    val tcgTbSizeMb: Int = 1024, // 256, 512, 1024, 2048 MB JIT translation block cache
    val diskCacheMode: String = "unsafe", // "unsafe" (fastest RAM-buffered), "writeback", "none", "writethrough"
    val diskAioMode: String = "threads", // "threads", "io_uring", "native"
    val ioThreadEnabled: Boolean = true, // -object iothread,id=iothread0 + virtio-blk-pci/virtio-scsi-pci data-plane
    val virtioMultiQueue: Boolean = true, // num-queues=<cores> for parallel block & network I/O
    val virtioRngEnabled: Boolean = true, // -device virtio-rng-pci to eliminate guest boot entropy stalls
    val virtioBalloonEnabled: Boolean = true, // -device virtio-balloon-pci dynamic RAM reclaim
    val usbXhciEnabled: Boolean = true, // USB 3.0 xHCI controller (-device qemu-xhci,id=xhci)
    val guestAgentEnabled: Boolean = true, // QEMU Guest Agent serial port (org.qemu.guest_agent.0)
    val virtioInputEnabled: Boolean = true, // VirtIO Keyboard & Tablet PCI for low-latency input
    val gicVersion: Int = 3, // ARM64 GIC interrupt controller version (2 or 3)
    val rtcHostClock: Boolean = true, // -rtc base=localtime,clock=host
    val pinPerformanceCores: Boolean = true, // taskset QEMU vCPU threads onto Prime/Performance CPU cores
    val fastTrimDiscard: Boolean = true, // discard=unmap,detect-zeroes=unmap on VirtIO-Blk
    val ramPreallocEnabled: Boolean = false, // -mem-prealloc to eliminate runtime page faults
    val noHpetOnX86: Boolean = true, // -no-hpet on x86_64/i386 to avoid slow TCG timer traps
    val hyperVEnlightenments: Boolean = true, // hv_relaxed,hv_spinlocks,hv_vapic,hv_time for Windows x86_64
    // Virtual Hardware Devices (Graphics + 3D Accel, Sound, Network, HID, Storage I/O, USB, CPU, TPM)
    val vgaCard: String = "virtio-gpu-pci", // "virtio-gpu-pci", "virtio-vga", "vmware-svga", "qxl-vga", "bochs-display", "std", "cirrus-vga", "ati-vga", "ramfb"
    val enable3dAcceleration: Boolean = true, // Launches bundled VirGL-EGL/GL4ES 3D server & Turnip/Zink pipeline
    val nicModel: String = "virtio-net-pci", // "virtio-net-pci", "e1000e", "e1000", "rtl8139", "vmxnet3", "ne2k_pci"
    val storageController: String = "virtio-blk", // "virtio-blk", "virtio-scsi", "nvme", "ahci", "ide", "usb-storage"
    val usbController: String = "qemu-xhci", // "qemu-xhci", "nec-usb-xhci", "usb-ehci", "piix3-usb-uhci", "none"
    val hidDeviceMode: String = "VIRTIO_AND_USB", // "VIRTIO_AND_USB", "USB_TABLET_KBD", "USB_MOUSE_KBD", "VIRTIO_ONLY", "PS2_LEGACY"
    val cpuModel: String = "AUTO_FAST", // "AUTO_FAST", "host", "max", "cortex-a76", "neoverse-n1", "cortex-a57", "qemu64"
    val nativeSpeedMode: Boolean = true, // ARM64 pauth-impdef=on, OOM-safe dynamic TB cache, split-wx=off, sustained perf
    val tpm2Enabled: Boolean = false, // Optional TPM 2.0 TIS device for Windows 11
    val cpuExtraFlags: String = "pmu=off", // e.g. "pmu=off" on ARM64 or "+topoext,+invtsc" on x86_64
    val customCliFlags: String = "",
    // Speed Boost & Power-Tool Fields (Warm-Boot, QCOW2 L2 Cache, Render Scale, Unix VNC, Mic)
    val warmBootSnapshotTag: String = "warm_boot_state",
    val autoWarmResumeEnabled: Boolean = false,
    val l2CacheSizeMb: Int = 0, // -1 = Auto dynamic (8/16/32M), 0 = Standard, 8/16/32 = Explicit MB
    val displayRenderScale: Float = 1.0f, // 0.75f (Perf) or 1.0f (Native)
    val useUnixSocketVnc: Boolean = true,
    val micPassthroughEnabled: Boolean = false,
    // Ultra / Apex / Auto-Turnip / Titan / Omega Pack v2.0 Fields
    val gamepadLayoutJson: String? = null,
    val useCustomTurnipDriver: Boolean = false,
    val useMemfdBackend: Boolean = false,
    val arm64Aarch64Off: Boolean = false,
    val virtualDisplayCount: Int = 1,
    val ufsWriteBoosterEnabled: Boolean = false,
    val nativeContextGpuEnabled: Boolean = false,
    val autoCheckpointOnBoot: Boolean = false,
    val unattendedIsoPath: String? = null,
    val cloudInitIsoPath: String? = null,
    val luksEncrypted: Boolean = false,
    val scheduleEnabled: Boolean = false,
    val scheduledBootHour: Int = 8,
    val scheduledBootMinute: Int = 0,
    val scheduledStopHour: Int = 22,
    val scheduledStopMinute: Int = 0,
    val chargerOnlyMode: Boolean = false,
    val remoteIsoUrl: String? = null,
    val arm64ShimPath: String? = null,
    val audioLatencyMode: String = "LOW_LATENCY",
    val pinnedForWidget: Boolean = false,
    // v11 Final Master Upgrade & QEMU 11.1 Advanced Flags
    val arm64VectorMode: String = "OFF", // "OFF", "SVE_128", "SVE_256", "SME_FP8"
    val experimentalGicV5: Boolean = false,
    val ufsHidEnabled: Boolean = false,
    val rtcDriftfixSlew: Boolean = false,
    val dynamicMonitorQmpObject: Boolean = false,
    val nfsDiskUrl: String? = null,
    val bootSplashImagePath: String? = null,
    val networkProfile: String = "SLIRP_NAT", // "SLIRP_NAT", "AIR_GAPPED", "VM_TO_VM_LAN"
    val adBlockDnsEnabled: Boolean = false,
    val pcapCaptureEnabled: Boolean = false,
    val vmcoreinfoEnabled: Boolean = false,
    val vmFolderTag: String = "",
    val startupChimeId: String = "NONE",
    val biometricLocked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vm_snapshots")
data class VmSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val vmId: Int,
    val tag: String,
    val description: String,
    val createdAt: Long = System.currentTimeMillis()
)
