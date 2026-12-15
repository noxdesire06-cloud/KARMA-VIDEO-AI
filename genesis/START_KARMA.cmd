@echo off
setlocal
cd /d "%~dp0"
if not exist "local_config.json" (
  echo Configuration locale manquante. Voir local_config.example.json.
  pause
  exit /b 1
)
if not exist "runtime\python.exe" (
  echo Runtime Python compatible Windows 8.1 non installe.
  pause
  exit /b 1
)
"runtime\python.exe" cpu_desktop.py
if errorlevel 1 pause
