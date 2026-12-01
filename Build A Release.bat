@echo off
setlocal
cd /d "%~dp0"
rem the folder, kept for the subroutines (inside a CALLed label, %0 is the label)
set "HERE=%~dp0"
title The Federation Home Planet Station - Release
rem Makes a release (6.51): builds the jar with the Construction Yard, then puts together a clean folder with only what
rem a player needs, and a zip of it to upload. It asks which (7.22):
rem   1: for Windows         Release\Federation Home Planet <version> Windows\  the jar and the Interface .bat
rem   2: for Linux           Release\Federation Home Planet <version> Linux\    the jar, and the Interface .sh in Linux\
rem   3: both, together      Release\Federation Home Planet <version>\          both Interfaces
rem   4: both, separate zips (1 and 2)
rem Each has a Documents\ folder: the manuals, changes.txt, README.md, CREDITS.md and LICENSE (heromedel, 6.82: the
rem reading in a folder of its own; the station reads its own copies from inside the jar); and each its zip, made by
rem "Release Zip.ps1" so Linux unpacks the .sh runnable (Windows' own zipping marks a zip made on Windows, and Linux then
rem takes no permissions from it). Each Interface finds Java, or offers to get it.
rem The player's settings, fleets and logs are made beside the jar on first start: nothing of yours goes in.

set "VERSION="
rem the first <version> is the station's (the plugins' come after it)
for /f "tokens=2 delims=<>	 " %%v in ('findstr /c:"<version>" pom.xml 2^>nul') do if not defined VERSION set "VERSION=%%v"
if not defined VERSION ( echo pom.xml has no version: run this from the station's source folder. & goto :failed )
set "NAME=Federation Home Planet %VERSION%"

echo ==========================================================
echo    THE FEDERATION HOME PLANET STATION
echo    Release %VERSION%
echo ==========================================================
echo.

rem the version should be a tagged, committed one; a test release carries on after the warning
where git >nul 2>&1
if errorlevel 1 (
	echo Note: git isn't on this computer's PATH, so the tag and uncommitted changes weren't checked.
) else (
	git describe --exact-match --tags >nul 2>&1 || echo Warning: this commit has no tag. Tag it %VERSION% for a real release.
	for /f %%c in ('git status --porcelain --untracked-files=no 2^>nul ^| find /c /v ""') do if not "%%c"=="0" echo Warning: there are changes not yet committed: the release builds them too.
)
echo.

echo    Which release?
echo.
echo    1: Release for Windows
echo    2: Release for Linux (the Steam Deck included)
echo    3: Both, Together
echo    4: Both, Separate Zips
echo.
choice /c 1234 /n /m "   Input -> "
set "KIND=%errorlevel%"
echo.

call "%~dp0Build The Federation Home Planet Station.bat" build
if errorlevel 1 ( echo. & echo The release wasn't made: the station couldn't be built. & goto :failed )
cd /d "%~dp0"

echo.
set "MADE="
rem 1: Windows, 2: Linux, 3: both in one, 4: both, apart
if "%KIND%"=="3" ( call :pack "" 1 1 ) else if "%KIND%"=="2" ( call :pack " Linux" 0 1 ) else ( call :pack " Windows" 1 0 )
if errorlevel 1 goto :failed
if not "%KIND%"=="4" goto :made
call :pack " Linux" 0 1
if errorlevel 1 goto :failed
:made

echo.
echo Release %VERSION% is ready, in Release\ (each folder, and its zip to upload):
for %%m in (%MADE%) do echo    %%~m
echo.
pause
exit /b 0

rem ---- :pack suffix windows linux: one release folder and its zip (1 or 0: with the Windows, the Linux Interface) ----
:pack
set "PNAME=%NAME%%~1"
set "POUT=%HERE%Release\%PNAME%"
echo Putting the release together in "Release\%PNAME%" ...
if exist "%POUT%" rmdir /s /q "%POUT%"
if exist "%POUT%.zip" del /f /q "%POUT%.zip"
mkdir "%POUT%\Documents"
copy /y "Current Build\Federation Home Planet.jar" "%POUT%\" >nul 2>&1
if not exist "%POUT%\Federation Home Planet.jar" ( echo The jar couldn't be copied into the release. & exit /b 1 )
if "%~2"=="1" copy /y "Current Build\Federation Home Planet Interface.bat" "%POUT%\" >nul 2>&1
if "%~2"=="1" if not exist "%POUT%\Federation Home Planet Interface.bat" ( echo The Windows Interface couldn't be copied into the release. & exit /b 1 )
rem the Linux starter in a Linux folder of its own (7.19)
if "%~3"=="1" mkdir "%POUT%\Linux"
if "%~3"=="1" copy /y "Current Build\Linux\Federation Home Planet Interface.sh" "%POUT%\Linux\" >nul 2>&1
if "%~3"=="1" if not exist "%POUT%\Linux\Federation Home Planet Interface.sh" ( echo The Linux Interface couldn't be copied into the release. & exit /b 1 )
for %%f in ("User-Manual.html" "User-Manual.txt" "changes.txt" "README.md" "CREDITS.md" "LICENSE") do (
	copy /y %%f "%POUT%\Documents\" >nul 2>&1
	if not exist "%POUT%\Documents\%%~nxf" ( echo %%~f couldn't be copied into the release. & exit /b 1 )
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%HERE%Release Zip.ps1" "%POUT%" "%POUT%.zip"
if not exist "%POUT%.zip" ( echo The zip couldn't be made: see the message above. The folder is ready in "Release\%PNAME%". & exit /b 1 )
set MADE=%MADE% "%PNAME%"
exit /b 0

:failed
echo.
pause
exit /b 1
