# Bloody Remote privacy policy

Google Play edition · JukeNews · Effective 27 December 2026

Bloody Remote lets you control a computer you choose. It does not require a JukeNews account. The Android app contains no advertising, analytics or crash reporting SDK. JukeNews does not operate a relay for your commands, files or screen.

## What moves between devices

- **Finding and pairing a PC.** The app broadcasts a discovery request on your local network. Nearby hosts can see the requesting address. When you pair, the app sends your phone model and the pairing PIN to the computer you selected. The host returns a session token.
- **Using the remote.** The app sends the actions you request, such as mouse movements, keyboard text and power commands. If you use the clipboard, file browser or screen viewer, the app and host exchange the requested clipboard text, file names and paths, or screen images. The app does not upload those contents to JukeNews.
- **Optional features.** Wake-on-LAN sends a wake packet using the hardware address you enter. An NFC tag can hold a shortcut you choose. Voice commands use the speech recognition service configured on your phone. That provider may send audio off your device under its own privacy policy. The app receives the recognized text and sends the resulting command or typed text to your PC.

**Use a private, trusted network.** Commands, files, clipboard contents and screen frames use TLS-encrypted HTTPS/WSS. UDP is limited to discovery and wake packets and does not carry remote commands or content. Do not forward server ports to the internet or use public Wi-Fi. Stop the server when you are finished.

## What is stored and how to remove it

The app keeps your selected host, session token, optional wake address and preferences in local app storage. Unpair clears the saved session token. Clear app storage in Android settings or uninstall the app to remove the remaining local settings. Restart the desktop host to invalidate existing sessions. Desktop logs can contain the pairing PIN, device names and network details. Keep logs private and delete them on the computer when no longer needed. Clipboard text and NFC tags remain under your control until cleared or overwritten.

## External services

The Play edition relies on Google Play for purchases and updates. It does not receive your payment card details. Opening the Windows download page or this policy connects your browser to [GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement). Choosing Copy link only writes the address to the Android clipboard. The separate Windows host can check GitHub for updates. You can turn automatic host checks off in its tray menu.

## Contact

For privacy questions, contact JukeNews through the [Bloody Remote project](https://github.com/JukeNews/BloodyRemote/issues/new). Issues are public. Never post a PIN, session token, private file, screenshot of personal data or unredacted log.
