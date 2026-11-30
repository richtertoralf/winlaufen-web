@echo off
rem Verwaltungskommando von WinLaufen Web; die Logik steht in winlaufen-web.ps1.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0winlaufen-web.ps1" %*
exit /b %ERRORLEVEL%
