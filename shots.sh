#!/bin/bash
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1030
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
for s in home sound usage status stats; do
  adb shell am force-stop com.soundhub.app
  adb shell am start -W -n com.soundhub.app/.DemoActivity --es screen $s
  sleep 6
  adb exec-out screencap -p > shots/$s.png
done
adb logcat -d -s AndroidRuntime:E | tail -40 > shots/log.txt
