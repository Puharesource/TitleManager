@echo off
cd /d "%~dp0"
call gradlew.bat --max-workers=3 --console=plain openViewer %*
pause
