@echo off
rem Builds EdenModLoader.jar. Requires JDK 17+ on PATH.
cd /d "%~dp0"
if not exist build mkdir build
if exist build\classes rmdir /s /q build\classes
if exist build\tools rmdir /s /q build\tools
mkdir build\classes
mkdir build\tools
set LIB=tools\lib
set CP=%LIB%\asm-9.7.1.jar;%LIB%\asm-tree-9.7.1.jar;%LIB%\asm-analysis-9.7.1.jar;%LIB%\asm-util-9.7.1.jar
set PACK_CP=%LIB%\asm-9.7.1.jar;%LIB%\asm-commons-9.7.1.jar;%LIB%\asm-tree-9.7.1.jar
javac --release 17 -encoding UTF-8 -cp %PACK_CP% -d build\tools tools\PackLoader.java || goto :fail
javac --release 17 -encoding UTF-8 -g -cp %CP% -d build\classes src\main\java\edenmod\api\*.java src\main\java\edenmod\loader\*.java src\main\java\edenmod\tools\*.java || goto :fail
xcopy /e /i /q gen-resources\* build\classes\ >nul
java -cp build\tools;%PACK_CP% PackLoader build\classes EdenModLoader.jar %LIB%\asm-9.7.1.jar %LIB%\asm-tree-9.7.1.jar %LIB%\asm-analysis-9.7.1.jar %LIB%\asm-util-9.7.1.jar || goto :fail
echo Built EdenModLoader.jar
goto :eof
:fail
echo Build failed (is a JDK 17+ installed and on PATH?)
exit /b 1
