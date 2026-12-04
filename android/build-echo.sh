#!/bin/sh
# Builds libxenon_echo.so, Echo.kt's echo canceller, for every phone: WebRTC's
# audio processing as PulseAudio packs it (webrtc-audio-processing), built
# static with the NDK, and app/src/main/cpp/echo.cpp on top, which also uses
# AEC3's own header from the source. Prints the folder that holds it. It is
# kept in the cache by its release, this script and echo.cpp, so a machine
# builds it once. Needs the NDK (ANDROID_NDK_ROOT, or the newest in
# ANDROID_HOME) and uv, which runs meson.
set -eu
APM=2.1
SUM=ae9302824b2038d394f10213cab05312c564a038434269f11dbf68f511f9f9fe
API=28
here=$(cd "$(dirname "$0")" && pwd)
key=$(cat "$here/build-echo.sh" "$here/app/src/main/cpp/echo.cpp" | shasum -a 256 | cut -c1-12)
out=${XDG_CACHE_HOME:-$HOME/.cache}/xenon-echo/$APM-$key/android
if [ -f "$out/libxenon_echo.so" ]; then
	echo "$out"
	exit 0
fi
ndk=${ANDROID_NDK_ROOT:-$(ls -d "${ANDROID_HOME:?set ANDROID_HOME or ANDROID_NDK_ROOT}"/ndk/* | sort -V | tail -1)}
bin=$(ls -d "$ndk"/toolchains/llvm/prebuilt/*/bin)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL -o "$tmp/apm.tar.xz" "https://freedesktop.org/software/pulseaudio/webrtc-audio-processing/webrtc-audio-processing-$APM.tar.xz"
echo "$SUM  $tmp/apm.tar.xz" | shasum -a 256 -c - >&2
tar -xJf "$tmp/apm.tar.xz" -C "$tmp"
cat > "$tmp/cross.ini" <<INI
[binaries]
c = '$bin/aarch64-linux-android$API-clang'
cpp = '$bin/aarch64-linux-android$API-clang++'
ar = '$bin/llvm-ar'
strip = '$bin/llvm-strip'

[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'aarch64'
endian = 'little'
INI
# With the abseil the release names, not one the machine may have.
meson() { nice -n 19 uvx --from meson==1.12.1 --with ninja==1.13.0 meson "$@"; }
meson setup "$tmp/build" "$tmp/webrtc-audio-processing-$APM" --cross-file "$tmp/cross.ini" --prefix "$tmp/install" \
	--default-library=static --buildtype=release --force-fallback-for=abseil-cpp >&2
meson install -C "$tmp/build" >&2
mkdir -p "$tmp/out"
# Static C++, so the app needs no libc++_shared.so; 16 KB pages, as Android 15 wants.
"$bin/aarch64-linux-android$API-clang++" -std=c++17 -O2 -shared -fPIC -static-libstdc++ \
	-DWEBRTC_POSIX -DWEBRTC_LINUX -DWEBRTC_ANDROID -DWEBRTC_APM_DEBUG_DUMP=0 \
	-I"$tmp/install/include" -I"$tmp/install/include/webrtc-audio-processing-2" -I"$tmp/webrtc-audio-processing-$APM/webrtc" \
	"$here/app/src/main/cpp/echo.cpp" \
	-Wl,--start-group $(find "$tmp/build" -name '*.a' | sort) -Wl,--end-group \
	-llog -lm -Wl,-z,max-page-size=16384 -Wl,--gc-sections -s \
	-o "$tmp/out/libxenon_echo.so"
mkdir -p "$(dirname "$out")"
mv "$tmp/out" "$out"
echo "$out"
