@echo off
cd /d "%~dp0ats"
echo ===================================================
echo   Dang khoi chay Backend Spring Boot (Port 8081)
echo ===================================================
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call mvnw.cmd spring-boot:run
pause
