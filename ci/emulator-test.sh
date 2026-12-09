#!/bin/bash
# End-to-end test of the exact APK we ship (dist/Adaa.apk) on an Android emulator.
set -uo pipefail
APK=${1:-dist/Adaa.apk}
PKG=com.adaa.studio
mkdir -p out/shots
exec > >(tee out/test-log.txt) 2>&1
FAILS=0
H=$(adb shell wm size | grep -oE '[0-9]+$' | tail -1); H=${H:-2400}
step() { echo; echo "=== $*"; }
check() { if eval "$2"; then echo "PASS: $1"; else echo "FAIL: $1"; FAILS=$((FAILS+1)); fi; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "out/shots/$1.png"; }
ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml out/ui.xml >/dev/null 2>&1; }
# tap something in a fixed bar (no scrolling)
tap_bar() { ui; local xy; xy=$(python3 ci/find.py out/ui.xml "$1") || { echo "FAIL: can't find '$1' on screen"; FAILS=$((FAILS+1)); return 1; }; adb shell input tap $xy; }
# tap a view by its text or content description, scrolling down until it is on screen
tap() {
  local xy y i
  for i in 1 2 3 4 5; do
    ui
    xy=$(python3 ci/find.py out/ui.xml "$1" 2>/dev/null) || { adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; continue; }
    y=${xy#* }
    if [ "$y" -gt $((H-260)) ]; then adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; continue; fi
    adb shell input tap $xy; return 0
  done
  echo "FAIL: can't find '$1' on screen"; FAILS=$((FAILS+1)); return 1
}
top_activity() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" ; }
alive() { adb shell pidof $PKG >/dev/null; }
# true when TEXT is on screen, scrolling down up to 4 times to find it
seen() { local i; for i in 1 2 3 4 5; do ui; grep -q "$1" out/ui.xml && return 0; adb shell input swipe 540 $((H*3/4)) 540 $((H/3)) 300; sleep 1; done; return 1; }

step "install"
adb install -r -g "$APK" || exit 1
adb logcat -c
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

step "Discover screen"
adb shell am start -W -n $PKG/.ui.MainActivity
shot 01_discover 4
ui; check "Discover shows ideas" "grep -q 'ideas, best match first' out/ui.xml"
tap "subject Couple"; shot 02_couple_filter 2
ui; check "Couple filter shows couple ideas" "grep -q 'Holding hands on the shore' out/ui.xml"
tap "Beach"; shot 03_couple_beach 2
tap "idea Holding hands on the shore"; shot 04_shot_card 3
ui; check "Shot Card opens with pose steps" "grep -qi 'how to pose' out/ui.xml"
tap "♡ Save"; sleep 1; ui; check "Save toggles to Saved" "grep -q '♥ Saved' out/ui.xml"

step "Guided camera"
tap "Try this shot"; shot 05_camera 6
check "Camera activity in front" "top_activity | grep -q CameraActivity"
# a live camera preview never goes idle, so uiautomator can't read this screen: use the volume-key shutter
adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 8; shot 06_after_capture 2
check "Capture opens the editor" "top_activity | grep -q EditorActivity"
check "App alive after capture" "alive"

step "Editor with the sample photo"
adb shell am start -W -n $PKG/.ui.EditorActivity --ez sample true --activity-clear-task
shot 07_editor_loaded 5
ui; check "Editor shows an enhance suggestion" "grep -q 'HD Boost will' out/ui.xml"
tap "enhance HD Boost"; shot 08_hd_boost 6
tap "enhance Night Fix"; shot 09_night_fix 5
tap "enhance Natural"; shot 10_natural 5
tap "Grade"; shot 11_grade_tab 4
ui; check "Grade tab explains what it sees" "grep -q 'Adaa sees:' out/ui.xml"
tap "grade Warm Film"; shot 12_warm_film 4
tap "Adjust"; shot 13_adjust 2
tap "Crop"; tap "4:5 Portrait post"; shot 14_crop_45 4
tap "Save"; sleep 10; shot 15_saved 1
check "Saved photo is in the gallery" "adb shell ls /sdcard/Pictures/Adaa/ | grep -q Adaa_ || adb shell content query --uri content://media/external/images/media --projection _display_name | grep -q Adaa_"
check "App alive after save" "alive"

step "Saved tab"
adb shell am start -W -n $PKG/.ui.MainActivity --activity-clear-task
sleep 2; tap_bar "Saved"; shot 16_saved_tab 2
ui; check "Saved tab shows only saved ideas" "grep -q '1 saved ideas' out/ui.xml && grep -q 'Holding hands on the shore' out/ui.xml"

step "Find inspiration (Instagram / YouTube / Pinterest search)"
adb shell am start -W -n $PKG/.ui.MainActivity --activity-clear-task
sleep 2; tap "Find inspiration"; shot 17_inspire 2
check "Inspiration screen opens" "top_activity | grep -q InspireActivity"
tap "place to search"; adb shell input text "Hampi"; adb shell input keyevent KEYCODE_BACK
tap "Monument"; tap "Couple"; tap "Golden hour"
tap "Find photos & reels"; shot 18_inspire_results 2
ui; check "Results built for Hampi" "grep -q 'Inspiration for Hampi monument' out/ui.xml"
check "Hashtags shown" "seen '#hampidiaries'"
tap "Copy hashtags"; sleep 1
tap "open Photoshoot Shorts on YouTube"; sleep 5; shot 19_youtube_opened 1
check "YouTube search opens outside Adaa" "! top_activity | grep -q $PKG"
check "App survives opening YouTube search" "alive"
# close whatever opened the link (YouTube app or Chrome) so its pop-ups don't cover the next steps
adb shell am force-stop com.google.android.youtube; adb shell am force-stop com.android.chrome
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -W -n $PKG/.ui.MainActivity --activity-clear-task
sleep 2; tap "Find inspiration"; sleep 1
tap "place to search"; adb shell input text "Goa%sbeach"; adb shell input keyevent KEYCODE_BACK
tap "Find photos & reels"; shot 20_inspire_goa 2
tap "Pose ideas in Adaa for a beach"; shot 21_beach_ideas 2
check "Discover opens filtered to beach" "top_activity | grep -q MainActivity && seen 'Great at a beach'"

step "Stress test: 2500 random taps, swipes and key presses"
adb shell monkey -p $PKG --pct-syskeys 0 --pct-appswitch 5 --throttle 120 -s 4242 -v 2500 > out/monkey.txt 2>&1
check "Monkey finished without a crash" "grep -q 'Monkey finished' out/monkey.txt && ! grep -q 'CRASH' out/monkey.txt"

step "crash scan"
adb logcat -d > out/logcat.txt
check "No crash in logcat" "! grep -E 'FATAL EXCEPTION|ANR in $PKG' out/logcat.txt"
grep -A 25 "FATAL EXCEPTION" out/logcat.txt | head -60 || true

echo; echo "RESULT: $FAILS failure(s)"
exit $FAILS
