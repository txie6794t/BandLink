# get-authkey.ps1
# Stage 0 helper: pull Mi Fitness logs from the pairing device (Galaxy Tab) over adb
# and extract the Xiaomi band auth key.
#
# Usage (run it yourself in a terminal so the key never leaves your machine):
#   powershell -ExecutionPolicy Bypass -File .\tools\get-authkey.ps1
#
# Output:
#   secrets\milogs\<timestamp>\   raw pulled logs (contain personal data, gitignored)
#   secrets\authkey.txt           extracted key + metadata (gitignored)
#
# Pattern follows the Gadgetbridge wiki method for Xiaomi protobuf devices:
#   (encryptKey|token|authKey|huamiAuthKey)[":= ]+<32 hex chars>
# When several keys are found, the most recent one is recommended.

param(
    [string]$OutDir = (Join-Path $PSScriptRoot "..\secrets"),
    [string]$LogPath = "/sdcard/Android/data/com.xiaomi.wearable/files/log/"
)

$ErrorActionPreference = "Stop"

function Find-Adb {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        "C:\platform-tools\adb.exe",
        "$env:USERPROFILE\platform-tools\adb.exe"
    )
    foreach ($c in $candidates) { if (Test-Path $c) { return $c } }
    throw "adb.exe not found. Install Android platform-tools or add it to PATH."
}

$adb = Find-Adb
Write-Host "adb: $adb"

# --- 1. Exactly one authorized device must be connected ---
$lines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_.Trim() -ne "" }
if (-not $lines) {
    throw "No device connected. Plug in the tablet, enable USB debugging, and accept the RSA prompt."
}
$unauth = $lines | Where-Object { $_ -match "\sunauthorized$" }
if ($unauth) {
    throw "Device is 'unauthorized'. Unlock the tablet and tap 'Allow' on the USB debugging prompt, then re-run."
}
$ready = @($lines | Where-Object { $_ -match "\sdevice$" })
if ($ready.Count -ne 1) {
    throw "Expected exactly 1 device, found $($ready.Count). Disconnect other devices (e.g. the Samsung phone)."
}
$serial = ($ready[0] -split "\s+")[0]
$model = (& $adb -s $serial shell getprop ro.product.model).Trim()
Write-Host "Device: $serial ($model)"

# --- 2. Check the Mi Fitness log directory exists ---
$listing = & $adb -s $serial shell "ls -l '$LogPath' 2>&1"
if ($LASTEXITCODE -ne 0 -or ($listing -join "`n") -match "No such file|Permission denied") {
    Write-Host ($listing -join "`n")
    throw "Cannot read $LogPath. Is Mi Fitness installed, and has it paired with the band at least once?"
}

# --- 3. Pull logs (with -a to keep timestamps, used to find the newest key) ---
# adb on Windows cannot create sub-directories under a non-ASCII path (e.g. this
# project's Chinese folder name), so PowerShell creates the folders and adb only
# pulls individual files into them.
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$OutDir = [System.IO.Path]::GetFullPath($OutDir)
$dest = Join-Path $OutDir "milogs\$stamp"
New-Item -ItemType Directory -Force -Path $dest | Out-Null
Write-Host "Pulling logs to $dest ..."

$remoteRoot = $LogPath.TrimEnd("/")
$remoteFiles = @(& $adb -s $serial shell "find '$remoteRoot' -type f 2>/dev/null" |
    ForEach-Object { $_.Trim() } | Where-Object { $_ -ne "" })
if ($remoteFiles.Count -eq 0) { throw "No log files found under $LogPath." }

$pulled = 0
foreach ($rf in $remoteFiles) {
    $rel = $rf.Substring($remoteRoot.Length).TrimStart("/") -replace "/", "\"
    $localFile = Join-Path $dest $rel
    New-Item -ItemType Directory -Force -Path (Split-Path $localFile -Parent) | Out-Null
    & $adb -s $serial pull -a $rf $localFile | Out-Null
    if ($LASTEXITCODE -ne 0) { Write-Warning "Failed to pull $rf"; continue }
    $pulled++
}
Write-Host "Pulled $pulled / $($remoteFiles.Count) file(s)."
if ($pulled -eq 0) { throw "adb pull failed for every file." }

# --- 4. Scan every pulled file, oldest first, line by line ---
$regex = [regex]'(?<kw>encryptKey|authKey|huamiAuthKey|token)["'':= ]+(?<key>[0-9a-fA-F]{32})(?![0-9a-fA-F])'
$files = Get-ChildItem -Path $dest -Recurse -File | Sort-Object LastWriteTime, FullName
$hits = New-Object System.Collections.Generic.List[object]
$order = 0
foreach ($f in $files) {
    $lineNo = 0
    foreach ($line in [System.IO.File]::ReadLines($f.FullName)) {
        $lineNo++
        foreach ($m in $regex.Matches($line)) {
            $order++
            $hits.Add([pscustomobject]@{
                Order   = $order
                Keyword = $m.Groups["kw"].Value
                Key     = $m.Groups["key"].Value.ToLower()
                File    = $f.Name
                Line    = $lineNo
                FileTime = $f.LastWriteTime
            })
        }
    }
}

if ($hits.Count -eq 0) {
    Write-Warning "No key found in $($files.Count) file(s)."
    Write-Host "Possible causes: logs rotated/cleared, or this Mi Fitness version no longer logs the key."
    Write-Host "Try: open Mi Fitness, let it sync with the band once, then re-run this script."
    exit 2
}

# --- 5. Summarize unique keys; most recent occurrence wins ---
$summary = $hits | Group-Object Key | ForEach-Object {
    $last = $_.Group | Sort-Object Order | Select-Object -Last 1
    [pscustomobject]@{
        Key       = $_.Name
        Count     = $_.Count
        Keywords  = (($_.Group.Keyword | Sort-Object -Unique) -join ",")
        LastFile  = $last.File
        LastLine  = $last.Line
        LastOrder = $last.Order
    }
} | Sort-Object LastOrder

Write-Host ""
Write-Host "Found $($summary.Count) distinct candidate key(s) (oldest -> newest):"
$summary | Format-Table Key, Count, Keywords, LastFile, LastLine -AutoSize | Out-Host

# Prefer keys seen with a key-ish keyword over plain 'token' matches.
$preferred = @($summary | Where-Object { $_.Keywords -match "encryptKey|authKey|huamiAuthKey" })
if ($preferred.Count -gt 0) { $best = $preferred[-1] } else { $best = @($summary)[-1] }

$outFile = Join-Path $OutDir "authkey.txt"
@(
    "# Xiaomi Smart Band 11 NFC auth key - DO NOT COMMIT, DO NOT SHARE"
    "extracted_at=$(Get-Date -Format s)"
    "source_device=$model ($serial)"
    "source_file=$($best.LastFile):$($best.LastLine)"
    "keywords=$($best.Keywords)"
    "authkey=0x$($best.Key)"
) | Set-Content -Path $outFile -Encoding UTF8

Write-Host "Recommended key (enter this in Gadgetbridge):" -ForegroundColor Green
Write-Host "  0x$($best.Key)" -ForegroundColor Green
Write-Host ""
Write-Host "Saved to $((Resolve-Path $outFile).Path)"
Write-Host "Back it up somewhere safe (e.g. a password manager). Raw logs in secrets\milogs can be deleted once done."
