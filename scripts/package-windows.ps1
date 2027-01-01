[CmdletBinding()]
param(
    [string]$Version = "0.1.0",
    [ValidateSet("exe", "msi", "all")]
    [string]$Format = "exe"
)

$ErrorActionPreference = "Stop"

if (-not ($IsWindows -or $env:OS -eq "Windows_NT")) {
    throw "Este script gera instalador Windows e precisa rodar no Windows."
}

if ($Version.StartsWith("v")) { $Version = $Version.Substring(1) }
if ($Version -notmatch '^\d+\.\d+\.\d+$') {
    throw "Versao invalida '$Version'. Use formato numerico x.y.z (ex: 0.1.0)."
}

$repoRoot = Split-Path -Parent $PSScriptRoot

$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome "bin\jpackage.exe"))) {
    $roots = @("C:\Program Files\Eclipse Adoptium", "C:\Program Files\Java", "C:\Program Files\Microsoft", "C:\Program Files\Zulu")
    $found = foreach ($r in $roots) {
        Get-ChildItem $r -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -like "jdk-21*" } |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\jpackage.exe") }
    }
    $javaHome = ($found | Select-Object -First 1).FullName
}
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome "bin\jpackage.exe"))) {
    throw "JDK 21 completo (com jpackage.exe) nao encontrado. Instale Temurin 21 e aponte JAVA_HOME."
}
$env:JAVA_HOME = $javaHome
$env:PATH = "$javaHome\bin;$env:PATH"
Write-Host "Java: $(& "$javaHome\bin\java.exe" -version 2>&1 | Select-Object -First 1)"

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw "Maven (mvn) nao encontrado no PATH. Instale Maven 3.9+ ou use o GitHub Actions."
}

if ($Format -in @("exe", "msi", "all")) {
    $wixDirs = @(
        "${env:ProgramFiles(x86)}\WiX Toolset v3.11\bin",
        "${env:ProgramFiles(x86)}\WiX Toolset v3.14\bin"
    )
    if ($env:WIX) { $wixDirs += (Join-Path $env:WIX "bin") }
    $wixBin = $wixDirs | Where-Object { Test-Path (Join-Path $_ "candle.exe") } | Select-Object -First 1
    if (-not $wixBin) {
        $cmd = Get-Command candle.exe -ErrorAction SilentlyContinue
        if ($cmd) { $wixBin = Split-Path $cmd.Source }
    }
    if (-not $wixBin) {
        throw "WiX 3.x (candle.exe) nao encontrado. Instale WiX Toolset 3.11+ (winget install --id WiXToolset.WiXToolset -e) e reabra o terminal."
    }
    $env:PATH = "$wixBin;$env:PATH"
    Write-Host "WiX: $wixBin"
}

Push-Location $repoRoot
try {
    Write-Host "[1/3] Instalando core no mavenLocal com perfil stable..."
    mvn -B -P stable "-DskipTests" install
    if ($LASTEXITCODE -ne 0) { throw "Build do core falhou (exit $LASTEXITCODE)" }

    Push-Location (Join-Path $repoRoot "desktop")
    try {
        $packageFormats = switch ($Format) {
            "exe"  { "exe" }
            "msi"  { "msi" }
            "all"  { "exe,msi" }
        }
        Write-Host "[2/3] Gerando pacotes desktop ($Format, versao $Version)..."
        & ".\gradlew.bat" --no-daemon packageDistributionForCurrentOS createDistributable "-PkairuVersion=$Version" "-PpackageFormats=$packageFormats" --console=plain
        if ($LASTEXITCODE -ne 0) { throw "Gradle packaging falhou (exit $LASTEXITCODE)" }
    } finally {
        Pop-Location
    }

    Write-Host "[3/3] Reunindo artefatos em dist\windows..."
    $outDir = Join-Path $repoRoot "dist\windows"
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null

    if ($Format -in @("exe", "all")) {
        Copy-Item (Join-Path $repoRoot "desktop\build\compose\binaries\main\exe\*.exe") -Destination $outDir -Force
    }
    if ($Format -in @("msi", "all")) {
        Copy-Item (Join-Path $repoRoot "desktop\build\compose\binaries\main\msi\*.msi") -Destination $outDir -Force
    }

    $appDir = Join-Path $repoRoot "desktop\build\compose\binaries\main\app\PO4"
    if (Test-Path (Join-Path $appDir "PO4.exe")) {
        Compress-Archive -Path $appDir -DestinationPath (Join-Path $outDir "PO4-$Version-portable-win-x64.zip") -Force
    }

    Get-ChildItem $outDir | Format-Table Name, Length -AutoSize
} finally {
    Pop-Location
}
