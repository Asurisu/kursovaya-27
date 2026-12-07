@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0"
if not exist "run\file-extension-recovery.jar" goto missing
set "JAVA_EXE=java"
if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
"%JAVA_EXE%" --module-path "run\lib\win" --add-modules javafx.controls -cp "run\file-extension-recovery.jar" ru.spbgut.filerecovery.gui.GuiLauncher
if not errorlevel 1 exit /b 0
echo JavaFX could not start. Install a 64-bit JDK 17 and check JAVA_HOME or PATH.
pause
exit /b 1
:missing
echo Missing run\file-extension-recovery.jar. Extract the entire ZIP before starting.
pause
exit /b 1
