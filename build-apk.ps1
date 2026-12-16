# Build APK TV (debug) per questo PC
param([switch]$Test)
$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
$env:ANDROID_HOME = "C:\Android\sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\sdk"

Set-Location $PSScriptRoot

$tasks = @("assembleDebug")
if ($Test) { $tasks = @("testDebugUnitTest") + $tasks }

Write-Host "Compilazione MyTV ($($tasks -join ', '))..." -ForegroundColor Cyan
# gradlew.bat si rompe con JAVA_HOME che contiene spazi: avvio il wrapper direttamente.
& "$env:JAVA_HOME\bin\java.exe" -classpath "$PSScriptRoot\gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain @tasks --console=plain

if ($LASTEXITCODE -ne 0) {
    Write-Host "Build fallita." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path "apk" | Out-Null
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "apk\MyTV.apk" -Force

Write-Host ""
Write-Host "APK: $PSScriptRoot\apk\MyTV.apk" -ForegroundColor Green
