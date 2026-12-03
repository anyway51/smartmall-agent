[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$EnvFile,
    [Parameter(Mandatory = $true)][string]$JarPath,
    [string]$PidFile = 'smartmall-backend.pid',
    [string]$StandardOutput = 'smartmall-backend.stdout.log',
    [string]$StandardError = 'smartmall-backend.stderr.log',
    [int]$ServerPort = 8080,
    [string]$BaseUrl = '',
    [int]$HealthTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\Import-DotEnv.ps1"
Import-DotEnv -Path $EnvFile
if (-not $BaseUrl) {
    $BaseUrl = "http://localhost:$ServerPort"
}

$resolvedJar = (Resolve-Path -LiteralPath $JarPath).Path
$pidPath = [IO.Path]::GetFullPath($PidFile)
$stdoutPath = [IO.Path]::GetFullPath($StandardOutput)
$stderrPath = [IO.Path]::GetFullPath($StandardError)

# Jenkins Pipeline normally terminates descendant processes when a durable step
# finishes. A distinct cookie keeps the backend alive until the post action
# stops the exact PID recorded below.
[Environment]::SetEnvironmentVariable('JENKINS_NODE_COOKIE', 'smartmall-backend-process', 'Process')

foreach ($path in @($pidPath, $stdoutPath, $stderrPath)) {
    $parent = Split-Path -Parent $path
    if ($parent) {
        New-Item -ItemType Directory -Force -Path $parent | Out-Null
    }
}

$process = Start-Process `
    -FilePath 'java' `
    -ArgumentList @('-jar', $resolvedJar, "--server.port=$ServerPort") `
    -WorkingDirectory (Split-Path -Parent $resolvedJar) `
    -RedirectStandardOutput $stdoutPath `
    -RedirectStandardError $stderrPath `
    -WindowStyle Hidden `
    -PassThru

Set-Content -LiteralPath $pidPath -Value $process.Id -Encoding ASCII
$deadline = (Get-Date).AddSeconds($HealthTimeoutSeconds)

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
            Write-Host "SmartMall backend is healthy at $BaseUrl (PID $($process.Id))."
            exit 0
        }
    } catch {
        # The application may still be starting.
    }
    Start-Sleep -Seconds 2
}

Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
throw "SmartMall backend did not become healthy within $HealthTimeoutSeconds seconds."
