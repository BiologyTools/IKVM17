#Requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $Configuration,
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [string] $JdkHome = $env:IKVM_JAVA17_HOME,
    [string] $SeedDirectory = $env:IKVM_JAVA17_SEED,
    [string] $PackageVersion = '8.16.2-local'
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows -or [Runtime.InteropServices.RuntimeInformation]::OSArchitecture -ne 'X64') {
    throw 'The default Java 17 bootstrap currently supports Windows x64 only. See doc/5.openjdk17-port.md for other platforms.'
}
$repo = (Resolve-Path "$PSScriptRoot/../../..").Path
if (!$JdkHome -and $env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME/release") -and
    (Select-String -LiteralPath "$env:JAVA_HOME/release" -Pattern '^JAVA_VERSION="17(?:[.+-]|")' -Quiet)) {
    $JdkHome = $env:JAVA_HOME
}
if (!$JdkHome) {
    $jdkRoots = @("$env:LOCALAPPDATA/Programs/Eclipse Adoptium", "$env:ProgramFiles/Eclipse Adoptium")
    $candidate = $jdkRoots | Where-Object { Test-Path -LiteralPath $_ } |
        ForEach-Object { Get-ChildItem -LiteralPath $_ -Directory -Filter 'jdk-17*' } |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($candidate) { $JdkHome = $candidate.FullName }
}
if (!$JdkHome) { throw 'Set IKVM_JAVA17_HOME to a complete JDK 17 containing src.zip and jmods.' }
if (!$SeedDirectory) {
    $packages = $env:NUGET_PACKAGES
    if (!$packages) {
        $location = & dotnet nuget locals global-packages --list
        if ($LASTEXITCODE -ne 0 -or $location -notmatch '^global-packages:\s*(.+)$') {
            throw 'Could not locate the NuGet global packages directory; set IKVM_JAVA17_SEED explicitly.'
        }
        $packages = $Matches[1].Trim()
    }
    $SeedDirectory = Join-Path $packages 'ikvm17/8.16.1'
}
$seed = (Resolve-Path -LiteralPath $SeedDirectory).Path
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$image = Join-Path $seed 'runtime/win-x64/bootstrap/image'
$shim = Join-Path $seed 'runtime/win-x64/native/ikvm.dll'
$compiler = Join-Path $repo "src/ikvmc/bin/$Configuration/net10.0/win-x64"
$runtime = Join-Path $repo "src/IKVM.Runtime/bin/$Configuration/net8.0"
$runtimeRef = Join-Path $repo "src/IKVM.Runtime-ref/bin/$Configuration/net8.0/IKVM.Runtime.dll"
$javaBuild = Join-Path $repo "src/IKVM.Java.runtime.win/obj/win/$Configuration/net8.0"
$dotnetRoot = Split-Path -Parent (Get-Command dotnet -CommandType Application | Select-Object -First 1).Source
$refs = Get-ChildItem -LiteralPath "$dotnetRoot/packs/Microsoft.NETCore.App.Ref" -Directory -Filter '8.0.*' |
    Sort-Object { [version] $_.Name } -Descending | Select-Object -First 1
if (!$refs) { throw 'Install the .NET 8 targeting pack.' }
$framework = Join-Path $refs.FullName 'ref/net8.0'
foreach ($required in "$compiler/ikvmc.exe", "$runtime/IKVM.Runtime.dll", $runtimeRef,
    "$javaBuild/classes", "$javaBuild/IKVM.Java.runtime.win.javac.rsp", $shim,
    "$image/bin/jvm.dll", "$image/bin/net.dll", "$image/bin/nio.dll", "$image/bin/zip.dll") {
    if (!(Test-Path -LiteralPath $required)) { throw "Missing Java 17 bootstrap input: $required" }
}
$out = [IO.Path]::GetFullPath($OutputDirectory)
$run = Join-Path $out ([Guid]::NewGuid().ToString('N'))
$null = New-Item -ItemType Directory -Path $run -Force
Write-Host "Building Java 17 bootstrap in $run"
$assembly = & "$repo/src/IKVM.Java/openjdk11/Build-Bootstrap.ps1" -JdkFeatureVersion 17 -JdkHome $jdk `
    -OutputDirectory "$run/bootstrap" -JavaBuildDirectory $javaBuild -CompilerPath "$compiler/ikvmc.exe" `
    -RuntimeReference $runtimeRef -FrameworkReferenceDirectory $framework `
    -AdditionalModules @('java.se', 'java.desktop', 'jdk.unsupported', 'jdk.jfr',
        'jdk.xml.dom', 'jdk.jsobject', 'jdk.unsupported.desktop')
$bootstrap = (Get-Item -LiteralPath $assembly.FullName).DirectoryName
$publish = Join-Path $run 'java-publish'
& dotnet publish "$repo/src/java/java.csproj" -c $Configuration -r win-x64 --self-contained false `
    --artifacts-path "$run/dotnet" --output $publish "-p:IkvmBootstrapJavaAssembly=$($assembly.FullName)" `
    "-p:IkvmBootstrapRuntimeDirectory=$runtime" "-p:IkvmBootstrapNativeLibrary=$shim" -p:NuGetAudit=false
if ($LASTEXITCODE -ne 0) { throw 'Java 17 launcher publish failed.' }
$distribution = Join-Path $run 'distribution'
$staging = @{
    OutputDirectory = $distribution; BootstrapDirectory = $bootstrap; LauncherDirectory = $publish
    CompilerDirectory = $compiler; BaselineImageDirectory = $image; JdkHome = $jdk
    NioLibrary = "$image/bin/nio.dll"; ZipLibrary = "$image/bin/zip.dll"
    NetLibrary = "$image/bin/net.dll"; TargetRuntimeIdentifier = 'win-x64'
}
if (Test-Path -LiteralPath "$image/bin/javajpeg.dll") { $staging.JpegLibrary = "$image/bin/javajpeg.dll" }
& "$repo/src/IKVM.Java/openjdk17/New-BootstrapDistribution.ps1" @staging | Out-Host
& "$distribution/launcher/java.exe" -version
if ($LASTEXITCODE -ne 0) { throw 'The staged Java 17 runtime could not start.' }
& dotnet pack "$repo/src/IKVM17/IKVM17.csproj" -c $Configuration --output "$out/packages" `
    -p:IkvmBootstrapRuntimeIdentifier=win-x64 "-p:IkvmBootstrapRuntimePackageVersion=$PackageVersion" `
    "-p:IkvmBootstrapDistribution=$distribution" -p:NuGetAudit=false
if ($LASTEXITCODE -ne 0) { throw 'Java 17 runtime packaging failed.' }
[IO.File]::WriteAllText((Join-Path $out 'latest-distribution.txt'), $distribution)
Write-Host "Java 17 distribution: $distribution"
