@echo off
setlocal
rem Match the Windows console to UTF-8 native output before PowerShell starts.
chcp 65001 >nul
pushd "%~dp0"
if errorlevel 1 (
    set "RC=1"
    goto :finish
)
set "MODE=%~1"
if not defined MODE set "MODE=Setup"
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\setup-windows.ps1" -Mode "%MODE%"
set "RC=%ERRORLEVEL%"
popd

:finish
echo.
if "%RC%"=="0" (
    echo Completed successfully.
) else (
    echo Failed. Exit code: %RC%
    echo Check the error above and the logs folder.
)
echo Window will close in 60 seconds...
timeout /t 60 /nobreak >nul
if errorlevel 1 powershell.exe -NoLogo -NoProfile -Command "Start-Sleep -Seconds 60"
endlocal & exit /b %RC%
