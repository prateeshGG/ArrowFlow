param(
    [ValidateSet("all", "jvm", "server", "android", "release", "journeys")]
    [string]$Layer = "all",
    [switch]$WithDocker,
    [switch]$WithRelease,
    [string]$OutDir = "e2e-tests/build/reports"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
Push-Location $RepoRoot

function Set-EnvDefaults {
    if (-not $env:JAVA_HOME -or -not (Test-Path $env:JAVA_HOME)) {
        $jdkFallback = "C:\Users\prate\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
        if (Test-Path $jdkFallback) {
            $env:JAVA_HOME = $jdkFallback
        }
    }
    if (-not $env:ANDROID_HOME -or -not (Test-Path $env:ANDROID_HOME)) {
        $sdkFallback = "C:\Users\prate\AppData\Local\Android\Sdk"
        if (Test-Path $sdkFallback) {
            $env:ANDROID_HOME = $sdkFallback
        }
    }
    if ($env:ANDROID_HOME) {
        $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
        $extraPaths = @(
            (Join-Path $env:ANDROID_HOME "platform-tools"),
            (Join-Path $env:ANDROID_HOME "cmdline-tools\latest\bin"),
            (Join-Path $env:ANDROID_HOME "cmdline-tools\23.0.0\bin")
        )
        $androidCliDir = Join-Path $env:USERPROFILE "AppData\AndroidCLI"
        if (Test-Path $androidCliDir) {
            $extraPaths += $androidCliDir
        }
        foreach ($p in $extraPaths) {
            if ((Test-Path $p) -and ($env:PATH -notlike "*$p*")) {
                $env:PATH = "$p;$env:PATH"
            }
        }
    }
}

function Get-FreeDiskGb {
    $drive = (Get-Item $RepoRoot).PSDrive.Name
    $psDrive = Get-PSDrive -Name $drive
    return [math]::Round($psDrive.Free / 1GB, 2)
}

function Invoke-GradleStage {
    param(
        [string]$StageName,
        [string[]]$GradleArgs
    )
    $start = Get-Date
    $allArgs = $GradleArgs + @("--max-workers=4", "-Dorg.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=512m", "--no-daemon")
    Write-Host "[$StageName] Running: .\gradlew.bat $($allArgs -join ' ')"
    $prevErr = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & .\gradlew.bat @allArgs | Out-Host
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prevErr
    }
    $durationSec = [math]::Round(((Get-Date) - $start).TotalSeconds, 2)
    $status = if ($code -eq 0) { "PASS" } else { "FAIL" }
    return [ordered]@{
        stage = $StageName
        status = $status
        exitCode = $code
        durationSec = $durationSec
        detail = if ($code -eq 0) { "Gradle tasks succeeded" } else { "Gradle exited with code $code" }
    }
}

function Collect-JUnitSummary {
    $totals = [ordered]@{ tests = 0; failures = 0; errors = 0; skipped = 0; suites = @() }
    $xmlFiles = @(Get-ChildItem -Path (Join-Path $RepoRoot "e2e-tests") -Recurse -Filter "TEST-*.xml" -ErrorAction SilentlyContinue)
    foreach ($f in $xmlFiles) {
        [xml]$doc = Get-Content -Path $f.FullName -Encoding UTF8
        $suite = $doc.testsuite
        if ($null -ne $suite) {
            $t = if ($suite.HasAttribute("tests")) { [int]$suite.tests } else { 0 }
            $fail = if ($suite.HasAttribute("failures")) { [int]$suite.failures } else { 0 }
            $err = if ($suite.HasAttribute("errors")) { [int]$suite.errors } else { 0 }
            $skip = if ($suite.HasAttribute("skipped")) { [int]$suite.skipped } else { 0 }
            $totals.tests += $t
            $totals.failures += $fail
            $totals.errors += $err
            $totals.skipped += $skip
            $totals.suites += [ordered]@{
                name = $suite.name
                tests = $t
                failures = $fail
                errors = $err
                skipped = $skip
            }
        }
    }
    return $totals
}

try {
    Set-EnvDefaults
    $freeGb = Get-FreeDiskGb
    $results = New-Object System.Collections.Generic.List[object]

    if ($freeGb -lt 4.0) {
        $results.Add([ordered]@{
            stage = "disk-guard"
            status = "BLOCKED_ENV"
            exitCode = 0
            durationSec = 0
            detail = "Free disk on drive is $freeGb GB (< 4.0 GB required)"
        })
    } else {
        $runJvm = ($Layer -eq "all" -or $Layer -eq "jvm")
        $runServer = ($Layer -eq "all" -or $Layer -eq "server")
        $runAndroid = ($Layer -eq "all" -or $Layer -eq "android")
        $runRelease = ($Layer -eq "release" -or $WithRelease.IsPresent)
        $runJourneys = ($Layer -eq "all" -or $Layer -eq "journeys")

        if ($runJvm) {
            $results.Add((Invoke-GradleStage -StageName "jvm" -GradleArgs @("verifyModuleBoundaries", "ktlintCheck", "detekt", ":e2e-tests:jvm-core:test")))
        } else {
            $results.Add([ordered]@{ stage = "jvm"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Skipped by -Layer $Layer" })
        }

        if ($runServer) {
            $results.Add((Invoke-GradleStage -StageName "server-contract" -GradleArgs @(":e2e-tests:server-api:contractTest")))
            $dockerRunning = $false
            if (Get-Command docker -ErrorAction SilentlyContinue) {
                $prevErr = $ErrorActionPreference
                $ErrorActionPreference = "Continue"
                docker info *> $null
                $dockerExit = $LASTEXITCODE
                $ErrorActionPreference = $prevErr
                $dockerRunning = ($dockerExit -eq 0)
            }
            if ($dockerRunning -and ($WithDocker.IsPresent -or $freeGb -ge 5.0)) {
                $results.Add((Invoke-GradleStage -StageName "server-integration" -GradleArgs @(":e2e-tests:server-api:integrationTest", "-PwithDocker=true")))
            } else {
                $reason = if (-not $dockerRunning) { "Docker daemon stopped" } else { "Disk $freeGb GB < 5.0 GB for Docker images" }
                $results.Add([ordered]@{ stage = "server-integration"; status = "BLOCKED_ENV"; exitCode = 0; durationSec = 0; detail = $reason })
            }
        } else {
            $results.Add([ordered]@{ stage = "server-contract"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Skipped by -Layer $Layer" })
            $results.Add([ordered]@{ stage = "server-integration"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Skipped by -Layer $Layer" })
        }

        if ($runAndroid) {
            $results.Add((Invoke-GradleStage -StageName "android" -GradleArgs @(":e2e-tests:android-app:testDebugUnitTest")))
        } else {
            $results.Add([ordered]@{ stage = "android"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Skipped by -Layer $Layer" })
        }

        if ($runRelease) {
            $relScript = Join-Path $ScriptDir "verify_release_artifacts.ps1"
            $start = Get-Date
            & powershell -ExecutionPolicy Bypass -File $relScript
            $relCode = $LASTEXITCODE
            $results.Add([ordered]@{
                stage = "release"
                status = if ($relCode -eq 0) { "PASS" } else { "FAIL" }
                exitCode = $relCode
                durationSec = [math]::Round(((Get-Date) - $start).TotalSeconds, 2)
                detail = if ($relCode -eq 0) { "Release artifact checks passed" } else { "Release check exited $relCode" }
            })
        } else {
            $results.Add([ordered]@{ stage = "release"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Pass -Layer release or -WithRelease to run" })
        }

        if ($runJourneys) {
            $jScript = Join-Path $ScriptDir "run_journeys.ps1"
            $start = Get-Date
            $prevErr = $ErrorActionPreference
            $ErrorActionPreference = "Continue"
            try {
                $jOutput = & powershell -ExecutionPolicy Bypass -File $jScript 2>&1
                $jCode = $LASTEXITCODE
            } finally {
                $ErrorActionPreference = $prevErr
            }
            $jText = ($jOutput | Out-String).Trim()
            $jStatus = if ($jText -match "BLOCKED_ENV") { "BLOCKED_ENV" } elseif ($jCode -eq 0) { "PASS" } else { "FAIL" }
            $results.Add([ordered]@{
                stage = "journeys"
                status = $jStatus
                exitCode = $jCode
                durationSec = [math]::Round(((Get-Date) - $start).TotalSeconds, 2)
                detail = $jText
            })
        } else {
            $results.Add([ordered]@{ stage = "journeys"; status = "NOT_RUN"; exitCode = 0; durationSec = 0; detail = "Skipped by -Layer $Layer" })
        }
    }

    $junit = Collect-JUnitSummary
    $reportDir = Join-Path $RepoRoot $OutDir
    New-Item -ItemType Directory -Force -Path $reportDir | Out-Null

    $summary = [ordered]@{
        timestampUtc = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
        freeDiskGb = $freeGb
        layer = $Layer
        stages = $results
        junit = $junit
    }
    $summary | ConvertTo-Json -Depth 6 | Set-Content -Encoding UTF8 (Join-Path $reportDir "e2e_summary.json")

    $mdLines = New-Object System.Collections.Generic.List[string]
    $mdLines.Add("# ArrowFlow E2E Run Summary")
    $mdLines.Add("")
    $mdLines.Add("- **Timestamp (UTC)**: $($summary.timestampUtc)")
    $mdLines.Add("- **Free Disk**: $freeGb GB")
    $mdLines.Add("- **JUnit Totals**: tests=$($junit.tests), failures=$($junit.failures), errors=$($junit.errors), skipped=$($junit.skipped)")
    $mdLines.Add("")
    $mdLines.Add("| Stage | Status | Duration (s) | Detail |")
    $mdLines.Add("|---|---|---:|---|")
    foreach ($r in $results) {
        $detailSingle = ($r.detail -replace "\r?\n", " ")
        $mdLines.Add("| $($r.stage) | $($r.status) | $($r.durationSec) | $detailSingle |")
    }
    $mdLines | Set-Content -Encoding UTF8 (Join-Path $reportDir "e2e_summary.md")
    Get-Content (Join-Path $reportDir "e2e_summary.md")

    $hasFail = @($results | Where-Object { $_.status -eq "FAIL" }).Count -gt 0
    if ($hasFail -or $junit.failures -gt 0 -or $junit.errors -gt 0) {
        exit 1
    }
    exit 0
} finally {
    Pop-Location
}
