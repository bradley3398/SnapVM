# SnapVM Studio — Native ARM64 & x86_64 QEMU 11.1.4 Virtualization Engine for Android

**Creator & Lead Architect:** **Lord Bradley Callison**  
**Package ID:** `com.aistudio.snapvmstudio.kxmpzq` • **Version:** `14.0 (Build 14)` • **License:** `GPL-2.0-only`

[![License: GPL v2](https://img.shields.io/badge/License-GPL_v2-blue.svg)](https://www.gnu.org/licenses/old-licenses/gpl-2.0.en.html)
[![Platform: Android ARM64](https://img.shields.io/badge/Android-ARM64--v8a-34D399.svg)](#)
[![Engine: QEMU 11.1.4](https://img.shields.io/badge/QEMU-11.1.4_Native-38BDF8.svg)](#)

**SnapVM Studio** is a free, open-source (GPLv2) native virtualization studio and hypervisor frontend for Android smartphones, foldables, and tablets. It bundles **79 native ARM64 ELF binaries** (`libqemu-system-aarch64.so`, `libqemu-system-x86_64.so`, `libqemu-system-i386.so`, `libqemu-img.so`, `libvirgl_test_server.so`, `libvirglrenderer.so`) and **87 BIOS/UEFI/iPXE/VBIOS firmware ROMs** directly inside the APK so you can install and boot full desktop operating systems—including **Windows 7 Ultimate x64** (clean install in under 20 minutes with **Aero Glass 3D WDDM Acceleration**), **Windows 11 on ARM**, **Ubuntu 24.04**, **Debian 12**, **Fedora 41**, and **macOS Darwin**—straight from your Android device.

---

## Live Screenshots on Samsung Galaxy S25+ (Qualcomm Snapdragon 8 Elite `SM8750`)

| Virtual Machines Dashboard | Windows 7 Desktop & VirtIO Driver Setup | Edit VM & Aero 3D Accelerator |
| :---: | :---: | :---: |
| ![VM Manager Dashboard](docs/screenshots/02_vm_manager_dashboard.jpg) | ![Live Display Console](docs/screenshots/03_live_display_console.jpg) | ![Edit VM Windows 7](docs/screenshots/01_edit_vm_windows7_x64.jpg) |

| Real `/proc` CPU & RAM Telemetry | Virtual Disk Creator (`qemu-img`) | Bundled QEMU 11.1.4 File Pack |
| :---: | :---: | :---: |
| ![Proc Telemetry](docs/screenshots/05_proc_telemetry_snapdragon.jpg) | ![Disks and Snapshots](docs/screenshots/04_virtual_disks_snapshots.jpg) | ![QEMU Bundled Files](docs/screenshots/06_qemu_bundled_file_pack.jpg) |

| Virtual Hardware & Driver Matrix | Binary Prober & `.cvbi` Importer | Pre-Built OS & Driver Download Catalog |
| :---: | :---: | :---: |
| ![Hardware Matrix](docs/screenshots/07_hardware_driver_matrix.jpg) | ![Tools and Prober](docs/screenshots/08_tools_and_prober.jpg) | ![VM Download Catalog](docs/screenshots/09_vm_download_catalog.jpg) |

| UEFI / SeaBIOS / Direct Kernel | VirGL 3D & Turnip Vulkan GPU | Snapdragon X2 Elite & Project Renegade |
| :---: | :---: | :---: |
| ![Boot Firmware](docs/screenshots/10_boot_firmware_uefi.jpg) | ![VirGL 3D Config](docs/screenshots/11_gpu_virgl_3d_config.jpg) | ![Snapdragon Profiles](docs/screenshots/12_snapdragon_profiles.jpg) |

---

## Key Features

- **Windows 7 / Vista Aero Glass 3D WDDM Accelerator:** 1-tap **Aero 3D (SVGA-II 128MB)** and **Aero 3D (VirtIO-VGA-GL)** modes configure 128 MB Video RAM (`-device vmware-svga,vgamem_mb=128` or `-device qxl-vga,vgamem_mb=64,ram_size_mb=128,vram_size_mb=128`) paired with the bundled VirGL OpenGL ES 3.2 socket server (`libvirgl_test_server.so`) and Hyper-V enlightenments (`hv_relaxed,hv_spinlocks=0x1fff,hv_vapic,hv_time`).
- **Dedicated Device Drivers ISO Button:** Mount any Windows/Linux driver disk image or the bundled Fedora `virtio-win.iso` in 1 tap from the VM Card, Create VM sheet, Edit VM sheet, or live Display Console toolbar via QMP `blockdev-change-medium`.
- **6 Virtual Drive Formats (`.qcow2`, `.raw`, `.vmdk`, `.vhdx`, `.vhd`, `.vdi`):** Create, inspect, resize (+8 GB), convert, and verify integrity of QEMU QCOW2, Raw, VMware VMDK, Hyper-V VHDX, Microsoft Virtual PC VHD (`vpc`), and Oracle VirtualBox VDI (`vdi`) disk images.
- **Expanded Virtual Hardware & Driver Matrix:**
  - **Graphics:** `vmware-svga` (128MB Aero 3D), `virtio-vga-gl`, `virtio-gpu-gl-pci`, `virtio-gpu-pci`, `qxl-vga` (128MB WDDM), `VGA`, `bochs-display`, `cirrus-vga`, `ati-vga`, `ramfb`
  - **Storage Controllers:** `virtio-blk-pci` (IOThread0), `virtio-scsi-pci` (Multi-Queue), `nvme`, `ich9-ahci` (SATA), `megasas-gen2` (LSI MegaRAID SAS 2108), `dc390` (Tekram SCSI), `sdhci-pci` (SD/MMC), `ide-hd`, `usb-storage`
  - **Network Adapters:** `virtio-net-pci`, `e1000e`, `e1000` (Windows 7 Inbox), `e1000-82545em`, `rtl8139`, `vmxnet3`, `pcnet` (AMD PCnet), `tulip` (DEC 21143), `usb-net` (USB RNDIS), `ne2k_pci`
  - **Sound Cards:** `intel-hda`, `ich9-intel-hda`, `virtio-sound-pci`, `AC97`, `es1370`, `sb16`, `adlib` (Yamaha OPL2 FM), `cs4231a` (Crystal WSS), `usb-audio`
  - **USB Controllers:** `qemu-xhci` (USB 3.0), `nec-usb-xhci`, `usb-ehci` (USB 2.0), `piix3-usb-uhci`, `vt82c686b-usb-uhci` (VIA UHCI), `pci-ohci` (Apple/Sun OHCI)

---

## Native Binary Source Code & Android NDK Build Instructions (GPLv2)

All native ARM64 binaries packaged in `app/src/main/jniLibs/arm64-v8a/` are compiled from the official upstream open-source repositories:

- **QEMU 11.1.4 Upstream Source:** [https://gitlab.com/qemu-project/qemu](https://gitlab.com/qemu-project/qemu) (`GPL-2.0-only`)
- **VirGL Renderer Upstream Source:** [https://gitlab.freedesktop.org/virgl/virglrenderer](https://gitlab.freedesktop.org/virgl/virglrenderer) (`MIT`)
- **Termux ARM64 Bionic Build Recipes:** [https://github.com/termux/termux-packages/tree/master/packages/qemu-system-x86-64-headless](https://github.com/termux/termux-packages/tree/master/packages/qemu-system-x86-64-headless)
- **EDK2 AAVMF / OVMF UEFI Firmware:** [https://github.com/tianocore/edk2](https://github.com/tianocore/edk2) (`BSD-2-Clause-Patent`)
- **SeaBIOS x86 Legacy BIOS:** [https://www.seabios.org/](https://www.seabios.org/) (`LGPL-3.0-only`)
- **Fedora VirtIO Windows Drivers (`virtio-win`):** [https://github.com/virtio-win/kvm-guest-drivers-windows](https://github.com/virtio-win/kvm-guest-drivers-windows) (`BSD-3-Clause`)

### Building the Android APK from Source

```bash
git clone https://github.com/lord-bradley-callison/SnapVM-Studio.git
cd SnapVM-Studio
gradle :app:assembleDebug
```

---

## Making the Repository Public & Searchable on Google

1. **Push via AI Studio GitHub Export or Git CLI:** Export directly to GitHub under a **Public** repository (`lord-bradley-callison/SnapVM-Studio`).
2. **GitHub Pages Auto-Deploy:** The included `.github/workflows/pages.yml` workflow automatically publishes `/docs/index.html`, `/docs/sitemap.xml`, and `/docs/robots.txt` to GitHub Pages with Schema.org `SoftwareApplication` JSON-LD metadata so Google Search indexes SnapVM Studio, its screenshots, and source code.

---

## License

Copyright © 2026 **Lord Bradley Callison**. Distributed under the **GNU General Public License v2.0 (GPL-2.0-only)**.
