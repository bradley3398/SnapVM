package com.example.engine

import com.example.data.VirtualMachineEntity

enum class HealthFindingSeverity {
    INFO,
    OPTIMIZATION,
    WARNING
}

data class VmHealthFinding(
    val title: String,
    val detail: String,
    val severity: HealthFindingSeverity
)

data class VmHealthReport(
    val score: Int,
    val badgeLabel: String,
    val canAutoOptimize: Boolean,
    val hasBlockingIssue: Boolean,
    val findings: List<VmHealthFinding>
)

/**
 * Real pre-boot compatibility and performance auditor for [VirtualMachineEntity].
 * Inspects architecture driver rules, host RAM budget, QEMU I/O data-plane flags,
 * Windows enlightenments, and probed QEMU capabilities so users can auto-tune any VM in 1 tap.
 */
object VmBootHealthAdvisor {

    fun auditVm(
        vm: VirtualMachineEntity,
        hostSpecs: HostSystemSpecs,
        preFlight: QemuPreFlightStatus? = null
    ): VmHealthReport {
        val findings = mutableListOf<VmHealthFinding>()
        var score = 100
        var optimizable = false
        var blocking = false

        // 1. Storage / boot media check
        val hasPrimary = vm.primaryImageUri.isNotBlank()
        val hasIso = !vm.driverIsoUri.isNullOrBlank()
        val hasDirectKernel = !vm.kernelUri.isNullOrBlank()
        if (!hasPrimary && !hasIso && !hasDirectKernel) {
            blocking = true
            score -= 35
            findings += VmHealthFinding(
                title = "No boot media or virtual disk attached",
                detail = "Mount a QCOW2/RAW drive or bootable ISO before launching.",
                severity = HealthFindingSeverity.WARNING
            )
        }

        // 2. Host RAM budget guard against Android Low Memory Killer (LMK)
        if (hostSpecs.totalRamMb > 0) {
            val safeCapMb = computeSafeRamCapMb(hostSpecs.totalRamMb)
            if (vm.ramLimitMb > safeCapMb) {
                optimizable = true
                score -= 20
                findings += VmHealthFinding(
                    title = "RAM exceeds safe host headroom (${vm.ramLimitMb} MB)",
                    detail = "Recommended max on ${hostSpecs.totalRamMb} MB device is $safeCapMb MB to prevent Android LMK termination.",
                    severity = HealthFindingSeverity.WARNING
                )
            }
        }

        // 3. Architecture hardware compatibility check
        if (vm.engineType == VirtualizationEngineType.QEMU) {
            val coerced = QemuCommandBuilder.coerceVmHardwareForArch(vm, vm.architecture)
            if (coerced.vgaCard != vm.vgaCard ||
                coerced.cpuModel != vm.cpuModel ||
                coerced.nicModel != vm.nicModel ||
                coerced.storageController != vm.storageController ||
                coerced.bootloaderMode != vm.bootloaderMode ||
                coerced.audioDevice != vm.audioDevice
            ) {
                optimizable = true
                score -= 22
                findings += VmHealthFinding(
                    title = "Incompatible device selected for ${vm.architecture}",
                    detail = "Auto-fix coerces GPU/CPU/NIC/storage/bootloader to architecture-safe ${vm.architecture} drivers.",
                    severity = HealthFindingSeverity.WARNING
                )
            }

            // 4. I/O data-plane & cache fast-path
            if (!vm.ioThreadEnabled || vm.diskCacheMode == "writethrough" || !vm.virtioRngEnabled) {
                optimizable = true
                score -= 10
                findings += VmHealthFinding(
                    title = "Storage I/O or RNG fast-path disabled",
                    detail = "Enable asynchronous IOThread0, writeback cache, and virtio-rng for faster OS boot.",
                    severity = HealthFindingSeverity.OPTIMIZATION
                )
            }

            // 5. Windows x86/x86_64 enlightenments
            val isX86 = vm.architecture == QemuCommandBuilder.ARCH_X86_64 || vm.architecture == QemuCommandBuilder.ARCH_I386
            val isWindows = vm.osFamily.equals("Windows", ignoreCase = true)
            if (isX86 && isWindows && (!vm.hyperVEnlightenments || !vm.noHpetOnX86)) {
                optimizable = true
                score -= 10
                findings += VmHealthFinding(
                    title = "Windows x86 enlightenments off",
                    detail = "Enabling Hyper-V enlightenments and disabling HPET reduces TCG timer overhead.",
                    severity = HealthFindingSeverity.OPTIMIZATION
                )
            }

            // 6. Probed SDL2 capability vs selected display backend
            if (preFlight != null &&
                vm.displayBackend == QemuCommandBuilder.DISPLAY_SDL_NATIVE &&
                !preFlight.capabilities.supportsNativeSdl
            ) {
                optimizable = true
                score -= 5
                findings += VmHealthFinding(
                    title = "Native SDL2 unavailable on current binary",
                    detail = "Will auto-fallback to triple-buffered SurfaceView VNC or switch explicitly to VNC/SPICE.",
                    severity = HealthFindingSeverity.INFO
                )
            }

            // 7. SPICE audio alignment
            if (vm.displayBackend == QemuCommandBuilder.DISPLAY_SPICE &&
                vm.audioBackend != "none" &&
                vm.audioBackend != "spice" &&
                (preFlight == null || preFlight.capabilities.supportsSpiceAudio)
            ) {
                optimizable = true
                score -= 6
                findings += VmHealthFinding(
                    title = "Audio backend can sync via SPICE",
                    detail = "Switch audio backend to spice so video and guest audio stream together cleanly.",
                    severity = HealthFindingSeverity.OPTIMIZATION
                )
            }
        }

        val clampedScore = score.coerceIn(0, 100)
        val badge = when {
            blocking -> "Needs Disk"
            clampedScore >= 92 && !optimizable -> "Optimal"
            clampedScore >= 75 -> "Tune Ready"
            else -> "Check Config"
        }

        return VmHealthReport(
            score = clampedScore,
            badgeLabel = badge,
            canAutoOptimize = optimizable,
            hasBlockingIssue = blocking,
            findings = findings
        )
    }

    fun applyAutoOptimize(
        vm: VirtualMachineEntity,
        hostSpecs: HostSystemSpecs,
        preFlight: QemuPreFlightStatus? = null
    ): VirtualMachineEntity {
        var tuned = QemuCommandBuilder.coerceVmHardwareForArch(vm, vm.architecture)

        if (hostSpecs.totalRamMb > 0) {
            val safeCapMb = computeSafeRamCapMb(hostSpecs.totalRamMb)
            if (tuned.ramLimitMb > safeCapMb) {
                tuned = tuned.copy(ramLimitMb = safeCapMb)
            }
        }

        val isX86 = tuned.architecture == QemuCommandBuilder.ARCH_X86_64 ||
            tuned.architecture == QemuCommandBuilder.ARCH_I386
        val isWindows = tuned.osFamily.equals("Windows", ignoreCase = true)

        tuned = tuned.copy(
            ioThreadEnabled = true,
            virtioRngEnabled = true,
            virtioBalloonEnabled = true,
            diskCacheMode = if (tuned.diskCacheMode == "writethrough") "writeback" else tuned.diskCacheMode,
            hyperVEnlightenments = if (isX86 && isWindows) true else tuned.hyperVEnlightenments,
            noHpetOnX86 = if (isX86 && isWindows) true else tuned.noHpetOnX86,
            displayBackend = if (preFlight != null &&
                tuned.displayBackend == QemuCommandBuilder.DISPLAY_SDL_NATIVE &&
                !preFlight.capabilities.supportsNativeSdl
            ) {
                QemuCommandBuilder.DISPLAY_VNC
            } else {
                tuned.displayBackend
            },
            audioBackend = if (tuned.displayBackend == QemuCommandBuilder.DISPLAY_SPICE &&
                tuned.audioBackend != "none" &&
                (preFlight == null || preFlight.capabilities.supportsSpiceAudio)
            ) {
                "spice"
            } else {
                tuned.audioBackend
            }
        )

        return tuned
    }

    fun computeSafeRamCapMb(totalHostRamMb: Int): Int {
        if (totalHostRamMb <= 0) return 4096
        val rawCap = (totalHostRamMb * 0.68).toInt().coerceAtLeast(512)
        return ((rawCap / 256) * 256).coerceAtLeast(512)
    }
}
