
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [Parameter(Mandatory)] [Alias('WindowsJavaBuildDirectory')] [string] $JavaBuildDirectory,
    [Parameter(Mandatory)] [string] $CompilerPath,
    [Parameter(Mandatory)] [string] $RuntimeReference,
    [Parameter(Mandatory)] [string] $FrameworkReferenceDirectory,
    [string] $JdkHome = $env:JAVA_HOME,
    [ValidateSet(11, 17)] [int] $JdkFeatureVersion = 11,
    [string[]] $AdditionalModules = @(),
    [string] $BuildJdkHome
)

$ErrorActionPreference = 'Stop'
# JavaFX's desktop renderer uses sun.misc.Unsafe from jdk.unsupported.
if ($JdkFeatureVersion -eq 17 -and $AdditionalModules -contains 'java.desktop' -and $AdditionalModules -notcontains 'jdk.unsupported') {
    $AdditionalModules += 'jdk.unsupported'
}

if ($AdditionalModules.Count -ne 0 -and $JdkFeatureVersion -ne 17) {
    throw 'Additional bootstrap modules require OpenJDK 17.'
}
$repository = (Resolve-Path "$PSScriptRoot/../../..").Path
$overlayDirectory = Join-Path $PSScriptRoot "../openjdk$JdkFeatureVersion"
$overlayPatch = Join-Path $overlayDirectory 'java.base.patch'
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
if (!(Select-String -LiteralPath (Join-Path $jdk 'release') -Pattern "^JAVA_VERSION=`"${JdkFeatureVersion}(?:[.+-]|`")" -Quiet)) {
    throw "Expected an OpenJDK $JdkFeatureVersion home with sources and JMODs at $jdk."
}
$javaBuild = (Resolve-Path -LiteralPath $JavaBuildDirectory).Path
$compiler = (Resolve-Path -LiteralPath $CompilerPath).Path
$runtime = (Resolve-Path -LiteralPath $RuntimeReference).Path
$framework = (Resolve-Path -LiteralPath $FrameworkReferenceDirectory).Path
$buildJdk = if ($BuildJdkHome) { (Resolve-Path -LiteralPath $BuildJdkHome).Path } else { $jdk }
$targetSystem = @()
if ($buildJdk -cne $jdk) {
    if (!(Select-String -LiteralPath (Join-Path $buildJdk 'release') -Pattern "^JAVA_VERSION=`"${JdkFeatureVersion}(?:[.+-]|`")" -Quiet)) {
        throw "Expected an OpenJDK $JdkFeatureVersion build JDK at $buildJdk."
    }
    $targetSystem = @('--system', $jdk)
}
$exeSuffix = if ([IO.Path]::DirectorySeparatorChar -eq '\') { '.exe' } else { '' }
$javac = Join-Path $buildJdk "bin/javac$exeSuffix"
$jar = Join-Path $buildJdk "bin/jar$exeSuffix"
$jmod = Join-Path $buildJdk "bin/jmod$exeSuffix"
$javaBaseJmod = Join-Path $jdk 'jmods/java.base.jmod'

$additionalJmods = [Collections.Generic.List[string]]::new()
$resolvedModules = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
$null = $resolvedModules.Add('java.base')
$requestedModules = [Collections.Generic.Queue[string]]::new()
foreach ($module in $AdditionalModules) {
    $requestedModules.Enqueue($module)
}
while ($requestedModules.Count -ne 0) {
    $module = $requestedModules.Dequeue()
    if ($module -cnotmatch '^[a-zA-Z0-9_]+(\.[a-zA-Z0-9_]+)*$') {
        throw "Invalid OpenJDK module name: $module"
    }
    if (!$resolvedModules.Add($module)) { continue }

    $moduleArchive = Join-Path $jdk "jmods/$module.jmod"
    if (!(Test-Path -LiteralPath $moduleArchive -PathType Leaf)) {
        throw "OpenJDK module $module is missing from $jdk."
    }
    $descriptor = & $jmod describe $moduleArchive
    if ($LASTEXITCODE -ne 0) { throw "Could not read the $module module descriptor." }
    foreach ($line in $descriptor) {
        if ($line -cmatch '^requires (\S+)(.*)$' -and ($Matches[2].Trim() -split '\s+') -cnotcontains 'static') {
            $requestedModules.Enqueue($Matches[1])
        }
    }
    $additionalJmods.Add($moduleArchive)
}

$legacyClasses = Join-Path $javaBuild 'classes'
$output = (New-Item -ItemType Directory -Force $OutputDirectory).FullName
$work = (New-Item -ItemType Directory (Join-Path $output ([Guid]::NewGuid().ToString('N')))).FullName
$sources = (New-Item -ItemType Directory "$work/sources").FullName
$overlays = (New-Item -ItemType Directory "$work/classes").FullName
$threadSources = (New-Item -ItemType Directory "$work/thread-source").FullName
$threadClasses = (New-Item -ItemType Directory "$work/thread-classes").FullName
$patchWindowsDesktop = $resolvedModules.Contains('java.desktop') -and
    (Select-String -LiteralPath "$jdk/release" -Pattern '^OS_NAME="Windows"$' -Quiet)
$threadSource = [IO.File]::ReadAllText("$repository/src/IKVM.Java/local/java/lang/Thread.java")
[IO.File]::WriteAllText("$threadSources/Thread.java", $threadSource.Replace("`r`n", "`n"))

$files = @(Select-String -LiteralPath $overlayPatch -Pattern '^\+\+\+ b/(.+\.java)$' | ForEach-Object {
    $_.Matches[0].Groups[1].Value
})
$sourceArchive = [IO.Compression.ZipFile]::OpenRead((Join-Path $jdk 'lib/src.zip'))
try {
    foreach ($file in $files) {
        $entry = $sourceArchive.GetEntry("java.base/$file")
        if ($null -eq $entry) { throw "The JDK source archive does not contain java.base/$file." }
        $target = Join-Path $sources $file
        $null = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($target))
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target)
    }
    if ($patchWindowsDesktop) {
        $desktopSources = Join-Path $work 'desktop-sources'
        $desktopPatch = Join-Path $overlayDirectory 'java.desktop.windows.patch'
        $desktopJavaFiles = @(Select-String -LiteralPath $desktopPatch -Pattern '^\+\+\+ b/(.+\.java)$' | ForEach-Object {
            $file = $_.Matches[0].Groups[1].Value
            $entry = $sourceArchive.GetEntry("java.desktop/$file")
            if ($null -eq $entry) { throw "The JDK source archive does not contain java.desktop/$file." }
            $target = Join-Path $desktopSources $file
            $null = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($target))
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target)
            $target
        })
    }
} finally {
    $sourceArchive.Dispose()
}

# Give git apply a directory without a containing checkout so it applies paths relative to the extracted sources.
$previousCeiling = $env:GIT_CEILING_DIRECTORIES
try {
    $env:GIT_CEILING_DIRECTORIES = $work
    git -C $sources apply --no-index $overlayPatch
    if ($LASTEXITCODE -ne 0) { throw "OpenJDK source patch failed. Sources are in $sources." }
    git -C $threadSources apply --no-index "$PSScriptRoot/Thread.patch"
    if ($LASTEXITCODE -ne 0) { throw "IKVM Thread source patch failed. Sources are in $threadSources." }
    if ($patchWindowsDesktop) {
        git -C $desktopSources apply --no-index $desktopPatch
        if ($LASTEXITCODE -ne 0) { throw "The Windows desktop source patch failed. Sources are in $desktopSources." }
    }
} finally {
    $env:GIT_CEILING_DIRECTORIES = $previousCeiling
}

$helperClasses = @('ikvm/runtime/Util.class', 'ikvm/runtime/AssemblyClassLoader.class', 'ikvm/lang/Internal.class',
    'ikvm/lang/Property.class', 'ikvm/internal/CallerID.class', 'java/lang/ClassSerializationProxy.class')
foreach ($file in $helperClasses) {
    $target = Join-Path $sources $file
    $null = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($target))
    Copy-Item -LiteralPath (Join-Path $legacyClasses $file) -Destination $target
}

$responseFiles = @(Get-ChildItem -LiteralPath $javaBuild -File -Filter 'IKVM.Java.runtime.*.javac.rsp')
if ($responseFiles.Count -ne 1) {
    throw "Expected one IKVM.Java.runtime.*.javac.rsp in $javaBuild. Pass a platform-specific baseline Java build directory."
}
$responseFile = $responseFiles[0].FullName
$response = Get-Content -LiteralPath $responseFile
$bootClasspath = [Array]::IndexOf($response, '-bootclasspath')
if ($bootClasspath -lt 0 -or $bootClasspath + 1 -ge $response.Count) {
    throw "The javac response file does not specify a boot class path: $responseFile."
}
$requiredStubs = @('IKVM.Runtime.jar', 'System.Runtime.jar', 'System.Diagnostics.StackTrace.jar')
$legacyBootClasspath = $response[$bootClasspath + 1].Trim('"')
$stubs = @($legacyBootClasspath.Split([IO.Path]::PathSeparator) |
    Where-Object { (Split-Path $_ -Leaf) -in $requiredStubs })
if ($stubs.Count -ne $requiredStubs.Count) { throw "The javac response file does not identify the required stub JARs." }
foreach ($stub in $stubs) { $null = Get-Item -LiteralPath $stub }

$patchModuleEntries = @($sources)
if ($JdkFeatureVersion -eq 17) {
    # Resolve OpenJDK internals against their current bytecode before checking the CLR stub JARs.
    $moduleImage = Join-Path $work 'java-base'
    & $jmod extract --dir $moduleImage $javaBaseJmod
    if ($LASTEXITCODE -ne 0) { throw "Could not extract $javaBaseJmod." }
    $patchModuleEntries += Join-Path $moduleImage 'classes'
}
$modulePath = ($patchModuleEntries + $stubs) -join [IO.Path]::PathSeparator
$stringInterop = Join-Path $sources 'java/lang/StringInterop.java'
Copy-Item -LiteralPath "$overlayDirectory/java/lang/StringInterop.java" -Destination $stringInterop
$javaFiles = @($files | ForEach-Object { Join-Path $sources $_ }) + $stringInterop
& $javac @targetSystem --patch-module "java.base=$modulePath" -implicit:none '-XDignore.symbol.file' -d $overlays @javaFiles
if ($LASTEXITCODE -ne 0) { throw "The OpenJDK class patches did not compile. Sources are in $sources." }
if ($patchWindowsDesktop) {
    & $javac @targetSystem --patch-module "java.desktop=$desktopSources" -implicit:none '-XDignore.symbol.file' `
        -d $overlays @desktopJavaFiles
    if ($LASTEXITCODE -ne 0) { throw "The Windows desktop class patch did not compile. Sources are in $desktopSources." }
}

# IKVM's managed Thread implementation still uses the Java 8 class and stub APIs.
$threadBootClasspath = ($legacyClasses, $legacyBootClasspath -join [IO.Path]::PathSeparator).Replace('\', '/')
$threadResponse = Join-Path $work 'thread.javac.rsp'
$threadArgs = @('-source', '8', '-target', '8', '-encoding', 'UTF-8', '-parameters', '-implicit:none', '-nowarn',
    '-bootclasspath', ('"{0}"' -f $threadBootClasspath), '-d', ('"{0}"' -f $threadClasses.Replace('\', '/')),
    ('"{0}/Thread.java"' -f $threadSources.Replace('\', '/')))
[IO.File]::WriteAllLines($threadResponse, [string[]]$threadArgs)
& $javac "@$threadResponse"
if ($LASTEXITCODE -ne 0) { throw "The IKVM Thread source patch did not compile. Sources are in $threadSources." }

$helperJar = Join-Path $work 'ikvm-support.jar'
& $jar --create --file $helperJar -C $legacyClasses ikvm
if ($LASTEXITCODE -ne 0) { throw "Could not package existing IKVM helper classes into $helperJar." }

[xml]$map = Get-Content -LiteralPath "$repository/src/IKVM.Java/map.xml" -Raw
$namespaces = [Xml.XmlNamespaceManager]::new($map.NameTable)
$namespaces.AddNamespace('m', $map.DocumentElement.NamespaceURI)
$stringClass = $map.SelectSingleNode("//m:class[@name='java.lang.String']", $namespaces)
$constructor = $stringClass.SelectSingleNode('m:clinit/m:body/m:newobj', $namespaces)
if ($constructor.PreviousSibling.LocalName -ne 'ldnull') { throw 'The case-insensitive comparator remap has changed.' }
$null = $constructor.ParentNode.RemoveChild($constructor.PreviousSibling)
$constructor.SetAttribute('sig', '()V')
$stringRemapPaths = @("$PSScriptRoot/String.remap.xml")
if ($JdkFeatureVersion -eq 17) {
    $signature = $stringClass.SelectSingleNode('m:attribute[@type="IKVM.Attributes.SignatureAttribute"]', $namespaces)
    $null = $stringClass.RemoveChild($signature)
    $contentEquals = $stringClass.SelectSingleNode('m:method[@name="contentEquals" and @sig="(Ljava.lang.CharSequence;)Z"]/m:redirect', $namespaces)
    $contentEquals.SetAttribute('class', 'java.lang.StringInterop')
    $stringRemapPaths += "$overlayDirectory/String.remap.xml"
}
foreach ($stringRemapPath in $stringRemapPaths) {
    [xml]$stringRemap = Get-Content -LiteralPath $stringRemapPath -Raw
    foreach ($member in $stringRemap.DocumentElement.ChildNodes) {
        $null = $stringClass.AppendChild($map.ImportNode($member, $true))
    }
}
$byteConstructors = @('([B)V', '([BII)V', '([BLjava.lang.String;)V', '([BIILjava.lang.String;)V',
    '([BLjava.nio.charset.Charset;)V', '([BIILjava.nio.charset.Charset;)V')
foreach ($signature in $byteConstructors) {
    $redirect = $stringClass.SelectSingleNode("m:constructor[@sig='$signature']/m:redirect", $namespaces)
    $redirect.SetAttribute('class', 'java.lang.StringInterop')
    $redirect.SetAttribute('name', 'decode')
}
foreach ($signature in '()[B', '(Ljava.lang.String;)[B', '(Ljava.nio.charset.Charset;)[B') {
    $redirect = $stringClass.SelectSingleNode("m:method[@name='getBytes' and @sig='$signature']/m:redirect", $namespaces)
    $redirect.SetAttribute('class', 'java.lang.StringInterop')
}
$lambdaCompiler = $map.SelectSingleNode("//m:class[@name='java.lang.invoke.LambdaForm']/m:method[@name='compileToBytecode']", $namespaces)
$lambdaCompiler.SetAttribute('sig', '()V')
$lambdaGeneratorCall = $lambdaCompiler.SelectSingleNode('m:replace-method-call/m:code/m:call', $namespaces)
$lambdaNameReceiver = $map.CreateElement('ldarg_0', $map.DocumentElement.NamespaceURI)
$lambdaNameCall = $map.CreateElement('call', $map.DocumentElement.NamespaceURI)
$lambdaNameCall.SetAttribute('class', 'java.lang.invoke.LambdaForm')
$lambdaNameCall.SetAttribute('name', 'lambdaName')
$lambdaNameCall.SetAttribute('sig', '()Ljava.lang.String;')
$null = $lambdaGeneratorCall.ParentNode.InsertBefore($lambdaNameReceiver, $lambdaGeneratorCall)
$null = $lambdaGeneratorCall.ParentNode.InsertBefore($lambdaNameCall, $lambdaGeneratorCall)
$lambdaGeneratorCall.SetAttribute('sig', '(Ljava.lang.invoke.LambdaForm;Ljava.lang.invoke.MethodType;Ljava.lang.String;)Ljava.lang.invoke.MemberName;')
$pairwiseConversion = $map.SelectSingleNode("//m:class[@name='java.lang.invoke.MethodHandleImpl']/m:method[@name='makePairwiseConvert']", $namespaces)
$null = $pairwiseConversion.ParentNode.RemoveChild($pairwiseConversion)
$remap = Join-Path $work 'map.xml'
$map.Save($remap)

$helpers = @(Get-ChildItem "$legacyClasses/java/lang" -Filter '*.class' |
    Where-Object Name -Match '^(StringHelper|ThrowableHelper|LangHelper|ClassSerializationProxy)(\$.*)?\.class$' |
    ForEach-Object FullName)
$patchedClasses = @(Get-ChildItem $overlays -Recurse -Filter '*.class' | ForEach-Object FullName)
$patchedThread = @(Get-ChildItem $threadClasses -Recurse -Filter '*.class' | ForEach-Object FullName)
$references = @(Get-ChildItem $framework -Filter '*.dll' | ForEach-Object { "-reference:$($_.FullName)" })
$version = [Reflection.AssemblyName]::GetAssemblyName($runtime).Version
$javaAssembly = Join-Path $work 'IKVM.Java.dll'
# Match the normal class library build's final-field ABI for managed runtime callers.
$options = @('-bootstrap', '-nostdlib', '-strictfinalfieldsemantics', '-target:library', '-assembly:IKVM.Java', "-version:$version",
    "-out:$javaAssembly", "-keyfile:$repository/ikvm.snk", "-runtime:$runtime", "-reference:$runtime",
    "-assemblyattributes:$legacyClasses/__AssemblyInfo.class", "-lib:$framework", "-remap:$remap")
$compilerArgs = $options + $references + @($helperJar) + $helpers + $patchedClasses + $patchedThread + @($javaBaseJmod) + $additionalJmods.ToArray()
$compilerResponse = Join-Path $work 'ikvmc.rsp'
[IO.File]::WriteAllLines($compilerResponse, [string[]]($compilerArgs | ForEach-Object { '"{0}"' -f $_ }))
if ([IO.Path]::GetExtension($compiler) -eq '.dll') {
    dotnet $compiler "@$compilerResponse" *> "$work/ikvmc.log"
} else {
    & $compiler "@$compilerResponse" *> "$work/ikvmc.log"
}
if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $javaAssembly -PathType Leaf)) {
    throw "The bootstrap import did not produce an assembly. See $work/ikvmc.log."
}

if ($JdkFeatureVersion -eq 17) {
    $runtimeData = (New-Item -ItemType Directory "$work/lib").FullName
    Copy-Item -LiteralPath (Join-Path $jdk 'lib/tzdb.dat') -Destination $runtimeData

    $moduleDirectory = (New-Item -ItemType Directory "$work/modules").FullName
    $workPrefix = $work + [IO.Path]::DirectorySeparatorChar
    foreach ($moduleArchive in @($javaBaseJmod) + $additionalJmods.ToArray()) {
        $module = [IO.Path]::GetFileNameWithoutExtension($moduleArchive)
        $extracted = $moduleImage
        if ($module -cne 'java.base') {
            $extracted = Join-Path $work "jmod-$module"
            & $jmod extract --dir $extracted $moduleArchive
            if ($LASTEXITCODE -ne 0) { throw "Could not extract $moduleArchive." }
        }
        # Preserve the original class and resource bytes for the JDK's recorded module hashes.
        $classes = (Resolve-Path -LiteralPath (Join-Path $extracted 'classes')).Path
        $destination = Join-Path $moduleDirectory $module
        if (!$classes.StartsWith($workPrefix, [StringComparison]::Ordinal) -or
            ![IO.Path]::GetFullPath($destination).StartsWith($workPrefix, [StringComparison]::Ordinal)) {
            throw "Module staging path is outside $work."
        }
        [IO.Directory]::Move($classes, $destination)
    }
}

Get-Item -LiteralPath $javaAssembly
