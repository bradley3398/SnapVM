package com.example.model

import com.example.data.VirtualDiskEntity
import com.example.data.VirtualMachineEntity

object QemuCommandBuilder {

    fun buildCommand(
        vm: VirtualMachineEntity,
        attachedDisk: VirtualDiskEntity?,
        firmware: FirmwareRomEntry?
    ): String {
        val arch = VmArchitecture.fromId(vm.architecture)
        val display = DisplayDriver.fromId(vm.displayDriver)
        val renderer = GpuRenderer.fromId(vm.renderer)
        val audio = AudioDevice.fromId(vm.audioDevice)

        val parts = mutableListOf<String>()

        if (vm.pinPerformanceCores) {
            parts += "taskset -c 4-7"
        }

        parts += arch.qemuBinary
        parts += "-name \"${vm.name}\""
        parts += "-machine ${vm.machineType}"
        parts += "-cpu ${vm.cpuModel}"
        parts += "-smp ${vm.cpuCores},sockets=1,cores=${vm.cpuCores},threads=1"
        parts += "-m ${vm.ramMb}M"

        val tcgFlag = if (vm.tcgMultiThread) "tcg,thread=multi" else "tcg,thread=single"
        parts += "-accel $tcgFlag"

        if (firmware != null) {
            when {
                firmware.id == "direct_kernel" -> {
                    parts += "-kernel Image -initrd initramfs.img -append \"console=ttyAMA0\""
                }
                firmware.id.contains("ipxe") -> {
                    parts += "-netdev user,id=net0 -device virtio-net-pci,netdev=net0,romfile=${firmware.romFile}"
                }
                else -> {
                    parts += "-bios ${firmware.romFile}"
                }
            }
        }

        parts += "-device ${display.qemuFlag}"
        parts += "-display ${renderer.backendFlag}"

        if (audio != AudioDevice.NONE) {
            parts += "-audiodev pa,id=snd0,out.frequency=44100 -device ${audio.qemuFlag} -device hda-duplex,audiodev=snd0"
        }

        if (attachedDisk != null) {
            val cacheFlags = if (vm.ufsDirectIo) "cache=none,aio=io_uring" else "cache=writeback"
            val formatExt = attachedDisk.format.lowercase()
            parts += "-drive file=\"${attachedDisk.fileName}\",format=$formatExt,if=virtio,$cacheFlags"
        }

        if (!vm.isoDisplayName.isNullOrBlank()) {
            parts += "-cdrom \"${vm.isoDisplayName}\" -boot order=dc"
        }

        parts += "-device qemu-xhci -device usb-kbd -device usb-tablet"
        parts += "-serial mon:stdio"

        return parts.joinToString(" \\\n  ")
    }
}
