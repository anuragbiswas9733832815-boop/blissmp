@echo off
setlocal enabledelayedexpansion

REM BlissMP Obfuscator Maker Tool — Windows CLI launcher
REM Examples:
REM   obfuscate.bat                                          (Builds & obfuscates BlissMP)
REM   obfuscate.bat -i MyPlugin.jar -o MyPlugin-obf.jar      (Obfuscates any Paper/Spigot JAR)
REM   obfuscate.bat --help                                   (Show all CLI flags)

cd /d "%~dp0"

if "%~1"=="" (
    call gradlew.bat obfuscateJar --no-daemon
    exit /b %ERRORLEVEL%
)

set "TOOL_JAR="
for %%F in (tools\obfuscator\build\libs\BlissObfuscator-*-all.jar) do set "TOOL_JAR=%%F"

if not defined TOOL_JAR (
    call gradlew.bat :obfuscator:standaloneJar --no-daemon
    if errorlevel 1 exit /b %ERRORLEVEL%
    for %%F in (tools\obfuscator\build\libs\BlissObfuscator-*-all.jar) do set "TOOL_JAR=%%F"
)

java -jar "%TOOL_JAR%" %*
