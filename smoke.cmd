@echo off
setlocal

set "ROOT_DIR=%~dp0"
set "GIT_BASH=C:\Program Files\Git\usr\bin\bash.exe"
set "PATH=C:\Program Files\Git\usr\bin;%PATH%"

if exist "%GIT_BASH%" goto run_smoke

set "GIT_BASH=C:\Program Files\Git\bin\bash.exe"

if exist "%GIT_BASH%" goto run_smoke

bash "%ROOT_DIR%scripts\smoke.sh" %*
exit /b %ERRORLEVEL%

:run_smoke
"%GIT_BASH%" "%ROOT_DIR%scripts\smoke.sh" %*
exit /b %ERRORLEVEL%
