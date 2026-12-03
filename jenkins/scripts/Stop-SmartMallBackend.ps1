[CmdletBinding()]
param(
    [string]$PidFile = 'smartmall-backend.pid'
)

$pidPath = [IO.Path]::GetFullPath($PidFile)
if (-not (Test-Path -LiteralPath $pidPath -PathType Leaf)) {
    Write-Host "No SmartMall PID file found at $pidPath."
    exit 0
}

$processId = (Get-Content -LiteralPath $pidPath -Raw).Trim()
if ($processId -match '^\d+$') {
    Stop-Process -Id ([int]$processId) -Force -ErrorAction SilentlyContinue
    Write-Host "Stopped SmartMall backend process $processId."
}
Remove-Item -LiteralPath $pidPath -Force -ErrorAction SilentlyContinue
