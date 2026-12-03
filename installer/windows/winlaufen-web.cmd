@echo off
rem Verwaltungskommando von WinLaufen Web; die Logik steht in command\winlaufen-web.ps1.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0command\winlaufen-web.ps1" %*
exit /b %ERRORLEVEL%
