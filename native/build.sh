#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to an NDK r27d or newer}"
DEST="$PWD/../app/src/main/jniLibs"
BUILD=${BUILD:-"$PWD/build"}
mkdir -p "$BUILD" "$DEST"
tar -xzf LibRaw-0.22.3.tar.gz -C "$BUILD"
cp Application.mk Android.mk bridge.cpp "$BUILD/"
cd "$BUILD"
"$ANDROID_NDK_HOME/ndk-build" NDK_PROJECT_PATH="$PWD" APP_BUILD_SCRIPT="$PWD/Android.mk" NDK_APPLICATION_MK="$PWD/Application.mk" NDK_LIBS_OUT="$DEST" -j4
