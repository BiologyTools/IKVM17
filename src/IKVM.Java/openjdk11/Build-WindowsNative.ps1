[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [Parameter(Mandatory)] [string] $OpenJdkSourceDirectory,
    [ValidateSet('Nio', 'Zip', 'Net', 'JavaJpeg')] [string] $Library = 'Nio',
    [string] $JdkHome = $env:JAVA_HOME,
    [string] $Configuration = 'Debug',
    [string] $MSBuildPath,
    [ValidateSet(11, 17)] [int] $JdkFeatureVersion = 11,
    [string] $NetLibrary
)

$ErrorActionPreference = 'Stop'
$repository = (Resolve-Path "$PSScriptRoot/../../..").Path
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$openJdk = (Resolve-Path -LiteralPath $OpenJdkSourceDirectory).Path
if (!(Select-String -LiteralPath (Join-Path $jdk 'release') -Pattern "^JAVA_VERSION=`"${JdkFeatureVersion}(?:[.+-]|`")" -Quiet)) {
    throw "Expected an OpenJDK $JdkFeatureVersion home with sources at $jdk."
}
if ($JdkFeatureVersion -eq 11 -and $Library -in 'Net', 'JavaJpeg') {
    throw "$Library requires OpenJDK 17."
}
if ($JdkFeatureVersion -eq 17 -and $Library -eq 'Nio') {
    if (!$NetLibrary) {
        throw 'Pass the OpenJDK 17 net.dll built by this script as -NetLibrary.'
    }
    $net = Get-Item -LiteralPath $NetLibrary
    if ($net.PSIsContainer -or !(Test-Path -LiteralPath "$($net.DirectoryName)/net.lib" -PathType Leaf)) {
        throw "The net.dll directory must also contain its net.lib import library: $NetLibrary."
    }
}

$output = (New-Item -ItemType Directory -Force $OutputDirectory).FullName
$work = (New-Item -ItemType Directory (Join-Path $output ([Guid]::NewGuid().ToString('N')))).FullName
$sourceRoot = (New-Item -ItemType Directory "$work/source").FullName
$headers = (New-Item -ItemType Directory "$work/headers").FullName
$classes = (New-Item -ItemType Directory "$work/classes").FullName
$module = if ($Library -eq 'JavaJpeg') { 'java.desktop' } else { 'java.base' }
$sourcePaths = switch ($Library) {
    'Nio' {
        'sun/nio/fs/WindowsNativeDispatcher.java'
        'sun/nio/ch/FileChannelImpl.java'
        'sun/nio/ch/FileDispatcherImpl.java'
        'sun/nio/ch/FileKey.java'
        'sun/nio/ch/IOUtil.java'
        if ($JdkFeatureVersion -eq 17) {
            'java/lang/Integer.java'
            'java/net/InetAddress.java'
            'java/nio/MappedMemoryUtils.java'
            'sun/nio/ch/DatagramChannelImpl.java'
            'sun/nio/ch/DatagramDispatcher.java'
            'sun/nio/ch/IOStatus.java'
            'sun/nio/ch/Iocp.java'
            'sun/nio/ch/NativeSocketAddress.java'
            'sun/nio/ch/Net.java'
            'sun/nio/ch/PollArrayWrapper.java'
            'sun/nio/ch/SocketDispatcher.java'
            'sun/nio/ch/WEPoll.java'
            'sun/nio/ch/WindowsAsynchronousFileChannelImpl.java'
            'sun/nio/ch/WindowsAsynchronousServerSocketChannelImpl.java'
            'sun/nio/ch/WindowsAsynchronousSocketChannelImpl.java'
            'sun/nio/ch/WindowsSelectorImpl.java'
            'sun/nio/fs/RegistryFileTypeDetector.java'
        }
    }
    'Zip' {
        'java/util/zip/Inflater.java'
        'java/util/zip/Deflater.java'
        'java/util/zip/Adler32.java'
        'java/util/zip/CRC32.java'
    }
    'Net' {
        'java/net/DatagramPacket.java'
        'java/net/DualStackPlainDatagramSocketImpl.java'
        'java/net/Inet4Address.java'
        'java/net/Inet4AddressImpl.java'
        'java/net/Inet6Address.java'
        'java/net/Inet6AddressImpl.java'
        'java/net/InetAddress.java'
        'java/net/NetworkInterface.java'
        'java/net/PlainSocketImpl.java'
        'java/net/SocketCleanable.java'
        'java/net/SocketInputStream.java'
        'java/net/SocketOptions.java'
        'java/net/SocketOutputStream.java'
        'java/net/TwoStacksPlainDatagramSocketImpl.java'
        'sun/net/spi/DefaultProxySelector.java'
    }
    'JavaJpeg' {
        'com/sun/imageio/plugins/jpeg/JPEGImageReader.java'
        'com/sun/imageio/plugins/jpeg/JPEGImageWriter.java'
    }
}

$archive = [IO.Compression.ZipFile]::OpenRead((Join-Path $jdk 'lib/src.zip'))
try {
    $sources = foreach ($sourcePath in $sourcePaths) {
        $entry = $archive.GetEntry("$module/$sourcePath")
        if ($null -eq $entry) { throw "The JDK source archive does not contain $sourcePath." }
        $source = Join-Path $sourceRoot $sourcePath
        $null = New-Item -ItemType Directory -Force (Split-Path -Parent $source)
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $source)
        $source
    }
} finally {
    $archive.Dispose()
}

& "$jdk/bin/javac.exe" --patch-module "$module=$sourceRoot" -implicit:none '-XDignore.symbol.file' -h $headers -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "Could not generate the OpenJDK $JdkFeatureVersion $Library headers in $headers." }

$target = $Library.ToLowerInvariant()
$buildOptions = @('-nologo', '-p:TargetIdentifier=win-x64', "-p:Configuration=$Configuration", '-p:BuildProjectReferences=false')
if ($JdkFeatureVersion -eq 17 -and $Library -ne 'Zip') {
    $buildOptions += @("$repository/src/IKVM.Java/openjdk17/Native-Windows.clangproj",
        "-p:OpenJdk17SourceDirectory=$openJdk", "-p:OpenJdk17WindowsBuildDirectory=$work",
        "-p:OpenJdk17WindowsLibrary=$target", "-p:OpenJdk17Home=$jdk")
    if ($Library -eq 'Nio') {
        $buildOptions += "-p:OpenJdk17WindowsNetDirectory=$($net.DirectoryName)"
    }
} else {
    $buildOptions += @("$repository/src/lib$target/lib$target.clangproj", "-p:OpenJdk11SourceDirectory=$openJdk",
        "-p:OpenJdk11Windows${Library}BuildDirectory=$work")
}
if ($MSBuildPath) {
    & $MSBuildPath @buildOptions *> "$work/msbuild.log"
} else {
    dotnet msbuild @buildOptions *> "$work/msbuild.log"
}
if ($LASTEXITCODE -ne 0) { throw "Could not build the experimental $target.dll. See $work/msbuild.log." }

Get-Item -LiteralPath "$work/bin/$target.dll"
