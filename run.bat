@echo off
setlocal
cd /d "%~dp0"
if not exist out mkdir out
echo Compiling Java portfolio server...
javac -d out src\com\jayesh\portfolio\*.java
if errorlevel 1 exit /b %errorlevel%
set PORT=8080
if not "%~1"=="" set PORT=%~1
echo Starting server on http://localhost:%PORT% ...
java -cp out com.jayesh.portfolio.PortfolioServer %PORT%
