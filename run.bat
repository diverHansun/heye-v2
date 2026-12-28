@echo off
setlocal
cd /d "%~dp0"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
where java.exe >nul 2>nul
if errorlevel 1 (
    echo Java 17 or 21 is required. Check your PATH.
    pause
    exit /b 1
)
if not exist "target\heye-1.0.0.jar" if not exist "heye.jar" (
    if not exist "mvnw.cmd" (
        echo Missing application JAR and Maven Wrapper.
        pause
        exit /b 1
    )
    call mvnw.cmd -B -ntp -DskipTests package
    if errorlevel 1 (
        pause
        exit /b 1
    )
)
if not defined HEYE_LOCAL_REDIS set "HEYE_LOCAL_REDIS=true"
if not defined SERVER_PORT set "SERVER_PORT=18080"
echo Heye - Open http://127.0.0.1:%SERVER_PORT%/ after startup.
echo Press Ctrl+C to stop the server.
set "APP=heye.jar"
if exist "target\heye-1.0.0.jar" set "APP=target\heye-1.0.0.jar"
java -Dfile.encoding=UTF-8 -jar "%APP%"
if errorlevel 1 pause
endlocal
