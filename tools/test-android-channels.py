"""Check channel separation in packaged resources, manifests and DEX without installing."""
from pathlib import Path
from zipfile import ZipFile
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "android/build"
PAGE = "https://github.com/JukeNews/BloodyRemote/releases/latest"
GITHUB_ONLY = ("ko-fi.com/juke", "gofund.me/267a0abd9", "AppUpdates;", "UpdateFeed;",
               "UpdateProvider;", "updates-v2.txt")
STRINGS = ("windows_server", "windows_question", "windows_details", "open_yes",
           "open_no", "copy_link", "link_copied", "page_failed", "copy_failed")


def check(data, value, expected=True):
    found = any(value.encode(codec) in data for codec in ("utf-8", "utf-16le"))
    if found != expected:
        raise ValueError(f"{'Missing' if expected else 'Unexpected'} {value!r}")


def verify(path, play):
    print(f"Checking {path.name}")
    bundle = path.suffix == ".aab"
    prefix = "base/" if bundle else ""
    package = "com.jukenews.bloodyremote" if play else "com.pcremote.app"
    with ZipFile(path) as archive:
        if archive.testzip() is not None:
            raise ValueError("Corrupt ZIP")
        if archive.read(prefix + "assets/LICENSE").splitlines() != (ROOT / "LICENSE").read_bytes().splitlines():
            raise ValueError("License missing or changed")
        dex = b"".join(archive.read(n) for n in archive.namelist() if n.endswith(".dex"))
        manifest = archive.read("base/manifest/AndroidManifest.xml" if bundle else "AndroidManifest.xml")
        resources = archive.read("base/resources.pb" if bundle else "resources.arsc")
        shortcuts = archive.read(prefix + "res/xml/shortcuts.xml")
    check(dex, PAGE)
    check(dex, "android/play/PRIVACY.md", play)
    check(resources, "privacy_policy", play)
    check(dex, "ExternalPage;")
    for marker in GITHUB_ONLY:
        check(dex, marker, not play)
    check(manifest, package)
    check(manifest, "REQUEST_INSTALL_PACKAGES", not play)
    check(manifest, "UpdateProvider", not play)
    check(shortcuts, package)
    check(shortcuts, "com.pcremote.app.MainActivity")
    for name in ("kofi_heading", "kofi_body", "gfm_heading", "gfm_body", "updates_check", "updates_auto"):
        check(resources, name, not play)
    for folder in ("values", "values-es"):
        strings = ET.parse(ROOT / f"android/res/{folder}/strings.xml")
        for name in STRINGS:
            check(resources, name)
            label = strings.find(f"./string[@name='{name}']").text
            if not label.strip():
                raise ValueError(f"Empty {folder}/{name}")
            check(resources, label.replace(r"\n", "\n"))


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else BUILD / "bloody-remote-github-unsigned.apk", False)
    verify(Path(sys.argv[2]) if len(sys.argv) > 2 else BUILD / "bloody-remote-play-unsigned.aab", True)
    print("Channel, desktop link, language and license checks passed.")
