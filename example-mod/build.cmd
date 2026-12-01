@echo off
rem Rebuilds example-mod.jar from src\ with any JDK 17+ on PATH (the game's own jre has no javac).
rem Run it from this folder: C:\EdenMods\mods\example-mod\build.cmd
cd /d "%~dp0"
if exist classes rmdir /s /q classes
javac --release 17 -cp ..\..\EdenModLoader.jar -d classes src\example\ExampleMod.java || goto :fail
jar --create --file example-mod.jar -C classes . || goto :fail
rmdir /s /q classes
echo Built example-mod.jar
goto :eof
:fail
echo Build failed (is a JDK 17+ installed and on PATH?)
exit /b 1
