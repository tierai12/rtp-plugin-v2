@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1"
set "BUILD_EXIT=%ERRORLEVEL%"
echo.
if not "%BUILD_EXIT%"=="0" (
  echo Build failed. Read the error above.
) else (
  echo Build completed successfully.
)
pause
exit /b %BUILD_EXIT%
