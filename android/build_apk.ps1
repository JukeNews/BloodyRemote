#requires -Version 7.0
# Build a locally debug-signed APK. Keep the same local key for in-place upgrades.
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$exe = if ($IsWindows) { '.exe' } else { '' }
$launcher = if ($IsWindows) { '.bat' } else { '' }

function Invoke-BuildTool([string]$Path, [string[]]$Arguments) {
    & $Path @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$(Split-Path -Leaf $Path) exited with status $LASTEXITCODE"
    }
}

$sdks = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)
if ($IsWindows) { $sdks += "$env:LOCALAPPDATA/Android/Sdk" }
$sdks += "$HOME/Android/Sdk", "$HOME/Library/Android/sdk"
$sdk = $sdks | Where-Object {
    $_ -and (Test-Path -LiteralPath "$_/platforms/android-35/android.jar") -and
        (Test-Path -LiteralPath "$_/build-tools/35.0.0/aapt2$exe")
} | Select-Object -First 1
if (!$sdk) { throw 'Set ANDROID_HOME to an SDK with platforms;android-35 and build-tools;35.0.0.' }
$bt = "$sdk/build-tools/35.0.0"
$platform = "$sdk/platforms/android-35/android.jar"
$jdk = if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { Split-Path (Get-Command javac).Source }
if (!(Test-Path -LiteralPath "$jdk/javac$exe")) { throw 'Set JAVA_HOME to a JDK (17 or newer).' }

# Fresh staging prevents a failed tool from publishing stale intermediate output.
$build = Join-Path "$root/build" ([guid]::NewGuid().ToString('N'))
$ks = "$root/debug.keystore"
$out = "$root/bloody-remote-debug.apk"
try {
    New-Item -ItemType Directory -Force -Path "$build/gen","$build/classes","$build/dex" | Out-Null
    Invoke-BuildTool "$bt/aapt2$exe" @('compile','--dir',"$root/res",'-o',"$build/res.zip")
    Invoke-BuildTool "$bt/aapt2$exe" @('link','-o',"$build/unsigned.apk",'-I',$platform,
        '--manifest',"$root/AndroidManifest.xml",'--java',"$build/gen","$build/res.zip",'--auto-add-overlay')

    $source = Get-ChildItem -Path "$build/gen","$root/src" -Recurse -Filter '*.java' -File
    Invoke-BuildTool "$jdk/javac$exe" (@('--release','11','-encoding','UTF-8','-classpath',$platform,
        '-d',"$build/classes") + $source.FullName)
    # A single JAR keeps the Windows command line short.
    Invoke-BuildTool "$jdk/jar$exe" @('cf',"$build/classes.jar",'-C',"$build/classes",'.')
    Invoke-BuildTool "$bt/d8$launcher" @('--min-api','26','--lib',$platform,'--output',"$build/dex","$build/classes.jar")

    $zip = [IO.Compression.ZipFile]::Open("$build/unsigned.apk", 'Update')
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$build/dex/classes.dex",
            'classes.dex', [IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    } finally { $zip.Dispose() }
    Invoke-BuildTool "$bt/zipalign$exe" @('-p','4',"$build/unsigned.apk","$build/aligned.apk")

    # Standard Android debug key convention. Never use this script for store signing.
    if (!(Test-Path -LiteralPath $ks)) {
        Invoke-BuildTool "$jdk/keytool$exe" @('-genkeypair','-keystore',$ks,'-storepass','android',
            '-alias','androiddebugkey','-keypass','android','-keyalg','RSA','-keysize','2048',
            '-validity','10000','-dname','CN=Android Debug,O=Android,C=US')
    }
    Invoke-BuildTool "$bt/apksigner$launcher" @('sign','--ks',$ks,'--ks-key-alias','androiddebugkey',
        '--ks-pass','pass:android','--key-pass','pass:android','--v4-signing-enabled','false',
        '--out',"$build/signed.apk","$build/aligned.apk")
    Invoke-BuildTool "$bt/apksigner$launcher" @('verify','--verbose',"$build/signed.apk")
    Invoke-BuildTool "$bt/zipalign$exe" @('-c','4',"$build/signed.apk")
    $package = & "$bt/aapt2$exe" dump badging "$build/signed.apk" | Select-String '^package:'
    [xml]$manifest = Get-Content -Raw -LiteralPath "$root/AndroidManifest.xml"
    $expected = $manifest.manifest
    if ($LASTEXITCODE -ne 0 -or !$package -or
        !$package.Line.Contains("name='$($expected.package)' versionCode='$($expected.versionCode)' versionName='$($expected.versionName)'")) {
        throw 'APK metadata differs from AndroidManifest.xml.'
    }
    Write-Output $package.Line
    Copy-Item -LiteralPath "$build/signed.apk" -Destination $out -Force
    Get-FileHash -LiteralPath $out -Algorithm SHA256
} finally {
    if ((Test-Path -LiteralPath $build) -and
        (Split-Path -Parent (Resolve-Path -LiteralPath $build).Path) -eq (Join-Path $root 'build')) {
        Remove-Item -LiteralPath $build -Recurse -Force
    }
}
