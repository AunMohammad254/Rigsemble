<#
.SYNOPSIS
    Builds Rigsemble and creates a folder you can copy to another Windows computer.

.DESCRIPTION
    1. Finds a JDK 25 or newer (JAVA_HOME first, then the registry and Program Files).
    2. Runs the tests and builds the jar. The script stops if a test fails.
    3. Uses jpackage to create target\dist\Rigsemble, which contains Rigsemble.exe and its own copy of Java.

    The whole target\dist\Rigsemble folder is the app. Copy the whole folder, not only the .exe.
    README.md, LICENSE and email.properties.example are copied into the Rigsemble folder too.
    Works in Windows PowerShell 5.1 and can be started from any folder:  powershell -File path\to\package.ps1

.PARAMETER FullRuntime
    Include every Java module instead of only the ones Rigsemble needs. The result is bigger, but this is the
    first thing to try if the smaller app ever fails to start on some computer.
#>
[CmdletBinding()]
param(
    [switch]$FullRuntime
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$root = $PSScriptRoot
$target = Join-Path $root 'target'
$dist = Join-Path $target 'dist'
$stage = Join-Path $target 'package-input'
$appFolder = Join-Path $dist 'Rigsemble'
$runtimeFolder = Join-Path $target 'package-runtime'
$minimumJava = 25

function Fail([string]$message) {
    throw "package.ps1: $message"
}

# Runs a program and stops the script if it reports a problem.
function Invoke-Tool([string]$what, [string]$program, [string[]]$arguments) {
    Write-Host "== $what"
    & $program @arguments
    if ($LASTEXITCODE -ne 0) {
        Fail "$what failed (exit code $LASTEXITCODE)."
    }
}

# Deletes a folder this script made, and nothing else: it must be inside this project's target folder.
function Remove-OwnFolder([string]$folder) {
    $full = [System.IO.Path]::GetFullPath($folder)
    $targetFull = [System.IO.Path]::GetFullPath($target).TrimEnd('\') + '\'
    if (-not $full.StartsWith($targetFull, [System.StringComparison]::OrdinalIgnoreCase) -or $full.Length -le $targetFull.Length) {
        Fail "Refusing to delete '$full' because it is not inside '$targetFull'."
    }
    if (Test-Path -LiteralPath $full) {
        Remove-LongTree $full
    }
}

# Deletes a folder and everything in it, even when a path inside is longer than the 260 characters that Remove-Item
# fails on. The "\\?\" prefix makes .NET skip that limit. Links and junctions are removed as links, never followed.
function Remove-LongTree([string]$folder) {
    $root = '\\?\' + $folder
    if (([IO.File]::GetAttributes($root) -band [IO.FileAttributes]::ReparsePoint) -ne 0) {
        [IO.Directory]::Delete($root)
        return
    }
    Clear-LongTree $root
    [IO.Directory]::Delete($root, $true)
}

# Makes every file writable and removes the links inside a folder, so that deleting the folder can't be refused.
function Clear-LongTree([string]$folder) {
    foreach ($entry in [IO.Directory]::GetFileSystemEntries($folder)) {
        $attributes = [IO.File]::GetAttributes($entry)
        $isFolder = ($attributes -band [IO.FileAttributes]::Directory) -ne 0
        if (($attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) {
            if ($isFolder) {
                [IO.Directory]::Delete($entry)
            } else {
                [IO.File]::SetAttributes($entry, [IO.FileAttributes]::Normal)
                [IO.File]::Delete($entry)
            }
        } elseif ($isFolder) {
            Clear-LongTree $entry
        } else {
            [IO.File]::SetAttributes($entry, [IO.FileAttributes]::Normal)
        }
    }
}

function Get-JdkMajor([string]$jdkHome) {
    $release = Join-Path $jdkHome 'release'
    if (-not (Test-Path -LiteralPath $release)) { return 0 }
    foreach ($line in Get-Content -LiteralPath $release) {
        if ($line -match '^JAVA_VERSION="(\d+)') { return [int]$Matches[1] }
    }
    return 0
}

function Test-Jdk([string]$jdkHome) {
    if ([string]::IsNullOrWhiteSpace($jdkHome)) { return $false }
    foreach ($tool in 'java.exe', 'jpackage.exe', 'jlink.exe', 'jdeps.exe') {
        if (-not (Test-Path -LiteralPath (Join-Path $jdkHome "bin\$tool"))) { return $false }
    }
    return (Get-JdkMajor $jdkHome) -ge $minimumJava
}

function Find-Jdk {
    if (Test-Jdk $env:JAVA_HOME) { return $env:JAVA_HOME }
    $candidates = @()
    # The Windows installers of most JDKs record where they went.
    foreach ($key in 'HKLM:\SOFTWARE\JavaSoft\JDK', 'HKLM:\SOFTWARE\JavaSoft\JDK\*', 'HKLM:\SOFTWARE\Eclipse Adoptium\JDK\*\hotspot\MSI',
                     'HKLM:\SOFTWARE\Microsoft\JDK\*\hotspot\MSI', 'HKLM:\SOFTWARE\Amazon Corretto\*\*', 'HKLM:\SOFTWARE\Azul Systems\Zulu\*') {
        foreach ($item in Get-ItemProperty -Path $key -ErrorAction SilentlyContinue) {
            foreach ($name in 'JavaHome', 'Path', 'InstallationPath') {
                if ($item.PSObject.Properties.Name -contains $name) { $candidates += [string]$item.$name }
            }
        }
    }
    foreach ($programFiles in $env:ProgramFiles, $env:ProgramW6432) {
        if ([string]::IsNullOrWhiteSpace($programFiles)) { continue }
        foreach ($vendor in 'Eclipse Adoptium', 'Java', 'Microsoft', 'Amazon Corretto', 'Zulu', 'BellSoft') {
            $folder = Join-Path $programFiles $vendor
            if (Test-Path -LiteralPath $folder) {
                $candidates += (Get-ChildItem -LiteralPath $folder -Directory -ErrorAction SilentlyContinue |
                    Sort-Object Name -Descending | ForEach-Object { $_.FullName })
            }
        }
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if (Test-Jdk $candidate) { return $candidate }
    }
    return $null
}

# Where the app version comes from: pom.xml, without a "-SNAPSHOT" ending, because Windows wants numbers only.
function Get-AppVersion {
    $pom = [xml](Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw)
    $version = [string]$pom.project.version
    if ($version -notmatch '^(\d+(\.\d+){0,2})') { Fail "The version '$version' in pom.xml does not start with numbers like 1.2.3." }
    return $Matches[1]
}

$jdk = Find-Jdk
if (-not $jdk) {
    Fail ("No JDK $minimumJava or newer was found. Install one (for example Temurin from https://adoptium.net, " +
          "choose JDK $minimumJava, Windows x64, .msi) and run this script again. If it is installed in an unusual " +
          "place, set the JAVA_HOME environment variable to its folder first.")
}
$env:JAVA_HOME = $jdk
Write-Host "Using JDK: $jdk"
$jpackage = Join-Path $jdk 'bin\jpackage.exe'
$jlink = Join-Path $jdk 'bin\jlink.exe'
$jdeps = Join-Path $jdk 'bin\jdeps.exe'
$version = Get-AppVersion
Write-Host "Version: $version"

Push-Location -LiteralPath $root
try {
    # 1. Tests and the jar. A failing test stops everything here.
    Invoke-Tool 'Run the tests and build the jar' (Join-Path $root 'mvnw.cmd') @('-q', 'package')
    $pomVersion = ([xml](Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw)).project.version
    $appJar = "rigsemble-$pomVersion.jar"
    if (-not (Test-Path -LiteralPath (Join-Path $target $appJar))) { Fail "The build did not create target\$appJar." }

    # 2. The jar and every library it needs, in one folder.
    Remove-OwnFolder $stage
    Invoke-Tool 'Collect the libraries' (Join-Path $root 'mvnw.cmd') @('-q', 'org.apache.maven.plugins:maven-dependency-plugin:3.11.0:copy-dependencies',
        '-DincludeScope=runtime', "-DoutputDirectory=$stage")
    Copy-Item -LiteralPath (Join-Path $target $appJar) -Destination $stage

    # 3. Only the Java modules Rigsemble needs, unless -FullRuntime was given.
    Remove-OwnFolder $runtimeFolder
    $runtimeArguments = @()
    if (-not $FullRuntime) {
        Write-Host '== Find the Java modules the app needs'
        $classPath = (Get-ChildItem -LiteralPath $stage -Filter '*.jar' | ForEach-Object { $_.FullName }) -join ';'
        $found = & $jdeps --print-module-deps --ignore-missing-deps --multi-release $minimumJava --class-path $classPath (Join-Path $stage $appJar)
        if ($LASTEXITCODE -ne 0 -or -not $found) { Fail 'jdeps could not work out which Java modules are needed.' }
        # jdk.unsupported: JavaFX uses it. java.naming and java.security.jgss: the mail library may ask for them.
        # jdk.localedata is left out on purpose: the app only formats numbers for Locale.US.
        $modules = (($found -split ',') + 'jdk.unsupported', 'java.naming', 'java.security.jgss', 'java.logging', 'java.sql' |
            ForEach-Object { $_.Trim() } | Where-Object { $_ } | Select-Object -Unique) -join ','
        Write-Host "Modules: $modules"
        Invoke-Tool 'Create the trimmed Java runtime' $jlink @('--add-modules', $modules, '--strip-debug', '--no-header-files',
            '--no-man-pages', '--compress', 'zip-6', '--output', $runtimeFolder)
        $runtimeArguments = @('--runtime-image', $runtimeFolder)
    }

    # 4. The app folder. Only its own previous output is deleted.
    Remove-OwnFolder $appFolder
    New-Item -ItemType Directory -Force -Path $dist | Out-Null
    $arguments = @(
        '--type', 'app-image',
        '--name', 'Rigsemble',
        '--app-version', $version,
        '--vendor', 'Rigsemble',
        '--description', 'Rigsemble PC builder and store',
        '--copyright', 'Rigsemble',
        '--icon', (Join-Path $root 'packaging\rigsemble.ico'),
        '--input', $stage,
        '--main-jar', $appJar,
        '--main-class', 'com.rigsemble.Launcher',
        # The libraries are on the class path, so their native code belongs to the unnamed module.
        '--java-options', '--enable-native-access=ALL-UNNAMED',
        '--dest', $dist
    ) + $runtimeArguments
    Invoke-Tool 'Create Rigsemble.exe with jpackage' $jpackage $arguments

    # The setup guide and the email settings example go in the app folder, so they travel with it.
    Copy-Item -LiteralPath (Join-Path $root 'README.md') -Destination $appFolder
    Copy-Item -LiteralPath (Join-Path $root 'LICENSE') -Destination $appFolder
    Copy-Item -LiteralPath (Join-Path $root 'email.properties.example') -Destination $appFolder

    $exe = Join-Path $appFolder 'Rigsemble.exe'
    if (-not (Test-Path -LiteralPath $exe)) { Fail 'jpackage finished but Rigsemble.exe is missing.' }
    $bytes = (Get-ChildItem -LiteralPath $appFolder -Recurse -File | Measure-Object -Property Length -Sum).Sum
    Write-Host ''
    Write-Host ("Done. Folder: {0} ({1:N0} MB)" -f $appFolder, ($bytes / 1MB))
    Write-Host 'Copy the whole Rigsemble folder to another computer, not only Rigsemble.exe.'
}
finally {
    Pop-Location
}
