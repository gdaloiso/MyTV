# Build APK TV ottimizzato (release: R8 + shrink risorse) -> apk\MyTV-release.apk
# Convive con build-apk.ps1 (debug -> apk\MyTV.apk). Stessa firma (debug key), stesso package:
# si installa sopra l'altra versione senza disinstallare.
$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
$env:ANDROID_HOME = "C:\Android\sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\sdk"

Set-Location $PSScriptRoot

Write-Host "Compilazione MyTV (assembleRelease)..." -ForegroundColor Cyan
# gradlew.bat si rompe con JAVA_HOME che contiene spazi: avvio il wrapper direttamente.
& "$env:JAVA_HOME\bin\java.exe" -classpath "$PSScriptRoot\gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain assembleRelease --console=plain

if ($LASTEXITCODE -ne 0) {
    Write-Host "Build release fallita." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path "apk" | Out-Null
Copy-Item "app\build\outputs\apk\release\app-release.apk" "apk\MyTV-release.apk" -Force

$mb = [math]::Round((Get-Item "apk\MyTV-release.apk").Length / 1MB, 1)
Write-Host ""
Write-Host "APK release: $PSScriptRoot\apk\MyTV-release.apk ($mb MB)" -ForegroundColor Green
