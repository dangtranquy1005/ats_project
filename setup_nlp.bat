@echo off
cd /d "%~dp0nlpservice"
echo ===================================================
echo   Dang cai dat thu vien cho NLP Service
echo ===================================================
if not exist ".venv" (
    echo Dang tao moi truong Python .venv...
    "C:\Users\Admin\AppData\Local\Programs\Python\Python313\python.exe" -m venv .venv
)
call .venv\Scripts\activate.bat
echo Dang cai dat requirements.txt va requirements-dev.txt...
pip install -r requirements-dev.txt
echo Dang tai mo hinh spaCy...
python -m spacy download en_core_web_sm
echo.
echo ===================================================
echo   Cai dat NLP Service hoan tat!
echo ===================================================
pause
