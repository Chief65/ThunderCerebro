@echo off
title ThunderHub Desktop
cd /d "%~dp0creator\lab\ThunderHub"
where pythonw >nul 2>&1
if %errorlevel%==0 (
    start "" pythonw "%~dp0creator\lab\ThunderHub\ThunderHub_Desktop.pyw"
) else (
    start "" python "%~dp0creator\lab\ThunderHub\ThunderHub_Desktop.pyw"
)
exit /b 0
