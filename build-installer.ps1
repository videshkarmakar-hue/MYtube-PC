# Build the Windows installer (.exe) for other PCs.
# Requirements: JDK 21 + WiX Toolset 3.x (C:\Program Files (x86)\WiX Toolset v3.14\bin)
# Output: dist\MYtube-<version>-win-x64-setup.exe  (self-contained: bundled JRE + libmpv,
# so the other PC needs no Java install)
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$jdk21 = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
if (Test-Path $jdk21) { $env:JAVA_HOME = $jdk21 }
$wix = "C:\Program Files (x86)\WiX Toolset v3.14\bin"
if (Test-Path $wix) { $env:PATH = "$env:JAVA_HOME\bin;$wix;$env:PATH" }

java -version
candle -? | Select-Object -First 2

.\gradlew.bat :desktop:packageExe --stacktrace
if ($LASTEXITCODE -ne 0) { throw "packageExe failed ($LASTEXITCODE)" }

$version = (Select-String -Path gradle.properties -Pattern "^app\.version=(.+)$").Matches.Groups[1].Value.Trim()
$src = "desktop\build\compose\binaries\main\exe\MYtube-$version.exe"
$dstDir = Join-Path $PSScriptRoot "dist"
New-Item -ItemType Directory -Force $dstDir | Out-Null
$dst = Join-Path $dstDir "MYtube-$version-win-x64-setup.exe"
Copy-Item $src $dst -Force

Get-Item $dst | Format-List FullName, Length, LastWriteTime
Get-FileHash $dst -Algorithm SHA256
Write-Host "`nDone. Send this file to the other PC and run it (per-user install, no admin needed)."
Write-Host "Note: it is not code-signed, so Windows SmartScreen will warn on first run -> 'More info' -> 'Run anyway'."
