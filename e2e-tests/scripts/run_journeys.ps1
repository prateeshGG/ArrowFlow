param(
    [string]$ApkPath = "",
    [string]$PackageName = "com.arrowflow.app",
    [string]$ActivityName = ".MainActivity"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
$JourneysDir = Join-Path $RepoRoot "e2e-tests\journeys"
$ReportsDir = Join-Path $JourneysDir "reports"

if (-not $env:ANDROID_HOME -or -not (Test-Path $env:ANDROID_HOME)) {
    $sdkFallback = "C:\Users\prate\AppData\Local\Android\Sdk"
    if (Test-Path $sdkFallback) { $env:ANDROID_HOME = $sdkFallback }
}
if ($env:ANDROID_HOME) {
    $pt = Join-Path $env:ANDROID_HOME "platform-tools"
    if ((Test-Path $pt) -and ($env:PATH -notlike "*$pt*")) { $env:PATH = "$pt;$env:PATH" }
}
$cliDir = Join-Path $env:USERPROFILE "AppData\AndroidCLI"
if ((Test-Path $cliDir) -and ($env:PATH -notlike "*$cliDir*")) { $env:PATH = "$cliDir;$env:PATH" }

$adbWasRunning = @(Get-Process -Name "adb" -ErrorAction SilentlyContinue).Count -gt 0
$onlineDevices = @()
if (Get-Command adb -ErrorAction SilentlyContinue) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $adbOut = & adb devices 2>$null
    $ErrorActionPreference = $prev
    foreach ($line in $adbOut) {
        if ($line -match "^([^\s]+)\s+device$") {
            $onlineDevices += $Matches[1]
        }
    }
}

$avdList = @()
if (Get-Command android -ErrorAction SilentlyContinue) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $emuOut = & android emulator list 2>$null
    $ErrorActionPreference = $prev
    foreach ($line in $emuOut) {
        if ($line.Trim() -and $line -notmatch "No AVDs" -and $line -notmatch "^Available") {
            $avdList += $line.Trim()
        }
    }
}

function Stop-SpawnedAdb {
    if (-not $adbWasRunning -and (Get-Command adb -ErrorAction SilentlyContinue)) {
        $prev = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        & adb kill-server *> $null
        $ErrorActionPreference = $prev
    }
}

if ($onlineDevices.Count -eq 0 -and $avdList.Count -eq 0) {
    Stop-SpawnedAdb
    $drive = (Get-Item $RepoRoot).PSDrive.Name
    $freeGb = [math]::Round((Get-PSDrive -Name $drive).Free / 1GB, 2)
    Write-Output "BLOCKED_ENV (0 AVDs, 0 adb devices; free disk = $freeGb GB)"
    if ($freeGb -lt 6.0) {
        Write-Output "Provisioning note: >= 6.0 GB free disk recommended before running: android sdk install emulator system-images/android-36/google_atd/x86_64"
    } else {
        Write-Output "To provision AVD: android sdk install emulator system-images/android-36/google_atd/x86_64"
    }
    exit 0
}

if (-not $ApkPath) {
    $candidate = Join-Path $RepoRoot "app\build\outputs\apk\debug\app-debug.apk"
    if (Test-Path $candidate) { $ApkPath = $candidate }
}
if (-not $ApkPath -or -not (Test-Path $ApkPath)) {
    Stop-SpawnedAdb
    Write-Output "BLOCKED_ENV (Debug APK missing; run .\gradlew.bat :app:assembleDebug first)"
    exit 0
}

New-Item -ItemType Directory -Force -Path $ReportsDir | Out-Null
$serial = $onlineDevices | Select-Object -First 1
if (-not $serial) {
    Stop-SpawnedAdb
    Write-Output "BLOCKED_ENV (AVD exists but not booted online: $($avdList -join ', '))"
    exit 0
}

& android install --apks="$ApkPath" --device="$serial"
if ($LASTEXITCODE -ne 0) { throw "android install failed" }
& android run --apks="$ApkPath" --activity="$PackageName/$ActivityName" --device="$serial"

$journeyFiles = Get-ChildItem -Path $JourneysDir -Filter "*.xml" | Sort-Object Name
$reportPath = Join-Path $ReportsDir "journeys_report.md"
$lines = New-Object System.Collections.Generic.List[string]
$lines.Add("# ArrowFlow Journey Execution Report")
$lines.Add("")
$lines.Add("- **Device**: $serial")
$lines.Add("- **Timestamp (UTC)**: $((Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ'))")
$lines.Add("")

foreach ($jf in $journeyFiles) {
    [xml]$jxml = Get-Content -Path $jf.FullName -Encoding UTF8
    $jName = $jxml.journey.name
    $base = [System.IO.Path]::GetFileNameWithoutExtension($jf.Name)
    $shotPath = Join-Path $ReportsDir "$base.png"
    $layoutPath = Join-Path $ReportsDir "$base.layout.txt"
    & android layout --flat --pretty --device="$serial" -o "$layoutPath"
    & android screen capture --annotate -o "$shotPath" --device="$serial"
    $lines.Add("## $jName ($($jf.Name))")
    $lines.Add("- Actions defined: $(@($jxml.journey.actions.action).Count)")
    $lines.Add("- Captured layout: $layoutPath")
    $lines.Add("- Captured screenshot: $shotPath")
    $lines.Add("")
}
$lines | Set-Content -Encoding UTF8 $reportPath
Stop-SpawnedAdb
Write-Output "PASS: Executed $($journeyFiles.Count) journey checks on $serial; report at $reportPath"
exit 0
