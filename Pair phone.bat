@echo off
setlocal
cd /d "%~dp0" || exit /b 1
".venv\Scripts\python.exe" -B phone_sync.py pair --wifi
if errorlevel 1 goto end
".venv\Scripts\python.exe" -B phone_sync.py publish
:end
pause
