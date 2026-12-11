$ErrorActionPreference = 'Stop'

$GradleVersion = '8.14.3'
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$BootstrapRoot = Join-Path $env:USERPROFILE ".gradle\biomertp-bootstrap\gradle-$GradleVersion"
$GradleHome = Join-Path $BootstrapRoot "gradle-$GradleVersion"
$GradleExe = Join-Path $GradleHome 'bin\gradle.bat'

Write-Host '=== BiomeRTP build ===' -ForegroundColor Cyan

try {
    $javaVersionOutput = (& java -version 2>&1 | Out-String)
} catch {
    Write-Host 'Java was not found. Install a Java 21 JDK and add it to PATH.' -ForegroundColor Red
    exit 1
}

if ($javaVersionOutput -notmatch 'version "21([.]|"|-)') {
    Write-Host 'Java 21 is required. Install a Java 21 JDK, set JAVA_HOME, and try again.' -ForegroundColor Red
    Write-Host $javaVersionOutput
    exit 1
}

$InstalledGradle = Get-Command gradle -ErrorAction SilentlyContinue
if ($InstalledGradle) {
    Write-Host 'Using the Gradle installation found on PATH.' -ForegroundColor Green
    Push-Location $ProjectRoot
    try {
        & $InstalledGradle.Source clean build
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
} else {
    if (-not (Test-Path $GradleExe)) {
        New-Item -ItemType Directory -Force -Path $BootstrapRoot | Out-Null
        $ZipPath = Join-Path $BootstrapRoot "gradle-$GradleVersion-bin.zip"
        $DownloadUrl = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"

        Write-Host "Gradle was not installed. Downloading Gradle $GradleVersion..." -ForegroundColor Yellow
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -Uri $DownloadUrl -OutFile $ZipPath
        Expand-Archive -LiteralPath $ZipPath -DestinationPath $BootstrapRoot -Force
    }

    if (-not (Test-Path $GradleExe)) {
        Write-Host 'Gradle bootstrap failed: gradle.bat was not found after extraction.' -ForegroundColor Red
        exit 1
    }

    Push-Location $ProjectRoot
    try {
        & $GradleExe clean build
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
}

$JarPath = Join-Path $ProjectRoot 'build\libs\BiomeRTP-1.1.1.jar'
if (Test-Path $JarPath) {
    Write-Host ''
    Write-Host 'BUILD SUCCESSFUL' -ForegroundColor Green
    Write-Host "JAR: $JarPath" -ForegroundColor Green
} else {
    Write-Host 'Build command finished, but the expected JAR was not found.' -ForegroundColor Red
    exit 1
}
