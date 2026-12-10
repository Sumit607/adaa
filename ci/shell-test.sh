#!/bin/bash
# Emulator test of the Adaa Android app (thin app around the live site).
set -uo pipefail
APK=${1:-web/Adaa.apk}
PKG=com.adaa.studio
SITE=https://adaa-flax.vercel.app
mkdir -p out/shots
exec > >(tee out/test-log.txt) 2>&1
FAILS=0
H=$(adb shell wm size | grep -oE '[0-9]+$' | tail -1); H=${H:-2400}
step() { echo; echo "=== $*"; }
check() { if eval "$2"; then echo "PASS: $1"; else echo "FAIL: $1"; FAILS=$((FAILS+1)); fi; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "out/shots/$1.png"; }
ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml out/ui.xml >/dev/null 2>&1; }
top_activity() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity"; }
alive() { adb shell pidof $PKG >/dev/null; }
# wait until TEXT is on screen (WebView pages load over the network)
# wait until TEXT is shown, read either from the screen or from the page text the app logs
waitfor() { local i; for i in $(seq 1 ${2:-20}); do adb logcat -d -s AdaaWeb:I 2>/dev/null | grep -q "$1" && return 0; ui; grep -q "$1" out/ui.xml && return 0; sleep 2; done; return 1; }
seen() { local i; for i in 1 2 3 4 5; do ui; grep -q "$1" out/ui.xml && return 0; adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; sleep 1; done; return 1; }
tap() {
  local xy y i
  for i in 1 2 3 4 5 6; do
    ui
    xy=$(python3 ci/find.py out/ui.xml "$1" 2>/dev/null) || { adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; sleep 1; continue; }
    y=${xy#* }
    if [ "$y" -gt $((H-260)) ]; then adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; sleep 1; continue; fi
    adb shell input tap $xy; return 0
  done
  echo "FAIL: can't find '$1' on screen"; FAILS=$((FAILS+1)); return 1
}
open_url() { adb logcat -c; adb shell am start -W -a android.intent.action.VIEW -d "'$1'" -n $PKG/.MainActivity >/dev/null; }

step "install and open"
adb install -r -g "$APK" || exit 1
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
check "Home loads inside the app" "waitfor 'Trending now' 30"
check "Home shows ideas for men" "waitfor 'Trending reels for men' 20"
shot 01_home 5
echo "--- what the app reports:"; adb logcat -d -s AdaaWeb:I | tail -5

step "Search a monument"
open_url "$SITE/#/s/Taj%20Mahal"
check "Taj Mahal results open" "waitfor 'tap one to copy it' 25"
shot 02_search_taj 5

step "Reels play inside Adaa"
tap "play reel*"
check "Reel player opens" "waitfor 'Previous' 15"
sleep 10; shot 03_reel_playing 1
check "Reel stays inside Adaa" "top_activity | grep -q $PKG"
tap "Close"; sleep 2

step "Copy a photo with the camera guide"
tap "photo idea:*"
check "Photo page opens" "waitfor 'Copy this shot' 20"
shot 04_photo 3
tap "Copy this shot"
sleep 6; shot 05_camera_guide 1
check "Camera opens with the photo guide" "waitfor 'Line yourself up' 10"
adb shell input keyevent KEYCODE_VOLUME_DOWN
check "Volume button takes the photo into the editor" "waitfor 'Hold the photo to compare' 30"

step "Editor: enhance, grade, save to gallery"
open_url "$SITE/#/editor"
check "Sample photo opens" "waitfor 'Hold the photo to compare' 30"
tap "enhance HD Boost"; sleep 6
tap "Grade"; sleep 3
shot 06_editor_grade 1
tap "Save"
saved() { local i; for i in $(seq 1 20); do adb shell ls /sdcard/Pictures/Adaa/ 2>/dev/null | grep -q Adaa_ && return 0; sleep 2; done; return 1; }
check "Save puts the photo in Pictures/Adaa" "saved"

step "Instagram hashtag opens outside the app"
open_url "$SITE/#/s/Goa"
check "Goa results open" "waitfor 'tap one to copy it' 25"
tap "#goa"; sleep 6; shot 07_instagram_link 1
check "Instagram link opens outside Adaa" "! top_activity | grep -q $PKG"
check "Adaa still running" "alive"
adb shell am force-stop com.android.chrome

step "Stress test inside the app"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 5
adb shell monkey -p $PKG --pct-syskeys 0 --pct-appswitch 0 --throttle 150 -s 777 -v 1200 > out/monkey.txt 2>&1
check "Monkey finished without a crash" "grep -q 'Monkey finished' out/monkey.txt && ! grep -q 'CRASH' out/monkey.txt"
adb logcat -d > out/logcat.txt
adb logcat -d -s AdaaWeb:I > out/adaa-web.txt
check "No crash in logcat" "! grep -E 'FATAL EXCEPTION|ANR in $PKG' out/logcat.txt"
grep -A 20 "FATAL EXCEPTION" out/logcat.txt | head -40 || true
echo; echo "RESULT: $FAILS failure(s)"
exit $FAILS
