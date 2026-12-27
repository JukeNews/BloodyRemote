# Bloody Remote for Android

Build 10 is a candidate based on v1.2.1 build 9. The published update record stays on build 9 until the new APK and both Windows hosts are signed and checked. MITNC-1.0 applies to both Android packages.

| Channel | Package | Target | Updates | Support |
|---|---|---|---|---|
| GitHub | com.pcremote.app | 35 | Signed GitHub feed | GoFundMe and Ko-fi |
| Google Play | com.jukenews.bloodyremote | 36 | Google Play | Neither |

Both require Android 8 or newer. Distinct packages can coexist. Pair each installation separately. The server runs on Windows, not on the phone. Use a trusted LAN because the host protocol uses cleartext HTTP and UDP.

## Build and verify

Use PowerShell 7, JDK 17 or later, Python 3.9+, Android SDK platforms 35 and 36, and build tools 35.0.0. Set ANDROID_HOME if needed. From the repository root run the following in PowerShell.

```powershell
$jar = Join-Path ([IO.Path]::GetTempPath()) 'bundletool-all-1.18.3.jar'
Invoke-WebRequest https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar -OutFile $jar
./android/build_apk.ps1 -Unsigned
./android/build_apk.ps1 -Channel play -Bundletool $jar
python tools/test-android-channels.py
```

The Play build checks the official bundletool SHA-256 before use and validates the AAB. Language splitting is disabled to keep both languages available offline. The artifact test checks compiled code, resources, license, manifest and shortcut targets. Manual Android CI also checks the Play bundle against the debug-signed GitHub APK.

| Output under android/build | Use |
|---|---|
| bloody-remote-play-unsigned.aab | Sign using the Play upload identity before internal testing. |
| bloody-remote-github-unsigned.apk | Inspect or sign through the existing GitHub release process. |

For the existing local debug APK workflow use `./android/build_apk.ps1` without options. Preserve the original GitHub signing identity for upgrades. Never ship a CI or preview signature. Keep Android versionCode and Windows BR_BUILD equal when preparing the next signed feed.

## Quick phone check

1. With no PC paired, tap **Connect → Get Windows server**. Choose **No** and check that no external page opens.
2. In **Settings → Connection**, choose **Get Windows server → Copy link**. Paste into a text field and verify the exact address `https://github.com/JukeNews/BloodyRemote/releases/latest`.
3. Repeat with **Yes** and confirm the GitHub release page opens without starting a download. Return to the app and switch to Spanish. Check **Conectar → Servidor para Windows**.
4. Check the bottom of Settings. Only the GitHub edition should show automatic updates, GoFundMe and Ko-fi.

Before release, test pairing, the widget, shortcuts, fullscreen Back on Android 16, large text, and updates from the previous signed GitHub build. Verify availability of the proposed Play ID before reserving it. Set the initial Play price to **Paid, USD 0.99** in [App pricing](https://support.google.com/googleplay/android-developer/answer/6334373). Price is managed by the store. Complete the privacy policy, Data safety review, app access instructions and internal testing before publishing.
