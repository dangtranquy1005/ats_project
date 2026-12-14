@echo off
set "PATH=C:\Users\Admin\AppData\Local\Programs\DockerDesktop\resources\bin;%PATH%"
cd /d "%~dp0"

echo ===================================================
echo          DUNG TOAN BO DU AN ATS PROJECT
echo ===================================================
echo.

echo Dang dung cac container Docker (PostgreSQL & MinIO)...
docker compose stop

echo.
echo Dang tat cac cua so chay Backend, Frontend, NLP...
taskkill /F /FI "WINDOWTITLE eq ATS*" 2>nul

echo.
echo ===================================================
echo   Da dung thanh cong!
echo ===================================================
pause
