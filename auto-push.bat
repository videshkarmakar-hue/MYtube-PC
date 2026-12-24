@echo off
title MYtube-PC - AUTOMATIC GITHUB PUSH

cd /d "%~dp0"

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0auto-push.ps1"

pause
