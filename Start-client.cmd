@echo off
setlocal
chcp 65001 >nul
call "%~dp0Run-java.cmd" ru.example.chat.client.ClientWindow %*
if errorlevel 1 pause
