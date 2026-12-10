# Builds BetterThanBasic with Gradle and starts the console app (Main): FTP zones, analysing one
# ride, or analysing every training file in a folder. The files are only read.
#
#   powershell -ExecutionPolicy Bypass -File .\run-console.ps1
#
# Uses the Gradle wrapper (gradlew.bat), like run-server.ps1. Type 0 in the menu to exit.

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$gradlew = Join-Path $PSScriptRoot 'gradlew.bat'
& $gradlew --console=plain --quiet runConsole
if ($LASTEXITCODE -ne 0) { throw "The console app could not be started (see the errors above)." }
