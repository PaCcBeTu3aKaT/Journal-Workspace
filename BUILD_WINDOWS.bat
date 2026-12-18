@echo off
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0RUN_WINDOWS.ps1" -Mode build
exit /b %ERRORLEVEL%
