$ErrorActionPreference = "Stop"
$sdk = "C:\Users\nickj\AppData\Local\Android\Sdk"
$bt = "$sdk\build-tools\35.0.0"
$platform = "$sdk\platforms\android-35\android.jar"
$jdk = "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot\bin"

$root = $PSScriptRoot
$build = "$root\build"
if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force -Path "$build\res_compiled", "$build\gen", "$build\classes", "$build\dex" | Out-Null

Write-Output "=== 1. aapt2 compile ==="
& "$bt\aapt2.exe" compile --dir "$root\res" -o "$build\res_compiled\res.zip"

Write-Output "=== 2. aapt2 link ==="
& "$bt\aapt2.exe" link -o "$build\unsigned.apk" -I $platform --manifest "$root\AndroidManifest.xml" --java "$build\gen" "$build\res_compiled\res.zip" --auto-add-overlay

Write-Output "=== 3. javac ==="
$javaFiles = @(Get-ChildItem "$build\gen" -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName) + @(Get-ChildItem "$root\src" -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName)
& "$jdk\javac.exe" --release 11 -classpath $platform -d "$build\classes" $javaFiles

Write-Output "=== 4. d8 ==="
$classFiles = Get-ChildItem "$build\classes" -Recurse -Filter "*.class" | Select-Object -ExpandProperty FullName
& "$bt\d8.bat" --lib $platform --output "$build\dex" $classFiles

Write-Output "=== 5. package classes.dex into apk ==="
Copy-Item "$build\unsigned.apk" "$build\with_dex.apk"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$build\with_dex.apk", "Update")
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$build\dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null
$zip.Dispose()

Write-Output "=== 6. zipalign ==="
& "$bt\zipalign.exe" -f -p 4 "$build\with_dex.apk" "$build\aligned.apk"

Write-Output "=== 7. sign debug apk ==="
$ks = "$root\debug.keystore"
if (-not (Test-Path $ks)) {
    cmd.exe /c "`"$jdk\keytool.exe`" -genkeypair -keystore `"$ks`" -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname `"CN=Android Debug,O=Android,C=US`" 2>nul"
}
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --key-pass pass:android --out "$root\bloody-remote-debug.apk" "$build\aligned.apk"
Get-Item "$root\bloody-remote-debug.apk" | Select-Object Name, Length
