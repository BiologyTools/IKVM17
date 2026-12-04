#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 4 || ( $1 != nio && $1 != zip && $1 != net && $1 != javajpeg ) ]]; then
    echo "Usage: $0 nio|zip|net|javajpeg OUTPUT_DIRECTORY OPENJDK_SOURCE_DIRECTORY BASELINE_NATIVE_DIRECTORY" >&2
    exit 2
fi

case ${IKVM_NATIVE_SYSTEM:-$(uname -s)} in
    Linux)
        platform=linux
        extension=so
        defines=(-D_GNU_SOURCE -D_LARGEFILE64_SOURCE)
        link_options=(-shared -Wl,-z,defs '-Wl,-rpath,$ORIGIN')
        ;;
    Darwin)
        platform=darwin
        extension=dylib
        defines=(-D_DARWIN_C_SOURCE -DMACOSX -D_ALLBSD_SOURCE)
        link_options=(-dynamiclib '-Wl,-rpath,@loader_path')
        ;;
    *)
        echo "This build needs Linux or macOS." >&2
        exit 2
        ;;
esac

jdk=$(cd -- "${JAVA_HOME:?Set JAVA_HOME to the matching full OpenJDK 11 or 17 JDK}" && pwd -P)
if [[ ! -f $jdk/release || ! -f $jdk/lib/src.zip || ! -f $jdk/include/$platform/jni_md.h ]]; then
    echo "Use a full OpenJDK 11 or 17 JDK for $platform with lib/src.zip and JNI headers." >&2
    exit 2
fi
jdk_feature=$(sed -nE 's/^JAVA_VERSION="([0-9]+)([.+-][^"]*)?"$/\1/p' "$jdk/release")
if [[ $jdk_feature != 11 && $jdk_feature != 17 ]]; then
    echo "Expected an OpenJDK 11 or 17 JDK at $jdk." >&2
    exit 2
fi
library=$1
if [[ $jdk_feature != 17 && ( $library == net || $library == javajpeg ) ]]; then
    echo "$library requires an OpenJDK 17 target." >&2
    exit 2
fi

build_jdk=$(cd -- "${IKVM_BUILD_JAVA_HOME:-$jdk}" && pwd -P)
suffix=
if [[ -f $build_jdk/bin/javac.exe ]]; then
    suffix=.exe
fi
javac=$build_jdk/bin/javac$suffix
jar=$build_jdk/bin/jar$suffix
if [[ ! -x $javac || ! -x $jar ]]; then
    echo "Use a JDK with runnable java tools at IKVM_BUILD_JAVA_HOME or JAVA_HOME." >&2
    exit 2
fi
javac_options=(-implicit:none -XDignore.symbol.file)
if [[ $build_jdk != "$jdk" ]]; then
    build_feature=$(sed -nE 's/^JAVA_VERSION="([0-9]+)([.+-][^"]*)?"$/\1/p' "$build_jdk/release")
    if [[ $build_feature != "$jdk_feature" ]]; then
        echo "The build and target JDKs must use the same Java feature version." >&2
        exit 2
    fi
    javac_options+=(--system "$jdk")
fi
mkdir -p "$2"
output=$(cd -- "$2" && pwd -P)
openjdk=$(cd -- "$3/src" && pwd -P)
baseline=$(cd -- "$4" && pwd -P)
base=$openjdk/java.base
repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../../.." && pwd)
work=$(mktemp -d "$output/$library.XXXXXX")
mkdir "$work/source" "$work/headers" "$work/classes"
binary=lib$library.$extension

includes=(-I"$work/headers" -I"$jdk/include" -I"$jdk/include/$platform"
    -I"$base/share/native/libjava" -I"$base/unix/native/libjava")
dependencies=(-liava -ljvm)
module=java.base
if [[ $platform == darwin ]]; then
    link_options+=("-Wl,-install_name,@rpath/$binary")
fi

if [[ $library == nio ]]; then
    mapped_memory=MappedByteBuffer
    if [[ $jdk_feature == 17 ]]; then
        mapped_memory=MappedMemoryUtils
    fi
    classes=(java/lang/{Integer,Long}.java "java/nio/$mapped_memory.java"
        sun/nio/ch/{FileChannelImpl,FileDispatcherImpl,FileKey,IOStatus,IOUtil,NativeThread}.java
        sun/nio/fs/{UnixCopyFile,UnixNativeDispatcher}.java)
    sources=("$base/unix/native/libnio/ch/"{FileChannelImpl,FileDispatcherImpl,FileKey,IOUtil,NativeThread}.c
        "$base/unix/native/libnio/fs/"{UnixCopyFile,UnixNativeDispatcher}.c
        "$base/unix/native/libnio/$mapped_memory.c")
    if [[ $jdk_feature == 17 ]]; then
        net_library=${IKVM_NET_LIBRARY:-}
        if [[ ! -f $net_library ]]; then
            echo "Set IKVM_NET_LIBRARY to the OpenJDK 17 libnet.$extension built by this script." >&2
            exit 2
        fi
        net_library=$(cd -- "$(dirname -- "$net_library")" && pwd -P)/$(basename -- "$net_library")
        classes+=(sun/nio/ch/{DatagramChannelImpl,DatagramDispatcher,SocketDispatcher,Net}.java
            sun/nio/ch/{InheritedChannel,NativeSocketAddress,UnixAsynchronousSocketChannelImpl,UnixDomainSockets,PollSelectorImpl}.java)
        sources+=("$base/share/native/libnio/ch/NativeSocketAddress.c"
            "$base/unix/native/libnio/ch/"{DatagramChannelImpl,DatagramDispatcher,SocketDispatcher,Net}.c
            "$base/unix/native/libnio/ch/"{InheritedChannel,UnixAsynchronousSocketChannelImpl,UnixDomainSockets,PollSelectorImpl}.c)
        sources+=("$repo/src/IKVM.Java/openjdk17/native/nio-compat.c")
        dependencies+=("$net_library")
    fi
    includes+=(-I"$openjdk/hotspot/share/include" -I"$openjdk/hotspot/os/posix/include"
        -I"$base/share/native/libnet" -I"$base/unix/native/libnet"
        -I"$base/share/native/libnio/ch" -I"$base/unix/native/libnio/ch")
    if [[ $platform == darwin ]]; then
        classes+=(sun/nio/fs/{BsdNativeDispatcher,MacOSXNativeDispatcher}.java)
        sources+=("$base/macosx/native/libnio/fs/"{BsdNativeDispatcher,MacOSXNativeDispatcher}.c)
        dependencies+=(-framework CoreFoundation)
        if [[ $jdk_feature == 17 ]]; then
            classes+=(sun/nio/ch/KQueue.java sun/nio/fs/UTIFileTypeDetector.java)
            sources+=("$base/macosx/native/libnio/ch/KQueue.c" "$base/macosx/native/libnio/fs/UTIFileTypeDetector.c")
            dependencies+=(-framework CoreServices)
        fi
    else
        classes+=(sun/nio/fs/LinuxNativeDispatcher.java)
        sources+=("$base/linux/native/libnio/fs/LinuxNativeDispatcher.c")
        dependencies+=(-ldl -pthread)
        if [[ $jdk_feature == 17 ]]; then
            classes+=(sun/nio/ch/{EPoll,EventFD}.java sun/nio/fs/LinuxWatchService.java)
            sources+=("$base/linux/native/libnio/ch/"{EPoll,EventFD}.c
                "$base/linux/native/libnio/fs/LinuxWatchService.c")
        fi
    fi
elif [[ $library == zip ]]; then
    legacy=$repo/ext/openjdk/jdk/src
    zip=$base/share/native/libzip
    classes=(java/util/zip/{Inflater,Deflater,Adler32,CRC32}.java)
    sources=("$zip/"{Adler32,CRC32,Inflater,Deflater}.c
        "$legacy/share/native/java/util/zip/zip_util.c" "$zip/zlib/"*.c)
    includes+=(-I"$legacy/share/javavm/export" -I"$legacy/solaris/javavm/export"
        -I"$legacy/share/native/java/io" -I"$legacy/solaris/native/java/io" -I"$zip/zlib")
    defines+=(-DHAVE_UNISTD_H)
    if [[ $platform == linux ]]; then
        defines+=(-DUSE_MMAP)
    fi
elif [[ $library == net ]]; then
    classes=(java/net/{Inet4Address,Inet4AddressImpl,Inet6Address,Inet6AddressImpl,InetAddress,NetworkInterface}.java
        java/net/{DatagramPacket,PlainDatagramSocketImpl,PlainSocketImpl}.java
        java/net/{SocketCleanable,SocketInputStream,SocketOptions,SocketOutputStream}.java
        sun/net/PortConfig.java sun/net/spi/DefaultProxySelector.java)
    sources=("$base/share/native/libnet/"*.c)
    for source in "$base/unix/native/libnet/"*.c; do
        if [[ $platform != darwin || ${source##*/} != DefaultProxySelector.c ]]; then
            sources+=("$source")
        fi
    done
    includes+=(-I"$openjdk/hotspot/share/include" -I"$openjdk/hotspot/os/posix/include"
        -I"$base/share/native/libnet" -I"$base/unix/native/libnet")
    if [[ $platform == darwin ]]; then
        sources+=("$base/macosx/native/libnet/"*.c)
        dependencies+=(-framework CoreFoundation -framework CoreServices)
    else
        sources+=("$base/linux/native/libnet/"*.c)
        dependencies+=(-ldl -pthread)
        link_options+=("-Wl,-soname,$binary")
    fi
else
    module=java.desktop
    jpeg=$openjdk/java.desktop/share/native/libjavajpeg
    classes=(com/sun/imageio/plugins/jpeg/{JPEGImageReader,JPEGImageWriter}.java)
    sources=("$jpeg/"*.c)
    includes+=(-I"$jpeg")
    defines+=(-fvisibility=hidden)
fi

if [[ $library == nio || $library == zip ]]; then
    sources+=("$repo/src/libnio/jni_onload.c")
fi

cd "$work/source"
module_sources=("${classes[@]/#/$module/}")
"$jar" -xf "$jdk/lib/src.zip" "${module_sources[@]}"
"$javac" "${javac_options[@]}" --patch-module "$module=$module" \
    -h "$work/headers" -d "$work/classes" "${module_sources[@]}"

if [[ $suffix == .exe ]]; then
    # Windows javac uses the Microsoft integer suffix for Java long constants.
    for header in "$work/headers/"*.h; do
        sed -E 's/([0-9])i64$/\1LL/' "$header" > "$header.tmp"
        mv "$header.tmp" "$header"
    done
fi

"${CC:-cc}" -std=c99 -fPIC -g -O1 "${link_options[@]}" "${defines[@]}" "${includes[@]}" \
    "${sources[@]}" -L"$baseline" "${dependencies[@]}" \
    -o "$work/$binary"
printf '%s\n' "$work/$binary"
