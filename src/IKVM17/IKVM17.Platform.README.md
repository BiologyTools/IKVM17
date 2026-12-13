# IKVM17 operating system packages

Each package contains the IKVM Java 17 runtime and compiler for one operating system. `IKVM17.Windows` supports `win-x64`; `IKVM17.Linux` supports `linux-x64` and `linux-arm64`; and `IKVM17.macOS` supports `osx-x64` and `osx-arm64`. Install the package matching the target platform. Set `RuntimeIdentifier` when targeting a runtime other than the build host.

The compiler runs on the build host. When cross-building from a different operating system, set `IkvmBootstrapCompilerDirectory` to the `tools/<host-rid>` directory of a compatible IKVM17 package for the build host. Applications target .NET 8 or later; the Linux and macOS compilers require .NET 10 on the build host.

Windows x64 uses the Java 17 runtime tested with QuPath. The Linux and macOS payloads are from the older IKVM17 8.16.1 preview and do not include the newer Windows shutdown fix or the `jdk.xml.dom`, `jdk.jsobject`, and `jdk.unsupported.desktop` modules. QuPath compatibility on these systems has not been verified. This split reduces package size; it does not add platform features.
