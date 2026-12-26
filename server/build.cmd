@echo off
setlocal
call "C:\Program Files (x86)\Microsoft Visual Studio\18\BuildTools\VC\Auxiliary\Build\vcvars64.bat" >nul
cd /d "%~dp0"
set BLOOD=C:\Users\nickj\.blood\v0.0.23\bin\blood.exe
echo === blood check ===
"%BLOOD%" check || exit /b 1
echo === blood test ===
"%BLOOD%" test || exit /b 1
echo === blood lint ===
"%BLOOD%" lint || exit /b 1
echo === blood build ===
"%BLOOD%" build pc_remote.main -o pc-remote-server.exe || exit /b 1
echo === embed app icon ===
python embed_icon.py pc-remote-server.exe assets\app_icon.ico || exit /b 1
echo === DONE ===
dir pc-remote-server.exe
