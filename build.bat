@echo off
setlocal EnableExtensions EnableDelayedExpansion
rem ----------------------------------------------------------------------------
rem  Skytop 1.1-beta - build script for Windows
rem  Usage:  build.bat            (build + tests + security scan + checksums)
rem          build.bat test       (only the tests and the security scan)
rem          build.bat clean      (remove build output)
rem  Needs a JDK 25 (not only a JRE). Output: build\libs\skytop-1.1-beta.jar
rem ----------------------------------------------------------------------------
cd /d "%~dp0"

if /I "%~1"=="clean" (
    call gradlew.bat clean
    exit /b %ERRORLEVEL%
)

rem --- find Java ---
set "JAVA_CMD="
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
)
if not defined JAVA_CMD (
    where java >nul 2>nul
    if not errorlevel 1 set "JAVA_CMD=java"
)
if not defined JAVA_CMD (
    echo [Skytop] Java was not found.
    echo          Install JDK 25, for example Eclipse Temurin 25: https://adoptium.net/
    echo          then set JAVA_HOME to its folder, or add its "bin" folder to PATH.
    exit /b 1
)

rem --- check the Java major version (must be 25 or newer) ---
set "JAVA_MAJOR="
for /f "tokens=3" %%v in ('"%JAVA_CMD%" -version 2^>^&1 ^| findstr /i "version"') do (
    if not defined JAVA_MAJOR set "JAVA_MAJOR=%%~v"
)
for /f "tokens=1 delims=." %%m in ("%JAVA_MAJOR%") do set "JAVA_MAJOR=%%m"
if not defined JAVA_MAJOR (
    echo [Skytop] Could not read the Java version. Output of "java -version":
    "%JAVA_CMD%" -version
    exit /b 1
)
if %JAVA_MAJOR% LSS 25 (
    echo [Skytop] Java %JAVA_MAJOR% was found, but Minecraft 26.2 and this project need JDK 25 or newer.
    echo          Install JDK 25 and point JAVA_HOME at it. Current: "%JAVA_CMD%"
    exit /b 1
)
echo [Skytop] Using Java %JAVA_MAJOR%.

if /I "%~1"=="test" (
    call gradlew.bat --no-daemon test securityScan
    exit /b %ERRORLEVEL%
)

call gradlew.bat --no-daemon clean build
if errorlevel 1 (
    echo.
    echo [Skytop] BUILD FAILED. See docs\BUILD_AND_TEST.md, section "Troubleshooting".
    exit /b 1
)

echo.
echo [Skytop] BUILD OK
echo          Jar:       build\libs\skytop-1.1-beta.jar
echo          Checksums: build\libs\SHA256SUMS.txt
echo          Next: copy the jar into your .minecraft\mods folder (see docs\BUILD_AND_TEST.md).
exit /b 0
