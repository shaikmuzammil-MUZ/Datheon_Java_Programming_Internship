@echo off
setlocal
cd /d "%~dp0"
where javac >nul 2>&1 || set "PATH=C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\bin;%PATH%"
if not exist out mkdir out
javac -cp ".;lib/*" -d out *.java
if errorlevel 1 exit /b %errorlevel%
start "" javaw -cp "out;lib/*" GradeManager
