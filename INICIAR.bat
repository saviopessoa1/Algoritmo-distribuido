@echo off
cd /d "%~dp0"
if not exist bin mkdir bin
javac -encoding UTF-8 --release 17 -d bin src\*.java
if errorlevel 1 (pause & exit /b 1)
java -cp bin Principal
if errorlevel 1 pause
