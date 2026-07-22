@echo off
setlocal

set "MODE=%~1"
set "TARGET=%~2"
set "BUNDLED_NODE=%USERPROFILE%\.cache\codex-runtimes\codex-primary-runtime\dependencies\node\bin"

if exist "%BUNDLED_NODE%\node.exe" set "PATH=%BUNDLED_NODE%;%PATH%"

if "%MODE%"=="" set "MODE=local"

if /I "%MODE%"=="help" goto :help
if /I "%MODE%"=="build" goto :build
if /I "%MODE%"=="local" goto :local
if /I "%MODE%"=="static" goto :static
if /I "%MODE%"=="docker" goto :docker

echo Unknown deploy mode: %MODE%
echo.
goto :help

:build
call :buildOnly
if errorlevel 1 goto :fail
call npm run test:deployment
if errorlevel 1 goto :fail
goto :success

:local
call :buildOnly
if errorlevel 1 goto :fail
call npm run test:deployment
if errorlevel 1 goto :fail
docker rm -f real-world-local >nul 2>nul
docker compose -f deploy/docker-compose.yml up -d --build
if errorlevel 1 goto :fail
echo.
echo Local deployment is running:
echo   http://127.0.0.1:18080/
echo.
echo To stop it:
echo   docker compose -f deploy/docker-compose.yml down
goto :success

:static
if "%TARGET%"=="" (
  echo Missing target.
  echo Example:
  echo   deploy.bat static user@example.com:/var/www/real-world/
  set "ERRORLEVEL_TO_RETURN=1"
  goto :failWithCode
)
call :buildOnly
if errorlevel 1 goto :fail
rsync -avz --delete "real/dist/" "%TARGET%"
if errorlevel 1 goto :fail
goto :success

:docker
call :buildOnly
if errorlevel 1 goto :fail
docker build -t real-world:latest .
if errorlevel 1 goto :fail
goto :success

:buildOnly
pushd real
call npm run build
set "BUILD_EXIT=%ERRORLEVEL%"
popd
exit /b %BUILD_EXIT%

:help
echo Usage:
echo   deploy.bat
echo   deploy.bat local
echo   deploy.bat build
echo   deploy.bat static user@example.com:/var/www/real-world/
echo   deploy.bat docker
echo.
echo Modes:
echo   local   Build, test, package into Docker, and run on http://127.0.0.1:18080/
echo   build   Build and run deployment requirements smoke checks only
echo   static  Build and upload real/dist to a server target with rsync/scp
echo   docker  Build and package the Docker image as real-world:latest
goto :success

:success
echo.
echo Done.
pause
exit /b 0

:fail
set "ERRORLEVEL_TO_RETURN=%ERRORLEVEL%"

:failWithCode
echo.
echo Deployment failed with exit code %ERRORLEVEL_TO_RETURN%.
pause
exit /b %ERRORLEVEL_TO_RETURN%
