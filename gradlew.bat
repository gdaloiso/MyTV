@echo off
setlocal
set DEFAULT_JAVACMD=java
set JAVA_HOME=%JAVA_HOME%
if defined JAVA_HOME (
  set JAVA_EXE="%JAVA_HOME%\bin\%DEFAULT_JAVACMD%"
) else (
  for %%i in ("java") do set "JAVA_EXE=%%~$PATH:i"
)
"%JAVA_EXE%" -classpath "%~dp0gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
