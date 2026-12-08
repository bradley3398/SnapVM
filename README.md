# SnapVM Studio (Android)

Native Kotlin & Jetpack Compose Android rewrite of **SnapVM Studio** (`bradley3398/SnapVM`), built with Material 3, Room, Jetpack DataStore, and Navigation Compose.

## Features Implemented
- **Machines Hub & Quick-Start OS Presets**: Deploy pre-configured Windows 11 ARM64, Windows 7 Aero x64, Ubuntu Desktop 24.04, and Alpine Linux profiles, or build custom VMs, clone configs, and manage VM snapshots.
- **VM Architect**: Configure ARM64 (`aarch64`), `x86_64`, and `i386` profiles with vCPU core counts, RAM allocation, TCG multi-threading, big.LITTLE core pinning, UFS 4.1 Direct I/O flags, VirtIO-GPU 3D / Mesa Turnip / VirGL / SDL2 / SPICE display drivers, Intel HDA 44.1 kHz audio, 14+ UEFI/BIOS/iPXE/Direct Kernel firmware profiles, SAF ISO mounting, and real-time QEMU CLI export.
- **Live Display & Serial Console**: Interactive console monitor with pause/resume/reset/ACPI power off controls, HID shortcut keys, audio/pointer toggles, snapshot capture, and serial command shell.
- **Virtual Disk & Firmware Manager**: Create, resize, convert, and LUKS AES-256 protect `.qcow2`, `.raw`, `.vmdk`, `.vhdx`, `.vhd`, and `.vdi` disk images on-device, import/export images via Android Storage Access Framework, and browse 14 firmware ROM profiles.
- **Host Silicon Telemetry & 6 OS Themes**: Real-time Android hardware inspection (SoC, ABI, 4 KB / 16 KB page alignment check, RAM, storage, and CPU core frequencies) alongside 6 persisted OS-inspired themes (SnapVM Dark, Windows 95, Windows XP Luna, Windows 7 Aero, Windows 11, and macOS).
