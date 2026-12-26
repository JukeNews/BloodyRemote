@echo off
setlocal
call "C:\Program Files (x86)\Microsoft Visual Studio\18\BuildTools\VC\Auxiliary\Build\vcvars64.bat" >nul
cd /d "%~dp0"
set BLOOD=C:\Users\nickj\.blood\v0.0.23\bin\blood.exe

echo === blood check ===
"%BLOOD%" check || exit /b 1
echo === blood build --release ===
"%BLOOD%" build --release bloody_trailer.main -o bloody-trailer.exe || exit /b 1
echo === render audio + 10 QA preview frames ===
bloody-trailer.exe --preview || exit /b 1
echo === render 45s 1280x720 60fps MP4 (Blood stdout -> ffmpeg mux) ===
bloody-trailer.exe | ffmpeg -y -f rawvideo -pix_fmt rgb24 -s 1280x720 -r 60 -i - -i out\trailer_audio.wav -c:v libx264 -pix_fmt yuv420p -crf 18 -preset fast -c:a aac -b:a 192k -shortest -movflags +faststart out\bloody-remote-trailer.mp4 || exit /b 1
echo === DONE ===
dir out\bloody-remote-trailer.mp4
