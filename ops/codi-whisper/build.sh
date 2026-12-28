#!/usr/bin/env bash
set -euo pipefail
: "${WORK:?set WORK to a build directory}"
src=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$WORK"
if [[ ! -d "$WORK/whisper/.git" ]]; then
    git clone --quiet --depth 1 --branch v1.8.2 https://github.com/ggml-org/whisper.cpp "$WORK/whisper"
fi
test "$(git -C "$WORK/whisper" rev-parse HEAD)" = 4979e04f5dcaccb36057e059bbaed8a2f5288315
target=${1:-host}
flags=()
if [[ $target == android ]]; then
    flags+=("-DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 -DANDROID_STL=c++_static)
fi
cmake -S "$src" -B "$WORK/$target" -DCMAKE_BUILD_TYPE=Release -DWHISPER_SOURCE="$WORK/whisper" "${flags[@]}"
cmake --build "$WORK/$target" --target codi-whisper --parallel 3
