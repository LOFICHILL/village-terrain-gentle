@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle 8.6 or newer was not found on PATH.
  echo Install Gradle, then run this file again.
  exit /b 1
)
gradle --no-daemon clean build
if errorlevel 1 exit /b %errorlevel%
echo.
echo Built: build\libs\village-terrain-gentle-1.0.0.jar
