# IKVM17

IKVM17 is an experimental Java 17 runtime and bytecode compiler for .NET. It imports Java 17 class files (major version 61) and makes Java classes callable from C# through MSBuild's `IkvmReference`. The bundled NuGet package includes OpenJDK 17 classes, native runtime support, and the `ikvmc` compiler.

This source checkout starts from BiologyTools' OpenJDK 17 port at commit `f03a66e75ecc19c35392264c25b6197570c9c5fe`. It retains the [runtime and compiler source](IKVM.sln), [IKVM17 packaging project](src/IKVM17/IKVM17.csproj), and [license and notices](LICENSE.md).

## Run the Java 17 example

Install the .NET 10 SDK and a JDK with `javac` and `jar`. Set `JAVA_HOME` to the JDK directory. The example uses `javac --release 17` to compile [a Java record](examples/Java17Hello/Greeting.java), translates its JAR through `IkvmReference`, and calls it from [C#](examples/Java17Hello/Program.cs).

The preview package used by the example is `IKVM17.8.15.5-java17.8-qupath.nupkg`. Place it in `artifacts/feed` or use the feed that provides it. The package's application runtime targets .NET 8, and the example targets .NET 10.

```powershell
$env:JAVA_HOME = 'C:\Java\jdk-17'
$project = 'examples/Java17Hello/Java17Hello.csproj'
dotnet restore $project --source ./artifacts/feed --source https://api.nuget.org/v3/index.json
dotnet run --project $project -c Release --no-restore
```

Add a source for the shared IKVM and .NET dependencies if your environment uses a private or offline feed. The example checks that the runtime reports Java 17 and that the Java record and `HexFormat` calls return the expected values.

```text
Java 17.0.21.1+2
Hello, IKVM17!
HexFormat result: 11
```

## Use IKVM17 in another .NET project

```xml
<ItemGroup>
  <PackageReference Include="IKVM17" Version="8.15.5-java17.8-qupath" />
  <IkvmReference Include="lib/my-java-library.jar"
                 AssemblyName="MyJavaLibrary" AssemblyVersion="1.0.0.0" />
</ItemGroup>
```

Compile your Java sources for Java 17 and restore from a feed containing the IKVM17 package and its dependencies. The Java package names are available as .NET namespaces after the build.

## Build and verify the runtime

The [OpenJDK 17 build notes](doc/5.openjdk17-port.md) cover bootstrapping `IKVM.Java.dll` from a matching JDK, staging native images and compiler tools, and packing runtime-specific or bundled packages with `src/IKVM17/IKVM17.csproj`. Populate the pinned source submodules when preparing a full build from source.

The bundled preview includes `win-x64`, `linux-x64`, `linux-arm64`, `osx-x64`, and `osx-arm64` payloads. The included [package smoke test](src/IKVM.Java/openjdk17/smoke/Run-PackageSmoke.ps1) checks the selected payload, translates Java 17 and multi-release JARs, and runs a relocated .NET 8 consumer. Pass the matching JDK used for the target runtime image when running its trust-store check.

On Windows x64, the .NET 10 example passed with class-file version 61. The relocated .NET 8 consumer passed the Java 17 boot, multi-release JAR, and bundled trust-store checks. The Windows preview trust store differs from the separately installed JDK used to compile the fixtures, so the final trust-store check compared the deployed runtime with the store from the package archive.

This is a preview. Applications that depend on JavaFX or additional JNI libraries need their own runtime checks.

## Upstream

IKVM17 builds on [IKVM](https://github.com/ikvmnet/ikvm), [BiologyTools' IKVM fork](https://github.com/BiologyTools/ikvm), and [OpenJDK 17](https://github.com/openjdk/jdk17u).
