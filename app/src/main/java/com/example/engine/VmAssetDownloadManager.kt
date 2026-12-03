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
    GUI_FAST("Instant GUI"),
    ARM64_FULL_GUI("ARM64 Full GUI"),
    X86_FULL_GUI("x86_64 Full GUI"),
    SERVER_SECURITY_CLI("Security & Server"),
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

    // 4. Security, Server & Compact CLI VMs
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
    DEBIAN_NOCLOUD_ARM64_QCOW2(
        fileName = "debian-12-nocloud-arm64.qcow2",
        title = "Debian 12 ARM64 Ready-to-Boot QCOW2",
        subtitle = "Pre-installed Debian ARM64 VirtIO disk image — boots straight to root shell with zero installer wait.",
        defaultUrl = "https://cloud.debian.org/images/cloud/bookworm/latest/debian-12-nocloud-arm64.qcow2",
        category = VmAssetCategory.SERVER_SECURITY_CLI,
        targetArch = "aarch64",
        hasGuiDesktop = false,
        approximateSizeLabel = "~391 MB",
        desktopEnvironment = "Pre-Installed CLI"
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

    private fun executeHttpsSafe(rawUrl: String): okhttp3.Response {
        var currentUrl = forceHttpsUrl(rawUrl)
        var hops = 0
        while (hops < 10) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "SnapVM-Studio-Android/2.0 (OpenSource-QEMU-Frontend)")
                .get()
                .build()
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
        onComplete: ((ManagedVmAssetState) -> Unit)? = null
    ) {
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
            if (tempFile.exists()) tempFile.delete()

            updateState(
                assetId,
                current.copy(
                    downloadedBytes = 0L,
                    totalBytes = -1L,
                    computedSha256 = null,
                    phase = AssetDownloadPhase.DOWNLOADING,
                    errorMessage = null
                )
            )

            try {
                var response = executeHttpsSafe(current.downloadUrl)
                if (!response.isSuccessful && !assetId.fallbackUrl.isNullOrBlank() &&
                    current.downloadUrl == assetId.defaultUrl
                ) {
                    response.close()
                    response = executeHttpsSafe(assetId.fallbackUrl)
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

                    val contentLength = body.contentLength()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var bytesReadTotal = 0L
                    var lastEmitTime = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (!isActive) throw CancellationException("Download cancelled")
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                bytesReadTotal += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 80L) {
                                    lastEmitTime = now
                                    updateState(
                                        assetId,
                                        current.copy(
                                            downloadedBytes = bytesReadTotal,
                                            totalBytes = contentLength,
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
                            totalBytes = if (contentLength > 0) contentLength else bytesReadTotal,
                            phase = AssetDownloadPhase.VERIFYING_SHA256
                        )
                    )

                    val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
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
                    val renamed = tempFile.renameTo(targetFile)
                    if (!renamed) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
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
                tempFile.delete()
                updateState(
                    assetId,
                    current.copy(
                        downloadedBytes = 0L,
                        phase = AssetDownloadPhase.NOT_DOWNLOADED,
                        errorMessage = "Download cancelled"
                    )
                )
            } catch (e: Exception) {
                tempFile.delete()
                val errState = current.copy(
                    phase = AssetDownloadPhase.ERROR,
                    errorMessage = e.message ?: e.javaClass.simpleName
                )
                updateState(assetId, errState)
                onComplete?.invoke(errState)
            }
        }
        activeDownloadJobs[assetId] = job
    }

    fun cancelDownload(assetId: VmAssetId) {
        activeDownloadJobs[assetId]?.cancel()
        activeDownloadJobs.remove(assetId)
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
