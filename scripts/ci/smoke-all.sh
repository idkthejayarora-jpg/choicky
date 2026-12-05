#!/usr/bin/env bash
# Runs the emulator smoke test on the debug and release APKs.
# Both always run, so one failure doesn't hide the other.
set -u
cd "$(dirname "$0")/../.."
adb wait-for-device
python3 scripts/ci/smoke.py out/debug-smoke.apk com.choicky.app.debug smoke/debug
debug=$?
python3 scripts/ci/smoke.py out/release-smoke.apk com.choicky.app smoke/release
release=$?
echo "debug=$debug release=$release"
exit $((debug | release))
