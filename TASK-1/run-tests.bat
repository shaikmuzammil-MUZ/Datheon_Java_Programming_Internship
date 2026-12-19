@echo off
setlocal
cd /d "%~dp0"
where javac >nul 2>&1 || set "PATH=C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\bin;%PATH%"
if not exist out mkdir out
if not exist out-test mkdir out-test
javac -cp ".;lib/*" -d out *.java
if errorlevel 1 exit /b %errorlevel%
javac -cp "out;lib/*" -d out-test test\*.java
if errorlevel 1 exit /b %errorlevel%
java -jar lib\junit-platform-console-standalone-1.11.4.jar execute --class-path "out;out-test;lib\sqlite-jdbc-3.47.1.0.jar;lib\slf4j-api-2.0.16.jar;lib\slf4j-nop-2.0.16.jar" --scan-class-path out-test
