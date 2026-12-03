# SnapVM Studio

**[Website & Live Screenshots](https://bradley3398.github.io/SnapVM-Studio/)** • **[Download Latest APK (GitHub Releases)](https://github.com/bradley3398/SnapVM-Studio/releases/latest)**

**SnapVM Studio** is a native Android multi-engine virtualization studio built with Jetpack Compose and **full Termux X11 QEMU 11.1.4** (`aarch64`, `x86_64`, and `i386`) — with **zero `proot`**, zero root required, and direct native ELF execution from Android's `nativeLibraryDir`.

## Architecture & Highlights

- **Native QEMU 11.1.4 (Full X11 + Headless Auto-Detection):**
  - Bundled `arm64-v8a` native binaries (`libqemu-system-aarch64.so`, `libqemu-system-x86_64.so`, `libqemu-system-i386.so`, `libqemu-img.so`) with SDL2, VirGL 3D, Mesa GBM, SPICE, and PulseAudio shared libraries.
  - All 136 bundled `arm64-v8a` `.so` libraries have **16 KB (`0x4000`) ELF LOAD segment alignment** for Android 15+/16+ devices.
  - Automatically probes `-display help` and `-audiodev help` at startup to unlock `-display sdl,gl=on` on full builds or fall back cleanly to triple-buffered VNC / SPICE on headless builds.
- **High-FPS Display & Input Pipelines:**
  - Zero-recomposition `NativeDisplaySurfaceView` (`lockHardwareCanvas()`), triple-buffered `Bitmap` ring, pipelined VNC framebuffer updates, 16-bit RGB565 turbo mode, and 1-tap external **aSPICE**, **RDP**, and **VNC** launchers.
  - Direct Touch and Ballistic Trackpad modes with two-finger scroll/right-click, hardware Volume button L/R click, and full Unicode X11 keyboard mapping.
- **Guest Audio Engine:**
  - Per-VM **Audio Output** toggle wiring `-device ich9-intel-hda -device hda-duplex,audiodev=snd0` with SPICE (`-audiodev spice`), PulseAudio (`-audiodev pa`), or SnapVM's live 44.1 kHz Android PCM bridge.
- **Per-Architecture Hardware & Bootloader Compatibility:**
  - Hardware device pickers (GPU, CPU model, sound card, NIC, storage bus, USB controller, HID mode, and bootloaders) filter strictly by architecture (`aarch64`, `x86_64`, `i386`) and auto-coerce selections when switching architectures.
  - Bundled open-source firmware and bootloaders: EDK2 UEFI (with persistent per-VM `vars.fd` NVRAM), EDK2 Secure Boot (`x86_64` & `i386`), QubeVM UEFI, SeaBIOS (`256K`, `128K`, `MicroVM`), QBoot, LinuxBoot DMA, Multiboot DMA, PVH Direct, iPXE/PXE Network Boot, U-Boot, OpenSBI, and Direct Linux Kernel.
- **One-Tap Performance Profiles:**
  - **Eco:** 2 vCPUs, `tb-size=128`, 30 FPS cap
  - **Balanced:** 4 vCPUs, `tb-size=256`, 60 FPS cap
  - **Max Turbo:** 6 vCPUs, `tb-size=512`, `pauth-impdef=on`, 120 FPS + RGB565 turbo
- **Portable `.snapvm` & Vectras `.cvbi` Import/Export:**
  - Export any VM's JSON configuration + per-VM `vars.fd` UEFI NVRAM into `/Download/SnapVM_Exports/<name>.snapvm` via zero-permission `MediaStore.Downloads`, and import `.snapvm` or Vectras `.cvbi` archives via Storage Access Framework.
- **QMP Live Management:**
  - Live snapshots, ISO hot-swap & eject, VirtIO/Windows driver ISO packager, ACPI powerdown, memory balloon reclaim, and persistent `QemuForegroundService` execution.

## Requirements & Play Compliance

- **Compile / Target SDK:** Android 16 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **AGP:** 9.1.1+ with R8 release minification & resource shrinking (`app/proguard-rules.pro`)
- **16 KB Page-Size Verification:**
  - Run `bash scripts/check_16kb_alignment.sh` (or `gradle :app:verify16KbAlignment`) to inspect every `arm64-v8a` `.so` binary's `PT_LOAD` alignment (`>= 0x4000`) and check APK/AAB size against Google Play's 500 MB base module limit.
  - Note: `jniLibs.useLegacyPackaging = true` is intentionally preserved so Android extracts `libqemu-system-*.so` into `applicationInfo.nativeLibraryDir` for `ProcessBuilder`/`execve()` execution on Android 10–17 while keeping all 136 `.so` binaries 16 KB ELF-aligned.

## Building Locally

### Debug Build & Unit Tests

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
bash scripts/check_16kb_alignment.sh app/build/outputs/apk/debug/app-debug.apk
```

### Signed Release APK & Play Store AAB

Provide your upload keystore via environment variables (never commit `.jks` files or `keystore.properties`):

```bash
export KEYSTORE_PATH="/path/to/my-upload-key.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

gradle :app:assembleRelease :app:bundleRelease
bash scripts/check_16kb_alignment.sh app/build/outputs/bundle/release/app-release.aab
```

### GitHub Actions CI/CD Secrets

Configure these repository secrets in **Settings -> Secrets and variables -> Actions** to build signed release APKs & AABs automatically on every push:

- `KEYSTORE_BASE64`: Base64-encoded `.jks` upload keystore (with key alias `upload`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password

When signing secrets are absent (for example, on forked PRs), the workflow automatically runs unit tests, checks 16 KB alignment, and builds an installable debug APK artifact.

## License

SnapVM Studio is licensed under the **GNU General Public License v2.0 (`GPL-2.0-only`)**. See [LICENSE](LICENSE) for the full text.
