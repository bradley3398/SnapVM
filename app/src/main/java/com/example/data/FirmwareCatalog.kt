package com.example.data

import com.example.model.AudioDevice
import com.example.model.DisplayDriver
import com.example.model.FirmwareRomEntry
import com.example.model.GpuRenderer
import com.example.model.GuestOsProfile
import com.example.model.VmArchitecture
import com.example.model.VmPreset

object FirmwareCatalog {

    val firmwareRoms: List<FirmwareRomEntry> = listOf(
        FirmwareRomEntry(
            id = "edk2_aavmf",
            name = "EDK2 AAVMF UEFI (ARM64)",
            category = "UEFI Firmware",
            architecture = VmArchitecture.AARCH64,
            romFile = "edk2-aarch64-code.fd",
            bootloaderType = "UEFI 2.10 GPT",
            supportsSecureBoot = false,
            description = "Standard 64-bit ARMv8 UEFI firmware for Windows 11 ARM64 and modern Linux distributions."
        ),
        FirmwareRomEntry(
            id = "edk2_aavmf_secboot",
            name = "EDK2 AAVMF Secure Boot",
            category = "UEFI Secure Boot",
            architecture = VmArchitecture.AARCH64,
            romFile = "edk2-aarch64-secure-code.fd",
            bootloaderType = "UEFI Secure Boot + TPM 2.0",
            supportsSecureBoot = true,
            description = "Signed UEFI firmware profile with Secure Boot keys pre-enrolled for Windows 11."
        ),
        FirmwareRomEntry(
            id = "edk2_ovmf_x64",
            name = "EDK2 OVMF UEFI (x86_64)",
            category = "UEFI Firmware",
            architecture = VmArchitecture.X86_64,
            romFile = "edk2-x86_64-code.fd",
            bootloaderType = "UEFI 2.10 Q35",
            supportsSecureBoot = false,
            description = "Standard OVMF UEFI firmware tailored for x86_64 Q35 chipsets."
        ),
        FirmwareRomEntry(
            id = "edk2_ovmf_secboot",
            name = "EDK2 OVMF Secure Boot (x86_64)",
            category = "UEFI Secure Boot",
            architecture = VmArchitecture.X86_64,
            romFile = "edk2-x86_64-secure-code.fd",
            bootloaderType = "UEFI Secure Boot",
            supportsSecureBoot = true,
            description = "OVMF firmware with SMM and Microsoft Secure Boot key store."
        ),
        FirmwareRomEntry(
            id = "seabios_legacy",
            name = "SeaBIOS 1.16 Legacy BIOS",
            category = "Legacy BIOS",
            architecture = VmArchitecture.X86_64,
            romFile = "bios-256k.bin",
            bootloaderType = "MBR / El Torito",
            supportsSecureBoot = false,
            description = "Classic legacy PC BIOS ideal for Windows 7 Aero, Windows XP, and DOS utilities."
        ),
        FirmwareRomEntry(
            id = "seabios_i386",
            name = "SeaBIOS 32-bit PC",
            category = "Legacy BIOS",
            architecture = VmArchitecture.I386,
            romFile = "bios.bin",
            bootloaderType = "i440FX Legacy MBR",
            supportsSecureBoot = false,
            description = "Compact PC BIOS for 32-bit x86 operating systems and retro software."
        ),
        FirmwareRomEntry(
            id = "ipxe_arm64",
            name = "iPXE HTTP/HTTPS Netboot (ARM64)",
            category = "Network Boot",
            architecture = VmArchitecture.AARCH64,
            romFile = "efi-virtio-arm64.rom",
            bootloaderType = "HTTP/HTTPS ISO Stream",
            supportsSecureBoot = false,
            description = "Boots remote cloud OS installers and netboot.xyz over HTTPS."
        ),
        FirmwareRomEntry(
            id = "ipxe_x64",
            name = "iPXE PXE/HTTP Netboot (x86_64)",
            category = "Network Boot",
            architecture = VmArchitecture.X86_64,
            romFile = "pxe-virtio.rom",
            bootloaderType = "PXE / HTTP Netboot",
            supportsSecureBoot = false,
            description = "Network bootloader supporting TFTP, iSCSI, and HTTP ISO booting."
        ),
        FirmwareRomEntry(
            id = "direct_kernel",
            name = "Direct Kernel + Initrd",
            category = "Direct Boot",
            architecture = VmArchitecture.AARCH64,
            romFile = "Image + initramfs.img",
            bootloaderType = "Linux EFI Stub",
            supportsSecureBoot = false,
            description = "Skips firmware menus by loading Linux kernel Image & initrd directly into RAM."
        ),
        FirmwareRomEntry(
            id = "vgabios_virtio",
            name = "QEMU VirtIO-VGA VBIOS",
            category = "Video ROM",
            architecture = VmArchitecture.X86_64,
            romFile = "vgabios-virtio.bin",
            bootloaderType = "PCI Option ROM",
            supportsSecureBoot = false,
            description = "Hardware-accelerated VirtIO-GPU PCI option ROM for high-res framebuffers."
        ),
        FirmwareRomEntry(
            id = "vgabios_bochs",
            name = "Bochs VBE 2.0 VBIOS",
            category = "Video ROM",
            architecture = VmArchitecture.I386,
            romFile = "vgabios-stdvga.bin",
            bootloaderType = "VESA VBE 2.0",
            supportsSecureBoot = false,
            description = "Standard VESA BIOS Extensions ROM compatible with legacy Windows installers."
        ),
        FirmwareRomEntry(
            id = "qboot_microvm",
            name = "QBoot Fast MicroVM ROM",
            category = "Minimal BIOS",
            architecture = VmArchitecture.X86_64,
            romFile = "qboot.rom",
            bootloaderType = "Fast Linux Boot",
            supportsSecureBoot = false,
            description = "Ultra-lightweight 64 KB x86 firmware that boots Linux kernels in milliseconds."
        ),
        FirmwareRomEntry(
            id = "u_boot_arm64",
            name = "Das U-Boot QEMU ARM64",
            category = "Embedded Boot",
            architecture = VmArchitecture.AARCH64,
            romFile = "u-boot-qemu-arm64.bin",
            bootloaderType = "Extlinux / FitImage",
            supportsSecureBoot = false,
            description = "Embedded ARM64 bootloader supporting extlinux.conf and device tree blobs."
        ),
        FirmwareRomEntry(
            id = "edk2_i386_ovmf",
            name = "EDK2 OVMF IA32 (32-bit UEFI)",
            category = "UEFI Firmware",
            architecture = VmArchitecture.I386,
            romFile = "edk2-i386-code.fd",
            bootloaderType = "IA32 UEFI",
            supportsSecureBoot = false,
            description = "32-bit UEFI firmware for older tablet-era UEFI operating systems."
        )
    )

    val presets: List<VmPreset> = listOf(
        VmPreset(
            id = "win11_arm64",
            name = "Windows 11 ARM64",
            guestOs = GuestOsProfile.WINDOWS_11,
            architecture = VmArchitecture.AARCH64,
            cpuCores = 4,
            ramMb = 4096,
            displayDriver = DisplayDriver.VIRTIO_GPU_GL,
            renderer = GpuRenderer.MESA_TURNIP,
            audioDevice = AudioDevice.INTEL_HDA_44100,
            firmwareId = "edk2_aavmf_secboot",
            pinPerformanceCores = true,
            ufsDirectIo = true,
            tcgMultiThread = true,
            summary = "EDK2 Secure Boot • 4 vCPU • 4 GB RAM • Mesa Turnip 3D"
        ),
        VmPreset(
            id = "win7_aero",
            name = "Windows 7 Ultimate x64",
            guestOs = GuestOsProfile.WINDOWS_7,
            architecture = VmArchitecture.X86_64,
            cpuCores = 2,
            ramMb = 2048,
            displayDriver = DisplayDriver.VIRTIO_GPU_GL,
            renderer = GpuRenderer.VIRGL_OPENGL,
            audioDevice = AudioDevice.INTEL_HDA_44100,
            firmwareId = "seabios_legacy",
            pinPerformanceCores = true,
            ufsDirectIo = true,
            tcgMultiThread = true,
            summary = "SeaBIOS • VirGL Aero Glass • Intel HDA 44.1 kHz"
        ),
        VmPreset(
            id = "ubuntu_arm64",
            name = "Ubuntu 24.04 Desktop",
            guestOs = GuestOsProfile.UBUNTU,
            architecture = VmArchitecture.AARCH64,
            cpuCores = 4,
            ramMb = 3072,
            displayDriver = DisplayDriver.VIRTIO_GPU_GL,
            renderer = GpuRenderer.MESA_TURNIP,
            audioDevice = AudioDevice.INTEL_HDA_44100,
            firmwareId = "edk2_aavmf",
            pinPerformanceCores = true,
            ufsDirectIo = true,
            tcgMultiThread = true,
            summary = "ARM64 Native • EDK2 UEFI • Turnip Vulkan Acceleration"
        ),
        VmPreset(
            id = "alpine_fast",
            name = "Alpine Linux Edge",
            guestOs = GuestOsProfile.ALPINE,
            architecture = VmArchitecture.X86_64,
            cpuCores = 2,
            ramMb = 1024,
            displayDriver = DisplayDriver.VIRTIO_VGA,
            renderer = GpuRenderer.SDL2_SW,
            audioDevice = AudioDevice.NONE,
            firmwareId = "direct_kernel",
            pinPerformanceCores = false,
            ufsDirectIo = true,
            tcgMultiThread = true,
            summary = "Minimal Direct Kernel • 1 GB RAM • Ultra-fast boot"
        )
    )

    fun findById(id: String): FirmwareRomEntry? = firmwareRoms.find { it.id == id }
}
