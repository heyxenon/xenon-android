#!/bin/sh
# Puts what local models need into jniLibs: the llama.cpp release that Kronk
# pins, for any phone and for Snapdragon, into the app, and libffi built with
# the NDK (Android doesn't ship it) into the shared module, as the phone and
# the watch both load it with xenon's Go library.
set -eu
LLAMA=b12283
LLAMA_SHA256=96c61952425f2d61a48835e056238c1fd3b5b59aece70af82c3953da61661d9e
LLAMA_SNAPDRAGON_SHA256=02bf8bd14e4113160c8c0d3cf2fb4ad729051261946a6d182e5b15e0053978eb
LIBFFI=3.8.1
LIBFFI_SHA256=81e879c094cc5ec3186c48510c6385ac6b3e866192e8bc71a35245703757ee40

cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
rm -rf app/src/*/jniLibs shared/src/*/jniLibs

stage() {
	flavour=$1 release=$2 sha=$3 libdir=$4
	out=app/src/$flavour/jniLibs/arm64-v8a
	mkdir -p "$out" "$tmp/$flavour"
	curl -fsSL -o "$tmp/$flavour.tar.gz" "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA/llama-$LLAMA-bin-$release.tar.gz"
	echo "$sha  $tmp/$flavour.tar.gz" | shasum -a 256 -c -
	tar -xzf "$tmp/$flavour.tar.gz" -C "$tmp/$flavour"
	lib=$tmp/$flavour/llama-$LLAMA/$libdir
	cp "$lib"/libllama.so "$lib"/libmtmd.so "$lib"/libggml*.so "$out"/
	rm -f "$out/libggml-rpc.so"
}
stage generic android-arm64 "$LLAMA_SHA256" .
stage snapdragon android-arm64-snapdragon "$LLAMA_SNAPDRAGON_SHA256" lib

out=shared/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
curl -fsSL -o "$tmp/libffi.tar.gz" "https://github.com/libffi/libffi/releases/download/v$LIBFFI/libffi-$LIBFFI.tar.gz"
echo "$LIBFFI_SHA256  $tmp/libffi.tar.gz" | shasum -a 256 -c -
tar -xzf "$tmp/libffi.tar.gz" -C "$tmp"
ndk=${ANDROID_NDK_HOME:-$(ls -d "${ANDROID_HOME:?Set ANDROID_HOME.}"/ndk/* | sort -V | tail -1)}/toolchains/llvm/prebuilt/$(uname -s | tr A-Z a-z)-x86_64/bin
(cd "$tmp/libffi-$LIBFFI" && ./configure -q --host=aarch64-linux-android --prefix="$tmp/ffi" CC="$ndk/aarch64-linux-android26-clang" --disable-static --disable-docs && make -s install)
cp "$tmp/ffi/lib/libffi.so" "$out"/
