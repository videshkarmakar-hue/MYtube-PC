# Build the wizard installer for other PCs: dist\MYtube-<version>-win-x64-setup.exe
# (Welcome -> License -> Folder -> Shortcuts -> Installing -> Finish, with an uninstaller)
# It packs the jpackage app image (:desktop:createDistributable) with Inno Setup 6
# (packaging\windows\MYtube.iss). The result is self-contained (bundled JRE + libmpv):
# the other PC needs no Java, and the install is per-user (no admin rights).
# Requirements: JDK 21. Inno Setup is fetched to %TEMP%\opencode\InnoSetup6 when missing.
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$jdk21 = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
if (Test-Path $jdk21) { $env:JAVA_HOME = $jdk21 }

function Find-Iscc {
    $cmd = Get-Command ISCC.exe -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($p in @(
        "$env:TEMP\opencode\InnoSetup6\ISCC.exe",
        "C:\Program Files (x86)\Inno Setup 6\ISCC.exe",
        "C:\Program Files\Inno Setup 6\ISCC.exe")) {
        if (Test-Path $p) { return $p }
    }
    # Download the official Inno Setup 6 installer (jrsoftware.org -> GitHub) and install it per-user into TEMP.
    $dl = "$env:TEMP\opencode\innosetup-6.7.4.exe"
    $dir = "$env:TEMP\opencode\InnoSetup6"
    New-Item -ItemType Directory -Force (Split-Path $dl) | Out-Null
    if (!(Test-Path $dl)) {
        Invoke-WebRequest -Uri "https://github.com/jrsoftware/issrc/releases/download/is-6_7_4/innosetup-6.7.4.exe" -OutFile $dl -UseBasicParsing
    }
    $sig = Get-AuthenticodeSignature $dl
    if ($sig.Status -ne "Valid") { throw "Inno Setup download signature is $($sig.Status), refusing to run it" }
    $p = Start-Process -FilePath $dl -ArgumentList "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/CURRENTUSER", "/DIR=`"$dir`"" -Wait -PassThru
    if ($p.ExitCode -ne 0) { throw "Inno Setup install failed ($($p.ExitCode))" }
    return "$dir\ISCC.exe"
}

$iscc = Find-Iscc
Write-Host "Inno compiler: $iscc"

java -version
.\gradlew.bat :desktop:createDistributable
if ($LASTEXITCODE -ne 0) { throw "createDistributable failed ($LASTEXITCODE)" }

$version = (Select-String -Path gradle.properties -Pattern "^app\.version=(.+)$").Matches.Groups[1].Value.Trim()
& $iscc "/DAppVersion=$version" "packaging\windows\MYtube.iss"
if ($LASTEXITCODE -ne 0) { throw "ISCC failed ($LASTEXITCODE)" }

$dst = Join-Path $PSScriptRoot "dist\MYtube-$version-win-x64-setup.exe"
Get-Item $dst | Format-List FullName, Length, LastWriteTime
Get-FileHash $dst -Algorithm SHA256
Write-Host "`nDone. Send this one file to the other PC: double-click it and follow the wizard."
Write-Host "Note: it is not code-signed, so Windows SmartScreen may warn on first run -> 'More info' -> 'Run anyway'."
