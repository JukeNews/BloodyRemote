#requires -Version 7.0
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/android-release-signer.ps1"
$old = '7926e85c041feefae19e20e9ceeeb4b6f4ebf1a016d8ba47774b9c7d1b7256cc'
$wrong = 'edc3ec73f5ff59a8e0d655dcb9e318160e4bcafe2417d2a0bed4f0863164101d'
$good = @('Verifies',
    'Verified using v2 scheme (APK Signature Scheme v2): true',
    'Number of signers: 1',
    "Signer #1 certificate SHA-256 digest: $old")
if ((Assert-AndroidReleaseSigner -Lines $good -ExitCode 0) -cne $old) { throw 'Positive proof failed' }
if ((Assert-AndroidReleaseSigner -Lines ($good | ForEach-Object { $_ -replace $old,$old.ToUpperInvariant() }) -ExitCode 0) -cne $old) { throw 'Uppercase proof failed' }
$script:Rejected = 0
function Must-Reject([string[]]$Lines,[int]$Code,[string]$Reason) {
    $caught = $null
    try { $null = Assert-AndroidReleaseSigner -Lines $Lines -ExitCode $Code } catch { $caught = $_.Exception.Message }
    if (!$caught -or !$caught.StartsWith($Reason + ':')) { throw "Expected refusal: $Reason" }
    $script:Rejected++
}
Must-Reject -Lines ($good | ForEach-Object { $_ -replace $old,$wrong }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_MISMATCH'
Must-Reject -Lines @() -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines $good -Code 1 -Reason 'ANDROID_RELEASE_SIGNER_VERIFY_FAILED'
Must-Reject -Lines ($good + 'Number of signers: 1') -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines ($good | ForEach-Object { $_ -replace 'Number of signers: 1','Number of signers: 2' }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines ($good + "Signer #2 certificate SHA-256 digest: $wrong") -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines ($good + "Signer #1 certificate SHA-256 digest: $old") -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines ($good | Where-Object { $_ -notmatch '^Verified using v2 scheme' }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_V2_REQUIRED'
Must-Reject -Lines ($good | ForEach-Object { $_ -replace '\): true$','): false' }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_V2_REQUIRED'
Must-Reject -Lines ($good | ForEach-Object { $_ -replace $old,'bad' }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
Must-Reject -Lines ($good | ForEach-Object { $_ -replace 'certificate SHA-256 digest:','public key SHA-256 digest:' }) -Code 0 -Reason 'ANDROID_RELEASE_SIGNER_PROOF_MISSING'
if ($script:Rejected -ne 11) { throw 'Wrong negative count' }
Write-Output 'ANDROID_RELEASE_SIGNER_TEST_PASS 2 positives, 11 refusal cases; synthetic output only.'

$case = "package: name='com.pcremote.app' versionCode='13' versionName='1.2.5'"
$ok = Assert-AndroidReleaseMetadata -Lines @($case) -ExitCode 0 -ExpectedVersion '1.2.5' -ExpectedBuild '13'
if ($ok.package -cne 'com.pcremote.app' -or $ok.version_name -cne '1.2.5' -or $ok.version_code -cne '13') { throw 'Metadata positive failed' }
$tail = " platformBuildVersionName='15' platformBuildVersionCode='35' compileSdkVersion='35' compileSdkVersionCodename='15'"
$null = Assert-AndroidReleaseMetadata -Lines @(($case+$tail), "sdkVersion:'26'") -ExitCode 0 -ExpectedVersion '1.2.5' -ExpectedBuild '13'
$script:MetaRejected=0
function Reject-Metadata([string[]]$Lines,[int]$Code,[string]$Reason,[string]$Version='1.2.5',[string]$Build='13') {
    $caught = $null
    try { $null = Assert-AndroidReleaseMetadata -Lines $Lines -ExitCode $Code -ExpectedVersion $Version -ExpectedBuild $Build } catch { $caught = $_.Exception.Message }
    if (!$caught -or !$caught.StartsWith($Reason + ':')) { throw "Expected metadata refusal: $Reason" }
    $script:MetaRejected++
}
Reject-Metadata -Lines @() -Code 0 -Reason 'ANDROID_RELEASE_METADATA_PROOF_MISSING'
Reject-Metadata -Lines @($case,$case) -Code 0 -Reason 'ANDROID_RELEASE_METADATA_PROOF_MISSING'
Reject-Metadata -Lines @($case) -Code 1 -Reason 'ANDROID_RELEASE_METADATA_TOOL_FAILED'
Reject-Metadata -Lines @($case.Replace('com.pcremote.app','com.example.app')) -Code 0 -Reason 'ANDROID_RELEASE_PACKAGE_MISMATCH'
Reject-Metadata -Lines @($case.Replace('com.pcremote.app','com.PcRemote.app')) -Code 0 -Reason 'ANDROID_RELEASE_PACKAGE_MISMATCH'
Reject-Metadata -Lines @($case.Replace("versionCode='13'","versionCode='12'")) -Code 0 -Reason 'ANDROID_RELEASE_VERSION_MISMATCH'
Reject-Metadata -Lines @($case.Replace("versionName='1.2.5'","versionName='1.2.4'")) -Code 0 -Reason 'ANDROID_RELEASE_VERSION_MISMATCH'
Reject-Metadata -Lines @($case.Replace("versionCode='13'","versionCode=''")) -Code 0 -Reason 'ANDROID_RELEASE_METADATA_PROOF_MISSING'
Reject-Metadata -Lines @($case+" versionName='1.2.4'") -Code 0 -Reason 'ANDROID_RELEASE_METADATA_PROOF_MISSING'
Reject-Metadata -Lines @($case+" split='config.arm64_v8a'") -Code 0 -Reason 'ANDROID_RELEASE_METADATA_PROOF_MISSING'
Reject-Metadata -Lines @($case) -Code 0 -Reason 'ANDROID_RELEASE_METADATA_EXPECTATION_INVALID' -Version 'v1.2.5'
Reject-Metadata -Lines @($case) -Code 0 -Reason 'ANDROID_RELEASE_METADATA_EXPECTATION_INVALID' -Build '013'
if ($script:MetaRejected -ne 12) { throw 'Wrong metadata negative count' }
Write-Output 'ANDROID_RELEASE_METADATA_TEST_PASS 2 positives, 12 refusal cases; synthetic output only.'
