# Builds BetterThanBasic with Gradle and starts the console app (Main): FTP zones, analysing one
# ride, or analysing every stored ride. It works on the same training.db as the web app.
#
#   powershell -ExecutionPolicy Bypass -File .\run-console.ps1
#
# Uses the Gradle wrapper (gradlew.bat), like run-server.ps1. Type 0 in the menu to exit.

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot   # training.db is found relative to the project

$gradlew = Join-Path $PSScriptRoot 'gradlew.bat'
& $gradlew --console=plain --quiet runConsole
if ($LASTEXITCODE -ne 0) { throw "The console app could not be started (see the errors above)." }
