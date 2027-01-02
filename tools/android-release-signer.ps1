#requires -Version 7.0
# Public certificate fingerprint from the last compatible public Android APK, v1.2.4.
# A future signer change requires a separate reviewed Android migration; no bypass here.
function Assert-AndroidReleaseSigner([string[]]$Lines, [int]$ExitCode) {
    if ($ExitCode -ne 0) { throw 'ANDROID_RELEASE_SIGNER_VERIFY_FAILED: APK did not verify.' }
    $counts = @($Lines | Where-Object { $_ -match '^Number of signers:' })
    if ($counts.Count -ne 1 -or $counts[0] -cne 'Number of signers: 1') {
        throw 'ANDROID_RELEASE_SIGNER_PROOF_MISSING: exactly one verified signer required.'
    }
    $scheme = @($Lines | Where-Object { $_ -match '^Verified using v2 scheme \(' })
    if ($scheme.Count -ne 1 -or $scheme[0] -cne 'Verified using v2 scheme (APK Signature Scheme v2): true') {
        throw 'ANDROID_RELEASE_SIGNER_V2_REQUIRED: missing verified v2 scheme.'
    }
    $certs = @($Lines | Where-Object { $_ -match '^Signer #[0-9]+ certificate SHA-256 digest:' })
    if ($certs.Count -ne 1) {
        throw 'ANDROID_RELEASE_SIGNER_PROOF_MISSING: unambiguous SHA-256 certificate required.'
    }
    $certificateMatch = [regex]::Match($certs[0], '^Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]{64})$')
    if (!$certificateMatch.Success) { throw 'ANDROID_RELEASE_SIGNER_PROOF_MISSING: unambiguous SHA-256 certificate required.' }
    $actual = $certificateMatch.Groups[1].Value.ToLowerInvariant()
    if ($actual -cne '7926e85c041feefae19e20e9ceeeb4b6f4ebf1a016d8ba47774b9c7d1b7256cc') {
        throw 'ANDROID_RELEASE_SIGNER_MISMATCH: APK is incompatible with the last qualified public release. Do not publish or change the update feed.'
    }
    return $actual
}


function Assert-AndroidReleaseMetadata([string[]]$Lines, [int]$ExitCode, [string]$ExpectedVersion, [string]$ExpectedBuild) {
    if ($ExpectedVersion -cnotmatch '\A[0-9]+\.[0-9]+\.[0-9]+\z' -or $ExpectedBuild -cnotmatch '\A[1-9][0-9]{0,8}\z') {
        throw 'ANDROID_RELEASE_METADATA_EXPECTATION_INVALID: expected numeric release version and build.'
    }
    if ($ExitCode -ne 0) { throw 'ANDROID_RELEASE_METADATA_TOOL_FAILED: APK badging failed.' }
    $packageLines = @($Lines | Where-Object { $_ -cmatch '^package:' })
    if ($packageLines.Count -ne 1) { throw 'ANDROID_RELEASE_METADATA_PROOF_MISSING: exactly one APK package line required.' }
    $pattern = "\Apackage: name='(?<name>[A-Za-z0-9_.]+)' versionCode='(?<build>[1-9][0-9]{0,8})' versionName='(?<version>[0-9]+\.[0-9]+\.[0-9]+)'(?: platformBuildVersionName='[^'\r\n]*')?(?: platformBuildVersionCode='[^'\r\n]*')?(?: compileSdkVersion='[0-9]+')?(?: compileSdkVersionCodename='[^'\r\n]*')?\z"
    $m = [regex]::Match($packageLines[0], $pattern)
    if (!$m.Success) { throw 'ANDROID_RELEASE_METADATA_PROOF_MISSING: expected complete unsplit APK metadata.' }
    if ($m.Groups['name'].Value -cne 'com.pcremote.app') { throw 'ANDROID_RELEASE_PACKAGE_MISMATCH: APK package differs from the installed app.' }
    if ($m.Groups['build'].Value -cne $ExpectedBuild -or $m.Groups['version'].Value -cne $ExpectedVersion) {
        throw 'ANDROID_RELEASE_VERSION_MISMATCH: APK version differs from the release manifest.'
    }
    return [pscustomobject]@{ package = $m.Groups['name'].Value; version_name = $ExpectedVersion; version_code = $ExpectedBuild }
}

function Get-AndroidReleaseProof([string]$Apk, [string]$ExpectedVersion, [string]$ExpectedBuild) {
    $file = Get-Item -LiteralPath $Apk -ErrorAction Stop
    if ($file.PSIsContainer -or $file.Length -lt 1KB -or $file.Length -gt 32MB) {
        throw 'ANDROID_RELEASE_APK_INVALID: expected a bounded signed APK file.'
    }
    $launcher = if ($IsWindows) { '.bat' } else { '' }
    $sdks = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)
    if ($IsWindows) { $sdks += "$env:LOCALAPPDATA/Android/Sdk" }
    $sdks += "$HOME/Android/Sdk", "$HOME/Library/Android/sdk"
    $tool = $sdks | Where-Object { $_ } | ForEach-Object { "$_/build-tools/35.0.0/apksigner$launcher" } |
        Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
    if (!$tool) { throw 'ANDROID_RELEASE_SIGNER_TOOL_MISSING: Android build-tools 35.0.0 required.' }
    $before = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    $proofLines = @(& $tool verify --verbose --print-certs $file.FullName 2>&1 | ForEach-Object { [string]$_ })
    $rc = $LASTEXITCODE
    $certificate = Assert-AndroidReleaseSigner -Lines $proofLines -ExitCode $rc
    $aaptName = if ($IsWindows) { 'aapt2.exe' } else { 'aapt2' }
    $aapt = Join-Path (Split-Path -Parent $tool) $aaptName
    if (!(Test-Path -LiteralPath $aapt -PathType Leaf)) { throw 'ANDROID_RELEASE_METADATA_TOOL_MISSING: Android build-tools 35.0.0 aapt2 required.' }
    $badging = @(& $aapt dump badging $file.FullName 2>&1 | ForEach-Object { [string]$_ })
    $badgingRc = $LASTEXITCODE
    $metadata = Assert-AndroidReleaseMetadata -Lines $badging -ExitCode $badgingRc -ExpectedVersion $ExpectedVersion -ExpectedBuild $ExpectedBuild
    $after = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($before -cne $after) { throw 'ANDROID_RELEASE_APK_CHANGED: verification bytes changed.' }
    return [pscustomobject]@{ certificate_sha256 = $certificate; apk_sha256 = $after; metadata = $metadata }
}
