@echo off
setlocal EnableExtensions DisableDelayedExpansion
set "SDK=%LOCALAPPDATA%\Android\Sdk"
if defined ANDROID_SDK_ROOT set "SDK=%ANDROID_SDK_ROOT%"
if defined ANDROID_HOME set "SDK=%ANDROID_HOME%"
set "APK=%~dp0android\app\build\outputs\apk\debug\app-debug.apk"
set "AVD=Pixel_10"
set "PACKAGE=com.janis.komornikgpt.android.debug"

echo Przygotowuje APK dla lokalnego serwera na porcie 8080...
set "ANDROID_HOME=%SDK%"
pushd "%~dp0android" || goto error
call gradlew.bat assembleDebug "-PkomornikDebugUrl=http://10.0.2.2:8080"
if errorlevel 1 goto failed
popd
for %%F in ("%SDK%\emulator\emulator.exe" "%SDK%\platform-tools\adb.exe") do (
    if not exist "%%~F" (
        echo Nie znaleziono "%%~F". Sprawdz ANDROID_HOME.
        goto error
    )
)
pushd "%SDK%\platform-tools" || goto error
adb.exe start-server || goto failed
call :findPixel
if not defined SERIAL (
    echo [1/4] Uruchamiam %AVD%...
    start "" "%SDK%\emulator\emulator.exe" -avd "%AVD%" || goto failed
) else echo [1/4] %AVD% jest juz uruchomiony.

echo [2/4] Czekam na gotowosc Androida...
set /a tries=150
:wait
if not defined SERIAL call :findPixel
if defined SERIAL (
    adb.exe -s "%SERIAL%" shell getprop sys.boot_completed 2>nul | findstr /x "1" >nul && (
        adb.exe -s "%SERIAL%" shell pm path android 2>nul | findstr /b "package:" >nul && goto ready
    )
)
set /a tries-=1
if %tries% leq 0 (
    echo Przekroczono czas oczekiwania na %AVD%.
    goto failed
)
ping -n 3 127.0.0.1 >nul
goto wait

:ready
echo [3/4] Instaluje "%APK%" na %SERIAL%...
adb.exe -s "%SERIAL%" install -r "%APK%" || goto failed
echo [4/4] Uruchamiam Komornika...
adb.exe -s "%SERIAL%" shell am start -W -n "%PACKAGE%/com.janis.komornikgpt.android.MainActivity" || goto failed
popd
exit /b 0

:findPixel
set "SERIAL="
for /f "tokens=1,2" %%D in ('adb.exe devices ^| findstr /b "emulator-"') do (
    if "%%E"=="device" for /f "delims=" %%N in ('powershell.exe -NoProfile -Command "(.\adb.exe -s %%D emu avd name 2>$null) | Select-Object -First 1 | ForEach-Object { $_.Trim() }"') do (
        if "%%N"=="%AVD%" set "SERIAL=%%D"
    )
)
exit /b 0

:failed
popd
:error
echo Nie udalo sie uruchomic Komornika.
pause
exit /b 1
