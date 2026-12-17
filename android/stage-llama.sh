#!/bin/sh
# Puts llama-server for local models, built by ../core/llama/build.sh for
# every phone, into jniLibs with its libraries. It is named lib*.so so the
# phone installs it as a file it can run, beside the libraries it loads.
# Hearing's libraries go beside it, from ../core/hearing/build.sh, and
# the echo canceller, from build-echo.sh.
set -eu
cd "$(dirname "$0")"
rm -rf app/src/*/jniLibs
out=app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
lib=$(../core/llama/build.sh android)
cp "$lib"/*.so "$out"/
cp "$lib"/llama-server "$out"/libllama-server.so
cp "$(../core/hearing/build.sh android)"/*.so "$out"/
cp "$(./build-echo.sh)"/*.so "$out"/
