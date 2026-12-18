@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0RUN_WINDOWS.ps1" -Mode package
if errorlevel 1 pause
