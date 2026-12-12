@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0" || exit /b 1
for /d %%J in ("%USERPROFILE%\.gradle\jdks\*-17-*-windows*") do if exist "%%~fJ\bin\javac.exe" set "JAVA_HOME=%%~fJ"
if exist "%JAVA17_HOME%\bin\javac.exe" set "JAVA_HOME=%JAVA17_HOME%"
set "JAVA_TOOL_OPTIONS=%JAVA_TOOL_OPTIONS% -Dfile.encoding=UTF-8"
call gradlew.bat runClient --offline
set "result=%errorlevel%"
pause
exit /b %result%
