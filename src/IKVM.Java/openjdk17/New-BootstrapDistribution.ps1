#Requires -Version 7.0

[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [Parameter(Mandatory)] [string] $BootstrapDirectory,
    [Parameter(Mandatory)] [string] $LauncherDirectory,
    [Parameter(Mandatory)] [string] $CompilerDirectory,
    [Parameter(Mandatory)] [string] $BaselineImageDirectory,
    [Parameter(Mandatory)] [string] $NioLibrary,
    [Parameter(Mandatory)] [string] $ZipLibrary,
    [string] $JdkHome = $env:JAVA_HOME,
    [string] $NetLibrary,
    [string] $JpegLibrary,
    [ValidatePattern('^(win|linux|osx)-[a-z0-9]+(-[a-z0-9]+)*$')]
    [string] $TargetRuntimeIdentifier
)

$ErrorActionPreference = 'Stop'

$bootstrap = (Resolve-Path -LiteralPath $BootstrapDirectory).Path
$launcher = (Resolve-Path -LiteralPath $LauncherDirectory).Path
$compiler = (Resolve-Path -LiteralPath $CompilerDirectory).Path
$baseline = (Resolve-Path -LiteralPath $BaselineImageDirectory).Path
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$nio = (Resolve-Path -LiteralPath $NioLibrary).Path
$zip = (Resolve-Path -LiteralPath $ZipLibrary).Path
$output = [IO.Path]::TrimEndingDirectorySeparator($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory))

$targetSystem = if ($TargetRuntimeIdentifier) {
    ($TargetRuntimeIdentifier -split '-', 2)[0]
} elseif ($IsWindows) {
    'win'
} elseif ($IsLinux) {
    'linux'
} elseif ($IsMacOS) {
    'osx'
}
$pathComparison = if ($IsWindows -or $IsMacOS) { [StringComparison]::OrdinalIgnoreCase } else { [StringComparison]::Ordinal }

if ($targetSystem -eq 'win') {
    $appHost = 'java.exe'
    $nativeNames = 'ikvm.dll', 'jvm.dll', 'nio.dll', 'zip.dll'
    $netName = 'net.dll'
    $jpegName = 'javajpeg.dll'
} elseif ($targetSystem -eq 'linux') {
    $appHost = 'java'
    $nativeNames = 'libikvm.so', 'libjvm.so', 'libnio.so', 'libzip.so'
    $netName = 'libnet.so'
    $jpegName = 'libjavajpeg.so'
} elseif ($targetSystem -eq 'osx') {
    $appHost = 'java'
    $nativeNames = 'libikvm.dylib', 'libjvm.dylib', 'libnio.dylib', 'libzip.dylib'
    $netName = 'libnet.dylib'
    $jpegName = 'libjavajpeg.dylib'
} else {
    throw 'The bootstrap distribution supports Windows, Linux, and macOS.'
}
$ikvmName, $jvmName, $nioName, $zipName = $nativeNames
$optionalLibraries = @{}
if ($NetLibrary) {
    $optionalLibraries[$netName] = (Resolve-Path -LiteralPath $NetLibrary).Path
}
if ($JpegLibrary) {
    $optionalLibraries[$jpegName] = (Resolve-Path -LiteralPath $JpegLibrary).Path
}

if (Test-Path -LiteralPath $output) {
    throw "The output directory must be new: $output"
}
foreach ($source in $launcher, $compiler, $baseline, $bootstrap, $jdk) {
    $prefix = [IO.Path]::TrimEndingDirectorySeparator($source) + [IO.Path]::DirectorySeparatorChar
    if ($output.StartsWith($prefix, $pathComparison)) {
        throw "The output directory cannot be under an input directory: $source"
    }
}

if (!(Select-String -LiteralPath "$jdk/release" -Pattern '^JAVA_VERSION="17(?:[.+-]|")' -Quiet)) {
    throw "Expected an OpenJDK 17 home at $jdk."
}
$requiredFiles = @(
    "$bootstrap/IKVM.Java.dll", "$bootstrap/modules/java.base/module-info.class", "$bootstrap/lib/tzdb.dat",
    "$launcher/$appHost", "$launcher/java.dll", "$launcher/java.deps.json", "$launcher/java.runtimeconfig.json",
    "$launcher/IKVM.Runtime.dll", "$launcher/IKVM.CoreLib.dll", "$launcher/$ikvmName",
    "$compiler/ikvmc.dll", "$compiler/ikvmc.deps.json", "$compiler/ikvmc.runtimeconfig.json", "$compiler/IKVM.Tools.Importer.dll",
    "$baseline/bin/$jvmName", "$jdk/conf/security/java.security", $nio, $zip
)
foreach ($file in $requiredFiles + @($optionalLibraries.Values)) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "Missing bootstrap distribution input: $file"
    }
}

$parent = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($output)).FullName
$work = [IO.Directory]::CreateDirectory((Join-Path $parent ('.ikvm17-' + [Guid]::NewGuid().ToString('N')))).FullName
try {
    $stagedLauncher = Join-Path $work 'launcher'
    $stagedCompiler = Join-Path $work 'compiler'
    $image = Join-Path $stagedLauncher 'image'
    $null = [IO.Directory]::CreateDirectory($image)
    foreach ($item in Get-ChildItem -LiteralPath $launcher -Force) {
        if ($item.Name -notin 'image', 'ikvm.properties', 'IKVM.Java.dll', 'IKVM.Java.pdb') {
            Copy-Item -LiteralPath $item.FullName -Destination $stagedLauncher -Recurse -Force
        }
    }
    Copy-Item -LiteralPath $compiler -Destination $stagedCompiler -Recurse -Force
    Copy-Item -LiteralPath "$baseline/bin" -Destination "$image/bin" -Recurse -Force
    if (Test-Path -LiteralPath "$baseline/lib" -PathType Container) {
        Copy-Item -LiteralPath "$baseline/lib" -Destination "$image/lib" -Recurse -Force
    }
    Copy-Item -LiteralPath "$jdk/conf", "$bootstrap/modules" -Destination $image -Recurse -Force
    $null = [IO.Directory]::CreateDirectory("$image/lib")
    Copy-Item -LiteralPath "$bootstrap/lib/tzdb.dat" -Destination "$image/lib/tzdb.dat" -Force
    if (Test-Path -LiteralPath "$jdk/lib/security" -PathType Container) {
        $imageSecurity = [IO.Directory]::CreateDirectory("$image/lib/security").FullName
        foreach ($asset in Get-ChildItem -LiteralPath "$jdk/lib/security" -File -Force) {
            # Copy the file contents so a JDK symlink does not become an external image dependency.
            $stagedAsset = Join-Path $work ([IO.Path]::GetRandomFileName())
            [IO.File]::Copy($asset.FullName, $stagedAsset)
            [IO.File]::Move($stagedAsset, (Join-Path $imageSecurity $asset.Name), $true)
        }
    }
    Copy-Item -LiteralPath $nio -Destination "$image/bin/$nioName" -Force
    Copy-Item -LiteralPath $zip -Destination "$image/bin/$zipName" -Force
    foreach ($library in $optionalLibraries.GetEnumerator()) {
        Copy-Item -LiteralPath $library.Value -Destination "$image/bin/$($library.Key)" -Force
    }
    foreach ($directory in $stagedLauncher, $stagedCompiler) {
        Copy-Item -LiteralPath "$bootstrap/IKVM.Java.dll" -Destination "$directory/IKVM.Java.dll" -Force
        if (Test-Path -LiteralPath "$bootstrap/IKVM.Java.pdb" -PathType Leaf) {
            Copy-Item -LiteralPath "$bootstrap/IKVM.Java.pdb" -Destination "$directory/IKVM.Java.pdb" -Force
        }
    }
    # ikvmc finds the Java class library beside the runtime it uses for compilation.
    Copy-Item -LiteralPath "$launcher/IKVM.Runtime.dll" -Destination "$stagedCompiler/IKVM.Runtime.dll" -Force
    [IO.File]::WriteAllText("$stagedLauncher/ikvm.properties", "ikvm.home=image`n")

    [IO.Directory]::Move($work, $output)
} finally {
    if ([IO.Directory]::Exists($work)) {
        [IO.Directory]::Delete($work, $true)
    }
}

Get-Item -LiteralPath $output
