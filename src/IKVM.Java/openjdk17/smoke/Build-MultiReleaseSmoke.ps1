[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $JdkHome,
    [Parameter(Mandatory)] [string] $OutputDirectory
)

$ErrorActionPreference = 'Stop'
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$suffix = if ([IO.Path]::DirectorySeparatorChar -eq '\') { '.exe' } else { '' }
$javac = Join-Path $jdk "bin/javac$suffix"
$output = (New-Item -ItemType Directory -Force $OutputDirectory).FullName
$work = (New-Item -ItemType Directory (Join-Path $output ([Guid]::NewGuid().ToString('N')))).FullName
$classDirectories = @{}
$source = Join-Path $work 'Variant.java'
$fallback = Join-Path $work 'Fallback.java'
$versionOnly = Join-Path $work 'VersionOnly.java'
[IO.File]::WriteAllText($versionOnly, 'package mrfixture; final class VersionOnly {}')

foreach ($release in 8, 11, 17) {
    $build = (New-Item -ItemType Directory (Join-Path $work "classes-$release")).FullName
    $classDirectories[$release] = $build
    [IO.File]::WriteAllText($source, "package mrfixture; final class Variant { static int release() { return $release; } }")
    $inputs = @($source)
    if ($release -lt 17) {
        [IO.File]::WriteAllText($fallback, "package mrfixture; final class Fallback { static int release() { return $release; } }")
        $inputs += $fallback
    } else {
        $inputs += $versionOnly
    }
    if ($release -eq 8) { $inputs += Join-Path $PSScriptRoot 'MultiRelease17Smoke.java' }

    & $javac --release $release -d $build @inputs
    if ($LASTEXITCODE -ne 0) { throw "Could not compile the Java $release fixture." }
}

$moduleSource = Join-Path $work 'module-info.java'
[IO.File]::WriteAllText($moduleSource, 'module mrfixture {}')
& $javac --release 11 -d $work $moduleSource
if ($LASTEXITCODE -ne 0) { throw 'Could not compile the fixture module descriptor.' }

function Add-Entry([IO.Compression.ZipArchive] $archive, [string] $name, [byte[]] $bytes) {
    $stream = $archive.CreateEntry($name).Open()
    try {
        $stream.Write($bytes, 0, $bytes.Length)
    } finally {
        $stream.Dispose()
    }
}

$markers = [ordered]@{
    MultiRelease17Smoke = "mUlTi-ReLeAsE: Tr`r`n Ue`r`n"
    NonMultiRelease17Smoke = ''
    InvalidMultiRelease17Smoke = "Multi-Release: yes`r`n"
}
foreach ($name in $markers.Keys) {
    $path = Join-Path $work "$name.jar"
    $file = [IO.File]::Open($path, [IO.FileMode]::CreateNew)
    try {
        $archive = [IO.Compression.ZipArchive]::new($file, [IO.Compression.ZipArchiveMode]::Create)
        try {
            $manifest = "Manifest-Version: 1.0`r`nMain-Class: mrfixture.MultiRelease17Smoke`r`n$($markers[$name])"
            $manifest += "`r`nName: mrfixture/value.txt`r`nMulti-Release: true`r`n`r`n"
            Add-Entry $archive 'META-INF/MANIFEST.MF' ([Text.Encoding]::ASCII.GetBytes($manifest))
            Add-Entry $archive 'META-INF/value.txt' ([Text.Encoding]::ASCII.GetBytes('base metadata'))
            Add-Entry $archive 'META-INF/versions/17/META-INF/value.txt' ([Text.Encoding]::ASCII.GetBytes('versioned metadata'))
            Add-Entry $archive 'META-INF/versions/11/module-info.class' ([IO.File]::ReadAllBytes((Join-Path $work 'module-info.class')))
            Add-Entry $archive 'mrfixture/MultiRelease17Smoke.class' ([IO.File]::ReadAllBytes((Join-Path $classDirectories[8] 'mrfixture/MultiRelease17Smoke.class')))
            foreach ($release in 8, 11, 17) {
                $prefix = if ($release -eq 8) { '' } else { "META-INF/versions/$release/" }
                foreach ($class in Get-ChildItem (Join-Path $classDirectories[$release] 'mrfixture') -Filter '*.class') {
                    if ($class.Name -ne 'MultiRelease17Smoke.class') {
                        Add-Entry $archive "${prefix}mrfixture/$($class.Name)" ([IO.File]::ReadAllBytes($class.FullName))
                    }
                }
                Add-Entry $archive "${prefix}mrfixture/value.txt" ([Text.Encoding]::ASCII.GetBytes([string]$release))
                if ($release -lt 17) {
                    Add-Entry $archive "${prefix}mrfixture/fallback.txt" ([Text.Encoding]::ASCII.GetBytes([string]$release))
                }
            }

            Add-Entry $archive 'META-INF/versions/017/mrfixture/Variant.class' ([IO.File]::ReadAllBytes((Join-Path $classDirectories[8] 'mrfixture/Variant.class')))
            $future = [IO.File]::ReadAllBytes((Join-Path $classDirectories[17] 'mrfixture/Variant.class'))
            $future[7] = 65
            Add-Entry $archive 'META-INF/versions/21/mrfixture/Variant.class' $future
        } finally {
            $archive.Dispose()
        }
    } finally {
        $file.Dispose()
    }
    Get-Item -LiteralPath $path
}
