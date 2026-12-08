@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0" 2>nul || goto local_folder

set "app=run\file-extension-recovery.jar"
set "fx=run\lib\win"
set "main=ru.spbgut.filerecovery.gui.GuiLauncher"

for %%F in ("runtime\bin\javaw.exe" "runtime\bin\java.exe" "runtime\lib\modules" "%app%" "%fx%\javafx-base-17.0.21-win.jar" "%fx%\javafx-controls-17.0.21-win.jar" "%fx%\javafx-graphics-17.0.21-win.jar") do if not exist "%%~F" goto incomplete

set "JDK_JAVA_OPTIONS="
set "JAVA_TOOL_OPTIONS="
set "_JAVA_OPTIONS="

if /i "%~1"=="--debug" goto debug
start "" "%~dp0runtime\bin\javaw.exe" -Dprism.order=sw --module-path "%fx%" --add-modules javafx.controls -cp "%app%" %main%
if errorlevel 1 goto failed
exit /b 0

:debug
chcp 65001 >nul
"%~dp0runtime\bin\java.exe" -Dprism.order=sw --module-path "%fx%" --add-modules javafx.controls -cp "%app%" %main%
if errorlevel 1 goto failed
exit /b 0

:local_folder
echo Extract the ZIP to a local folder, then run start.bat there.
pause
exit /b 1

:incomplete
echo Some application files are missing.
echo Extract the entire ZIP archive, then run start.bat from the extracted folder.
pause
exit /b 1

:failed
echo Could not start the application. This build requires 64-bit Windows.
pause
exit /b 1
