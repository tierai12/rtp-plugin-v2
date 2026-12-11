@echo off
rem Lightweight Windows launcher for this project. Downloads Gradle through build.ps1 if needed.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1"
exit /b %ERRORLEVEL%
