#requires -Version 7.0
param([Parameter(Mandatory)][string]$Directory)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dir = (Resolve-Path -LiteralPath $Directory).Path
[xml]$manifest = Get-Content -Raw -LiteralPath "$root/android/AndroidManifest.xml"
$version = $manifest.manifest.versionName
$build = $manifest.manifest.versionCode
if ($version -notmatch '^[0-9]+\.[0-9]+\.[0-9]+$' -or $build -notmatch '^[1-9][0-9]{0,8}$') {
    throw 'Expected a numeric release version and build.'
}
$header = Get-Content -Raw -LiteralPath "$root/server/c/update_version.h"
if (!$header.Contains("#define BR_BUILD $build`n") -and !$header.Contains("#define BR_BUILD $build`r")) {
    throw 'Set BR_BUILD to the Android versionCode before building both hosts.'
}
$names = @('bloody-remote-server-blood-windows-x64.exe', 'bloody-remote-server-rust-windows-x64.exe',
           "bloody-remote-android-v$version.apk")
. "$PSScriptRoot/android-release-signer.ps1"
$apkProof = Get-AndroidReleaseProof -Apk (Join-Path $dir $names[2]) -ExpectedVersion $version -ExpectedBuild $build
$hashes = foreach ($name in $names) {
    $file = Get-Item -LiteralPath (Join-Path $dir $name)
    if ($file.Length -gt 32MB -or $file.Length -lt 1KB) { throw "Unexpected file size for $name" }
    (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
}
if ($hashes[2] -cne $apkProof.apk_sha256) { throw 'ANDROID_RELEASE_APK_CHANGED: APK no longer matches verified bytes.' }
# This script never creates or exports a private key.
$key = [Security.Cryptography.CngKey]::Open('JukeNews.BloodyRemote.Updates.2')
$rsa = [Security.Cryptography.RSACng]::new($key)
try {
    $modulus = [Convert]::ToHexString($rsa.ExportParameters($false).Modulus).ToLowerInvariant()
    $android = Get-Content -LiteralPath "$root/android/github/src/com/pcremote/app/UpdateFeed.java" -Raw
    if (!$header.Contains($modulus) -or !$android.Contains($modulus)) { throw 'Wrong release public key' }
    $line = "BloodyRemote/1 $build $version " + ($hashes -join ' ')
    $data = [Text.Encoding]::ASCII.GetBytes($line)
    $signature = $rsa.SignData($data, [Security.Cryptography.HashAlgorithmName]::SHA256,
        [Security.Cryptography.RSASignaturePadding]::Pkcs1)
    $output = Join-Path $dir 'updates-v2.txt'
    [IO.File]::WriteAllText($output, $line + "`n" + [Convert]::ToHexString($signature).ToLowerInvariant() + "`n", [Text.Encoding]::ASCII)
    Get-FileHash -LiteralPath $output
} finally {
    $rsa.Dispose()
    $key.Dispose()
}
