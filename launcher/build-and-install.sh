#!/bin/sh
# Upstream-compatible build-and-install.sh for CleanYourTV Cirebon & Football Mod
set -e

SCRIPT_DIR=$( cd "${0%/*}" && pwd -P )
ROOT_DIR=$( cd "$SCRIPT_DIR/.." && pwd -P )

if [ -z "$TV_HOST" ]; then
    echo "Building APK only (set TV_HOST=<tv_ip> to also install over Wi-Fi ADB)..."
    cd "$ROOT_DIR"
    ./gradlew assembleRelease --no-daemon
    echo "APK built at: launcher/app/build/outputs/apk/release/app-release.apk"
    exit 0
fi

cd "$ROOT_DIR"
if [ "${SKIP_BUILD:-0}" != "1" ]; then
    ./gradlew assembleRelease --no-daemon
fi

APK_PATH="$ROOT_DIR/launcher/app/build/outputs/apk/release/app-release.apk"
echo "Installing $APK_PATH to TV at $TV_HOST..."
adb connect "$TV_HOST:5555"
adb -s "$TV_HOST:5555" install -r "$APK_PATH"
adb -s "$TV_HOST:5555" shell cmd package set-home-activity --user 0 com.crb.tv/.MainActivity
adb -s "$TV_HOST:5555" shell settings put secure screensaver_components com.crb.tv/.ClockDream || true
adb -s "$TV_HOST:5555" shell settings put secure screensaver_enabled 1 || true
adb -s "$TV_HOST:5555" shell am start -n com.crb.tv/.MainActivity
echo "Done! CleanYourTV Cirebon & Football Mod is now active on $TV_HOST."
