package com.example.engine

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class VmAssetCategory(val displayTitle: String) {
    WINDOWS_PREMADE("Windows & Win32 VMs"),
    READY_TO_BOOT_QCOW2("Pre-Installed Disks (QCOW2)"),
    GUI_FAST("Instant-Boot Mini GUIs"),
    ARM64_FULL_GUI("ARM64 Linux Desktops"),
    X86_FULL_GUI("x86_64 PC Desktops"),
    SERVER_SECURITY_CLI("Security, Kali & Servers"),
    FIRMWARE_DRIVERS("Firmware & Drivers")
}

/**
 * Identifiers for downloadable Pre-Built OS VMs and non-executable firmware & driver assets
 * stored in `context.filesDir/assets/`.
 */
enum class VmAssetId(
    val fileName: String,
    val title: String,
    val subtitle: String,
    val defaultUrl: String,
    val fallbackUrl: String? = null,
    val expectedSha256: String = "",
    val category: VmAssetCategory = VmAssetCategory.FIRMWARE_DRIVERS,
    val targetArch: String = "",
    val hasGuiDesktop: Boolean = false,
    val approximateSizeLabel: String = "",
    val desktopEnvironment: String = ""
) {
    // 0. Pre-Made Windows & Win32/NT Compatible Desktop VMs
    REACTOS_WIN_LIVE_GUI_ISO(
        fileName = "ReactOS-0.4.15-Live.iso",
        title = "ReactOS 0.4.15 Windows NT Live Desktop (Instant Boot)",
        subtitle = "Pre-made open-source Windows NT/2003/7 binary-compatible Live GUI OS (.exe & Win32 apps, Explorer shell, Wine/DirectX) — boots straight to a classic Windows desktop with zero install.",
        defaultUrl = "https://sourceforge.net/projects/reactos/files/ReactOS/0.4.15/ReactOS-0.4.15-release-1-gd23fc4b-x86-Live.zip/download",
        fallbackUrl = "https://sourceforge.net/projects/reactos/files/ReactOS/0.4.14/ReactOS-0.4.14-release-105-g9254442-Live.zip/download",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "i386",
        hasGuiDesktop = true,
        approximateSizeLabel = "~105 MB",
        desktopEnvironment = "Windows Explorer GUI"
    ),
    WIN11_ENTERPRISE_EVAL_X64_ISO(
        fileName = "Win11_Enterprise_Eval_x64.iso",
        title = "Windows 11 Enterprise 24H2 x64 (Official Microsoft Eval)",
        subtitle = "Official Microsoft Evaluation Center 90-day Windows 11 Enterprise 64-bit ISO with pre-tuned Q35 + NVMe + TPM 2.0 + VirtIO hardware profile.",
        defaultUrl = "https://go.microsoft.com/fwlink/?linkid=2289029",
        fallbackUrl = "https://go.microsoft.com/fwlink/p/?LinkID=2195404",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~6.2 GB",
        desktopEnvironment = "Windows 11 Fluent GUI"
    ),
    WIN10_ENTERPRISE_LTSC_EVAL_X64_ISO(
        fileName = "Win10_Enterprise_LTSC_Eval_x64.iso",
        title = "Windows 10 Enterprise LTSC x64 (Official Microsoft Eval)",
        subtitle = "Lightweight official Microsoft Windows 10 Enterprise LTSC 64-bit Evaluation ISO — no bloatware, fast boot, and full Win32/DirectX desktop compatibility.",
        defaultUrl = "https://go.microsoft.com/fwlink/p/?LinkID=2195174",
        fallbackUrl = "https://go.microsoft.com/fwlink/p/?LinkID=2195404",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~4.7 GB",
        desktopEnvironment = "Windows 10 Desktop GUI"
    ),
    WIN_SERVER_2022_EVAL_X64_ISO(
        fileName = "Windows_Server_2022_Eval_x64.iso",
        title = "Windows Server 2022 Desktop Experience x64 (Microsoft Eval)",
        subtitle = "Official Microsoft Windows Server 2022 64-bit Evaluation ISO with full Windows Desktop Experience GUI, Hyper-V enlightenments & e1000e networking.",
        defaultUrl = "https://go.microsoft.com/fwlink/p/?LinkID=2195280",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~4.9 GB",
        desktopEnvironment = "Windows Server Desktop GUI"
    ),
    WINDOWS_PE_HIRE_RESCUE_X64_ISO(
        fileName = "HBCD_PE_x64.iso",
        title = "Hiren's BootCD PE x64 (Pre-Made Windows 11/10 Live Desktop)",
        subtitle = "Pre-built bootable Windows 10/11 Preinstallation Environment (WinPE x64) — boots straight into a live Windows desktop in RAM with Explorer, network, browser & diagnostic tools.",
        defaultUrl = "https://www.hirensbootcd.org/files/HBCD_PE_x64.iso",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.9 GB",
        desktopEnvironment = "Live Windows PE Desktop"
    ),
    REACTOS_WIN_INSTALLER_ISO(
        fileName = "ReactOS-0.4.15-Boot.iso",
        title = "ReactOS 0.4.15 Windows NT Persistent Disk Installer",
        subtitle = "Install a persistent Windows NT-compatible OS onto a 32 GB QCOW2/VHD drive in under 3 minutes with AC97 audio & VMware SVGA/VESA graphics.",
        defaultUrl = "https://sourceforge.net/projects/reactos/files/ReactOS/0.4.15/ReactOS-0.4.15-release-1-gd23fc4b-x86-Iso.zip/download",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "i386",
        hasGuiDesktop = true,
        approximateSizeLabel = "~130 MB",
        desktopEnvironment = "Windows Classic GUI"
    ),
    FREEDOS_13_LIVE_CD_ISO(
        fileName = "FD13LIVE.iso",
        title = "FreeDOS 1.3 LiveCD + Classic DOS Games & GUI (i386)",
        subtitle = "Pre-made MS-DOS / Windows 3.x compatible Live OS with OpenGEM graphical desktop, SoundBlaster 16 / AdLib OPL2 audio, and classic DOS applications.",
        defaultUrl = "https://www.ibiblio.org/pub/micro/pc-stuff/freedos/files/distributions/1.3/official/FD13-LiveCD.zip",
        category = VmAssetCategory.WINDOWS_PREMADE,
        targetArch = "i386",
        hasGuiDesktop = true,
        approximateSizeLabel = "~405 MB",
        desktopEnvironment = "OpenGEM / DOS Shell"
    ),

    // 1. Instant & Fast GUI Desktops
    TINYCORE_PURE64_GUI_ISO(
        fileName = "TinyCorePure64-current.iso",
        title = "TinyCorePure64 16.x Linux GUI",
        subtitle = "Instant-boot 64-bit X11/FLWM graphical desktop with Terminal, Editor & App Store — runs smoothly on any phone.",
        defaultUrl = "https://distro.ibiblio.org/tinycorelinux/16.x/x86_64/release/TinyCorePure64-current.iso",
        fallbackUrl = "https://distro.ibiblio.org/tinycorelinux/15.x/x86_64/release/TinyCorePure64-current.iso",
        category = VmAssetCategory.GUI_FAST,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~40 MB",
        desktopEnvironment = "FLWM X11 GUI"
    ),
    KOLIBRIOS_INSTANT_GUI_ISO(
        fileName = "kolibri.iso",
        title = "KolibriOS Instant Assembly GUI Desktop (Boots in 2 Seconds)",
        subtitle = "Ultra-fast 100% x86 Assembly graphical desktop OS with 3D demos, Doom/Quake engine, file manager, text editor, and media player in just 45 MB.",
        defaultUrl = "https://builds.kolibrios.org/eng/kolibri.iso",
        category = VmAssetCategory.GUI_FAST,
        targetArch = "i386",
        hasGuiDesktop = true,
        approximateSizeLabel = "~45 MB",
        desktopEnvironment = "Kolibri Native GUI"
    ),
    SLAX_DEBIAN_FAST_GUI_ISO(
        fileName = "slax-64bit-debian-12.2.0.iso",
        title = "Slax Linux 12.2 Pocket Debian GUI Desktop (x86_64)",
        subtitle = "Compact pre-made Debian-based modular live graphical desktop with Fluxbox window manager, Chromium/terminal support, and apt package manager.",
        defaultUrl = "https://ftp.fi.muni.cz/pub/linux/slax/Slax-12.x/slax-64bit-debian-12.2.0.iso",
        category = VmAssetCategory.GUI_FAST,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~270 MB",
        desktopEnvironment = "Slax Fluxbox GUI"
    ),
    PUPPY_LINUX_BOOKWORM_GUI_ISO(
        fileName = "BookwormPup64_10.0.8.iso",
        title = "BookwormPup64 10.0.8 Puppy Linux Desktop (x86_64)",
        subtitle = "Famous pre-made lightweight Puppy Linux desktop running entirely in RAM with JWM/ROX desktop, Synaptic package manager & full suite of apps.",
        defaultUrl = "https://distro.ibiblio.org/puppylinux/puppy-bookwormpup/BookwormPup64/10.0.8/BookwormPup64_10.0.8.iso",
        category = VmAssetCategory.GUI_FAST,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~760 MB",
        desktopEnvironment = "Puppy JWM Desktop"
    ),
    HAIKU_R1B5_X64_GUI_ISO(
        fileName = "haiku-r1beta5-x86_64-anyboot.iso",
        title = "Haiku OS R1/Beta5 Desktop (x86_64)",
        subtitle = "Open-source BeOS-inspired graphical desktop OS — fast native C++ GUI, WebPositive browser & media stack.",
        defaultUrl = "https://s3.wasabisys.com/haiku-release/r1beta5/haiku-r1beta5-x86_64-anyboot.iso",
        category = VmAssetCategory.GUI_FAST,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~1.4 GB",
        desktopEnvironment = "Haiku Desktop GUI"
    ),

    // 2. Full-Size Native ARM64 Desktop GUI VMs
    DEBIAN_LIVE_LXQT_ARM64_ISO(
        fileName = "debian-live-12.8.0-arm64-lxqt.iso",
        title = "Debian 12 Live LXQt Desktop ARM64",
        subtitle = "Official pre-made Debian ARM64 Live Graphical Desktop ISO with LXQt window manager, Firefox ESR & native ARM64 speed.",
        defaultUrl = "https://cdimage.debian.org/debian-cd/current-live/arm64/iso-hybrid/debian-live-12.8.0-arm64-lxqt.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.1 GB",
        desktopEnvironment = "Debian ARM64 LXQt"
    ),
    DEBIAN_LIVE_XFCE_ARM64_ISO(
        fileName = "debian-live-12.8.0-arm64-xfce.iso",
        title = "Debian 12 Live XFCE4 Desktop ARM64",
        subtitle = "Official pre-made Debian ARM64 Live DVD with full XFCE4 graphical desktop, LibreOffice, and Firefox ESR.",
        defaultUrl = "https://cdimage.debian.org/debian-cd/current-live/arm64/iso-hybrid/debian-live-12.8.0-arm64-xfce.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.2 GB",
        desktopEnvironment = "Debian ARM64 XFCE4"
    ),
    FEDORA_LXQT_ARM64_ISO(
        fileName = "Fedora-LXQt-Live-43-1.6.aarch64.iso",
        title = "Fedora 43 LXQt Desktop ARM64 Live",
        subtitle = "Fast native ARM64 Linux desktop with LXQt GUI, file manager, web browser & terminal — tuned for mobile ARM64 UEFI.",
        defaultUrl = "https://dl.fedoraproject.org/pub/fedora/linux/releases/43/Spins/aarch64/iso/Fedora-LXQt-Live-43-1.6.aarch64.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.0 GB",
        desktopEnvironment = "LXQt Desktop GUI"
    ),
    FEDORA_XFCE_ARM64_ISO(
        fileName = "Fedora-Xfce-Live-43-1.6.aarch64.iso",
        title = "Fedora 43 XFCE Desktop ARM64 Live",
        subtitle = "Full native ARM64 XFCE4 workstation environment with live desktop session and VirtIO graphics support.",
        defaultUrl = "https://dl.fedoraproject.org/pub/fedora/linux/releases/43/Spins/aarch64/iso/Fedora-Xfce-Live-43-1.6.aarch64.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.5 GB",
        desktopEnvironment = "XFCE4 Desktop GUI"
    ),
    FEDORA_KDE_PLASMA_ARM64_ISO(
        fileName = "Fedora-KDE-Live-43-1.6.aarch64.iso",
        title = "Fedora 43 KDE Plasma 6 Desktop ARM64 Live",
        subtitle = "Modern KDE Plasma 6 graphical desktop for ARM64 with Windows-style taskbar, Dolphin file manager, and VirGL 3D support.",
        defaultUrl = "https://dl.fedoraproject.org/pub/fedora/linux/releases/43/Spins/aarch64/iso/Fedora-KDE-Live-43-1.6.aarch64.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.7 GB",
        desktopEnvironment = "KDE Plasma 6 GUI"
    ),
    FEDORA_WORKSTATION_ARM64_ISO(
        fileName = "Fedora-Workstation-Live-43-1.6.aarch64.iso",
        title = "Fedora 43 Workstation ARM64 (GNOME)",
        subtitle = "Full-size official Fedora ARM64 Workstation Live DVD featuring GNOME Shell graphical desktop.",
        defaultUrl = "https://dl.fedoraproject.org/pub/fedora/linux/releases/43/Workstation/aarch64/iso/Fedora-Workstation-Live-43-1.6.aarch64.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.4 GB",
        desktopEnvironment = "GNOME Workstation GUI"
    ),
    OPENSUSE_TUMBLEWEED_XFCE_ARM64_ISO(
        fileName = "openSUSE-Tumbleweed-XFCE-Live-aarch64-Current.iso",
        title = "openSUSE Tumbleweed XFCE Live ARM64",
        subtitle = "Pre-made rolling-release openSUSE ARM64 Live XFCE graphical desktop with YaST control center and zypper.",
        defaultUrl = "https://download.opensuse.org/ports/aarch64/tumbleweed/iso/openSUSE-Tumbleweed-XFCE-Live-aarch64-Current.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~1.1 GB",
        desktopEnvironment = "openSUSE XFCE GUI"
    ),
    UBUNTU_DESKTOP_ARM64_ISO(
        fileName = "ubuntu-24.04.5-desktop-arm64.iso",
        title = "Ubuntu 24.04.5 LTS Desktop ARM64",
        subtitle = "Full-size Canonical Ubuntu ARM64 Desktop ISO with GNOME UI, snaps, and hardware VirtIO drivers.",
        defaultUrl = "https://cdimage.ubuntu.com/ubuntu/releases/noble/release/ubuntu-24.04.5-desktop-arm64.iso",
        fallbackUrl = "https://cdimage.ubuntu.com/releases/noble/release/ubuntu-24.04.5-desktop-arm64.iso",
        category = VmAssetCategory.ARM64_FULL_GUI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.7 GB",
        desktopEnvironment = "Ubuntu GNOME GUI"
    ),

    // 3. Full-Size x86_64 PC Desktop GUI VMs
    LINUX_MINT_CINNAMON_X64_ISO(
        fileName = "linuxmint-22-cinnamon-64bit.iso",
        title = "Linux Mint 22 Cinnamon Desktop (x86_64 Windows-Like UI)",
        subtitle = "Pre-made Windows 7-style Cinnamon graphical desktop with Start Menu, taskbar, Firefox, and multimedia codecs.",
        defaultUrl = "https://mirrors.edge.kernel.org/linuxmint/stable/22/linuxmint-22-cinnamon-64bit.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.9 GB",
        desktopEnvironment = "Mint Cinnamon GUI"
    ),
    ZORIN_OS_CORE_X64_ISO(
        fileName = "Zorin-OS-17.2-Core-64-bit.iso",
        title = "Zorin OS 17.2 Core (Windows 11 / 7 Styled Desktop x86_64)",
        subtitle = "Polished Windows-styled graphical desktop environment designed for Windows users with Wine/Win32 app support.",
        defaultUrl = "https://mirrors.edge.kernel.org/zorinos-isos/17/Zorin-OS-17.2-Core-64-bit.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.5 GB",
        desktopEnvironment = "Zorin Windows-Like GUI"
    ),
    DEBIAN_LIVE_LXQT_X64_ISO(
        fileName = "debian-live-13.8.0-amd64-lxqt.iso",
        title = "Debian 13 Live LXQt Desktop (x86_64)",
        subtitle = "Lightweight full Debian PC Live DVD with LXQt graphical desktop and broad x86_64 software compatibility.",
        defaultUrl = "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.8.0-amd64-lxqt.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.7 GB",
        desktopEnvironment = "Debian LXQt GUI"
    ),
    DEBIAN_LIVE_XFCE_X64_ISO(
        fileName = "debian-live-13.8.0-amd64-xfce.iso",
        title = "Debian 13 Live XFCE Desktop (x86_64)",
        subtitle = "Full Debian Live PC DVD with classic XFCE4 graphical desktop, Firefox ESR, and office suite.",
        defaultUrl = "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.8.0-amd64-xfce.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.6 GB",
        desktopEnvironment = "Debian XFCE4 GUI"
    ),
    UBUNTU_DESKTOP_X64_ISO(
        fileName = "ubuntu-24.04.5.1-desktop-amd64.iso",
        title = "Ubuntu 24.04.5 LTS Desktop (x86_64 PC)",
        subtitle = "Full-size 64-bit PC Ubuntu Desktop image translated dynamically on ARM64 via QEMU MTTCG.",
        defaultUrl = "https://releases.ubuntu.com/noble/ubuntu-24.04.5.1-desktop-amd64.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~5.8 GB",
        desktopEnvironment = "Ubuntu PC GNOME GUI"
    ),
    LINUX_MINT_XFCE_X64_ISO(
        fileName = "linuxmint-22-xfce-64bit.iso",
        title = "Linux Mint 22 XFCE Lightweight Desktop (x86_64)",
        subtitle = "Fast, low-overhead XFCE desktop edition of Linux Mint 22 with full browser, terminal, and flatpak app store.",
        defaultUrl = "https://mirrors.edge.kernel.org/linuxmint/stable/22/linuxmint-22-xfce-64bit.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~2.7 GB",
        desktopEnvironment = "Mint XFCE GUI"
    ),
    XUBUNTU_2404_X64_ISO(
        fileName = "xubuntu-24.04.2-desktop-amd64.iso",
        title = "Xubuntu 24.04 LTS Desktop (x86_64 XFCE)",
        subtitle = "Official Ubuntu flavor with sleek XFCE4 desktop — boots fast and renders smoothly at 60-144 Hz under QEMU.",
        defaultUrl = "https://cdimage.ubuntu.com/xubuntu/releases/24.04/release/xubuntu-24.04.2-desktop-amd64.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.9 GB",
        desktopEnvironment = "Xubuntu XFCE4 GUI"
    ),
    LUBUNTU_2404_X64_ISO(
        fileName = "lubuntu-24.04.2-desktop-amd64.iso",
        title = "Lubuntu 24.04 LTS LXQt Desktop (x86_64)",
        subtitle = "Lightweight Qt-powered Lubuntu graphical desktop tuned for fast x86_64 emulation and low RAM usage.",
        defaultUrl = "https://cdimage.ubuntu.com/lubuntu/releases/24.04/release/lubuntu-24.04.2-desktop-amd64.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.2 GB",
        desktopEnvironment = "Lubuntu LXQt GUI"
    ),
    FREEBSD_14_X64_ISO(
        fileName = "FreeBSD-14.2-RELEASE-amd64-disc1.iso",
        title = "FreeBSD 14.2 RELEASE (x86_64 UNIX Workstation)",
        subtitle = "Official FreeBSD 14.2 64-bit UNIX disc1 installer with ZFS, DTrace, and pkg ports ecosystem.",
        defaultUrl = "https://download.freebsd.org/releases/amd64/amd64/ISO-IMAGES/14.2/FreeBSD-14.2-RELEASE-amd64-disc1.iso",
        category = VmAssetCategory.X86_FULL_GUI,
        targetArch = "x86_64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~1.1 GB",
        desktopEnvironment = "FreeBSD 14 x64"
    ),

    // 4. Pre-Installed Ready-to-Boot QCOW2 Disks (Zero Installer Wait)
    DEBIAN_NOCLOUD_ARM64_QCOW2(
        fileName = "debian-12-nocloud-arm64.qcow2",
        title = "Debian 12 ARM64 Pre-Installed Ready-to-Boot QCOW2",
        subtitle = "Pre-made Debian 12 ARM64 VirtIO disk image — boots straight to root login (`root` with no password) with zero OS installer wait.",
        defaultUrl = "https://cloud.debian.org/images/cloud/bookworm/latest/debian-12-nocloud-arm64.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~391 MB",
        desktopEnvironment = "Pre-Installed QCOW2"
    ),
    DEBIAN_NOCLOUD_X64_QCOW2(
        fileName = "debian-12-nocloud-amd64.qcow2",
        title = "Debian 12 x86_64 Pre-Installed Ready-to-Boot QCOW2",
        subtitle = "Pre-made 64-bit PC Debian 12 QCOW2 hard drive — boots straight to root login (`root`, no password) without running an installer.",
        defaultUrl = "https://cloud.debian.org/images/cloud/bookworm/latest/debian-12-nocloud-amd64.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "x86_64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~415 MB",
        desktopEnvironment = "Pre-Installed PC QCOW2"
    ),
    FEDORA_CLOUD_BASE_ARM64_QCOW2(
        fileName = "Fedora-Cloud-Base-Generic-41-1.4.aarch64.qcow2",
        title = "Fedora 41 ARM64 Pre-Installed Ready-to-Boot QCOW2",
        subtitle = "Pre-installed Fedora 41 ARM64 VirtIO QCOW2 disk image ready for instant UEFI boot on Snapdragon ARM64.",
        defaultUrl = "https://dl.fedoraproject.org/pub/fedora/linux/releases/41/Cloud/aarch64/images/Fedora-Cloud-Base-Generic-41-1.4.aarch64.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~460 MB",
        desktopEnvironment = "Pre-Installed QCOW2"
    ),
    UBUNTU_CLOUD_ARM64_IMG(
        fileName = "noble-server-cloudimg-arm64.img",
        title = "Ubuntu 24.04 LTS ARM64 Pre-Installed QCOW2 Disk",
        subtitle = "Official Canonical pre-built Ubuntu 24.04 Noble ARM64 QCOW2 virtual disk image with VirtIO drivers pre-loaded.",
        defaultUrl = "https://cloud-images.ubuntu.com/noble/current/noble-server-cloudimg-arm64.img",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~610 MB",
        desktopEnvironment = "Pre-Installed QCOW2"
    ),
    UBUNTU_CLOUD_X64_IMG(
        fileName = "noble-server-cloudimg-amd64.img",
        title = "Ubuntu 24.04 LTS x86_64 Pre-Installed Ready-to-Boot QCOW2",
        subtitle = "Official Canonical pre-built Ubuntu 24.04 Noble 64-bit PC QCOW2 virtual disk image with VirtIO & AHCI drivers pre-installed.",
        defaultUrl = "https://cloud-images.ubuntu.com/noble/current/noble-server-cloudimg-amd64.img",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "x86_64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~640 MB",
        desktopEnvironment = "Pre-Installed PC QCOW2"
    ),
    ALPINE_NOCLOUD_ARM64_QCOW2(
        fileName = "nocloud_alpine-3.21.2-aarch64-uefi-tiny-r0.qcow2",
        title = "Alpine Linux 3.21 ARM64 Pre-Installed Instant QCOW2",
        subtitle = "Ultra-fast pre-installed Alpine ARM64 UEFI QCOW2 hard drive — boots to root login in under 3 seconds.",
        defaultUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/cloud/nocloud_alpine-3.21.2-aarch64-uefi-tiny-r0.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~110 MB",
        desktopEnvironment = "Instant Boot QCOW2"
    ),
    ALMALINUX_9_ARM64_QCOW2(
        fileName = "AlmaLinux-9-GenericCloud-latest.aarch64.qcow2",
        title = "AlmaLinux 9 ARM64 Pre-Installed Cloud QCOW2",
        subtitle = "Enterprise RHEL-compatible AlmaLinux 9 ARM64 QCOW2 image with VirtIO storage/network drivers pre-loaded.",
        defaultUrl = "https://repo.almalinux.org/almalinux/9/cloud/aarch64/images/AlmaLinux-9-GenericCloud-latest.aarch64.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~560 MB",
        desktopEnvironment = "AlmaLinux 9 QCOW2"
    ),
    ROCKY_9_ARM64_QCOW2(
        fileName = "Rocky-9-GenericCloud.aarch64.qcow2",
        title = "Rocky Linux 9 ARM64 Pre-Installed Cloud QCOW2",
        subtitle = "Official Rocky Linux 9 ARM64 GenericCloud QCOW2 virtual hard drive — boots cleanly on ARM64 UEFI.",
        defaultUrl = "https://download.rockylinux.org/pub/rocky/9/images/aarch64/Rocky-9-GenericCloud-Base.latest.aarch64.qcow2",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~610 MB",
        desktopEnvironment = "Rocky 9 QCOW2"
    ),
    FREEBSD_14_ARM64_QCOW2(
        fileName = "FreeBSD-14.2-RELEASE-arm64-aarch64-BASIC-CLOUDINIT-ufs.qcow2.xz",
        title = "FreeBSD 14.2 ARM64 CloudInit Image (.qcow2.xz)",
        subtitle = "Official FreeBSD 14.2 native ARM64 pre-installed disk image with pkg, ZFS/UFS and e1000e/VirtIO support.",
        defaultUrl = "https://download.freebsd.org/releases/VM-IMAGES/14.2-RELEASE/aarch64/Latest/FreeBSD-14.2-RELEASE-arm64-aarch64-BASIC-CLOUDINIT-ufs.qcow2.xz",
        category = VmAssetCategory.READY_TO_BOOT_QCOW2,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~380 MB",
        desktopEnvironment = "FreeBSD 14 ARM64"
    ),

    // 5. Security, Kali & Server VMs
    KALI_LINUX_ARM64_ISO(
        fileName = "kali-linux-2026.3-installer-arm64.iso",
        title = "Kali Linux 2026.3 ARM64 (XFCE / KDE)",
        subtitle = "Full-size official Offensive Security Kali Linux ARM64 image with penetration testing suite & desktop.",
        defaultUrl = "https://cdimage.kali.org/current/kali-linux-2026.3-installer-arm64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "aarch64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~3.8 GB",
        desktopEnvironment = "Kali XFCE / CLI"
    ),
    KALI_LIVE_X64_ISO(
        fileName = "kali-linux-2024.4-live-amd64.iso",
        title = "Kali Linux Live XFCE Desktop (x86_64 No-Install Live)",
        subtitle = "Pre-made bootable Kali Linux Live x86_64 DVD — boots directly into the full Kali XFCE graphical desktop.",
        defaultUrl = "https://cdimage.kali.org/current/kali-linux-2024.4-live-amd64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~4.2 GB",
        desktopEnvironment = "Kali Live XFCE GUI"
    ),
    ARCH_LINUX_X64_ISO(
        fileName = "archlinux-x86_64.iso",
        title = "Arch Linux Latest Release (x86_64)",
        subtitle = "Official rolling-release Arch Linux 64-bit bootable image with archinstall guided desktop installer.",
        defaultUrl = "https://geo.mirror.pkgbuild.com/iso/latest/archlinux-x86_64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "x86_64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~1.1 GB",
        desktopEnvironment = "Arch Linux Live"
    ),
    UBUNTU_SERVER_ARM64_ISO(
        fileName = "ubuntu-24.04.5-live-server-arm64.iso",
        title = "Ubuntu 24.04.5 LTS Live Server ARM64",
        subtitle = "Full official Ubuntu ARM64 server installer with cloud-init, Docker, SSH & KVM tooling.",
        defaultUrl = "https://cdimage.ubuntu.com/ubuntu/releases/noble/release/ubuntu-24.04.5-live-server-arm64.iso",
        fallbackUrl = "https://cdimage.ubuntu.com/releases/noble/release/ubuntu-24.04.5-live-server-arm64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~3.6 GB",
        desktopEnvironment = "Ubuntu Server CLI"
    ),
    ALPINE_VIRT_ARM64_ISO(
        fileName = "alpine-virt-3.21.3-aarch64.iso",
        title = "Alpine Linux 3.21 ARM64 Virt",
        subtitle = "Ultra-lightweight ARM64 Linux kernel tuned for QEMU VirtIO — boots in seconds at peak TCG speed.",
        defaultUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-virt-3.21.3-aarch64.iso",
        fallbackUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-virt-3.21.0-aarch64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~76 MB",
        desktopEnvironment = "Minimal CLI"
    ),
    GPARTED_LIVE_X64_ISO(
        fileName = "gparted-live-1.7.0-1-amd64.iso",
        title = "GParted Live 1.7 Partition & Rescue Desktop (x86_64)",
        subtitle = "Bootable Linux graphical disk partitioning & recovery suite — resize QCOW2 partitions, NTFS/EXT4/FAT32 volumes.",
        defaultUrl = "https://downloads.sourceforge.net/gparted/gparted-live-1.7.0-1-amd64.iso",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "x86_64",
        hasGuiDesktop = true,
        approximateSizeLabel = "~520 MB",
        desktopEnvironment = "GParted Fluxbox GUI"
    ),

    // 5. UEFI Firmware, SeaBIOS & VirtIO Driver ISOs
    ARM64_UEFI_FIRMWARE(
        fileName = "QEMU_EFI.fd",
        title = "ARM64 UEFI Firmware (TianoCore EDK2 Release)",
        subtitle = "Zero-debug EDK2 AArch64 Release UEFI firmware for fastest ARM64 Linux/Windows POST (-bios / pflash)",
        defaultUrl = "https://retrage.github.io/edk2-nightly/bin/RELEASEAARCH64_QEMU_EFI.fd",
        fallbackUrl = "https://raw.githubusercontent.com/qemu/qemu/master/pc-bios/edk2-aarch64-code.fd.bz2"
    ),
    ARM64_UEFI_VARS(
        fileName = "QEMU_VARS.fd",
        title = "ARM64 UEFI NVRAM Variable Store (64 MiB pflash)",
        subtitle = "TianoCore EDK2 AArch64 writable NVRAM template for persistent Windows 11 & Linux UEFI boot entries",
        defaultUrl = "https://retrage.github.io/edk2-nightly/bin/RELEASEAARCH64_QEMU_VARS.fd",
        fallbackUrl = "https://raw.githubusercontent.com/qemu/qemu/master/pc-bios/edk2-arm-vars.fd.bz2"
    ),
    ARM32_UEFI_FIRMWARE(
        fileName = "ARM32_QEMU_EFI.fd",
        title = "ARM32 / ARMv7 UEFI Firmware (EDK2 ArmVirt)",
        subtitle = "Open-source TianoCore EDK2 32-bit ARM UEFI firmware for lightweight ARMv7 virtual machines",
        defaultUrl = "https://retrage.github.io/edk2-nightly/bin/RELEASEARM_QEMU_EFI.fd",
        fallbackUrl = "https://raw.githubusercontent.com/qemu/qemu/master/pc-bios/edk2-arm-code.fd.bz2"
    ),
    QUBE_ARM_EFI_FIRMWARE(
        fileName = "QUBE_ARM_EFI.fd",
        title = "QubeVM ARM64 EDK2 UEFI Firmware (QUBE_ARM_EFI.fd)",
        subtitle = "Custom EDK2 AArch64 UEFI image from rhn-1k/QubeVM tuned for QEMU 11.1.x ARM64 virtual machines",
        defaultUrl = "https://raw.githubusercontent.com/rhn-1k/QubeVM/main/qube-android-lib/src/main/assets/roms/QUBE_ARM_EFI.fd"
    ),
    QUBE_ARM_VARS_FIRMWARE(
        fileName = "QUBE_ARM_VARS.fd",
        title = "QubeVM ARM64 NVRAM Variable Store (QUBE_ARM_VARS.fd)",
        subtitle = "64 MiB AArch64 NVRAM template from rhn-1k/QubeVM paired with QUBE_ARM_EFI.fd for pflash BootOrder persistence",
        defaultUrl = "https://raw.githubusercontent.com/rhn-1k/QubeVM/main/qube-android-lib/src/main/assets/roms/QUBE_ARM_VARS.fd"
    ),
    QUBE_X86_EFI_FIRMWARE(
        fileName = "QUBE_x86_EFI.fd",
        title = "QubeVM x86_64 EDK2 UEFI Firmware (QUBE_x86_EFI.fd)",
        subtitle = "OVMF x86_64 EDK2 UEFI image from rhn-1k/QubeVM for QEMU 11.1.x Q35 & PC virtual machines",
        defaultUrl = "https://raw.githubusercontent.com/rhn-1k/QubeVM/main/qube-android-lib/src/main/assets/roms/QUBE_x86_EFI.fd",
        expectedSha256 = "4d8946b7d5cc723d21f6d1c45f77b4cac97d6024fe5393b5f306f1d8d8062fcf"
    ),
    X86_64_UEFI_FIRMWARE(
        fileName = "OVMF.fd",
        title = "x86_64 UEFI Firmware (OVMF.fd)",
        subtitle = "EDK2 OVMF X64 UEFI firmware for 64-bit x86_64 PC/Q35 virtual machines (-bios)",
        defaultUrl = "https://retrage.github.io/edk2-nightly/bin/RELEASEX64_OVMF.fd"
    ),
    SEABIOS_FIRMWARE(
        fileName = "bios-256k.bin",
        title = "Legacy PC SeaBIOS Firmware (bios-256k.bin)",
        subtitle = "Open-source SeaBIOS legacy x86/i386 & Q35 MBR BIOS ROM (-bios)",
        defaultUrl = "https://raw.githubusercontent.com/qemu/qemu/master/pc-bios/bios-256k.bin",
        fallbackUrl = "https://gitlab.com/qemu-project/qemu/-/raw/master/pc-bios/bios-256k.bin"
    ),
    VIRTIO_WIN_DRIVER_ISO(
        fileName = "virtio-win.iso",
        title = "Fedora VirtIO Windows Driver ISO (virtio-win.iso)",
        subtitle = "Official Fedora open-source VirtIO storage, network (NetKVM), GPU, and audio drivers for Windows guests",
        defaultUrl = "https://fedorapeople.org/groups/virt/virtio-win/direct-downloads/stable-virtio/virtio-win.iso",
        fallbackUrl = "https://fedorapeople.org/groups/virt/virtio-win/direct-downloads/latest-virtio/virtio-win.iso"
    );

    val isDownloadableVm: Boolean
        get() = category != VmAssetCategory.FIRMWARE_DRIVERS

    companion object {
        val downloadableVmEntries: List<VmAssetId>
            get() = entries.filter { it.isDownloadableVm }

        val firmwareAndDriverEntries: List<VmAssetId>
            get() = entries.filter { !it.isDownloadableVm }
    }
}

enum class AssetDownloadPhase {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    VERIFYING_SHA256,
    VERIFIED_READY,
    HASH_MISMATCH,
    ERROR
}

data class ManagedVmAssetState(
    val assetId: VmAssetId,
    val localFilePath: String,
    val downloadUrl: String,
    val expectedSha256: String,
    val computedSha256: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val phase: AssetDownloadPhase = AssetDownloadPhase.NOT_DOWNLOADED,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isReadyForVm: Boolean
        get() = phase == AssetDownloadPhase.VERIFIED_READY && File(localFilePath).exists()
}

/**
 * Google Play Feature Delivery (`SplitInstallManager`) & W^X compliance status for optional
 * on-demand native engine modules (`:engine_arm64`, `:engine_x86_64`).
 */
enum class OnDemandModuleInstallState {
    INSTALLED_IN_NATIVE_LIB_DIR,
    AVAILABLE_ON_DEMAND,
    REQUESTING_SPLIT_INSTALL,
    REQUIRES_PLAY_STORE_OR_CI_APK
}

data class OnDemandEngineModuleStatus(
    val moduleName: String,
    val displayTitle: String,
    val targetBinaryName: String,
    val nativeBinaryPath: String,
    val binaryExistsInNativeDir: Boolean,
    val state: OnDemandModuleInstallState,
    val statusDetail: String
)

/**
 * Real OkHttp streaming Asset Downloader with live byte-level progress, SHA-256 verification,
 * and Google Play Feature Delivery (`SplitInstallManager`) reflection bridge.
 *
 * Compliant with Android W^X (`SELinux app_data_file` noexec rules): only non-executable data assets
 * (`QEMU_EFI.fd`, `OVMF.fd`, `virtio-win.iso`) are downloaded into `context.filesDir/assets/`, while
 * executable `.so` engines reside exclusively in `context.applicationInfo.nativeLibraryDir`.
 */
class VmAssetDownloadManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private fun executeHttpsSafe(rawUrl: String, rangeStartBytes: Long = 0L): okhttp3.Response {
        var currentUrl = forceHttpsUrl(rawUrl)
        var hops = 0
        while (hops < 10) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "SnapVM-Studio-Android/2.0 (OpenSource-QEMU-Frontend)")
                .get()
            if (rangeStartBytes > 0L) {
                reqBuilder.header("Range", "bytes=$rangeStartBytes-")
            }
            val request = reqBuilder.build()
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) {
                    throw java.io.IOException("HTTP $code redirect missing Location header")
                }
                val resolved = request.url.resolve(location)?.toString() ?: location
                currentUrl = forceHttpsUrl(resolved)
                hops++
                continue
            }
            return response
        }
        throw java.io.IOException("Too many HTTP redirects (>10) for $rawUrl")
    }

    private fun forceHttpsUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
    }

    val assetsDir: File = File(context.filesDir, "assets").apply { mkdirs() }

    private val activeDownloadJobs = mutableMapOf<VmAssetId, Job>()
    private val pausedAssetIds = java.util.Collections.synchronizedSet(mutableSetOf<VmAssetId>())

    private val _assetsState = MutableStateFlow<Map<VmAssetId, ManagedVmAssetState>>(emptyMap())
    val assetsState: StateFlow<Map<VmAssetId, ManagedVmAssetState>> = _assetsState.asStateFlow()

    private val _onDemandModules = MutableStateFlow<List<OnDemandEngineModuleStatus>>(emptyList())
    val onDemandModules: StateFlow<List<OnDemandEngineModuleStatus>> = _onDemandModules.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            refreshLocalAssetInventory()
            refreshOnDemandModuleStatuses()
        }
    }

    fun refreshLocalAssetInventory() {
        val currentMap = _assetsState.value
        val updated = mutableMapOf<VmAssetId, ManagedVmAssetState>()

        for (asset in VmAssetId.entries) {
            val file = File(assetsDir, asset.fileName)
            val existingState = currentMap[asset]
            if (existingState?.phase == AssetDownloadPhase.DOWNLOADING) {
                updated[asset] = existingState
                continue
            }

            if (file.exists() && file.length() > 0L) {
                val sha256 = existingState?.computedSha256 ?: computeFileSha256(file)
                val expected = existingState?.expectedSha256 ?: asset.expectedSha256
                val hashMatches = expected.isBlank() || expected.equals(sha256, ignoreCase = true)
                updated[asset] = ManagedVmAssetState(
                    assetId = asset,
                    localFilePath = file.absolutePath,
                    downloadUrl = existingState?.downloadUrl ?: asset.defaultUrl,
                    expectedSha256 = expected,
                    computedSha256 = sha256,
                    downloadedBytes = file.length(),
                    totalBytes = file.length(),
                    phase = if (hashMatches) AssetDownloadPhase.VERIFIED_READY else AssetDownloadPhase.HASH_MISMATCH,
                    errorMessage = if (hashMatches) null else "SHA-256 mismatch (expected $expected, got $sha256)"
                )
            } else {
                val partFile = File(assetsDir, "${asset.fileName}.part")
                if (partFile.exists() && partFile.length() > 0L) {
                    updated[asset] = ManagedVmAssetState(
                        assetId = asset,
                        localFilePath = file.absolutePath,
                        downloadUrl = existingState?.downloadUrl ?: asset.defaultUrl,
                        expectedSha256 = existingState?.expectedSha256 ?: asset.expectedSha256,
                        computedSha256 = null,
                        downloadedBytes = partFile.length(),
                        totalBytes = existingState?.totalBytes ?: -1L,
                        phase = AssetDownloadPhase.PAUSED,
                        errorMessage = null
                    )
                } else {
                    updated[asset] = ManagedVmAssetState(
                        assetId = asset,
                        localFilePath = file.absolutePath,
                        downloadUrl = existingState?.downloadUrl ?: asset.defaultUrl,
                        expectedSha256 = existingState?.expectedSha256 ?: asset.expectedSha256,
                        computedSha256 = null,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                        phase = AssetDownloadPhase.NOT_DOWNLOADED
                    )
                }
            }
        }
        _assetsState.value = updated
    }

    fun updateAssetUrlOrExpectedSha(assetId: VmAssetId, customUrl: String, expectedSha256: String) {
        _assetsState.update { current ->
            val prev = current[assetId] ?: return@update current
            current + (assetId to prev.copy(
                downloadUrl = customUrl.trim().ifBlank { assetId.defaultUrl },
                expectedSha256 = expectedSha256.trim().lowercase()
            ))
        }
    }

    /**
     * Streams the requested firmware or driver ISO over HTTPS via OkHttp into `context.filesDir/assets/`,
     * computes its SHA-256 digest on the fly, updates byte-level progress, and verifies integrity.
     */
    fun downloadAsset(
        assetId: VmAssetId,
        resumeIfPossible: Boolean = true,
        onComplete: ((ManagedVmAssetState) -> Unit)? = null
    ) {
        pausedAssetIds.remove(assetId)
        activeDownloadJobs[assetId]?.cancel()

        val job = scope.launch(Dispatchers.IO) {
            val current = _assetsState.value[assetId] ?: ManagedVmAssetState(
                assetId = assetId,
                localFilePath = File(assetsDir, assetId.fileName).absolutePath,
                downloadUrl = assetId.defaultUrl,
                expectedSha256 = assetId.expectedSha256
            )
            val targetFile = File(assetsDir, assetId.fileName)
            val tempFile = File(assetsDir, "${assetId.fileName}.part")
            val existingPartialBytes = if (resumeIfPossible && tempFile.exists() && tempFile.length() > 0L) {
                tempFile.length()
            } else {
                if (tempFile.exists()) tempFile.delete()
                0L
            }

            updateState(
                assetId,
                current.copy(
                    downloadedBytes = existingPartialBytes,
                    totalBytes = current.totalBytes,
                    computedSha256 = null,
                    phase = AssetDownloadPhase.DOWNLOADING,
                    errorMessage = null
                )
            )

            try {
                var response = executeHttpsSafe(current.downloadUrl, rangeStartBytes = existingPartialBytes)
                if (!response.isSuccessful && response.code != 416 && !assetId.fallbackUrl.isNullOrBlank() &&
                    current.downloadUrl == assetId.defaultUrl
                ) {
                    response.close()
                    response = executeHttpsSafe(assetId.fallbackUrl, rangeStartBytes = existingPartialBytes)
                }

                // If server rejected Range with 416 or sent full 200 without partial content, start cleanly from 0
                if (response.code == 416) {
                    response.close()
                    if (tempFile.exists()) tempFile.delete()
                    response = executeHttpsSafe(current.downloadUrl, rangeStartBytes = 0L)
                }

                response.use { res ->
                    if (!res.isSuccessful) {
                        val failState = current.copy(
                            phase = AssetDownloadPhase.ERROR,
                            errorMessage = "HTTP ${res.code}: ${res.message}"
                        )
                        updateState(assetId, failState)
                        onComplete?.invoke(failState)
                        return@use
                    }

                    val body = res.body
                    if (body == null) {
                        val failState = current.copy(
                            phase = AssetDownloadPhase.ERROR,
                            errorMessage = "Empty HTTP response body"
                        )
                        updateState(assetId, failState)
                        onComplete?.invoke(failState)
                        return@use
                    }

                    val isResumed206 = res.code == 206 && existingPartialBytes > 0L
                    if (!isResumed206 && tempFile.exists() && existingPartialBytes > 0L) {
                        tempFile.delete()
                    }
                    val baseOffset = if (isResumed206) existingPartialBytes else 0L
                    val bodyLen = body.contentLength()
                    val totalExpectedBytes = if (bodyLen > 0L) baseOffset + bodyLen else -1L
                    var bytesReadTotal = baseOffset
                    var lastEmitTime = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile, isResumed206).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (!isActive) throw CancellationException("Download cancelled")
                                output.write(buffer, 0, read)
                                bytesReadTotal += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 80L) {
                                    lastEmitTime = now
                                    updateState(
                                        assetId,
                                        current.copy(
                                            downloadedBytes = bytesReadTotal,
                                            totalBytes = totalExpectedBytes,
                                            phase = AssetDownloadPhase.DOWNLOADING,
                                            errorMessage = null
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    updateState(
                        assetId,
                        current.copy(
                            downloadedBytes = bytesReadTotal,
                            totalBytes = if (totalExpectedBytes > 0) totalExpectedBytes else bytesReadTotal,
                            phase = AssetDownloadPhase.VERIFYING_SHA256
                        )
                    )

                    val actualSha256 = computeFileSha256(tempFile)
                    val expectedSha = (_assetsState.value[assetId]?.expectedSha256 ?: "").trim().lowercase()

                    if (expectedSha.isNotEmpty() && !expectedSha.equals(actualSha256, ignoreCase = true)) {
                        tempFile.delete()
                        val mismatchState = current.copy(
                            downloadedBytes = bytesReadTotal,
                            totalBytes = bytesReadTotal,
                            computedSha256 = actualSha256,
                            phase = AssetDownloadPhase.HASH_MISMATCH,
                            errorMessage = "SHA-256 verification failed! Expected $expectedSha but computed $actualSha256"
                        )
                        updateState(assetId, mismatchState)
                        onComplete?.invoke(mismatchState)
                        return@use
                    }

                    if (targetFile.exists()) targetFile.delete()
                    val unpackedFromZip = unpackZipDiskIfNeeded(tempFile, targetFile)
                    if (unpackedFromZip) {
                        tempFile.delete()
                    } else {
                        val renamed = tempFile.renameTo(targetFile)
                        if (!renamed) {
                            tempFile.copyTo(targetFile, overwrite = true)
                            tempFile.delete()
                        }
                    }

                    val verifiedState = current.copy(
                        localFilePath = targetFile.absolutePath,
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        computedSha256 = actualSha256,
                        phase = AssetDownloadPhase.VERIFIED_READY,
                        errorMessage = null
                    )
                    updateState(assetId, verifiedState)
                    onComplete?.invoke(verifiedState)
                }
            } catch (ce: CancellationException) {
                if (pausedAssetIds.remove(assetId) && tempFile.exists()) {
                    val savedBytes = tempFile.length()
                    val prevTotal = _assetsState.value[assetId]?.totalBytes ?: current.totalBytes
                    updateState(
                        assetId,
                        current.copy(
                            downloadedBytes = savedBytes,
                            totalBytes = prevTotal,
                            phase = AssetDownloadPhase.PAUSED,
                            errorMessage = null
                        )
                    )
                } else {
                    tempFile.delete()
                    updateState(
                        assetId,
                        current.copy(
                            downloadedBytes = 0L,
                            phase = AssetDownloadPhase.NOT_DOWNLOADED,
                            errorMessage = "Download cancelled"
                        )
                    )
                }
            } catch (e: Exception) {
                val errState = current.copy(
                    downloadedBytes = if (tempFile.exists()) tempFile.length() else 0L,
                    phase = AssetDownloadPhase.ERROR,
                    errorMessage = e.message ?: e.javaClass.simpleName
                )
                updateState(assetId, errState)
                onComplete?.invoke(errState)
            }
        }
        activeDownloadJobs[assetId] = job
    }

    fun pauseDownload(assetId: VmAssetId) {
        pausedAssetIds.add(assetId)
        activeDownloadJobs[assetId]?.cancel()
        activeDownloadJobs.remove(assetId)
    }

    fun cancelDownload(assetId: VmAssetId) {
        pausedAssetIds.remove(assetId)
        activeDownloadJobs[assetId]?.cancel()
        activeDownloadJobs.remove(assetId)
        val partFile = File(assetsDir, "${assetId.fileName}.part")
        if (partFile.exists()) partFile.delete()
        refreshLocalAssetInventory()
    }

    fun deleteDownloadedAsset(assetId: VmAssetId) {
        cancelDownload(assetId)
        val file = File(assetsDir, assetId.fileName)
        if (file.exists()) file.delete()
        refreshLocalAssetInventory()
    }

    /**
     * Checks `context.applicationInfo.nativeLibraryDir` for `:engine_arm64` (`libqemu-system-aarch64.so`)
     * and `:engine_x86_64` (`libqemu-system-x86_64.so`) and bridges with Google Play Feature Delivery
     * (`com.google.android.play.core.splitinstall.SplitInstallManagerFactory`) when available.
     */
    fun refreshOnDemandModuleStatuses() {
        val nativeDir = context.applicationInfo.nativeLibraryDir ?: ""
        val arm64Bin = File(nativeDir, "libqemu-system-aarch64.so")
        val x8664Bin = File(nativeDir, "libqemu-system-x86_64.so")

        val installedPlayModules = queryPlaySplitInstallInstalledModules()

        val arm64ValidElf = QemuVirtualizationEngine.isValidElfBinary(arm64Bin)
        val x8664ValidElf = QemuVirtualizationEngine.isValidElfBinary(x8664Bin)

        val arm64Installed = arm64ValidElf || installedPlayModules.contains("engine_arm64")
        val x8664Installed = x8664ValidElf || installedPlayModules.contains("engine_x86_64")

        val arm64Module = OnDemandEngineModuleStatus(
            moduleName = "engine_arm64",
            displayTitle = ":engine_arm64 (QEMU AArch64 + Termux Deps)",
            targetBinaryName = "libqemu-system-aarch64.so",
            nativeBinaryPath = arm64Bin.absolutePath,
            binaryExistsInNativeDir = arm64ValidElf,
            state = if (arm64Installed) {
                OnDemandModuleInstallState.INSTALLED_IN_NATIVE_LIB_DIR
            } else {
                OnDemandModuleInstallState.AVAILABLE_ON_DEMAND
            },
            statusDetail = if (arm64ValidElf) {
                "Verified ELF binary in nativeLibraryDir (W^X SELinux compliant)"
            } else {
                "Not in nativeLibraryDir — request Play Feature Delivery (:engine_arm64) or build via GitHub Actions APK workflow"
            }
        )

        val x8664Module = OnDemandEngineModuleStatus(
            moduleName = "engine_x86_64",
            displayTitle = ":engine_x86_64 (QEMU x86_64 + MTTCG/KVM)",
            targetBinaryName = "libqemu-system-x86_64.so",
            nativeBinaryPath = x8664Bin.absolutePath,
            binaryExistsInNativeDir = x8664ValidElf,
            state = if (x8664Installed) {
                OnDemandModuleInstallState.INSTALLED_IN_NATIVE_LIB_DIR
            } else {
                OnDemandModuleInstallState.AVAILABLE_ON_DEMAND
            },
            statusDetail = if (x8664ValidElf) {
                "Verified ELF binary in nativeLibraryDir (W^X SELinux compliant)"
            } else {
                "Not in nativeLibraryDir — request Play Feature Delivery (:engine_x86_64) or build via GitHub Actions APK workflow"
            }
        )

        _onDemandModules.value = listOf(arm64Module, x8664Module)
    }

    /**
     * Initiates an on-demand dynamic feature module request via Google Play Feature Delivery
     * (`SplitInstallManager.startInstall(SplitInstallRequest)`), falling back gracefully with
     * diagnostic feedback when running outside a Play Store App Bundle install session.
     */
    fun requestOnDemandEngineModule(
        moduleName: String,
        onStatusMessage: (String) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            _onDemandModules.update { list ->
                list.map {
                    if (it.moduleName == moduleName) {
                        it.copy(
                            state = OnDemandModuleInstallState.REQUESTING_SPLIT_INSTALL,
                            statusDetail = "Requesting SplitInstallManager.startInstall(:$moduleName)..."
                        )
                    } else {
                        it
                    }
                }
            }

            try {
                val factoryClass = Class.forName("com.google.android.play.core.splitinstall.SplitInstallManagerFactory")
                val createMethod = factoryClass.getMethod("create", Context::class.java)
                val manager = createMethod.invoke(null, context)

                val reqBuilderClass = Class.forName("com.google.android.play.core.splitinstall.SplitInstallRequest")
                val newBuilderMethod = reqBuilderClass.getMethod("newBuilder")
                val builder = newBuilderMethod.invoke(null)
                val addModuleMethod = builder.javaClass.getMethod("addModule", String::class.java)
                addModuleMethod.invoke(builder, moduleName)
                val buildMethod = builder.javaClass.getMethod("build")
                val request = buildMethod.invoke(builder)

                val startInstallMethod = manager.javaClass.getMethod("startInstall", reqBuilderClass)
                startInstallMethod.invoke(manager, request)

                onStatusMessage("Submitted Play Feature Delivery request for :$moduleName")
            } catch (_: ClassNotFoundException) {
                val msg = "Play Feature Delivery (: $moduleName): Standalone APK install detected. To bundle pre-built Termux ARM64 .so engines directly into nativeLibraryDir, run .github/workflows/build-apk.yml."
                _onDemandModules.update { list ->
                    list.map {
                        if (it.moduleName == moduleName) {
                            it.copy(
                                state = OnDemandModuleInstallState.REQUIRES_PLAY_STORE_OR_CI_APK,
                                statusDetail = msg
                            )
                        } else {
                            it
                        }
                    }
                }
                onStatusMessage(msg)
            } catch (e: Exception) {
                val msg = "SplitInstallManager request for :$moduleName returned: ${e.message ?: e.javaClass.simpleName}"
                _onDemandModules.update { list ->
                    list.map {
                        if (it.moduleName == moduleName) {
                            it.copy(
                                state = OnDemandModuleInstallState.REQUIRES_PLAY_STORE_OR_CI_APK,
                                statusDetail = msg
                            )
                        } else {
                            it
                        }
                    }
                }
                onStatusMessage(msg)
            }
        }
    }

    private fun queryPlaySplitInstallInstalledModules(): Set<String> {
        return try {
            val factoryClass = Class.forName("com.google.android.play.core.splitinstall.SplitInstallManagerFactory")
            val createMethod = factoryClass.getMethod("create", Context::class.java)
            val manager = createMethod.invoke(null, context)
            val getInstalledMethod = manager.javaClass.getMethod("getInstalledModules")
            @Suppress("UNCHECKED_CAST")
            (getInstalledMethod.invoke(manager) as? Set<String>) ?: emptySet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun unpackZipDiskIfNeeded(tempFile: File, targetFile: File): Boolean {
        if (!tempFile.exists() || tempFile.length() < 16L) return false
        val header = ByteArray(4)
        try {
            FileInputStream(tempFile).use { fis ->
                if (fis.read(header) != 4) return false
            }
        } catch (_: Exception) {
            return false
        }
        // Standard PKZIP magic bytes: 0x50 ('P'), 0x4B ('K'), 0x03, 0x04
        val isZip = header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
        if (!isZip) return false

        return try {
            java.util.zip.ZipInputStream(FileInputStream(tempFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val lower = entry.name.lowercase()
                    if (!entry.isDirectory && (
                            lower.endsWith(".iso") ||
                                lower.endsWith(".qcow2") ||
                                lower.endsWith(".img") ||
                                lower.endsWith(".vhd") ||
                                lower.endsWith(".vdi") ||
                                lower.endsWith(".vmdk")
                            )
                    ) {
                        FileOutputStream(targetFile).use { fos ->
                            val buf = ByteArray(64 * 1024)
                            var r: Int
                            while (zis.read(buf).also { r = it } != -1) {
                                fos.write(buf, 0, r)
                            }
                        }
                        zis.closeEntry()
                        return true
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun updateState(assetId: VmAssetId, newState: ManagedVmAssetState) {
        _assetsState.update { current ->
            current + (assetId to newState)
        }
    }

    companion object {
        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16 * 1024)
                var r: Int
                while (fis.read(buf).also { r = it } != -1) {
                    digest.update(buf, 0, r)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
