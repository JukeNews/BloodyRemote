#requires -Version 7.0
# GitHub APK by default. Play always produces an unsigned app bundle.
param(
    [ValidateSet('github', 'play')][string]$Channel = 'github',
    [switch]$Unsigned,
    [string]$Bundletool = $env:BUNDLETOOL_JAR
)
$ErrorActionPreference = 'Stop'
$Channel = $Channel.ToLowerInvariant()
$play = $Channel -eq 'play'
if ($play) {
    $digest = 'a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29'
    if (!$Bundletool -or (Get-FileHash -LiteralPath $Bundletool -Algorithm SHA256).Hash -ne $digest) {
        throw 'Provide the official bundletool-all-1.18.3.jar via -Bundletool or BUNDLETOOL_JAR.'
    }
}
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
$api = if ($play) { 36 } else { 35 }
$platform = $sdks | Where-Object { $_ } | ForEach-Object { "$_/platforms/android-$api/android.jar" } |
    Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
$bt = $sdks | Where-Object { $_ } | ForEach-Object { "$_/build-tools/35.0.0" } |
    Where-Object { Test-Path -LiteralPath "$_/aapt2$exe" } | Select-Object -First 1
if (!$bt -or !$platform) { throw "Install platforms;android-$api and build-tools;35.0.0 in the Android SDK." }
$jdk = if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { Split-Path (Get-Command javac).Source }
if (!(Test-Path -LiteralPath "$jdk/javac$exe")) { throw 'Set JAVA_HOME to a JDK (17 or newer).' }

# Fresh staging prevents a failed tool from publishing stale intermediate output.
$build = Join-Path "$root/build" ([guid]::NewGuid().ToString('N'))
$ks = "$root/debug.keystore"
$out = "$root/bloody-remote-debug.apk"
try {
    New-Item -ItemType Directory -Force -Path "$build/gen","$build/classes","$build/dex" | Out-Null
    $manifestPath = "$root/AndroidManifest.xml"
    $resources = "$root/res"
    $link = @()
    if ($play) {
        # Keep Java class names intact while separating Play and sideload identities.
        $package = 'com.jukenews.bloodyremote'
        $android = 'http://schemas.android.com/apk/res/android'
        [xml]$xml = Get-Content -Raw -LiteralPath $manifestPath
        $xml.manifest.'uses-sdk'.SetAttribute('targetSdkVersion', $android, "$api") | Out-Null
        $permission = $xml.manifest.'uses-permission' | Where-Object { $_.name -eq 'android.permission.REQUEST_INSTALL_PACKAGES' }
        $provider = $xml.manifest.application.provider | Where-Object { $_.name -eq '.UpdateProvider' }
        $xml.manifest.RemoveChild($permission) | Out-Null
        $xml.manifest.application.RemoveChild($provider) | Out-Null
        $manifestPath = "$build/AndroidManifest.xml"
        $xml.Save($manifestPath)
        Copy-Item -LiteralPath $resources -Destination "$build/res" -Recurse
        $resources = "$build/res"
        $shortcuts = "$resources/xml/shortcuts.xml"
        [xml]$actions = Get-Content -Raw -LiteralPath $shortcuts
        foreach ($intent in $actions.shortcuts.shortcut.intent) {
            $intent.SetAttribute('targetPackage', $android, $package) | Out-Null
        }
        $actions.Save($shortcuts)
        $link += @('--rename-manifest-package', $package, '--proto-format')
    } else {
        Invoke-BuildTool "$bt/aapt2$exe" @('compile','--dir',"$root/github/res",'-o',"$build/github.zip")
        $link += "$build/github.zip"
    }
    New-Item -ItemType Directory "$build/assets" | Out-Null
    Copy-Item -LiteralPath "$root/../LICENSE" -Destination "$build/assets/LICENSE"
    Invoke-BuildTool "$bt/aapt2$exe" @('compile','--dir',$resources,'-o',"$build/res.zip")
    Invoke-BuildTool "$bt/aapt2$exe" (@('link','-o',"$build/unsigned.apk",'-I',$platform,
        '--manifest',$manifestPath,'--java',"$build/gen",'-A',"$build/assets","$build/res.zip") + $link)

    $source = Get-ChildItem -Path "$build/gen","$root/src","$root/$Channel/src" -Recurse -Filter '*.java' -File
    Invoke-BuildTool "$jdk/javac$exe" (@('--release','11','-encoding','UTF-8','-classpath',$platform,
        '-d',"$build/classes") + $source.FullName)
    # A single JAR keeps the Windows command line short.
    Invoke-BuildTool "$jdk/jar$exe" @('cf',"$build/classes.jar",'-C',"$build/classes",'.')
    Invoke-BuildTool "$bt/d8$launcher" @('--min-api','26','--lib',$platform,'--output',"$build/dex","$build/classes.jar")

    if ($play) {
        # AAB base module requires protobuf resources, manifest/ and dex/ subfolders.
        $base = "$build/base"
        [IO.Compression.ZipFile]::ExtractToDirectory("$build/unsigned.apk", $base)
        New-Item -ItemType Directory "$base/manifest" | Out-Null
        Move-Item -LiteralPath "$base/AndroidManifest.xml" -Destination "$base/manifest/"
        Move-Item -LiteralPath "$build/dex" -Destination "$base/dex"
        [IO.Compression.ZipFile]::CreateFromDirectory($base, "$build/base.zip")
        $aab = "$build/bloody-remote-play-unsigned.aab"
        Invoke-BuildTool "$jdk/java$exe" @('-jar',$Bundletool,'build-bundle',"--modules=$build/base.zip","--output=$aab",
            "--config=$root/play/bundle.json")
        Invoke-BuildTool "$jdk/java$exe" @('-jar',$Bundletool,'validate',"--bundle=$aab")
        $out = "$root/build/bloody-remote-play-unsigned.aab"
        Copy-Item -LiteralPath $aab -Destination $out -Force
        Get-FileHash -LiteralPath $out -Algorithm SHA256
        return
    }

    $zip = [IO.Compression.ZipFile]::Open("$build/unsigned.apk", 'Update')
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$build/dex/classes.dex",
            'classes.dex', [IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    } finally { $zip.Dispose() }
    Invoke-BuildTool "$bt/zipalign$exe" @('-p','4',"$build/unsigned.apk","$build/aligned.apk")

    if ($Unsigned) {
        $out = "$root/build/bloody-remote-github-unsigned.apk"
        Invoke-BuildTool "$bt/zipalign$exe" @('-c','4',"$build/aligned.apk")
        Copy-Item -LiteralPath "$build/aligned.apk" -Destination $out -Force
        Get-FileHash -LiteralPath $out -Algorithm SHA256
        return
    }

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
