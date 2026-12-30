# Builds the WinUI app. Run on Windows with the .NET 10 SDK and a JDK.
# Usage: .\build.ps1 [debug|release]
param([string]$Mode = "release")
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$kotlin = if ($Mode -eq "debug") { "Debug" } else { "Release" }
$configuration = if ($Mode -eq "debug") { "Debug" } else { "Release" }
Push-Location ..
& .\gradlew.bat ":core:link${kotlin}SharedMingwX64"
if ($LASTEXITCODE -ne 0) { throw "Kotlin link failed" }
Pop-Location
dotnet publish .\IDash.csproj -c $configuration -r win-x64 --self-contained true -o .\publish
$dll = if ($kotlin -eq "Debug") { "..\core\build\bin\mingwX64\debugShared\IDashCore.dll" } else { "..\core\build\bin\mingwX64\releaseShared\IDashCore.dll" }
Copy-Item $dll .\publish\IDashCore.dll -Force
Write-Host "Built $PSScriptRoot\publish\IDash.exe"
