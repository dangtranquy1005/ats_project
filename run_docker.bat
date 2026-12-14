@echo off
set "PATH=C:\Users\Admin\AppData\Local\Programs\DockerDesktop\resources\bin;%PATH%"
cd /d "%~dp0"
echo ===================================================
echo   Dang khoi dong PostgreSQL va MinIO qua Docker
echo ===================================================
docker compose up -d
echo.
echo Kiem tra trang thai cac container:
docker ps
pause
