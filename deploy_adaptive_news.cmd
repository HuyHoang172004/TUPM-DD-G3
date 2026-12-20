@echo off
setlocal EnableExtensions
chcp 65001 >nul
title Adaptive News - Deploy
pushd "%~dp0" || exit /b 1
set "PYTHONIOENCODING=utf-8"

set "PYTHON=.lab\venv\Scripts\python.exe"
if not exist "%PYTHON%" set "PYTHON=backend\.venv\Scripts\python.exe"
if not exist "%PYTHON%" (
    echo Creating the Python environment for Adaptive News...
    python -m venv backend\.venv
    if errorlevel 1 goto fail
)

"%PYTHON%" -u scripts\deploy_adaptive_news.py %*
if errorlevel 1 goto fail
popd
exit /b 0

:fail
popd
echo.
echo Deploy that bai. Xem loi ben tren.
if not defined CI pause
exit /b 1
