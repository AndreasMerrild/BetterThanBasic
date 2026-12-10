# Builds BetterThanBasic with Gradle and starts the web server (frontend + API).
#
#   powershell -ExecutionPolicy Bypass -File .\run-server.ps1            # port 8080
#   powershell -ExecutionPolicy Bypass -File .\run-server.ps1 -Port 9000
#   powershell -ExecutionPolicy Bypass -File .\run-server.ps1 -CompileOnly
#
# Stop the server with Ctrl+C. Uses the Gradle wrapper (gradlew.bat), which downloads Gradle,
# the libraries and, if none is installed, a JDK 25 on first use. Nothing else needs installing
# except a Java 17+ to start Gradle itself.

param(
    [int]$Port = 8080,
    [switch]$CompileOnly
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot   # athletes\, athletes.txt and frontend\ are found relative to the project

$gradlew = Join-Path $PSScriptRoot 'gradlew.bat'

if ($CompileOnly) {
    & $gradlew --console=plain classes
    if ($LASTEXITCODE -ne 0) { throw "Compilation failed (see the errors above)." }
    Write-Host "Compiled."
    return
}

& $gradlew --console=plain run --args="$Port"
if ($LASTEXITCODE -ne 0) { throw "Gradle run failed (see the errors above)." }
