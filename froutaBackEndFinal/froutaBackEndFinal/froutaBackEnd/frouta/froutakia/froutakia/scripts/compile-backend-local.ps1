$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$SourceDir = Join-Path $ProjectRoot "src"
$TargetDir = Join-Path $ProjectRoot "target\classes"
$SourcesFile = Join-Path $ProjectRoot "target\sources-local.txt"
$JsonJar = Join-Path $ProjectRoot "json-20240303.jar"

if (-not (Get-Command "javac" -ErrorAction SilentlyContinue)) {
    throw "javac was not found. Install a JDK and make sure javac is available in PATH."
}

if (-not (Test-Path $JsonJar)) {
    throw "Missing dependency jar: $JsonJar"
}

New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $SourcesFile) | Out-Null

Get-ChildItem -Path $SourceDir -Recurse -Filter "*.java" |
    ForEach-Object { $_.FullName } |
    Set-Content -Path $SourcesFile -Encoding UTF8

Write-Host "Compiling backend sources..."
javac -encoding UTF-8 -cp $JsonJar -d $TargetDir "@$SourcesFile"
Write-Host "Backend compiled to $TargetDir"
