@echo off
rem KARMA VIDEO ENGINE V2 - lanceur PC Windows 10 (Python 3 + FFmpeg requis)
cd /d %~dp0core
python -m karma_video %*
pause
