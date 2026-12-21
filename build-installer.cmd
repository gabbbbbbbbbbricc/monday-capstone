@echo off
rem Builds the Windows installer target\installer\Monday-1.0.0.exe.
rem Needs: JDK 25 (with jpackage; set JAVA_HOME to it) and WiX Toolset 3.14 on the PATH (candle.exe, light.exe).
rem If WiX is not on the PATH, set WIX_HOME to its folder before running this file.
setlocal
cd /d "%~dp0"
if defined WIX_HOME set "PATH=%WIX_HOME%;%PATH%"
rem jpackage comes with the JDK; JAVA_HOME points to it.
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"

rem 1. Compile, make the jar, and copy every library into target\libs.
call "%~dp0mvnw.cmd" clean package dependency:copy-dependencies -DoutputDirectory=target\libs || exit /b 1

rem 2. jpackage takes everything from one folder, so the app's own jar goes there too.
copy /y target\monday-1.0.0.jar target\libs\ >nul || exit /b 1

rem 3. The installer: it brings its own Java, so the computer does not need one.
rem    Launcher (not MainApp) is the start class, see Launcher.java.
jpackage --type exe ^
  --name Monday ^
  --app-version 1.0.0 ^
  --vendor "Monday" ^
  --description "Monday - tasks, notes and sketches" ^
  --input target\libs ^
  --main-jar monday-1.0.0.jar ^
  --main-class kg.ecla.monday.Launcher ^
  --icon src\main\resources\kg\ecla\monday\ui\monday.ico ^
  --java-options "--enable-native-access=ALL-UNNAMED" ^
  --win-shortcut ^
  --win-menu ^
  --win-dir-chooser ^
  --win-upgrade-uuid 6f3c2b9e-4f1d-4a7e-9a52-6a1f0c9d2e41 ^
  --dest target\installer || exit /b 1

echo.
echo Done: target\installer\Monday-1.0.0.exe
