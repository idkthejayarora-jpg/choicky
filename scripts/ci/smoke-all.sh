#!/usr/bin/env bash
# Runs the emulator smoke test on the debug and release APKs.
# Both always run, so one failure doesn't hide the other.
set -u
cd "$(dirname "$0")/../.."
adb wait-for-device
# Render at 720x1600 @ 280 dpi: the same 411x914 dp layout as the Pixel 6 profile,
# with 2.25x fewer pixels for the software GPU (SwiftShader) to draw and blur.
adb shell wm size 720x1600
adb shell wm density 280
adb shell wm size; adb shell wm density
python3 scripts/ci/smoke.py out/debug-smoke.apk com.choicky.app.debug smoke/debug
debug=$?
python3 scripts/ci/smoke.py out/release-smoke.apk com.choicky.app smoke/release
release=$?
echo "debug=$debug release=$release"
exit $((debug | release))
