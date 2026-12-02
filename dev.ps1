[CmdletBinding()]
param(
    [switch]$Watch,
    [switch]$Logcat,
    [int]$Port = 16384,
    [string]$Serial = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch {
    # Ignore if console handle is not attached
}

$ProjectRoot = $PSScriptRoot
$AndroidDir = Join-Path $ProjectRoot "android"
$GradlewPath = Join-Path $AndroidDir "gradlew.bat"
$LocalPropsPath = Join-Path $AndroidDir "local.properties"
$PackageName = "com.example.mytimetable"
$MainActivity = "com.example.mytimetable/.MainActivity"

function Write-Info([string]$Message) {
    Write-Host "[INFO] $Message" -ForegroundColor Cyan
}

function Write-Ok([string]$Message) {
    Write-Host "[OK]   $Message" -ForegroundColor Green
}

function Write-Warn([string]$Message) {
    Write-Host "[WARN] $Message" -ForegroundColor Yellow
}

function Write-Err([string]$Message) {
    Write-Host "[ERR]  $Message" -ForegroundColor Red
}

function Find-AdbPath {
    $adbCmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($adbCmd -and $adbCmd.Source) {
        return $adbCmd.Source
    }

    if (Test-Path $LocalPropsPath) {
        $lines = Get-Content -Path $LocalPropsPath -Encoding UTF8
        foreach ($line in $lines) {
            if ($line -match '^\s*sdk\.dir\s*=\s*(.+)$') {
                $rawSdk = $Matches[1].Trim()
                # Unescape Java .properties formatting (e.g. C\:\\Users\\...)
                $sdkDir = $rawSdk -replace '\\\\', '\' -replace '\\:', ':'
                $candidate = Join-Path $sdkDir "platform-tools\adb.exe"
                if (Test-Path $candidate) {
                    return $candidate
                }
            }
        }
    }

    foreach ($envName in @("ANDROID_HOME", "ANDROID_SDK_ROOT")) {
        $envVal = [Environment]::GetEnvironmentVariable($envName)
        if (-not [string]::IsNullOrWhiteSpace($envVal)) {
            $candidate = Join-Path $envVal "platform-tools\adb.exe"
            if (Test-Path $candidate) {
                return $candidate
            }
        }
    }

    throw "Khong tim thay adb. Hay them Android platform-tools vao PATH hoac cau hinh sdk.dir trong android/local.properties."
}

function Get-ConnectedDevices([string]$AdbPath) {
    $output = & $AdbPath devices 2>&1
    $devices = @()
    foreach ($line in $output) {
        $text = "$line".Trim()
        if ($text -match '^(\S+)\s+device$') {
            $devices += $Matches[1]
        }
    }
    return $devices
}

function Resolve-TargetDevice([string]$AdbPath, [string]$RequestedSerial, [int]$MuMuPort) {
    $mumuTarget = "127.0.0.1:$MuMuPort"

    if (-not [string]::IsNullOrWhiteSpace($RequestedSerial)) {
        $connected = @(Get-ConnectedDevices -AdbPath $AdbPath)
        if (($connected -notcontains $RequestedSerial) -and ($RequestedSerial -match '^\d{1,3}(\.\d{1,3}){3}:\d+$')) {
            Write-Info "Dang ket noi toi thiet bi $RequestedSerial..."
            & $AdbPath connect $RequestedSerial | Out-Null
            $connected = @(Get-ConnectedDevices -AdbPath $AdbPath)
        }
        if ($connected -notcontains $RequestedSerial) {
            throw "Thiet bi '$RequestedSerial' chua ket noi hoac dang offline. Kiem tra lai bang 'adb devices'."
        }
        return $RequestedSerial
    }

    $connected = @(Get-ConnectedDevices -AdbPath $AdbPath)

    if ($connected -contains $mumuTarget) {
        return $mumuTarget
    }

    if ($connected.Count -eq 1) {
        Write-Info "Tu dong su dung thiet bi dang ket noi: $($connected[0])"
        return $connected[0]
    }

    Write-Info "Dang ket noi MuMu Player tai $mumuTarget..."
    $connectOut = & $AdbPath connect $mumuTarget 2>&1
    if ($connectOut) {
        Write-Host ($connectOut -join [Environment]::NewLine) -ForegroundColor DarkGray
    }

    $connected = @(Get-ConnectedDevices -AdbPath $AdbPath)
    if ($connected -contains $mumuTarget) {
        Write-Ok "Da ket noi MuMu Player ($mumuTarget)."
        return $mumuTarget
    }

    if ($connected.Count -eq 1) {
        Write-Info "Su dung thiet bi kha dung: $($connected[0])"
        return $connected[0]
    }

    if ($connected.Count -gt 1) {
        throw "Phat hien nhieu thiet bi ($($connected -join ', ')). Hay chi dinh thiet bi bang -Serial <id>."
    }

    throw "Khong co thiet bi Android nao ket noi. Hay mo MuMu Player (port $MuMuPort) roi thu lai."
}

function Invoke-BuildAndLaunch([string]$AdbPath, [string]$TargetSerial) {
    if (-not (Test-Path $GradlewPath)) {
        throw "Khong tim thay $GradlewPath."
    }

    $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    Write-Info "Dang build va cai dat debug APK len $TargetSerial..."

    $prevAndroidSerial = $env:ANDROID_SERIAL
    $env:ANDROID_SERIAL = $TargetSerial
    $buildExitCode = 0

    Push-Location $AndroidDir
    try {
        & $GradlewPath installDebug
        $buildExitCode = $LASTEXITCODE
    } finally {
        Pop-Location
        if ($null -eq $prevAndroidSerial) {
            Remove-Item Env:ANDROID_SERIAL -ErrorAction SilentlyContinue
        } else {
            $env:ANDROID_SERIAL = $prevAndroidSerial
        }
    }

    if ($buildExitCode -ne 0) {
        $stopwatch.Stop()
        Write-Err "Build hoac cai dat that bai (exit code: $buildExitCode) sau $([Math]::Round($stopwatch.Elapsed.TotalSeconds, 1))s."
        return $false
    }

    Write-Info "Dang khoi dong $MainActivity tren $TargetSerial..."
    & $AdbPath -s $TargetSerial shell am start -S -n $MainActivity
    if ($LASTEXITCODE -ne 0) {
        $stopwatch.Stop()
        Write-Err "Khong the khoi dong ung dung $MainActivity."
        return $false
    }

    $stopwatch.Stop()
    Write-Ok "Hoan tat build, cai dat va mo app trong $([Math]::Round($stopwatch.Elapsed.TotalSeconds, 1))s."
    return $true
}

function Start-AppLogcat([string]$AdbPath, [string]$TargetSerial) {
    Start-Sleep -Milliseconds 800

    $appPid = (& $AdbPath -s $TargetSerial shell pidof -s $PackageName 2>$null)
    if ($appPid) {
        $appPid = "$appPid".Trim()
    }
    if (-not ($appPid -match '^\d+$')) {
        $rawPid = (& $AdbPath -s $TargetSerial shell pidof $PackageName 2>$null)
        if ($rawPid) {
            $appPid = ("$rawPid".Trim() -split '\s+')[0]
        }
    }

    if ($appPid -match '^\d+$') {
        Write-Info "Dang theo doi logcat cua $PackageName (PID: $appPid). Nhan Ctrl+C de dung."
        & $AdbPath -s $TargetSerial logcat --pid=$appPid
    } else {
        Write-Warn "Khong lay duoc PID cua $PackageName. Chuyen sang loc log loi (*:E). Nhan Ctrl+C de dung."
        & $AdbPath -s $TargetSerial logcat *:E
    }
}

function Start-WatchMode([string]$AdbPath, [string]$RequestedSerial, [int]$MuMuPort) {
    $srcPath = Join-Path $AndroidDir "app\src"
    $appDir = Join-Path $AndroidDir "app"
    $debounceSeconds = 1.5

    if (-not (Test-Path $srcPath)) {
        throw "Khong tim thay thu muc nguon: $srcPath"
    }

    $state = [hashtable]::Synchronized(@{
        Pending   = $false
        LastEvent = [DateTime]::MinValue
        LastFile  = ""
    })

    $notifyFilters = [System.IO.NotifyFilters]::FileName -bor
                     [System.IO.NotifyFilters]::LastWrite -bor
                     [System.IO.NotifyFilters]::Size

    $srcWatcher = New-Object System.IO.FileSystemWatcher
    $srcWatcher.Path = $srcPath
    $srcWatcher.Filter = "*.*"
    $srcWatcher.IncludeSubdirectories = $true
    $srcWatcher.NotifyFilter = $notifyFilters

    $gradleWatcher = New-Object System.IO.FileSystemWatcher
    $gradleWatcher.Path = $appDir
    $gradleWatcher.Filter = "build.gradle"
    $gradleWatcher.IncludeSubdirectories = $false
    $gradleWatcher.NotifyFilter = $notifyFilters

    $srcAction = {
        $path = $Event.SourceEventArgs.FullPath
        $ext = [System.IO.Path]::GetExtension($path).ToLowerInvariant()
        if ($ext -in @(".java", ".xml", ".gradle")) {
            $s = $Event.MessageData
            $s.Pending = $true
            $s.LastEvent = [DateTime]::UtcNow
            $s.LastFile = $path
        }
    }

    $gradleAction = {
        $s = $Event.MessageData
        $s.Pending = $true
        $s.LastEvent = [DateTime]::UtcNow
        $s.LastFile = $Event.SourceEventArgs.FullPath
    }

    $subscriptions = @()
    try {
        foreach ($evtName in @("Changed", "Created", "Renamed", "Deleted")) {
            $subscriptions += Register-ObjectEvent -InputObject $srcWatcher -EventName $evtName -Action $srcAction -MessageData $state
            $subscriptions += Register-ObjectEvent -InputObject $gradleWatcher -EventName $evtName -Action $gradleAction -MessageData $state
        }

        $srcWatcher.EnableRaisingEvents = $true
        $gradleWatcher.EnableRaisingEvents = $true

        Write-Ok "Che do Watch da bat: dang theo doi android\app\src (*.java, *.xml, *.gradle) va android\app\build.gradle."
        Write-Info "Luu file de tu dong build + cai dat + khoi dong lai app. Nhan Ctrl+C de dung."

        while ($true) {
            Start-Sleep -Milliseconds 200
            if ($state.Pending) {
                $elapsed = ([DateTime]::UtcNow - $state.LastEvent).TotalSeconds
                if ($elapsed -ge $debounceSeconds) {
                    $changedFile = $state.LastFile
                    $state.Pending = $false

                    $relPath = $changedFile
                    if ($changedFile -and $changedFile.StartsWith($ProjectRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
                        $relPath = $changedFile.Substring($ProjectRoot.Length).TrimStart('\', '/')
                    }

                    $timestamp = Get-Date -Format "HH:mm:ss"
                    Write-Host ""
                    Write-Info "[$timestamp] Phat hien thay doi: $relPath"
                    try {
                        $target = Resolve-TargetDevice -AdbPath $AdbPath -RequestedSerial $RequestedSerial -MuMuPort $MuMuPort
                        [void](Invoke-BuildAndLaunch -AdbPath $AdbPath -TargetSerial $target)
                    } catch {
                        Write-Err $_.Exception.Message
                    }
                    Write-Info "Dang cho thay doi tiep theo... (Ctrl+C de thoat)"
                }
            }
        }
    } finally {
        Write-Host ""
        Write-Info "Dang dung che do Watch va don dep tai nguyen..."
        $srcWatcher.EnableRaisingEvents = $false
        $gradleWatcher.EnableRaisingEvents = $false
        foreach ($sub in $subscriptions) {
            if ($sub) {
                Unregister-Event -SubscriptionId $sub.Id -ErrorAction SilentlyContinue
                Remove-Job -Id $sub.Id -Force -ErrorAction SilentlyContinue
            }
        }
        $srcWatcher.Dispose()
        $gradleWatcher.Dispose()
        Write-Ok "Da dung Watch mode an toan."
    }
}

# --- Main ---
$adb = Find-AdbPath
Write-Info "Su dung adb: $adb"

$targetDevice = Resolve-TargetDevice -AdbPath $adb -RequestedSerial $Serial -MuMuPort $Port
Write-Info "Thiet bi muc tieu: $targetDevice"

$launched = Invoke-BuildAndLaunch -AdbPath $adb -TargetSerial $targetDevice

if ($Watch) {
    Start-WatchMode -AdbPath $adb -RequestedSerial $Serial -MuMuPort $Port
} elseif ($Logcat) {
    if (-not $launched) {
        Write-Warn "Build/launch that bai, van thu mo logcat..."
    }
    Start-AppLogcat -AdbPath $adb -TargetSerial $targetDevice
}
