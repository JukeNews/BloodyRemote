# Bloody Remote

[![Release](https://img.shields.io/github/v/release/JukeNews/BloodyRemote?style=flat-square&color=b91c1c)](https://github.com/JukeNews/BloodyRemote/releases/latest)
[![Platforms](https://img.shields.io/badge/platforms-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Pi%20%7C%20Android%20%7C%20iOS%20%7C%20PWA-1f2937?style=flat-square)](https://github.com/JukeNews/BloodyRemote/releases/latest)
[![License](https://img.shields.io/badge/license-MITNC--1.0-7f1d1d?style=flat-square)](LICENSE)

Use your phone as a trackpad, keyboard, or live screen for a PC on your local network. Run one host on Windows, macOS, Linux, or Raspberry Pi, then connect from Android, iOS, or a browser.

It only took me 6 gorillion tokens and $9000.

**[Download the Android APK](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-android-v1.2.5.apk)** · **[Download the Windows x64 ZIP](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-windows-x64-v1.2.5.zip)** · [Checksums](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/SHA256SUMS.txt)

## Pair your phone

1. **On Windows**, extract the ZIP and start either the Blood or Rust EXE. Run one at a time. Keep the `web` and `assets` folders beside it for browser access. For other hosts, see [Build from source](#build-from-source).
2. **On Android 8 or newer**, open the downloaded APK and tap **Install**. On the same trusted Wi-Fi network, open Bloody Remote, tap **Connect**, and select your PC.
3. On Android or iOS, check the host tray menu or terminal. Compare all five TLS groups with the phone before tapping **Codes match**. Cancel if they differ. Re-pair after restarting the host, which generates a new certificate. Enter the six-digit PIN from the host. On Windows, hover over the tray icon or choose **Copy Pairing PIN** from its menu. If discovery misses your PC, use **Enter IP manually** and the TLS host address, e.g. `192.168.1.10:9523`.

For **browser access**, go directly to `https://<PC-address>:9523`. The certificate is self-signed and changes on each host restart. Inspect its SHA-256 fingerprint and compare the first 20 hex digits with the five TLS groups on the host before accepting. If the browser cannot show the fingerprint or blocks the certificate, use the native client. A plain HTTP link can be modified before the browser upgrades it.

Allow TCP 9523 on your trusted LAN. The native Android and iOS apps pin the certificate, use HTTPS for pairing, clipboard, commands and screen frames, and encrypt fast input on UDP 9522 using AES-256-GCM with replay rejection. Browser controls use HTTPS. The internal HTTP backend is loopback-only and cannot be reached from the LAN. Discovery and Wake-on-LAN carry only bootstrap metadata and magic packets. Keep ports off the public Internet.

Download the Rust host archive for Linux x64, Linux ARM64 or Apple Silicon from [Releases](https://github.com/JukeNews/BloodyRemote/releases/latest). Extract it and run `./bloody-remote-server` beside `web` and `assets`. The unsigned iOS build requires signing before installation. These platforms update manually. Building the Blood host on Unix now also requires Cargo, CMake and a C compiler.

## Language

Open **Settings → Language** and choose **English** or **Spanish**. The selection is saved on that device. The web client also offers the choice before pairing.

En **Ajustes → Idioma**, elige **Español** o **Inglés**. En Android puedes decir «pausar», «subir volumen» o «escribe» seguido de tu mensaje.

## Updates

On Android, open **Settings → Updates → Check for updates**. In Spanish, choose **Ajustes → Actualizaciones → Buscar actualizaciones**. On Windows, right-click the tray icon and choose **Check for updates**.

Both check GitHub automatically once a day while in use. Turn off automatic checks in the same menu. Downloads require your approval. The app verifies a signed release record and the file hash before installation.

- **Android** checks the APK identity and signer. Allow installs from Bloody Remote if Android asks, then confirm the update.
- **Windows** updates the running host in a writable folder and keeps a backup. Exit and reopen it when convenient. Use the full ZIP to refresh the browser files or both hosts together.

## Downloads

| v1.2.5 | What you get |
| --- | --- |
| [Android APK](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-android-v1.2.5.apk) | Native client for Android 8+ (build 13). Debug-signed APK for sideloading. |
| [Windows x64 ZIP](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-windows-x64-v1.2.5.zip) | Both host options, web client and icons. Extract before launching. |
| [Blood EXE](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-server-blood-windows-x64.exe) · [Rust EXE](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/bloody-remote-server-rust-windows-x64.exe) | Individual Windows hosts for native clients or an existing web folder. |
| [SHA256SUMS.txt](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.5/SHA256SUMS.txt) | Compare your download with `Get-FileHash .\bloody-remote-android-v1.2.5.apk` or `sha256sum`. |

https://github.com/user-attachments/assets/785a4dac-bc69-44dc-a308-9845e86151b0

*Launch trailer (`1280×720 @ 60 FPS`) — every frame, vector glyph, droplet, wet-floor reflection, and 48 kHz stereo sound effect is rendered 100% in pure Blood. ([Direct MP4 download](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.0/bloody-remote-trailer.mp4))*

## Architecture

<!-- coderabbit-ai-generated:v1 -->

<!-- coderabbit-ai-generated-section:v1:e479c1ce9801ab7336abdb94b9e36f68563c6918e4717d1251ac54ea65e33f90 -->

1. **Cross-Platform Host Server (`server/`)** — Written in native **Blood (`v0.0.30`)** with thin per-OS C/Obj-C FFI shims:
   - **Windows (`c/win32_input.c`, `c/win32_tray.c`, `c/win32_update.c`)**: `SendInput`, GDI desktop capture, `GetCursorInfo` I-beam detection, native `Shell_NotifyIconW` system tray (headless `-Wl,/SUBSYSTEM:WINDOWS`), `%LOCALAPPDATA%\PC Remote\server.log`.
   - **macOS (`c/macos_input.m`, `c/macos_tray.m`)**: `CoreGraphics` `CGEvent` + `CGDisplayCreateImage`, `NSCursor` I-beam detection, `NSPasteboard`, native `NSStatusBar` menu bar tray, `~/Library/Logs/BloodyRemote/server.log`.
   - **Linux & Raspberry Pi (`c/linux_input.c`, `c/linux_tray.c`)**: Zero compile-time X11/GTK dev deps! Uses `/dev/uinput` (works on **Wayland / Pi OS Bookworm `labwc`** and X11) with `dlopen` X11/XTest fallback, X11 `XGetImage` + Wayland `grim` screen capture, `dlopen` Ayatana AppIndicator tray, and `--no-tray` headless/`systemd` mode.
   - **Shared Protocol**:
     - **LAN Auto-Discovery** (UDP `9521`) — broadcasts hostname, port, and OS platform
     - **Sub-1ms Authenticated UDP Input Fast-Path** (UDP `9522`)
     - **HTTPS + Installable Mobile Web PWA** (TCP `9523`) — instant zero-install client for iOS, Android, and desktop browsers
     - **6-digit PIN Pairing** with SHA-256 hashed device tokens
     - **Live Screen Mirroring**: Dynamic `?w=1280&q=72` JPEG capture + `is_text_cursor` metadata for Auto-KB
     - **12 Built-in Remotes** + **Bidirectional Clipboard Sync** + **Cross-Platform File Browser**

2. **Native Android Client (`android/`)** — 100% native Android (no WebView):
   - Auto-discovers Windows/Mac/Linux/Pi hosts on LAN via UDP `9521`
   - Sub-1ms UDP trackpad, physical volume-rocker PC volume control
   - Fullscreen interactive `ScreenMirrorView` (`1.0×`–`5.0×` pinch-zoom, inverse-matrix tap/double-tap/long-press, collapsible HUD pill, `Auto-KB`)
   - Wake-on-LAN, IR Blaster, NFC Tag Triggers, Voice Commands, Home Screen Widget, and Launcher Shortcuts

3. **Native iOS Client (`ios/`)** — SwiftUI (iOS 16+) + Web PWA fallback:
   - **Instant zero-install option:** Open `https://<host-ip>:9523` in Safari → Share → **Add to Home Screen** (includes fullscreen mirror + `Auto-KB`).
   - **Native SwiftUI app (`ios/`):** `Network.framework` UDP 9521 discovery + UDP 9522 fast trackpad + Wake-on-LAN, native `ScreenMirrorView` pinch-zoom & `Auto-KB`, Remotes, Files, and Power. Generate the Xcode project with `cd ios && xcodegen generate`.

<!-- /coderabbit-ai-generated:v1 -->

## Build from source

### Publishing updates

Increment Android `versionCode` and Windows `BR_BUILD` together. Sign the final APK and host hashes with `tools/sign-update.ps1 -Directory <staging>`, then run `tools/test-updates.ps1 -Directory <staging>`. Upload the release downloads and verify them before copying the signed `updates-v2.txt` to the repository root on `main`. Keep this file out of the release assets and their checksums. Run the test again with `-Live` to verify the public feed and downloads.

### Windows host

<!-- coderabbit-ai-generated:v1 -->

<!-- coderabbit-ai-generated-section:v1:87ae77efe56fc2287365947caccacf8e4107ab7fac243b857bee0bd559348365 -->

Install [Blood v0.0.30 for Windows x64](https://github.com/anomalyco/blood/releases/tag/v0.0.30), Rust (MSVC), CMake, NASM, Clang 16+, lld-link, Python 3 and Visual Studio Build Tools with the C++ desktop workload and Windows SDK. Put Blood on PATH or set `BLOOD` to the compiler executable.

```cmd
cd server
build.cmd
pc-remote-server.exe
```

### macOS, Linux and Raspberry Pi

Use Blood v0.0.30 with Clang 16+ on Linux x86-64, Clang 18+ on Linux ARM64 (Pi 5 or newer for Raspberry Pi) or Apple Clang 17+ on macOS ARM64. Verify the archive against the release SHA256SUMS.txt. Both build scripts require the exact compiler version on PATH or via BLOOD. The optional Pi installer changes device permissions and installs a user service for ARM64.

```bash
cd server
chmod +x build-unix.sh packaging/install-pi.sh
./build-unix.sh
# Optional on Raspberry Pi / Linux for non-root /dev/uinput + systemd service:
# ./packaging/install-pi.sh
# Run headless (e.g. Raspberry Pi):
./bloody-remote-$(uname -s | tr '[:upper:]' '[:lower:]')-$(uname -m) --no-tray
```

### Nix host build

[blood-nix](https://github.com/grisetio/blood-nix/tree/3cc99310b739208e63d6e4b38e6e0be368af7a5d) supplies the Blood compiler and builds the dependencies in `server/package.lock`. The flake packages the web client and icons alongside the host.

```bash
nix build
./result/bin/bloody-remote-server --no-tray
```

For development, run `nix develop`, then `cd server` and `blood test`. Before the v0.0.25 migration, the Linux x86-64 build was tested under WSL2. ARM64 Linux and Apple Silicon macOS were evaluated with Nix, but still need native testing. Desktop input and capture require access to the host session and appropriate device permissions.

<!-- /coderabbit-ai-generated:v1 -->

### Blood and Rust hosts
The Rust host builds the same native C and Objective-C backends and speaks the same client protocol. It builds independently of Blood.

| Metric (Windows x64, 5 embedded icons) | Blood (`server/`) | Rust (`server-rust/`) |
| :--- | :--- | :--- |
| **Release Binary Size** | **1.12 MiB** | **0.67 MiB** |
| **Idle Memory (RSS)** | **8.90 MB** | **9.42 MB** |
| **1280×800 JPEG Capture (median)** | **60.1 ms** (min 47.3 ms) | **61.2 ms** (min 55.5 ms) |
| **Trackpad Fast-Path** | `< 1 ms` UDP `9522` | `< 1 ms` UDP `9522` |

### Rust Alternative Server
```bash
cd server-rust
cargo test
cargo build --release
./target/release/bloody-remote-server
```

### Android APK

The [prebuilt APK](#downloads) installs directly. With ADB, use `adb install -r bloody-remote-android-v1.2.5.apk`.

To build locally, use PowerShell 7, JDK 17 or later, Android SDK Platform 35 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME` if needed.

```powershell
cd android
./build_apk.ps1
adb install -r bloody-remote-debug.apk
```

The script verifies the package version, signature and alignment. Local builds use a local debug key. A different signing certificate cannot update an installed APK in place. The manual GitHub Actions build uses a temporary key.

### Android distribution builds

Android build 10 added **Get Windows server** under **Connect** and **Settings → Connection**. Choose **Yes** to open the [latest release page](https://github.com/JukeNews/BloodyRemote/releases/latest), **Copy link** to send the address to your PC, or **No** to stay in the app. On Windows, extract the x64 ZIP and run one server.

The GitHub package retains optional support and signed updates. The separate Google Play build uses Play for updates and omits both support cards. See [build and verification instructions](android/DISTRIBUTION.md).

### iOS Native App (Xcode on macOS)
```bash
cd ios
brew install xcodegen
xcodegen generate
open BloodyRemote.xcodeproj
```

## Security Model
- All control, file, clipboard, and screen-mirror endpoints require a paired device bearer token (`Authorization: Bearer <token>`).
- The TLS host checks SHA-256 token hashes. The encrypted UDP input service registers active tokens separately. The Android app clears its pairing when you change host or port.
- The host logs the pairing PIN. Keep host logs private. Pair only devices you trust, since a paired device can see your screen and control the PC.

## USB-only testing on Android

Launch the Windows server with `--usb-only --port 19529` to bind the internal HTTP backend to loopback and disable LAN discovery and UDP input. Then run `adb -d reverse tcp:9523 tcp:9523` for the authorized USB device. Open `https://127.0.0.1:9523` on that phone and pair after comparing the certificate fingerprint. Remove the mapping with `adb -d reverse --remove tcp:9523` when done. This mode does not isolate other local PC processes.

## Support

- **[GoFundMe](https://gofund.me/267a0abd9)** — help me pay for my medical bills (optional and never required).
- **[Ko-fi](https://ko-fi.com/juke)** — voluntary tips for general open-source development (optional and never required).

## License

MIT + NO CLAUDE License (`MITNC-1.0`) — see [LICENSE](LICENSE).


## Optional automatic update checks

Run `python -I update_check.py --watch` in a terminal with Python 3.10 or newer.
It checks GitHub immediately and every 24 hours while open. Stop with Ctrl+C.
Use `python -I update_check.py --check` for one read-only check.
The companion runs separately so using the app does not start this network check.

In a Git checkout, review the displayed comparison before typing `yes`.
Only a clean main branch can fast-forward to the exact commit you approved.
Rebuild or restart after updating. No dependencies are installed automatically.
In a downloaded copy, or with `--release`, only stable numeric releases are offered.
Approval opens the official release page. Choose and install the appropriate package there.
No response means no installation. The checker never asks for account details.
