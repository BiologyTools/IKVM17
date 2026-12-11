#Requires -Version 7.0

[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $PackagePath,
    [Parameter(Mandatory)] [string] $JdkHome,
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [string] $NuGetConfigFile,
    [string] $TopLevelPackagePath
)

$ErrorActionPreference = 'Stop'
$package = Get-Item -LiteralPath $PackagePath
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$config = if ($NuGetConfigFile) { (Resolve-Path -LiteralPath $NuGetConfigFile).Path }
$archive = [IO.Compression.ZipFile]::OpenRead($package.FullName)
try {
    $nuspec = $archive.Entries | Where-Object FullName -Match '^[^/]+\.nuspec$' | Select-Object -First 1
    if (!$nuspec) { throw 'Expected an IKVM17 package.' }
    $manifest = [IO.StreamReader]::new($nuspec.Open())
    try { [xml] $spec = $manifest.ReadToEnd() } finally { $manifest.Dispose() }
    $id = $spec.package.metadata.id
    $version = $spec.package.metadata.version
    if ($id -eq 'IKVM17') {
        $rid = [Runtime.InteropServices.RuntimeInformation]::RuntimeIdentifier
        $bootstrap = "runtime/$rid/bootstrap"
        $native = "runtime/$rid/native"
        if ($spec.package.metadata.dependencies.group.dependency.id -like 'IKVM17.runtime.*') {
            throw 'The bundled package has separate IKVM17 runtime dependencies.'
        }
    } elseif ($id -match '^IKVM17\.runtime\.(?<rid>[a-z0-9-]+)$') {
        $rid = $Matches.rid
        $bootstrap = 'bootstrap'
        $native = "runtimes/$rid/native"
    } else {
        throw 'Expected an IKVM17 package.'
    }
    $suffix = if ($rid.StartsWith('win-')) { '.exe' } else { '' }
    $shim = if ($rid.StartsWith('win-')) { 'ikvm.dll' } elseif ($rid.StartsWith('osx-')) { 'libikvm.dylib' } else { 'libikvm.so' }
    if ($archive.Entries.FullName -match '//') { throw 'The package contains paths with empty segments.' }
    foreach ($path in "tools/$rid/ikvmc$suffix", "tools/$rid/IKVM.Java.dll", "tools/$rid/IKVM.Runtime.dll",
        "$native/$shim", "$bootstrap/ikvm.properties", "$bootstrap/image/lib/security/cacerts",
        "$bootstrap/image/modules/java.base/module-info.class", "$bootstrap/image/modules/java.base/sun/text/resources/WordBreakIteratorData") {
        if (!$archive.GetEntry($path)) { throw "The package is missing '$path'." }
    }
} finally {
    $archive.Dispose()
}

$consumerPackageId = $id
$consumerPackage = $package
$expectedPackages = @{ "$id/$version" = $package }
if ($TopLevelPackagePath -and $id -ne 'IKVM17') {
    $consumerPackageId = 'IKVM17'
    $consumerPackage = Get-Item -LiteralPath $TopLevelPackagePath
    $expectedPackages["$consumerPackageId/$version"] = $consumerPackage
}

$output = (New-Item -ItemType Directory -Force $OutputDirectory).FullName
$work = (New-Item -ItemType Directory (Join-Path $output "ikvm17-package-$([Guid]::NewGuid().ToString('N'))")).FullName
$classes = (New-Item -ItemType Directory "$work/classes").FullName
$javaSuffix = if ($IsWindows) { '.exe' } else { '' }
& "$jdk/bin/javac$javaSuffix" --release 17 -d $classes "$PSScriptRoot/BootModule17Smoke.java" "$PSScriptRoot/TrustStore17Smoke.java"
if ($LASTEXITCODE -ne 0) { throw 'Could not compile the Java 17 boot fixture.' }
& "$jdk/bin/jar$javaSuffix" --create --file "$work/BootModule17Smoke.jar" -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Could not package the Java 17 boot fixture.' }
$fixtures = & "$PSScriptRoot/Build-MultiReleaseSmoke.ps1" -JdkHome $jdk -OutputDirectory "$work/fixtures"
Copy-Item -LiteralPath ($fixtures | Where-Object Name -eq 'MultiRelease17Smoke.jar').FullName -Destination $work

# Keep the consumer independent of build settings in the source checkout.
Set-Content -LiteralPath "$work/Directory.Build.props", "$work/Directory.Build.targets" -Value '<Project />'
$project = Join-Path $work 'Consumer.csproj'
@"
<Project Sdk="Microsoft.NET.Sdk">
    <PropertyGroup>
        <TargetFramework>net8.0</TargetFramework>
        <OutputType>Exe</OutputType>
        <RuntimeIdentifier>$rid</RuntimeIdentifier>
    </PropertyGroup>
    <ItemGroup>
        <PackageReference Include="$consumerPackageId" Version="$([Security.SecurityElement]::Escape($version))" />
        <IkvmReference Include="BootModule17Smoke.jar" AssemblyName="BootModule17Smoke" AssemblyVersion="1.0.0.0" />
        <IkvmReference Include="MultiRelease17Smoke.jar" AssemblyName="MultiRelease17Smoke" AssemblyVersion="1.0.0.0" />
    </ItemGroup>
</Project>
"@ | Set-Content -LiteralPath $project
@'
BootModule17Smoke.main(System.Array.Empty<string>());
mrfixture.MultiRelease17Smoke.main(new[] { "17" });
TrustStore17Smoke.main(args);
System.Console.WriteLine("Java 17 NuGet smoke OK");
'@ | Set-Content -LiteralPath "$work/Program.cs"

$restore = @('restore', $project, '--packages', "$work/packages", '-p:WarningsAsErrors=NU1603', "-p:RestoreAdditionalProjectSources=$($consumerPackage.DirectoryName)")
if ($config) { $restore += '--configfile', $config }
& dotnet @restore
if ($LASTEXITCODE -ne 0) { throw 'Could not restore the Java 17 package consumer.' }
$assets = Get-Content -LiteralPath "$work/obj/project.assets.json" -Raw | ConvertFrom-Json -AsHashtable
if ($id -eq 'IKVM17' -and ($assets.libraries.Keys -like 'IKVM17.runtime.*')) {
    throw 'The consumer restored a separate IKVM17 runtime package.'
}
foreach ($key in $expectedPackages.Keys) {
    $fileHash = (Get-FileHash -LiteralPath $expectedPackages[$key].FullName -Algorithm SHA512).Hash
    $expectedHash = [Convert]::ToBase64String([Convert]::FromHexString($fileHash))
    if ($assets.libraries[$key].sha512 -cne $expectedHash) { throw "The restored package '$key' differs from the requested archive." }
}

& dotnet publish $project -c Release --no-restore --self-contained false --output "$work/publish" -warnaserror:MSB3277
if ($LASTEXITCODE -ne 0) { throw 'Could not publish the Java 17 package consumer.' }
$relocated = Join-Path $work 'Relocated consumer'
[IO.Directory]::Move("$work/publish", $relocated)
$log = "$work/consumer.log"
& "$relocated/Consumer$suffix" "$jdk/lib/security/cacerts" 2>&1 | Tee-Object -FilePath $log
if ($LASTEXITCODE -ne 0 -or !(Select-String -Quiet -LiteralPath $log -Pattern '^Java 17 NuGet smoke OK$') -or
    (Select-String -Quiet -LiteralPath $log -Pattern 'Exception in thread')) {
    throw "The Java 17 package consumer failed. See '$log'."
}
