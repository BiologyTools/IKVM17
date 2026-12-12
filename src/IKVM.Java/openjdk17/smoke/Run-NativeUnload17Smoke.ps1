#Requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $JdkHome,
    [Parameter(Mandatory)] [string] $Launcher,
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [string] $Clang = 'clang'
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'This native unload fixture currently supports Windows only.' }
$work = New-Item -ItemType Directory -Path (Join-Path $OutputDirectory ("native-unload-" + [Guid]::NewGuid().ToString('N'))) -Force
$root = $work.FullName
$fixture = Join-Path $root 'ikvm-native-unload-fixture.dll'
$marker = Join-Path $root 'unloaded.marker'
& $Clang -shared "$PSScriptRoot/native-unload-fixture.c" -o $fixture
if ($LASTEXITCODE -ne 0) { throw 'Native fixture compilation failed.' }
& "$JdkHome/bin/javac.exe" --add-exports 'java.base/jdk.internal.loader=ALL-UNNAMED' -d $root `
    "$PSScriptRoot/NativeUnload17Smoke.java" "$PSScriptRoot/NativeUnload17Victim.java" "$PSScriptRoot/JniUnload17Smoke.java"
if ($LASTEXITCODE -ne 0) { throw 'Java fixture compilation failed.' }
& $Launcher '-Djdk.module.addexports.0=java.base/jdk.internal.loader=ALL-UNNAMED' -cp $root NativeUnload17Smoke $fixture
if ($LASTEXITCODE -ne 0) { throw 'Raw native unload test failed.' }
$oldMarker = $env:IKVM_UNLOAD_MARKER
try {
    $env:IKVM_UNLOAD_MARKER = $marker
    & $Launcher '-Djdk.module.addopens.0=java.base/jdk.internal.loader=ALL-UNNAMED' -cp $root JniUnload17Smoke $fixture $marker
    if ($LASTEXITCODE -ne 0) { throw 'JNI unload test failed.' }
} finally {
    $env:IKVM_UNLOAD_MARKER = $oldMarker
}

# Build outside the repository's Directory.Build settings and execute with the supplied launcher image.
$launcherDirectory = Split-Path -Parent (Resolve-Path -LiteralPath $Launcher).Path
$apiRoot = New-Item -ItemType Directory -Path (Join-Path $root 'shutdown-api')
'<Project />' | Set-Content -LiteralPath "$($apiRoot.FullName)/Directory.Build.props"
'<Project />' | Set-Content -LiteralPath "$($apiRoot.FullName)/Directory.Build.targets"
$escaped = [Security.SecurityElement]::Escape($launcherDirectory)
@"
<Project Sdk="Microsoft.NET.Sdk">
  <PropertyGroup><OutputType>Exe</OutputType><TargetFramework>net8.0</TargetFramework></PropertyGroup>
  <ItemGroup>
    <Reference Include="IKVM.Java" HintPath="$escaped/IKVM.Java.dll" />
    <Reference Include="IKVM.CoreLib" HintPath="$escaped/IKVM.CoreLib.dll" />
    <Reference Include="IKVM.Runtime" HintPath="$escaped/IKVM.Runtime.dll" />
  </ItemGroup>
</Project>
"@ | Set-Content -LiteralPath "$($apiRoot.FullName)/ShutdownApi.csproj"
Copy-Item -LiteralPath "$PSScriptRoot/JniShutdown17Smoke.cs" -Destination "$($apiRoot.FullName)/Program.cs"
& dotnet build "$($apiRoot.FullName)/ShutdownApi.csproj" -c Release -p:NuGetAudit=false -v:q
if ($LASTEXITCODE -ne 0) { throw 'Shutdown API fixture compilation failed.' }
$apiMarker = Join-Path $root 'shutdown-api-unloaded.marker'
try {
    $env:IKVM_UNLOAD_MARKER = $apiMarker
    & dotnet exec --depsfile "$launcherDirectory/java.deps.json" --runtimeconfig "$launcherDirectory/java.runtimeconfig.json" `
        "$($apiRoot.FullName)/bin/Release/net8.0/ShutdownApi.dll" $fixture $apiMarker
    if ($LASTEXITCODE -ne 0) { throw 'Shutdown API test failed.' }
} finally {
    $env:IKVM_UNLOAD_MARKER = $oldMarker
}