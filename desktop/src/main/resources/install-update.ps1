param(
    [int]$ParentPid,
    [string]$Installer,
    [string]$AppPath,
    [string]$InstallDir,
    [string]$Target,
    [string]$Marker
)
$ErrorActionPreference = 'Continue'
$log = Join-Path (Split-Path $Marker) 'update-error.log'
function Write-Log([string]$Message) {
    Add-Content -Path $log -Value $Message -ErrorAction SilentlyContinue
}

try { Wait-Process -Id $ParentPid -Timeout 60 -ErrorAction SilentlyContinue } catch {}
Start-Sleep -Seconds 2

$name = [System.IO.Path]::GetFileName($Installer)
$inno = ($name -match 'setup') -or (Test-Path -LiteralPath (Join-Path $InstallDir 'unins000.exe'))
if ($inno) {
    $installerArgs = @('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/CLOSEAPPLICATIONS', ('/DIR="' + $InstallDir + '"'))
} else {
    $installerArgs = @('/quiet', '/norestart', ('INSTALLDIR="' + $InstallDir + '"'))
}

$exitCode = 1
try {
    $p = Start-Process -FilePath $Installer -ArgumentList $installerArgs -Wait -PassThru
    $exitCode = $p.ExitCode
    if ($exitCode -ne 0) { Write-Log "Installer exited with $exitCode" }
} catch {
    Write-Log $_.Exception.Message
}

# Inno Setup writes the app files before the process exits. Wait up to 15 s for the version to change.
$cfg = Join-Path $InstallDir 'app\MYtube.cfg'
$wanted = $Target.Trim().TrimStart('v')
$installed = ''
for ($i = 0; $i -lt 15; $i++) {
    if (Test-Path -LiteralPath $cfg) {
        $line = Select-String -LiteralPath $cfg -Pattern 'Djpackage\.app-version=([^\s]+)' | Select-Object -First 1
        if ($line) { $installed = $line.Matches[0].Groups[1].Value.Trim() }
    }
    if ($installed -eq $wanted) { break }
    Start-Sleep -Seconds 1
}

if ($installed -eq $wanted) {
    Remove-Item -LiteralPath $Marker -Force -ErrorAction SilentlyContinue
} else {
    Write-Log "Installed version is '$installed', expected '$wanted'. The update did not apply."
}

$launch = Join-Path $InstallDir 'MYtube.exe'
if (!(Test-Path -LiteralPath $launch)) { $launch = $AppPath }
if (Test-Path -LiteralPath $launch) { Start-Process -FilePath $launch }
