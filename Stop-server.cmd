@echo off
setlocal
chcp 65001 >nul
call "%~dp0Run-java.cmd" ru.example.chat.server.ChatServer --stop %*
if errorlevel 1 pause
