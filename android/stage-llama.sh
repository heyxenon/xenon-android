#!/bin/sh
# Puts what local models need into jniLibs: the llama.cpp release that Kronk
# pins, and libffi built with the NDK (Android doesn't ship it).
set -eu
LLAMA=b12283
LLAMA_SHA256=96c61952425f2d61a48835e056238c1fd3b5b59aece70af82c3953da61661d9e
LIBFFI=3.8.1
LIBFFI_SHA256=81e879c094cc5ec3186c48510c6385ac6b3e866192e8bc71a35245703757ee40

cd "$(dirname "$0")"
out=app/src/main/jniLibs/arm64-v8a
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$out"

curl -fsSL -o "$tmp/llama.tar.gz" "https://github.com/ggml-org/llama.cpp/releases/download/$LLAMA/llama-$LLAMA-bin-android-arm64.tar.gz"
echo "$LLAMA_SHA256  $tmp/llama.tar.gz" | shasum -a 256 -c -
tar -xzf "$tmp/llama.tar.gz" -C "$tmp"
cp "$tmp/llama-$LLAMA"/libllama.so "$tmp/llama-$LLAMA"/libmtmd.so "$tmp/llama-$LLAMA"/libggml*.so "$out"/
rm -f "$out/libggml-rpc.so"

curl -fsSL -o "$tmp/libffi.tar.gz" "https://github.com/libffi/libffi/releases/download/v$LIBFFI/libffi-$LIBFFI.tar.gz"
echo "$LIBFFI_SHA256  $tmp/libffi.tar.gz" | shasum -a 256 -c -
tar -xzf "$tmp/libffi.tar.gz" -C "$tmp"
ndk=${ANDROID_NDK_HOME:-$(ls -d "${ANDROID_HOME:?Set ANDROID_HOME.}"/ndk/* | sort -V | tail -1)}/toolchains/llvm/prebuilt/$(uname -s | tr A-Z a-z)-x86_64/bin
(cd "$tmp/libffi-$LIBFFI" && ./configure -q --host=aarch64-linux-android --prefix="$tmp/ffi" CC="$ndk/aarch64-linux-android26-clang" --disable-static --disable-docs && make -s install)
cp "$tmp/ffi/lib/libffi.so" "$out"/
