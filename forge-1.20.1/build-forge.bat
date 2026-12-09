@echo off
cd /d "%~dp0"
set "GRADLE_USER_HOME=C:/Users/Taintsun/Documents/deepseek-harness/default-workspace/gca-resident-patch/tools/gradle-home"
set "JAVA_HOME=C:/Users/Taintsun/Documents/deepseek-harness/default-workspace/gca-resident-patch/tools/jdk17/jdk-17.0.13+11"
echo === build forge 1.20.1 ===
call "C:/Users/Taintsun/Documents/deepseek-harness/default-workspace/gca-resident-patch/tools/gradle-8.1.1/gradle-8.1.1/bin/gradle.bat" build --no-daemon --console=plain > "%~dp0build-run.log" 2>&1
set RC=%ERRORLEVEL%
echo exit code = %RC%
type "%~dp0build-run.log"
echo.
pause
