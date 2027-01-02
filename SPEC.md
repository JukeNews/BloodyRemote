# Bloody Remote — Clean-Room Product & Architecture Spec

## Overview
A self-hosted, low-latency PC remote control suite consisting of:
<!-- coderabbit-ai-generated:v1 -->

<!-- coderabbit-ai-generated-section:v1:6508782ac8e3b065d392e16ddb7c990b0f2f40a68b223006ac71b229e4e0950c -->

1. **PC Server (`server/`)**: Native Windows **Blood** (`v0.0.30`) daemon + desktop/tray app using Blood's `http` (HTTP + WebSockets), `image` (screen capture encoding), `lua` (optional extensible remote scripts), and Win32 C FFI (`extern service` -> `user32.dll` / `kernel32.dll` / `gdi32.dll`), plus an embedded Web Manager/PWA.
2. **Android Client (`android/`)**: Native Kotlin + Jetpack Compose app with LAN auto-discovery, full remote suite, screen mirroring, IR, NFC, voice commands, widgets, and quick actions.

<!-- /coderabbit-ai-generated:v1 -->

## Protocol & Security
- **Discovery**: UDP broadcast / mDNS (`_pcremote._tcp.local.`) advertises host name, TLS port (`9523`), and protocol version. Discovery metadata is the only LAN control-plane traffic outside TLS.
- **Transport**: TLS-encrypted HTTPS REST (pairing, file transfer, remote catalog, system config) + secure WebSocket (`/ws`) for real-time mouse deltas, keystrokes, remote state events, and screen frames. The embedded HTTP implementation binds to loopback only.
- **Authentication**: Local-network pairing via 6-digit PIN or QR code -> issues per-device bearer token stored hashed on server (`SHA-256`). TLS is mandatory. All mutating endpoints and WebSocket upgrades require a valid device token.
- **Declarative Remote Schema**: Remotes are defined as JSON descriptors (`id`, `name`, `category`, `layout` with `grid`, `row`, `button`, `toggle`, `slider`, `touchpad`, `text`, `list`, `image`, `space`) so both the Android app and Web UI render built-in and user-defined remotes identically.

## Feature Scope
### PC Server (`server/`, Rust)
- **Input Engine**: Win32 `SendInput` (relative/absolute mouse, clicks, wheel, Unicode typing, VK hotkeys, media keys).
- **System & Power**: Lock, Sleep, Hibernate, Restart, Shutdown, Log Off, Display Off, Volume/Audio endpoint control.
- **Media Control**: Global media keys + Windows Media Session (SMTC) metadata/playback controls.
- **File Manager**: Safe directory listing, drive enumeration, open-with-default-app, file download/upload.
- **Screen Mirroring**: DXGI Desktop Duplication capture -> adaptive JPEG/MJPEG stream over binary WebSocket frames + remote touch-to-cursor mapping.
- **Remote Catalog**: Built-in remotes (Touchpad & Keyboard, Media, Power, File Manager, Screen Mirror, Task Manager, App Launcher, Presentation, Browser, Numpad, Command Runner) + custom JSON remotes directory.
- **Tray & Web Manager**: System tray icon (status, QR pairing, open manager, exit) + embedded web UI at `https://localhost:9523`.

### Android Client (`android/`, Kotlin + Jetpack Compose)
- **Connection & Pairing**: Auto-discover PCs on LAN, manual IP fallback, QR/PIN pairing, multi-PC profiles.
- **Core Remotes**: Native Touchpad (multitouch scroll/right-click/drag), Keyboard + modifier/function bar, Media, Power, File Manager, Screen Mirroring viewer with touch input, and dynamic renderer for all JSON remotes.
- **Hardware & OS Integrations**:
  - **IR Actions**: `ConsumerIrManager` frequency/pattern transmitter for TV/AC/receiver macros.
  - **NFC Actions**: Read/write NDEF tags to fire any PC action or macro on tap.
  - **Voice Commands**: Android `SpeechRecognizer` mapped to PC commands (volume, media, power, app launch, dictation).
  - **Widgets & Quick Actions**: Home screen widgets (media, power, custom macro buttons), launcher shortcuts, and Quick Settings tiles.
