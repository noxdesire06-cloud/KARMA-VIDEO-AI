@echo off
setlocal
cd /d "%~dp0"
if not exist runtime\python.exe (
 echo Runtime manquant.
 pause
 exit /b 1
)
runtime\python.exe cpu_target_diagnostic.py
pause
