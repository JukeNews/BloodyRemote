@echo off
setlocal
cd /d "%~dp0"
if not defined BLOOD (
    set "BLOOD=blood"
    where blood >nul 2>&1 || set "BLOOD=%USERPROFILE%\.blood\v0.0.30\bin\blood.exe"
)
set "BLOOD_TOOLCHAIN=local"
python -c "import subprocess,sys; sys.exit(subprocess.check_output([sys.argv[1], '--version']).split()[:2] != [b'blood', b'0.0.30'])" "%BLOOD%" || (
    echo Expected Blood v0.0.30. Check PATH or BLOOD. 1>&2
    exit /b 1
)
if defined LIB if defined INCLUDE if /i "%VSCMD_ARG_TGT_ARCH%"=="x64" goto build
set "VSROOT="
set "VSWHERE=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"
if not exist "%VSWHERE%" goto missing
for /f "usebackq tokens=*" %%I in (`"%VSWHERE%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%I"
if not defined VSROOT goto missing
call "%VSROOT%\VC\Auxiliary\Build\vcvars64.bat" >nul || exit /b 1
:build
cargo build --locked --release --manifest-path ..\transport\Cargo.toml --target-dir ..\transport\target || exit /b 1
set "LIB=%CD%\..\transport\target\release;%LIB%"
"%BLOOD%" check || exit /b 1
"%BLOOD%" test || exit /b 1
"%BLOOD%" lint || exit /b 1
"%BLOOD%" build pc_remote.main -o pc-remote-server.exe || exit /b 1
python embed_icon.py pc-remote-server.exe assets\app_icon.ico || exit /b 1
dir pc-remote-server.exe
exit /b 0

:missing
echo Install Visual Studio Build Tools with Desktop development with C++ and a Windows SDK. 1>&2
exit /b 1
