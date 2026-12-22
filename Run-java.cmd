@echo off
setlocal
set "chat_java=java.exe"
if exist "%ProgramFiles%\Java\latest\jdk-25\bin\java.exe" set "chat_java=%ProgramFiles%\Java\latest\jdk-25\bin\java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "chat_java=%JAVA_HOME%\bin\java.exe"
"%chat_java%" -Djava.net.preferIPv4Stack=true -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 "-Dchat.home=%~dp0." -cp "%~dp0JavaChat.jar" %*
exit /b %errorlevel%
