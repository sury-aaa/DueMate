@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if not exist "logs" mkdir "logs" || exit /b 1
".venv\Scripts\python.exe" "refresh.py" >> "logs\refresh.log" 2>nul
exit /b %errorlevel%
