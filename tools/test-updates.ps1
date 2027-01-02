#requires -Version 7.0
# Run after signing. -Live additionally checks the public GitHub downloads.
param([Parameter(Mandatory)][string]$Directory, [switch]$Live)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
[xml]$manifest = Get-Content -Raw -LiteralPath "$root/android/AndroidManifest.xml"
$build = $manifest.manifest.versionCode
$dir = (Resolve-Path -LiteralPath $Directory).Path
. "$PSScriptRoot/android-release-signer.ps1"
$version = $manifest.manifest.versionName
if ($version -notmatch '^[0-9]+\.[0-9]+\.[0-9]+$') { throw 'Expected a numeric release version.' }
$null = Get-AndroidReleaseProof -Apk (Join-Path $dir "bloody-remote-android-v$version.apk") -ExpectedVersion $version -ExpectedBuild $build
$scratch = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ("br-" + [guid]::NewGuid()))
$vswhere = Join-Path ([Environment]::GetFolderPath('ProgramFilesX86')) 'Microsoft Visual Studio\Installer\vswhere.exe'
$vs = & $vswhere -latest -products '*' -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath
if (!$vs) { throw 'Visual Studio C++ build tools required' }
$mode = if ($Live) { '--live' }
Push-Location $dir
try {
    foreach ($edition in 'blood','rust') {
        $flag = if ($edition -eq 'rust') { '/DBR_RUST=1' } else { '' }
        $exe = "$scratch\$edition-swap-test.exe"
        $compile = 'call "{0}\VC\Auxiliary\Build\vcvars64.bat" >nul && cl /nologo /W4 /std:c11 /D_CRT_SECURE_NO_WARNINGS {1} "{2}\update_test.c" /Fo"{3}\test.obj" /Fe"{4}" user32.lib winhttp.lib bcrypt.lib advapi32.lib' -f $vs,$flag,$PSScriptRoot,$scratch,$exe
        & cmd.exe /d /c $compile
        if ($LASTEXITCODE) { throw "Compilation failed for $edition" }
        & $exe $mode
        if ($LASTEXITCODE) { throw "Test failed for $edition" }
    }
    & javac --release 11 -d $scratch.FullName "$root/android/github/src/com/pcremote/app/UpdateFeed.java" "$PSScriptRoot/UpdateTest.java"
    if ($LASTEXITCODE) { throw 'Java compilation failed' }
    & java -cp $scratch.FullName com.pcremote.app.UpdateTest $build $mode
    if ($LASTEXITCODE) { throw 'APK check failed' }
} finally {
    Pop-Location
    $tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath()).TrimEnd('\')
    if ($scratch.Parent.FullName -eq $tempRoot -and $scratch.Name -match '^br-[0-9a-f-]{36}$') {
        Remove-Item -LiteralPath $scratch.FullName -Recurse -Force
    }
}
