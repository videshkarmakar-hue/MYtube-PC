# ==================================================
# MYtube-PC - AUTOMATIC GITHUB SOURCE CODE PUSH
# Developer: Videsh Karmakar
# Repository: videshkarmakar-hue/MYtube-PC
# ==================================================

$ErrorActionPreference = "Stop"

$RepoPath = $PSScriptRoot
$RemoteURL = "https://github.com/videshkarmakar-hue/MYtube-PC.git"
$Branch = "main"
$Interval = 10

Set-Location $RepoPath

Write-Host "=========================================="
Write-Host "       MYtube-PC GITHUB AUTO PUSH"
Write-Host "=========================================="

# Check Git installation
if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    Write-Host "ERROR: Git is not installed."
    exit 1
}

# Initialize repository if needed
if (-not (Test-Path ".git")) {
    git init -b $Branch
    if ($LASTEXITCODE -ne 0) { exit 1 }
}

# Configure developer identity
git config user.name "Videsh Karmakar"
git config user.email "developer@users.noreply.github.com"

# Configure GitHub remote
$Remotes = git remote

if ($Remotes -contains "origin") {
    git remote set-url origin $RemoteURL
} else {
    git remote add origin $RemoteURL
}

# Verify current branch
$CurrentBranch = git branch --show-current

if (-not $CurrentBranch) {
    git checkout -b $Branch
    $CurrentBranch = $Branch
}

Write-Host "Repository: $RemoteURL"
Write-Host "Branch: $CurrentBranch"
Write-Host "Monitoring interval: $Interval seconds"

# Continuous monitoring
while ($true) {
    try {
        # Stage all additions, modifications and deletions
        git add -A

        if ($LASTEXITCODE -ne 0) {
            throw "Git staging failed."
        }

        # Detect staged changes
        git diff --cached --quiet

        if ($LASTEXITCODE -eq 1) {

            $Timestamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"

            git commit -m "MYtube-PC Auto Update: $Timestamp"

            if ($LASTEXITCODE -ne 0) {
                throw "Git commit failed."
            }

            Write-Host "Changes committed."

            # Push all committed updates
            git push -u origin HEAD

            if ($LASTEXITCODE -ne 0) {
                throw "Git push failed. Check authentication or conflicts."
            }

            Write-Host "SUCCESS: GitHub updated!" -ForegroundColor Green
        }
        elseif ($LASTEXITCODE -eq 0) {
            Write-Host "[$(Get-Date -Format 'HH:mm:ss')] No changes detected."
        }
        else {
            throw "Git change detection failed."
        }
    }
    catch {
        Write-Host "ERROR: $_" -ForegroundColor Red
    }

    Start-Sleep -Seconds $Interval
}
