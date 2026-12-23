@echo off
setlocal
cd /d "%~dp0"

set JAR="iec104-gui\target\iec104-gui-4.0.0.jar"
if not exist %JAR% (
    echo Building GUI jar with Maven...
    call mvn -q package -DskipTests
    if errorlevel 1 (
        echo Build failed.
        exit /b 1
    )
)

echo Starting IEC 104 GUI Toolbox...
java -jar %JAR%
endlocal
