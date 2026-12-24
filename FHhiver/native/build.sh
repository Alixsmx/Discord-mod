#!/bin/bash
# Buduje silnik 7-Zip dla Androida: ANDROID_HOME musi wskazywać SDK z NDK 28. Wynik: src/main/jniLibs/arm64-v8a/lib7zz.so
set -e
cd "$(dirname "$0")"; T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
git init -q "$T"; git -C "$T" fetch -q --depth 1 https://github.com/mcmilk/7-Zip-zstd f18acd2211968ce625766348f300e5a6d85b834d; git -C "$T" checkout -q FETCH_HEAD
git -C "$T" apply "$PWD/7zip.patch"
B=$(ls -d "$ANDROID_HOME"/ndk/28.*/toolchains/llvm/prebuilt/linux-x86_64/bin | tail -1)
make -j"$(nproc)" -C "$T/CPP/7zip/Bundles/Alone2" -f ../../cmpl_clang_arm64.mak CC="$B/aarch64-linux-android29-clang" CXX="$B/aarch64-linux-android29-clang++" CFLAGS_WARN_WALL=-Wall LIB2=-ldl \
  LDFLAGS_STATIC_3="-static-libstdc++ -s -Wl,--gc-sections -Wl,-z,max-page-size=16384"
install -D "$T/CPP/7zip/Bundles/Alone2/b/c_arm64/7zz" ../src/main/jniLibs/arm64-v8a/lib7zz.so
