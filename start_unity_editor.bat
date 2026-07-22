@echo off
setlocal

set "START_DIR=%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%START_DIR%start_un_editor.ps1"
pause
