@rem Logik: command\winlaufen-web.ps1
@powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0command\winlaufen-web.ps1" %* & call exit /b %%^ERRORLEVEL%%
