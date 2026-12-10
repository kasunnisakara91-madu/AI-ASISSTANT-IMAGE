@echo off
cd /d "%~dp0"
echo === Starting CHAT LANKA Localhost Server ===

where node >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Node.js is not installed. Download Node.js 18+ from https://nodejs.org
  pause
  exit /b 1
)

if not exist "node_modules" (
  echo Installing server dependencies...
  call npm install
  if errorlevel 1 (
    echo [ERROR] npm install failed.
    pause
    exit /b 1
  )
)

call npm run local
pause
