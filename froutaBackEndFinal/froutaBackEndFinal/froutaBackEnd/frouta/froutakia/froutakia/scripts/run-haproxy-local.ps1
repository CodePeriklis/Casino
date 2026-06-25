param(
    [ValidateSet("auto", "native", "docker")]
    [string] $Mode = "auto"
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ConfigDir = Join-Path $ProjectRoot "config"
$NativeConfig = Join-Path $ConfigDir "haproxy-local-native.cfg"
$DockerConfig = Join-Path $ConfigDir "haproxy-local-docker.cfg"

function Test-CommandExists {
    param([string] $Name)
    return $null -ne (Get-Command $Name -ErrorAction SilentlyContinue)
}

if ($Mode -eq "native" -or ($Mode -eq "auto" -and (Test-CommandExists "haproxy"))) {
    Write-Host "Starting native HAProxy with $NativeConfig"
    haproxy -f $NativeConfig -db
    exit $LASTEXITCODE
}

if ($Mode -eq "docker" -or ($Mode -eq "auto" -and (Test-CommandExists "docker"))) {
    $TempConfig = Join-Path $env:TEMP "frout-haproxy-local.cfg"
    Copy-Item -LiteralPath $DockerConfig -Destination $TempConfig -Force

    Write-Host "Starting Docker HAProxy with $DockerConfig"
    Write-Host "Copied Docker config to $TempConfig for a safer volume mount."

    docker run --rm --name frout-haproxy -p 4321:4321 -v "${TempConfig}:/usr/local/etc/haproxy/haproxy.cfg:ro" haproxy:2.9
    exit $LASTEXITCODE
}

Write-Host "Could not find haproxy or docker."
Write-Host "Install HAProxy and run: .\scripts\run-haproxy-local.ps1 -Mode native"
Write-Host "Or install Docker Desktop and run: .\scripts\run-haproxy-local.ps1 -Mode docker"
exit 1
