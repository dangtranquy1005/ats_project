@echo off
set "PATH=C:\Program Files\nodejs;%PATH%"
cd /d "%~dp0frontend"
echo ===================================================
echo   Dang kiem tra va khoi chay Frontend (Port 3000)
echo ===================================================
if not exist "node_modules" (
    echo Thu muc node_modules chua co, dang chay npm install...
    call npm.cmd install
)
echo Dang khoi dong giao dien Vite...
call npm.cmd run dev
pause
