@echo off
cd /d "%~dp0"

if not defined JAVA_HOME (
    echo JAVA_HOME eksik (JDK 17 gerekli).
    exit /b 1
)

if defined ANDROID_HOME (
    set "SDK_DIR=%ANDROID_HOME%"
) else (
    set "SDK_DIR=C:\Android\Sdk"
)
if not exist "local.properties" > local.properties echo sdk.dir=%SDK_DIR:\=\\%

if exist "gradlew.bat" (
    call gradlew.bat assembleRelease --no-daemon
) else (
    call gradle assembleRelease --no-daemon
)

if errorlevel 1 exit /b 1
explorer /select,"%~dp0app\build\outputs\apk\release\app-release.apk"
