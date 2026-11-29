#!/usr/bin/env bash
# Runs the instrumented tests; keeps the real exit code (the runner action expands "$?" in inline scripts).
mkdir -p app/build/outputs/logcat
(adb logcat -v time > app/build/outputs/logcat/logcat.txt &)
./gradlew :app:connectedDebugAndroidTest --stacktrace
rc=$?
adb logcat -d -s WATCHDOG:E | cut -c1-6000 | head -20
exit $rc
