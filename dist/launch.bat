@echo off
rem Eden Mod Loader launcher. Steam launch option:  "C:\EdenMods\launch.bat" %command%
rem Changes the environment of THIS game start only (nothing system-wide, nothing in the game folder):
rem  - points PATH at the game's own bundled Java (jre\bin) and drops other Java folders from PATH
rem  - clears JAVA_HOME / JDK_HOME / JRE_HOME
rem  - if EdenLoader.jar is in the game folder and edenloader=auto|on in loader.properties,
rem    starts the bundled java with -javaagent:EdenModLoader.jar PLUS EdenLoader's own args
rem    (so both loaders run in one process). Otherwise starts the Steam exe with
rem    JAVA_TOOL_OPTIONS=-javaagent:...EdenModLoader.jar
setlocal EnableExtensions EnableDelayedExpansion
set "EDENMODS=%~dp0"
if not exist "%EDENMODS%logs" mkdir "%EDENMODS%logs" >nul 2>&1
set "LAUNCHLOG=%EDENMODS%logs\launch.log"
echo %date% %time% launch.bat %* >> "%LAUNCHLOG%"

set "DEFAULTGAME=D:\SteamLibrary\steamapps\common\Eden Crafters"
set "GAMEDIR="
set "EXENAME=EdenCrafters"
if "%~1"=="" goto findgame
set "GAMEDIR=%~dp1"
set "EXENAME=%~n1"
:findgame
if defined GAMEDIR if "%GAMEDIR:~-1%"=="\" set "GAMEDIR=%GAMEDIR:~0,-1%"
if defined GAMEDIR if exist "%GAMEDIR%\jre\bin\server\jvm.dll" goto gotgame
if defined GAMEDIR if exist "%GAMEDIR%\jre32\bin\client\jvm.dll" goto gotgame
set "GAMEDIR=%DEFAULTGAME%"
:gotgame
echo %date% %time% game folder: %GAMEDIR% >> "%LAUNCHLOG%"

set "ELMODE=auto"
if exist "%EDENMODS%loader.properties" (
  for /f "usebackq tokens=1,* delims==" %%A in ("%EDENMODS%loader.properties") do (
    if /i "%%A"=="edenloader" set "ELMODE=%%B"
  )
)
set "ELMODE=%ELMODE: =%"
if /i not "%ELMODE%"=="off" if /i not "%ELMODE%"=="on" set "ELMODE=auto"

if exist "%EDENMODS%DISABLED" (
  echo [EdenModLoader] DISABLED file found - starting the game without mods.
  echo %date% %time% DISABLED file found, no mods, environment untouched >> "%LAUNCHLOG%"
  goto runexe
)
if /i "%EXENAME%"=="EdenCrafters32" (
  echo [EdenModLoader] 32-bit game version uses old Java 8 - mods not supported, starting without mods.
  echo %date% %time% 32-bit exe / jre32 Java 8, no mods >> "%LAUNCHLOG%"
  goto runexe
)
set "JREBIN=%GAMEDIR%\jre\bin"
if not exist "%JREBIN%\instrument.dll" (
  echo [EdenModLoader] Game Java not found at "%JREBIN%" - starting without mods.
  echo %date% %time% no instrument.dll in %JREBIN%, no mods >> "%LAUNCHLOG%"
  goto runexe
)
if not exist "%EDENMODS%EdenModLoader.jar" (
  echo [EdenModLoader] EdenModLoader.jar is missing - starting the game without mods.
  goto runexe
)
set "AGENT=%EDENMODS%EdenModLoader.jar"
if not "%AGENT: =%"=="%AGENT%" (
  echo [EdenModLoader] The folder path contains a space: "%EDENMODS%". Please put EdenMods at C:\EdenMods. Starting without mods.
  echo %date% %time% path has spaces, no mods >> "%LAUNCHLOG%"
  goto runexe
)

rem --- this game start only: use the game's own Java, not an installed JDK
set "JAVA_HOME="
set "JDK_HOME="
set "JRE_HOME="
set "NEWPATH=%JREBIN%;%JREBIN%\server"
set "DROPPED=0"
set "OLDPATH=%PATH%"
for %%P in ("%OLDPATH:;=";"%") do call :keeppath "%%~P"
set "PATH=%NEWPATH%"
echo %date% %time% PATH starts with %JREBIN%; removed %DROPPED% other Java folder(s) from PATH >> "%LAUNCHLOG%"

set "COMBINED="
if /i "%ELMODE%"=="off" (
  echo %date% %time% edenloader=off, using the Steam exe path >> "%LAUNCHLOG%"
  goto standalone
)
if exist "%GAMEDIR%\EdenLoader.jar" (
  set "COMBINED=1"
  goto combined
)
if /i "%ELMODE%"=="on" echo %date% %time% edenloader=on, but EdenLoader.jar is not in the game folder; using the Steam exe path >> "%LAUNCHLOG%"

:standalone
if defined JAVA_TOOL_OPTIONS (
  set "JAVA_TOOL_OPTIONS=%JAVA_TOOL_OPTIONS% -javaagent:%AGENT%"
) else (
  set "JAVA_TOOL_OPTIONS=-javaagent:%AGENT%"
)
echo %date% %time% mode: standalone exe >> "%LAUNCHLOG%"
echo %date% %time% JAVA_TOOL_OPTIONS=%JAVA_TOOL_OPTIONS% >> "%LAUNCHLOG%"
echo [EdenModLoader] Starting the game with mods. Log files: %EDENMODS%logs
echo [EdenModLoader] Keep this window open while you play; it closes when the game exits.
goto runexe

:combined
rem Combined launch: our agent on their java command. Do not also set JAVA_TOOL_OPTIONS
rem (that would attach the agent twice). Do not write anything into the game folder.
set "JAVA_TOOL_OPTIONS="
set "HEAP=-Xmx8G"
set "ELCFG=%APPDATA%\EdenLoader\config.json"
if exist "%ELCFG%" (
  for /f "usebackq tokens=*" %%L in ("%ELCFG%") do (
    echo %%L | findstr /i "heap_mb" >nul && set "HEAPLINE=%%L"
  )
)
if defined HEAPLINE (
  for /f "tokens=2 delims=:," %%N in ("!HEAPLINE!") do (
    set "N=%%N"
    set "N=!N: =!"
    set "N=!N:"=!"
    echo !N!| findstr /r "^[0-9][0-9]*$" >nul && set "HEAP=-Xmx!N!M"
  )
  echo %date% %time% EdenLoader heap from config.json: !HEAP! >> "%LAUNCHLOG%"
)
set "JAVAEXE=%JREBIN%\java.exe"
if exist "%JREBIN%\javaw.exe" set "JAVAEXE=%JREBIN%\javaw.exe"
set "GAMEJAR=AlchemistPGjar"
if exist "%GAMEDIR%\AlchemistPG.jar" if not exist "%GAMEDIR%\AlchemistPGjar" set "GAMEJAR=AlchemistPG.jar"
set "LIBS=%GAMEDIR%\libs"
echo %date% %time% mode: combined (EdenLoader.jar found, edenloader=%ELMODE%) >> "%LAUNCHLOG%"
echo %date% %time% combined command: "%JAVAEXE%" -javaagent:%AGENT% !HEAP! -Dorg.lwjgl.librarypath="%LIBS%" -Djava.library.path="%LIBS%" -cp "EdenLoader.jar;!GAMEJAR!" net.eden.loader.EdenLoader >> "%LAUNCHLOG%"
echo [EdenModLoader] Starting with EdenLoader + EdenMods. Log files: %EDENMODS%logs
cd /d "%GAMEDIR%"
"%JAVAEXE%" -javaagent:%AGENT% !HEAP! -Dorg.lwjgl.librarypath="%LIBS%" -Djava.library.path="%LIBS%" -cp "EdenLoader.jar;!GAMEJAR!" net.eden.loader.EdenLoader %~2 %~3 %~4 %~5 %~6 %~7 %~8 %~9
echo %date% %time% game exited with code %errorlevel% >> "%LAUNCHLOG%"
endlocal
goto :eof

:runexe
if "%~1"=="" goto nosteam
cd /d "%~dp1"
%*
goto end

:nosteam
cd /d "%GAMEDIR%"
"%GAMEDIR%\EdenCrafters.exe"

:end
echo %date% %time% game exited with code %errorlevel% >> "%LAUNCHLOG%"
endlocal
goto :eof

:keeppath
set "ENTRY=%~1"
if not defined ENTRY goto :eof
if exist "%ENTRY%\java.dll" goto droppath
if exist "%ENTRY%\jvm.dll" goto droppath
if exist "%ENTRY%\java.exe" goto droppath
if exist "%ENTRY%\javaw.exe" goto droppath
set "NEWPATH=%NEWPATH%;%ENTRY%"
goto :eof
:droppath
set /a DROPPED+=1
goto :eof
