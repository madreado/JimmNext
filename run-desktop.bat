@echo off
cd /d "%~dp0"
echo Starting JimmNext Desktop (Neo-Jimm Pro)...
call gradlew.bat :apps:desktopApp:run --console=plain
if errorlevel 1 pause
