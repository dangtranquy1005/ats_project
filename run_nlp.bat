@echo off
cd /d "%~dp0nlpservice"
echo ===================================================
echo   Dang khoi chay NLP Service (FastAPI - Port 8000)
echo ===================================================
set "PYTHONIOENCODING=utf-8"
set "NLP_MODE=full"
if not exist ".venv" (
    echo Chua cai dat moi truong! Vui long chay setup_nlp.bat truoc.
    pause
    exit /b 1
)
call .venv\Scripts\activate.bat
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
pause
