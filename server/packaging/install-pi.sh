#!/usr/bin/env bash
# Bloody Remote — Raspberry Pi (Bookworm Wayland/labwc & X11) & Linux Setup Helper
set -euo pipefail

echo "=== Configuring /dev/uinput permissions for non-root input ==="
if [ ! -f /etc/udev/rules.d/99-bloody-remote-uinput.rules ]; then
  echo 'KERNEL=="uinput", MODE="0660", GROUP="input", OPTIONS+="static_node=uinput"' | sudo tee /etc/udev/rules.d/99-bloody-remote-uinput.rules >/dev/null
  sudo udevadm control --reload-rules
  sudo udevadm trigger
fi
sudo modprobe uinput || true
sudo usermod -aG input "$USER" || true

echo "=== Installing optional Wayland/X11 clipboard & screen helpers ==="
if command -v apt-get >/dev/null 2>&1; then
  sudo apt-get update -qq
  sudo apt-get install -y -qq grim wl-clipboard wtype xclip libayatana-appindicator3-1 || true
fi

echo "=== Installing systemd user service (headless-safe) ==="
mkdir -p "$HOME/.config/systemd/user"
sed "s|@WORKDIR@|$(cd "$(dirname "$0")/.." && pwd)|g" "$(dirname "$0")/bloody-remote.service" > "$HOME/.config/systemd/user/bloody-remote.service"
systemctl --user daemon-reload
echo "Done! Log out/in once for 'input' group, then run:"
echo "  systemctl --user enable --now bloody-remote"
