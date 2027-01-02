# Bloody Remote 1.2.5 build 13 release checks

The host now exposes the control plane only through the TLS listener on TCP 9523. The HTTP implementation remains bound to loopback as an internal backend for the TLS proxy. Android and iOS refuse unpinned or plaintext sessions. Authenticated AES-256-GCM remains mandatory for UDP input.

The power API adds `shutdown` on Windows, macOS, Linux and Raspberry Pi. Every client shows a confirmation before sending it. Windows uses `ExitWindowsEx(EWX_POWEROFF | EWX_SHUTDOWN)`. macOS uses System Events shutdown. Linux uses `systemctl poweroff`.

Checks completed locally

- Blood host check, five tests, lint and Windows build passed.
- Rust host tests passed all five tests and the release build completed.
- Both Cargo lockfiles passed `cargo audit` with no advisories.
- Android build 13 signed successfully and its package metadata is correct.
- Existing updater swap, tamper rejection, backup and feed checks remain in the release process.
- Public live updater checks passed for Blood, Rust and Android after adding cache-busting to the signed feed and GitHub release downloads.
- Source inspection verifies that LAN HTTP binds to loopback, the mobile clients have no plaintext fallback, discovery advertises 9523, and shutdown is confirmation-gated in the web, Android and iOS clients.

Gaps

- No physical Android or iOS device was attached for touch, screen, certificate UI, accessibility or shutdown verification.
- The current workstation already has an older Bloody Remote host occupying 9520 and 9523, so the new binary was not started on those production ports locally. Clean-runner host checks and platform builds remain required before release.
- Discovery and Wake-on-LAN are bootstrap broadcasts. They carry no authenticated control operation. The internal HTTP backend is loopback-only.

Rollback uses the previous signed release and update feed. A shutdown action cannot be undone once confirmed by the user.
