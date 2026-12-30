# Builds the WinUI app. Run on Windows with the .NET 10 SDK and a JDK.
# Usage: .\build.ps1 [debug|release] [x64|arm64]
param([string]$Mode = "release", [ValidateSet("x64", "arm64")][string]$Arch = "x64")
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$kotlin = if ($Mode -eq "debug") { "Debug" } else { "Release" }
$configuration = if ($Mode -eq "debug") { "Debug" } else { "Release" }

if ($Arch -eq "arm64") {
    # Kotlin/Native has no Windows ARM64 target, so the core runs on a bundled ARM64 JVM.
    Push-Location ..
    & .\gradlew.bat ":core:windowsJvmLibs"
    if ($LASTEXITCODE -ne 0) { throw "Kotlin build failed" }
    Pop-Location

    $stage = (Resolve-Path ..\core\build\windowsJvm).Path
    $hostJdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Split-Path (Split-Path (Get-Command java).Source) }
    $jdk = if ($env:IDASH_ARM64_JDK) { $env:IDASH_ARM64_JDK } else { $hostJdk }
    function JdkInfo($dir, $key) {
        $file = Join-Path $dir "release"
        if (-not (Test-Path $file)) { return "" }
        $line = Select-String -Path $file -Pattern "^$key=`"(.*)`""
        if ($line) { $line.Matches[0].Groups[1].Value } else { "" }
    }
    if ((JdkInfo $jdk "OS_ARCH") -ne "aarch64") {
        $cache = Join-Path (Resolve-Path ..\core\build).Path "jdk-arm64"
        if (-not (Test-Path $cache)) {
            Write-Host "Downloading an ARM64 JDK for the bundled runtime"
            $zip = "$cache.zip"
            $ProgressPreference = "SilentlyContinue"
            Invoke-WebRequest "https://aka.ms/download-jdk/microsoft-jdk-21-windows-aarch64.zip" -OutFile $zip
            Expand-Archive $zip "$cache-tmp" -Force
            Move-Item (Get-ChildItem "$cache-tmp" -Directory | Select-Object -First 1).FullName $cache
            Remove-Item $zip, "$cache-tmp" -Recurse -Force
        }
        $jdk = $cache
    }

    $modules = & "$hostJdk\bin\jdeps.exe" --ignore-missing-deps --multi-release 17 --recursive --print-module-deps --class-path "$stage\lib\*" "$stage\lib\core-jvm.jar"
    if ($LASTEXITCODE -ne 0) { throw "jdeps failed" }
    $modules = (@($modules -split ',') + @("java.base", "java.instrument", "java.logging", "java.management", "java.naming", "java.net.http", "java.sql", "jdk.crypto.ec", "jdk.unsupported", "jdk.zipfs") | Where-Object { $_ } | Sort-Object -Unique) -join ','
    $runtime = "$stage\runtime"
    if (Test-Path $runtime) { Remove-Item $runtime -Recurse -Force }
    $linkArgs = @("--add-modules", $modules, "--strip-debug", "--no-header-files", "--no-man-pages", "--output", $runtime)
    if ($jdk -eq $hostJdk) {
        & "$hostJdk\bin\jlink.exe" @linkArgs
        if ($LASTEXITCODE -ne 0) { throw "jlink failed" }
    } elseif ((JdkInfo $hostJdk "JAVA_VERSION") -eq (JdkInfo $jdk "JAVA_VERSION") -and (Test-Path "$jdk\jmods")) {
        & "$hostJdk\bin\jlink.exe" --module-path "$jdk\jmods" @linkArgs
        if ($LASTEXITCODE -ne 0) { throw "jlink failed" }
    } else {
        # jlink only links modules from its own JDK version, so bundle the ARM64 JDK as is.
        Copy-Item $jdk $runtime -Recurse
    }

    $out = Join-Path $PSScriptRoot "publish-arm64"
    if (Test-Path "$out\core") { Remove-Item "$out\core" -Recurse -Force }
    dotnet publish .\IDash.csproj -c $configuration -r win-arm64 -p:Platform=ARM64 --self-contained true -o $out
    if ($LASTEXITCODE -ne 0) { throw "dotnet publish failed" }
    Write-Host "Built $out\IDash.exe"
    return
}

Push-Location ..
& .\gradlew.bat ":core:link${kotlin}SharedMingwX64"
if ($LASTEXITCODE -ne 0) { throw "Kotlin link failed" }
Pop-Location
dotnet publish .\IDash.csproj -c $configuration -r win-x64 --self-contained true -o .\publish
$dll = if ($kotlin -eq "Debug") { "..\core\build\bin\mingwX64\debugShared\IDashCore.dll" } else { "..\core\build\bin\mingwX64\releaseShared\IDashCore.dll" }
Copy-Item $dll .\publish\IDashCore.dll -Force
Write-Host "Built $PSScriptRoot\publish\IDash.exe"
