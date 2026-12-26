# Bloody Remote

A lightweight, self-hosted PC remote control suite built for speed, zero bloat, and full local-network privacy.

## Architecture

1. **Windows PC Server (`server/`)** — Written in native **Blood (`v0.0.23`)** with a zero-dependency Win32 C FFI shim:
   - Single native x64 executable (`pc-remote-server.exe`)
   - **LAN Auto-Discovery** (UDP `9521`) — zero IP typing on Wi-Fi
   - **Sub-1ms Authenticated UDP Input Fast-Path** (UDP `9522`) — silky-smooth trackpad movement, clicks, and two-finger scroll
   - **HTTP + Mobile Web/PWA Manager** (TCP `9520`) — instant fallback for any browser, iOS, or guest device
   - **6-digit PIN Pairing** with SHA-256 hashed device tokens
   - **12 Built-in Remotes**: Touchpad & Keyboard, Media & Volume, YouTube & Video, Spotify & Music, Power & System, File Manager, Screen Mirror, Browser, Presentation, Shortcuts & Macros, Numpad, and App Launcher
   - **Live Screen Mirroring**: Win32 GDI desktop capture encoded via Blood's SIMD `image.jpeg_encode_420` with direct tap-to-click coordinate mapping
   - **Bidirectional PC Clipboard Sync** (`GET`/`POST /api/clipboard`)

2. **Native Android App (`android/`)** — 100% native Android client (no WebView):
   - Auto-discovers PCs on your LAN via UDP broadcast
   - Custom `TouchpadView` streaming deltas over UDP `9522` (1-finger move/tap/double-tap, 2-finger scroll & right-click, haptic feedback)
   - Physical phone volume buttons control PC volume directly
   - Dynamic renderer for all server remotes, native File Manager, and live Screen Mirroring viewer
   - **Wake-on-LAN** magic packet sender
   - **IR Blaster** (`ConsumerIrManager`), **NFC Tag Triggers** (NDEF read/write), **Voice Commands** (`RecognizerIntent`), **Home Screen Widget**, and **Launcher Quick Actions**

## Quick Start

### 1. Build & Run the Windows Server
Requires Blood `v0.0.23` and Visual Studio Build Tools (`vcvars64.bat`):
```cmd
cd server
build.cmd
pc-remote-server.exe
```
The server prints your 6-digit pairing PIN and binds:
- HTTP / Web PWA: `http://0.0.0.0:9520` (override with `--port <N>`)
- LAN Discovery: `UDP 9521`
- Fast Trackpad Input: `UDP 9522`

### 2. Build & Install the Android APK
Requires Android SDK Platform 35 + Build-Tools 35.0.0 and JDK 17+:
```powershell
cd android
.\build_apk.ps1
adb install -r bloody-remote-debug.apk
```

## Security Model
- All control, file, clipboard, and screen-mirror endpoints require a paired device bearer token (`Authorization: Bearer <token>`).
- Tokens are stored SHA-256 hashed in memory; UDP fast-path packets without an active paired token are silently dropped.
- Designed strictly for trusted local networks (LAN).

## Support

If you find Bloody Remote useful and want to support general open-source development, voluntary tips are welcome on [Ko-fi](https://ko-fi.com/jukenews). Support is completely optional and never required to use any feature.

## License

MIT License — see [LICENSE](LICENSE).
