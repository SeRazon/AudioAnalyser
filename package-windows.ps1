$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectRoot

function Resolve-Tool {
    param([string]$Name, [string[]]$Fallbacks)
    $cmd = Get-Command $Name -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($candidate in $Fallbacks) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    throw "Required tool '$Name' was not found on PATH."
}

$MvnExe = Resolve-Tool -Name "mvn" -Fallbacks @(
    "$env:USERPROFILE\scoop\apps\maven\current\bin\mvn.cmd",
    "C:\ProgramData\chocolatey\bin\mvn.cmd"
)
$JpackageExe = Resolve-Tool -Name "jpackage" -Fallbacks @(
    $(if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\jpackage.exe" }),
    "$env:USERPROFILE\scoop\apps\temurin25-jdk\current\bin\jpackage.exe"
)

$DistDir = Join-Path $ProjectRoot "dist"
$AppImageDir = Join-Path $DistDir "AudioAnalyser"
$ExePath = Join-Path $AppImageDir "AudioAnalyser.exe"

if (Test-Path $ExePath) {
    $running = Get-Process -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $ExePath }
    if ($running) {
        throw "AudioAnalyser.exe is currently running (PID $($running.Id -join ', ')). Please close the app window first and re-run this script."
    }
}

Write-Host "[1/3] Building JAR and collecting runtime dependencies..."
$InputDir = Join-Path $ProjectRoot "target\jpackage-input"
if (Test-Path $InputDir) {
    Remove-Item $InputDir -Recurse -Force
}
& $MvnExe package -DskipTests
if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed with exit code $LASTEXITCODE"
}

$MainJar = Get-ChildItem (Join-Path $ProjectRoot "target") -Filter "audio-analyser-*.jar" |
    Where-Object { $_.Name -notlike "original-*" } |
    Select-Object -First 1

if (-not $MainJar) {
    throw "Built main JAR not found in target\"
}
Copy-Item $MainJar.FullName -Destination $InputDir -Force

if (Test-Path $AppImageDir) {
    Remove-Item $AppImageDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

Write-Host "[2/3] Packaging standalone app-image via jpackage..."
& $JpackageExe `
    --type app-image `
    --name "AudioAnalyser" `
    --app-version "1.0.0" `
    --vendor "AudioAnalyser" `
    --description "Audio Spectrum & Timeline Marker Editor" `
    --input $InputDir `
    --main-jar $MainJar.Name `
    --main-class "dev.serazon.audioanalyser.Launcher" `
    --dest $DistDir `
    --add-modules "java.base,java.desktop,java.logging,java.scripting,java.xml,jdk.unsupported" `
    --java-options "--enable-native-access=ALL-UNNAMED" `
    --java-options "-Dfile.encoding=UTF-8"

if ($LASTEXITCODE -ne 0) {
    throw "jpackage failed with exit code $LASTEXITCODE"
}

if (-not (Test-Path $ExePath)) {
    throw "Expected executable not found: $ExePath"
}

Write-Host "[3/3] Done! Portable app-image created at:"
Write-Host "  $AppImageDir"
Write-Host "Executable:"
Write-Host "  $ExePath"
