param(
    [switch]$SkipBuild
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
Push-Location $RepoRoot

function Set-EnvDefaults {
    if (-not $env:JAVA_HOME -or -not (Test-Path $env:JAVA_HOME)) {
        $jdkFallback = "C:\Users\prate\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
        if (Test-Path $jdkFallback) { $env:JAVA_HOME = $jdkFallback }
    }
    if (-not $env:ANDROID_HOME -or -not (Test-Path $env:ANDROID_HOME)) {
        $sdkFallback = "C:\Users\prate\AppData\Local\Android\Sdk"
        if (Test-Path $sdkFallback) { $env:ANDROID_HOME = $sdkFallback }
    }
}

function Assert-XmlKeyParity {
    param([string]$EnPath, [string]$HiPath, [string]$ElementTag)
    if (-not (Test-Path $EnPath) -or -not (Test-Path $HiPath)) {
        throw "Missing localization file: $EnPath or $HiPath"
    }
    [xml]$enXml = Get-Content -Path $EnPath -Encoding UTF8
    [xml]$hiXml = Get-Content -Path $HiPath -Encoding UTF8
    $enKeys = @($enXml.resources.SelectNodes($ElementTag) | ForEach-Object { $_.name } | Sort-Object)
    $hiKeys = @($hiXml.resources.SelectNodes($ElementTag) | ForEach-Object { $_.name } | Sort-Object)
    $diff = Compare-Object -ReferenceObject $enKeys -DifferenceObject $hiKeys
    if ($diff) {
        throw "Key mismatch between $EnPath and $HiPath ($ElementTag): $($diff | Out-String)"
    }
    Write-Host "PASS: $ElementTag parity ($($enKeys.Count) keys) between $EnPath and $HiPath"
}

function Assert-BackupRules {
    $fullBackup = Join-Path $RepoRoot "app\src\main\res\xml\full_backup_content.xml"
    $dataExtract = Join-Path $RepoRoot "app\src\main\res\xml\data_extraction_rules.xml"
    foreach ($path in @($fullBackup, $dataExtract)) {
        if (-not (Test-Path $path)) { throw "Missing backup rules file: $path" }
        [xml]$xmlDoc = Get-Content -Path $path -Encoding UTF8
        $includes = @($xmlDoc.SelectNodes("//include"))
        $hasDatastore = @($includes | Where-Object { $_.domain -eq "file" -and $_.path -eq "datastore/" }).Count -gt 0
        if (-not $hasDatastore) {
            throw "Backup file $path must allowlist domain='file' path='datastore/'"
        }
        $badIncludes = @($includes | Where-Object { $_.domain -in @("sharedpref", "database") })
        if ($badIncludes.Count -gt 0) {
            throw "Backup file $path must not allowlist sharedpref/database tokens"
        }
    }
    Write-Host "PASS: Backup rules exclude tokens and allowlist datastore/ only"
}

function Assert-FontAndLicenses {
    $required = @(
        "core\designsystem\src\main\res\font\fredoka.ttf",
        "core\designsystem\src\main\res\font\inter.ttf",
        "docs\licenses\Fredoka-OFL.txt",
        "docs\licenses\Inter-OFL.txt",
        "docs\decisions.md"
    )
    foreach ($rel in $required) {
        $full = Join-Path $RepoRoot $rel
        if (-not (Test-Path $full) -or (Get-Item $full).Length -eq 0) {
            throw "Missing or empty license/font artifact: $rel"
        }
    }
    $decisions = Get-Content -Path (Join-Path $RepoRoot "docs\decisions.md") -Raw -Encoding UTF8
    if ($decisions -notmatch "SIL OFL" -or $decisions -notmatch "Apache 2\.0") {
        throw "docs/decisions.md must record SIL OFL font and Apache 2.0 icon licenses"
    }
    Write-Host "PASS: SIL OFL fonts and icon licenses verified"
}

function Test-SecretsInDirectory {
    param([string]$TargetDir, [string[]]$ExcludeDirs = @("build", ".gradle", ".git", "e2e-tests"))
    $patterns = @(
        "AKIA[0-9A-Z]{16}",
        "-----BEGIN (RSA |EC |DSA )?PRIVATE KEY-----",
        '"type"\s*:\s*"service_account"',
        '"private_key"\s*:\s*"-----BEGIN'
    )
    $files = @(Get-ChildItem -Path $TargetDir -Recurse -File -ErrorAction SilentlyContinue | Where-Object {
        $full = $_.FullName
        $skip = $false
        foreach ($ex in $ExcludeDirs) {
            if ($full -match [regex]::Escape("\$ex\")) { $skip = $true; break }
        }
        -not $skip
    })
    foreach ($file in $files) {
        if ($file.Extension -in @(".kt", ".java", ".xml", ".json", ".properties", ".yml", ".yaml", ".txt", ".pro", ".dex")) {
            $content = Get-Content -Path $file.FullName -Raw -ErrorAction SilentlyContinue
            if ($null -ne $content) {
                foreach ($pat in $patterns) {
                    if ($content -match $pat) {
                        throw "Potential embedded secret matching '$pat' in $($file.FullName)"
                    }
                }
            }
        }
    }
}

$tmpDir = Join-Path $RepoRoot "e2e-tests\build\e2e-tmp"
try {
    Set-EnvDefaults
    $drive = (Get-Item $RepoRoot).PSDrive.Name
    $freeGb = [math]::Round((Get-PSDrive -Name $drive).Free / 1GB, 2)

    if (-not $SkipBuild) {
        if ($freeGb -lt 4.0) {
            Write-Host "BLOCKED_ENV: Free disk $freeGb GB < 4.0 GB required for release build"
            exit 0
        }
        & .\gradlew.bat verifyModuleBoundaries :app:lintRelease :app:assembleRelease :app:bundleRelease --max-workers=4 "-Dorg.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=512m" --no-daemon
        if ($LASTEXITCODE -ne 0) {
            throw "Release Gradle build failed with exit code $LASTEXITCODE"
        }
    }

    Assert-XmlKeyParity -EnPath (Join-Path $RepoRoot "app\src\main\res\values\strings.xml") -HiPath (Join-Path $RepoRoot "app\src\main\res\values-hi\strings.xml") -ElementTag "string"
    Assert-XmlKeyParity -EnPath (Join-Path $RepoRoot "app\src\main\res\values\plurals.xml") -HiPath (Join-Path $RepoRoot "app\src\main\res\values-hi\plurals.xml") -ElementTag "plurals"
    Assert-BackupRules
    Assert-FontAndLicenses
    Test-SecretsInDirectory -TargetDir $RepoRoot
    Write-Host "PASS: Source repository secret scan clean"

    $maxBytes = 26214400 # 25 MB
    $apks = @(Get-ChildItem -Path (Join-Path $RepoRoot "app\build\outputs\apk\release") -Filter "*.apk" -ErrorAction SilentlyContinue)
    $aabs = @(Get-ChildItem -Path (Join-Path $RepoRoot "app\build\outputs\bundle\release") -Filter "*.aab" -ErrorAction SilentlyContinue)

    if (-not $SkipBuild -and ($apks.Count -eq 0 -or $aabs.Count -eq 0)) {
        throw "Release APK or AAB not found after release build"
    }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archiveSecretPatterns = @(
        "AKIA[0-9A-Z]{16}",
        "-----BEGIN (RSA |EC |DSA )?PRIVATE KEY-----",
        '"type"\s*:\s*"service_account"',
        '"private_key"\s*:\s*"-----BEGIN'
    )
    $scanExts = @(".kt", ".java", ".xml", ".json", ".properties", ".yml", ".yaml", ".txt", ".pro", ".dex")
    foreach ($artifact in ($apks + $aabs)) {
        if ($artifact.Length -ge $maxBytes) {
            throw "Release artifact $($artifact.Name) size $($artifact.Length) bytes exceeds 25 MB ($maxBytes bytes)"
        }
        Write-Host "PASS: $($artifact.Name) size = $([math]::Round($artifact.Length / 1MB, 2)) MB (< 25 MB)"
        $zip = [System.IO.Compression.ZipFile]::OpenRead($artifact.FullName)
        try {
            $expectedProfPaths = if ($artifact.Extension -eq ".aab") {
                @("BUNDLE-METADATA/com.android.tools.build.profiles/baseline.prof", "base/assets/dexopt/baseline.prof")
            } else {
                @("assets/dexopt/baseline.prof")
            }
            $matchedProf = $zip.Entries | Where-Object { $_.FullName -in $expectedProfPaths -and $_.Length -gt 0 } | Select-Object -First 1
            if ($null -eq $matchedProf) {
                throw "Release artifact $($artifact.Name) is missing non-empty baseline.prof (checked: $($expectedProfPaths -join ', '))"
            }
            Write-Host "PASS: Verified $($matchedProf.FullName) ($($matchedProf.Length) bytes) in $($artifact.Name)"
            foreach ($entry in $zip.Entries) {
                $ext = [System.IO.Path]::GetExtension($entry.Name).ToLowerInvariant()
                if ($ext -in $scanExts -and $entry.Length -gt 0) {
                    $stream = $entry.Open()
                    $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8, $true)
                    try {
                        $content = $reader.ReadToEnd()
                    } finally {
                        $reader.Dispose()
                        $stream.Dispose()
                    }
                    foreach ($pat in $archiveSecretPatterns) {
                        if ($content -match $pat) {
                            throw "Potential embedded secret matching '$pat' in $($artifact.Name)!$($entry.FullName)"
                        }
                    }
                }
            }
        } finally {
            $zip.Dispose()
        }
        Write-Host "PASS: Unpacked secret scan clean for $($artifact.Name)"
    }
    if ($SkipBuild -and $apks.Count -eq 0 -and $aabs.Count -eq 0) {
        Write-Host "NOT_RUN: Release APK/AAB size & archive scan skipped (-SkipBuild and no built release artifacts)"
    }
    exit 0
} finally {
    if (Test-Path $tmpDir) { Remove-Item -Recurse -Force $tmpDir }
    Pop-Location
}
