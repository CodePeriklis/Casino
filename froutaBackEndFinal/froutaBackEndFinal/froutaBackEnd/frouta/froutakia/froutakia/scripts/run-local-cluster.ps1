param(
    [int] $MasterCount = 3,
    [int] $WorkerCount = 3,
    [switch] $NoCompile,
    [switch] $StartHaproxy,
    [ValidateSet("auto", "native", "docker")]
    [string] $HaproxyMode = "auto"
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$RuntimeConfigPath = Join-Path $ProjectRoot "config\runtime-local.properties"
$TargetDir = Join-Path $ProjectRoot "target\classes"
$JsonJar = Join-Path $ProjectRoot "json-20240303.jar"
$Classpath = "$TargetDir;$JsonJar"

if (-not (Test-Path $RuntimeConfigPath)) {
    throw "Runtime config not found: $RuntimeConfigPath"
}

if (-not $NoCompile) {
    & (Join-Path $PSScriptRoot "compile-backend-local.ps1")
}

if (-not (Test-Path $TargetDir)) {
    throw "Compiled classes not found. Run scripts\compile-backend-local.ps1 first, or run without -NoCompile."
}

function Start-FroutJavaWindow {
    param(
        [string] $Title,
        [string] $MainClass,
        [string[]] $AppArgs = @()
    )

    $SafeProjectRoot = $ProjectRoot.Replace("'", "''")
    $SafeRuntimeConfig = $RuntimeConfigPath.Replace("'", "''")
    $SafeClasspath = $Classpath.Replace("'", "''")
    $JoinedArgs = ($AppArgs -join " ")

    $Command = "`$Host.UI.RawUI.WindowTitle = '$Title'; cd '$SafeProjectRoot'; java -Dfrout.runtime.config='$SafeRuntimeConfig' -cp '$SafeClasspath' $MainClass $JoinedArgs"

    Start-Process powershell -ArgumentList @(
        "-NoExit",
        "-ExecutionPolicy", "Bypass",
        "-Command", $Command
    ) | Out-Null
}

Write-Host "Starting SRG..."
Start-FroutJavaWindow -Title "Froutakia SRG" -MainClass "frout.RandomGeneratorServer"

Write-Host "Starting Reducer..."
Start-FroutJavaWindow -Title "Froutakia Reducer" -MainClass "frout.Reducer.ReducerServer"

for ($i = 0; $i -lt $WorkerCount; $i++) {
    Write-Host "Starting Worker $i..."
    Start-FroutJavaWindow -Title "Froutakia Worker $i" -MainClass "frout.Worker.WorkerServer" -AppArgs @([string]$i)
}

for ($i = 0; $i -lt $MasterCount; $i++) {
    Write-Host "Starting Master $i..."
    Start-FroutJavaWindow -Title "Froutakia Master $i" -MainClass "frout.Master.MasterServer" -AppArgs @([string]$i)
}

if ($StartHaproxy) {
    Write-Host "Starting HAProxy ($HaproxyMode)..."
    Start-Process powershell -ArgumentList @(
        "-NoExit",
        "-ExecutionPolicy", "Bypass",
        "-File", (Join-Path $PSScriptRoot "run-haproxy-local.ps1"),
        "-Mode", $HaproxyMode
    ) | Out-Null
}

Write-Host "Local cluster launch requested."
Write-Host "Client/Android entrypoint: MASTER_HOST=<your PC IP or 127.0.0.1/emulator alias>, MASTER_PORT=4321"
Write-Host "Masters should listen on 5001, 5002, 5003. HAProxy listens on 4321 when -StartHaproxy is used."