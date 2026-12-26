# Bloody Remote

[![Release](https://img.shields.io/github/v/release/JukeNews/BloodyRemote?style=flat-square&color=b91c1c)](https://github.com/JukeNews/BloodyRemote/releases/latest)
[![Platforms](https://img.shields.io/badge/platforms-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Pi%20%7C%20Android%20%7C%20iOS%20%7C%20PWA-1f2937?style=flat-square)](https://github.com/JukeNews/BloodyRemote/releases/latest)
[![License](https://img.shields.io/badge/license-MITNC--1.0-7f1d1d?style=flat-square)](LICENSE)

A lightweight, self-hosted, cross-platform PC remote control suite for **Windows, macOS, Linux, and Raspberry Pi**, with native **Android**, **iOS (SwiftUI)**, and **Web PWA** clients.

<video src="https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.0/bloody-remote-trailer.mp4" controls width="100%"></video>

*Launch trailer (`1280×720 @ 60 FPS`) — every frame, vector glyph, droplet, wet-floor reflection, and 48 kHz stereo sound effect is rendered 100% in pure Blood. ([Direct MP4 download](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.0/bloody-remote-trailer.mp4))*

## Downloads

Pre-built binaries and SHA-256 checksums are published on **[Releases](https://github.com/JukeNews/BloodyRemote/releases/latest)**:

| Artifact | Platform | Notes |
| :--- | :--- | :--- |
| `bloody-remote-server-blood-windows-x64.exe` | Windows x64 | Native Blood (`v0.0.23`) host server (1.11 MB) |
| `bloody-remote-server-rust-windows-x64.exe` | Windows x64 | Drop-in Rust host server (0.66 MB, 100% wire-compatible) |
| `bloody-remote-android-v1.2.0.apk` | Android 8.0+ | Native Android client (no WebView) |
| `SHA256SUMS.txt` | All | SHA-256 verification checksums |

## Architecture

1. **Cross-Platform Host Server (`server/`)** — Written in native **Blood (`v0.0.23`)** with thin per-OS C/Obj-C FFI shims:
   - **Windows (`c/win32_input.c`, `c/win32_tray.c`)**: `SendInput`, GDI desktop capture, `GetCursorInfo` I-beam detection, native `Shell_NotifyIconW` system tray (headless `-Wl,/SUBSYSTEM:WINDOWS`), `%LOCALAPPDATA%\PC Remote\server.log`.
   - **macOS (`c/macos_input.m`, `c/macos_tray.m`)**: `CoreGraphics` `CGEvent` + `CGDisplayCreateImage`, `NSCursor` I-beam detection, `NSPasteboard`, native `NSStatusBar` menu bar tray, `~/Library/Logs/BloodyRemote/server.log`.
   - **Linux & Raspberry Pi (`c/linux_input.c`, `c/linux_tray.c`)**: Zero compile-time X11/GTK dev deps! Uses `/dev/uinput` (works on **Wayland / Pi OS Bookworm `labwc`** and X11) with `dlopen` X11/XTest fallback, X11 `XGetImage` + Wayland `grim` screen capture, `dlopen` Ayatana AppIndicator tray, and `--no-tray` headless/`systemd` mode.
   - **Shared Protocol**:
     - **LAN Auto-Discovery** (UDP `9521`) — broadcasts hostname, port, and OS platform
     - **Sub-1ms Authenticated UDP Input Fast-Path** (UDP `9522`)
     - **HTTP + Installable Mobile Web PWA** (TCP `9520`) — instant zero-install client for iOS, Android, and desktop browsers
     - **6-digit PIN Pairing** with SHA-256 hashed device tokens
     - **Live Screen Mirroring**: Dynamic `?w=1280&q=72` JPEG capture + `is_text_cursor` metadata for Auto-KB
     - **12 Built-in Remotes** + **Bidirectional Clipboard Sync** + **Cross-Platform File Browser**

2. **Native Android Client (`android/`)** — 100% native Android (no WebView):
   - Auto-discovers Windows/Mac/Linux/Pi hosts on LAN via UDP `9521`
   - Sub-1ms UDP trackpad, physical volume-rocker PC volume control
   - Fullscreen interactive `ScreenMirrorView` (`1.0×`–`5.0×` pinch-zoom, inverse-matrix tap/double-tap/long-press, collapsible HUD pill, `Auto-KB`)
   - Wake-on-LAN, IR Blaster, NFC Tag Triggers, Voice Commands, Home Screen Widget, and Launcher Shortcuts

3. **Native iOS Client (`ios/`)** — SwiftUI (iOS 16+) + Web PWA fallback:
   - **Instant zero-install option:** Open `http://<host-ip>:9520` in Safari → Share → **Add to Home Screen** (includes fullscreen mirror + `Auto-KB`).
   - **Native SwiftUI app (`ios/`):** `Network.framework` UDP 9521 discovery + UDP 9522 fast trackpad + Wake-on-LAN, native `ScreenMirrorView` pinch-zoom & `Auto-KB`, Remotes, Files, and Power. Generate the Xcode project with `cd ios && xcodegen generate`.

## Quick Start

### Windows Server
```cmd
cd server
build.cmd
pc-remote-server.exe
```

### macOS / Linux / Raspberry Pi Server
```bash
cd server
chmod +x build-unix.sh packaging/install-pi.sh
./build-unix.sh
# Optional on Raspberry Pi / Linux for non-root /dev/uinput + systemd service:
./packaging/install-pi.sh
# Run headless (e.g. Raspberry Pi):
./bloody-remote-linux-aarch64 --no-tray
```

### Blood vs. Rust Server (Same Wire Protocol & C Platform Backends)
Prefer not to install the early-stage Blood compiler yet? Use the drop-in **Rust server (`server-rust/`)** — it compiles the exact same C/Obj-C platform backends and shares 100% API/UDP/PWA compatibility with Android, iOS, and Web clients.

| Metric (Windows x64, 5 embedded icons) | Blood (`server/`) | Rust (`server-rust/`) |
| :--- | :--- | :--- |
| **Release Binary Size** | **1.11 MB** | **0.66 MB** |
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

### Pure-Blood Launch Trailer
The `45s` `1280×720 @ 60 FPS` launch trailer embedded above is available as a standalone release asset ([`bloody-remote-trailer.mp4`](https://github.com/JukeNews/BloodyRemote/releases/download/v1.2.0/bloody-remote-trailer.mp4)). Every frame, vector glyph, droplet, wet-floor reflection, and 48 kHz stereo sound effect is rendered 100% in pure Blood (`ffmpeg` only muxes the final MP4).

### Android APK
```powershell
cd android
.\build_apk.ps1
adb install -r bloody-remote-debug.apk
```

### iOS Native App (Xcode on macOS)
```bash
cd ios
brew install xcodegen
xcodegen generate
open BloodyRemote.xcodeproj
```

## Security Model
- All control, file, clipboard, and screen-mirror endpoints require a paired device bearer token (`Authorization: Bearer <token>`).
- Tokens are stored SHA-256 hashed in memory; UDP fast-path packets without an active paired token are silently dropped.
- Designed strictly for trusted local networks (LAN).

## Support

- **[GoFundMe](https://gofund.me/267a0abd9)** — help me pay for my medical bills (optional and never required).
- **[Ko-fi](https://ko-fi.com/juke)** — voluntary tips for general open-source development (optional and never required).

## License

MIT + NO CLAUDE License (`MITNC-1.0`) — see [LICENSE](LICENSE).
