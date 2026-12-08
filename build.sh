#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

: "${JAVA_HOME:=/home/reich/tools/jdk-17.0.21+9}"
: "${ANDROID_HOME:=/home/reich/android-sdk}"
export JAVA_HOME ANDROID_HOME
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

GRADLE="${GRADLE:-/home/reich/.gradle/wrapper/dists/gradle-8.8-all/6gdy1pgp427xkqcjbxw3ylt6h/gradle-8.8/bin/gradle}"
if [ ! -x "$GRADLE" ]; then
    if [ -x ./gradlew ]; then
        GRADLE=./gradlew
    elif command -v gradle >/dev/null 2>&1; then
        GRADLE="$(command -v gradle)"
    fi
fi

if [ ! -f local.properties ]; then
    echo "sdk.dir=$ANDROID_HOME" > local.properties
fi

TASK="${1:-assembleDebug}"
shift || true

ARGS=()
MACHINE="$(uname -m)"
if [ "$MACHINE" = "aarch64" ] || [ "$MACHINE" = "arm64" ]; then
    # AGP downloads an x86_64 aapt2 by default; use the SDK's native binary instead.
    AAPT2="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -name aapt2 -type f 2>/dev/null | sort -V | tail -1 || true)"
    if [ -n "$AAPT2" ]; then
        ARGS+=("-Pandroid.aapt2FromMavenOverride=$AAPT2")
    fi
fi

"$GRADLE" "$TASK" "${ARGS[@]}" --no-daemon "$@"

case "$TASK" in
    assembleRelease) APK=app/build/outputs/apk/release/app-release.apk ;;
    *) APK=app/build/outputs/apk/debug/app-debug.apk ;;
esac

echo "APK: $(pwd)/$APK"
if [ -d /sdcard/Download ] && [ -f "$APK" ]; then
    cp "$APK" /sdcard/Download/AirLink.apk
    echo "Copied to /sdcard/Download/AirLink.apk"
fi
