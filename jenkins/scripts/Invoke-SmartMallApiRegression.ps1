[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$BackendEnvFile,
    [Parameter(Mandatory = $true)][string]$TestEnvFile,
    [Parameter(Mandatory = $true)][string]$JarPath,
    [Parameter(Mandatory = $true)][string]$PythonPath,
    [string]$PidFile = 'smartmall-backend.pid',
    [string]$StandardOutput = 'smartmall-backend.stdout.log',
    [string]$StandardError = 'smartmall-backend.stderr.log',
    [string]$ReportsDirectory = 'smartmall-test\reports',
    [int]$ServerPort = 18080,
    [string]$BaseUrl = 'http://localhost:18080',
    [int]$HealthTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\Import-DotEnv.ps1"

$resolvedJar = (Resolve-Path -LiteralPath $JarPath).Path
$resolvedPython = (Resolve-Path -LiteralPath $PythonPath).Path
$pidPath = [IO.Path]::GetFullPath($PidFile)
$stdoutPath = [IO.Path]::GetFullPath($StandardOutput)
$stderrPath = [IO.Path]::GetFullPath($StandardError)
$reportsPath = [IO.Path]::GetFullPath($ReportsDirectory)

foreach ($path in @($pidPath, $stdoutPath, $stderrPath)) {
    $parent = Split-Path -Parent $path
    if ($parent) {
        New-Item -ItemType Directory -Force -Path $parent | Out-Null
    }
}
New-Item -ItemType Directory -Force -Path $reportsPath | Out-Null

Import-DotEnv -Path $BackendEnvFile
$process = Start-Process `
    -FilePath 'java' `
    -ArgumentList @('-jar', $resolvedJar, "--server.port=$ServerPort") `
    -WorkingDirectory (Split-Path -Parent $resolvedJar) `
    -RedirectStandardOutput $stdoutPath `
    -RedirectStandardError $stderrPath `
    -WindowStyle Hidden `
    -PassThru

Set-Content -LiteralPath $pidPath -Value $process.Id -Encoding ASCII
$testExitCode = 1

try {
    $deadline = (Get-Date).AddSeconds($HealthTimeoutSeconds)
    $healthy = $false

    while ((Get-Date) -lt $deadline) {
        if ($process.HasExited) {
            $stderrTail = if (Test-Path -LiteralPath $stderrPath) {
                (Get-Content -LiteralPath $stderrPath -Tail 40) -join [Environment]::NewLine
            } else {
                '<no stderr log>'
            }
            throw "SmartMall backend exited before becoming healthy. stderr tail:`n$stderrTail"
        }

        try {
            $health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -TimeoutSec 5
            if ($health.status -eq 'UP') {
                $healthy = $true
                Write-Host "SmartMall backend is healthy at $BaseUrl (PID $($process.Id))."
                break
            }
        } catch {
            # The application may still be starting.
        }
        Start-Sleep -Seconds 2
    }

    if (-not $healthy) {
        throw "SmartMall backend did not become healthy within $HealthTimeoutSeconds seconds."
    }

    Import-DotEnv -Path $TestEnvFile
    $env:SMARTMALL_BASE_URL = $BaseUrl

    $junitReport = Join-Path $reportsPath 'api-regression.xml'
    $htmlReport = Join-Path $reportsPath 'api-regression.html'
    & $resolvedPython -m pytest 'smartmall-test\tests' -m 'not fault' -v `
        "--junitxml=$junitReport" `
        "--html=$htmlReport" `
        '--self-contained-html'
    $testExitCode = $LASTEXITCODE
} finally {
    if ($process -and -not $process.HasExited) {
        Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        Wait-Process -Id $process.Id -ErrorAction SilentlyContinue
    }
    Remove-Item -LiteralPath $pidPath -Force -ErrorAction SilentlyContinue
}

exit $testExitCode
