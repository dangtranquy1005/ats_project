@echo off
set "PATH=C:\Users\Admin\AppData\Local\Programs\DockerDesktop\resources\bin;%PATH%"
cd /d "%~dp0"

echo ===================================================
echo        KHOI DONG TOAN BO DU AN ATS PROJECT
echo ===================================================
echo.

echo [1/4] Dang khoi dong Database (PostgreSQL) va MinIO...
docker compose up -d

echo.
echo [2/4] Dang khoi chay NLP Service tren cong 8000...
start "ATS - NLP Service" cmd /k "run_nlp.bat"

echo.
echo [3/4] Dang khoi chay Backend Spring Boot tren cong 8081...
start "ATS - Backend Spring Boot" cmd /k "run_backend.bat"

echo.
echo [4/4] Dang khoi chay Frontend React tren cong 3000...
start "ATS - Frontend" cmd /k "run_frontend.bat"

echo.
echo ===================================================
echo   Tat ca 4 dich vu da duoc bat trong cac cua so rieng!
echo   Trinh duyet se tu dong mo http://localhost:3000
echo ===================================================
timeout /t 5 >nul
start http://localhost:3000
