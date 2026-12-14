@echo off
chcp 65001 >nul
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0package-windows.ps1"
if errorlevel 1 (
    echo.
    echo Packaging failed. Press any key to exit...
    pause >nul
    exit /b 1
)
echo.
echo Packaging succeeded. Press any key to exit...
pause >nul
