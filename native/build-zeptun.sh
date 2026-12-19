#!/usr/bin/env bash
set -euo pipefail
out="$PWD/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$out" app/src/main/assets/licenses
cp zeptun/LICENSE app/src/main/assets/licenses/zeptun.txt
(cd zeptun && zig build -Dtarget=aarch64-linux-android -Doptimize=small)
cc="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
"$cc" -std=c11 -O2 -Wall -Wextra -Werror -fPIE -pie -Wl,-z,max-page-size=16384 \
    -Izeptun/include native/zeptun.c zeptun/zig-out/lib/libzeptun.a -llog -lm -o "$out/libzeptun.so"
readelf -lW "$out/libzeptun.so" | awk '$1=="LOAD"{n++; if ($NF!="0x4000") exit 1} END{if (!n) exit 1}'
