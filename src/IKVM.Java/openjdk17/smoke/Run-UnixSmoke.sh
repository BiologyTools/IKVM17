#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 4 ]]; then
    echo "Usage: $0 LAUNCHER_DIRECTORY IKVMC REFERENCE_PACK OUTPUT_DIRECTORY" >&2
    exit 2
fi

launcher=$(cd -- "$1" && pwd -P)
compiler=$(cd -- "$(dirname -- "$2")" && pwd -P)/$(basename -- "$2")
references=$(cd -- "$3" && pwd -P)
jdk=$(cd -- "${JAVA_HOME:?Set JAVA_HOME to the Java 17 JDK used for the staged image}" && pwd -P)
fixtures=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)

if [[ ! -x $launcher/java || ! -f $launcher/IKVM.Java.dll || ! -f $launcher/ikvm.properties ]]; then
    echo "Stage the Java 17 launcher, class library, and ikvm.properties before running the smoke tests." >&2
    exit 2
fi

mkdir -p "$4"
output=$(cd -- "$4" && pwd -P)
work=$(mktemp -d "$output/ikvm17-smoke.XXXXXX")
mkdir "$work/launcher" "$work/classes"
cp -a "$launcher/." "$work/launcher/"

importer=("$compiler")
if [[ $compiler == *.dll ]]; then
    importer=(dotnet "$compiler")
fi

tests=(BootModule17Smoke String17Smoke UnixNio17Smoke Network17Smoke
    Atomic17Smoke Serialization17Smoke ReferenceProcessing17Smoke TrustStore17Smoke)
if [[ $(uname -s) == Linux ]]; then
    tests+=(WatchService17Smoke)
fi

cd "$work/launcher"
for name in "${tests[@]}"; do
    classes="$work/classes/$name"
    mkdir "$classes"
    "$jdk/bin/javac" --release 17 -d "$classes" "$fixtures/$name.java"
    jar="$work/$name.jar"
    "$jdk/bin/jar" --create --file "$jar" --main-class "$name" -C "$classes" .
    set --
    if [[ $name == TrustStore17Smoke ]]; then
        set -- "$jdk/lib/security/cacerts"
    fi

    printf 'Stock Java %s\n' "$name"
    "$jdk/bin/java" -jar "$jar" "$@"
    printf 'IKVM launcher %s\n' "$name"
    ./java -jar "$jar" "$@"
    printf 'ikvmc %s\n' "$name"
    "${importer[@]}" -target:exe "-out:$name.exe" -runtime:IKVM.Runtime.dll -reference:IKVM.Java.dll "-lib:$references" "$jar"
    dotnet exec --runtimeconfig java.runtimeconfig.json --depsfile java.deps.json "$name.exe" "$@"
done
