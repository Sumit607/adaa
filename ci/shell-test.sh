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
open_url() { adb shell am start -W -a android.intent.action.VIEW -d "'$1'" -n $PKG/.MainActivity >/dev/null; }

step "install and open"
adb install -r -g "$APK" || exit 1
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
check "Discover loads inside the app" "waitfor 'ideas, best match first' 30"
shot 01_app_discover 3
echo "--- what the app reports:"; adb logcat -d -s AdaaWeb:I | tail -15
ui; echo "--- screen nodes with text: $(grep -o 'text=\"[^\"]\{3,\}\"' out/ui.xml | wc -l)"
check "Discover shows the Shot Cards" "waitfor 'Diya glow close-up' 5"

step "Shot Card and guided camera"
open_url "$SITE/#/shot/c_beach_walk"
check "Shot Card opens" "waitfor 'How to pose' 20 || waitfor 'HOW TO POSE' 5"
shot 02_shot_card 3
tap "Try this shot"
sleep 6; shot 03_camera 1
check "Camera screen open" "waitfor 'Line yourself up' 10"
adb shell input keyevent KEYCODE_VOLUME_DOWN
check "Volume button takes the photo into the editor" "waitfor 'Hold the photo to compare' 30"
shot 04_editor_after_capture 1

step "Editor: enhance, grade, save to gallery"
open_url "$SITE/#/editor"
check "Sample photo opens" "waitfor 'Hold the photo to compare' 30"
tap "enhance HD Boost"; sleep 6
tap "Grade"; sleep 3
shot 05_editor_grade 1
tap "Save"
saved() { local i; for i in $(seq 1 20); do adb shell ls /sdcard/Pictures/Adaa/ 2>/dev/null | grep -q Adaa_ && return 0; sleep 2; done; return 1; }
check "Save puts the photo in Pictures/Adaa" "saved"
shot 06_saved 1

step "Find inspiration opens YouTube outside the app"
open_url "$SITE/#/inspire/Goa%20beach"
check "Results for Goa beach" "waitfor 'Inspiration for Goa beach' 20"
shot 07_inspire 2
tap "open Photoshoot Shorts on YouTube"; sleep 6; shot 08_youtube 1
check "YouTube opens outside Adaa" "! top_activity | grep -q $PKG"
check "Adaa still running" "alive"
adb shell am force-stop com.google.android.youtube; adb shell am force-stop com.android.chrome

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
