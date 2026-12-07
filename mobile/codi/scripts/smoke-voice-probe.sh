#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../android"
adb install -r app/build/outputs/apk/voiceProbe/app-voiceProbe.apk
adb shell am start -W -n kr.co.feel2real.codi.voiceprobe/kr.co.feel2real.codi.MainActivity
for attempt in {1..15}; do
    adb shell uiautomator dump /sdcard/voice-probe-ui.xml >/dev/null
    if adb shell cat /sdcard/voice-probe-ui.xml | grep -F '끊김 없는 받아쓰기' >/dev/null; then
        adb shell cat /sdcard/voice-probe-ui.xml | grep -F '반응 시간 측정' >/dev/null
        exit 0
    fi
    sleep 1
done
exit 1
