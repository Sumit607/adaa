#!/bin/bash
# Two Android phones linked over the real internet: "shop" gets the bank alerts, "vivo" should speak them too.
API=$1; P=com.sumit.galla; R=$PWD/results/api-$API; W=$(mktemp -d); mkdir -p "$R"
source ci/pdu.sh
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
export ANDROID_AVD_HOME=$HOME/.android/avd; mkdir -p "$ANDROID_AVD_HOME"
exec > "$R/log.txt" 2>&1
IMG="system-images;android-$API;google_apis;x86_64"; yes | sdkmanager "$IMG" emulator platform-tools >/dev/null 2>&1
pulseaudio --start --exit-idle-time=-1; sleep 2
for n in shop vivo; do pactl load-module module-null-sink sink_name=$n >/dev/null; echo no | avdmanager create avd -f -n $n -k "$IMG" -d pixel_4 2>&1 | tail -1; done; ls "$ANDROID_AVD_HOME"
SH="adb -s emulator-5554"; VI="adb -s emulator-5556"
PULSE_SINK=shop QEMU_AUDIO_DRV=pa emulator -avd shop -port 5554 -no-window -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 -cores 2 > "$R/emu-shop.log" 2>&1 &
PULSE_SINK=vivo QEMU_AUDIO_DRV=pa emulator -avd vivo -port 5556 -no-window -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 -cores 2 > "$R/emu-vivo.log" 2>&1 &
up(){ timeout 420 bash -c "until [ \"\$($1 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')\" = 1 ]; do sleep 3; done"; sleep 15; $1 shell input keyevent 82; $1 shell wm dismiss-keyguard; }
up "$SH"; up "$VI"; [ "$($VI shell getprop sys.boot_completed | tr -d "\r")" = 1 ] || { echo "PHONES DID NOT START"; exit 1; }; echo "BOOTED android $($VI shell getprop ro.build.version.release)"
ok=0; bad=0; pass(){ ok=$((ok+1)); echo "PASS  $*"; }; fail(){ bad=$((bad+1)); echo "FAIL  $*"; }
cnt(){ $1 logcat -d -s Galla:V 2>/dev/null | grep -cE "$2"; }
want(){ for i in $(seq 1 $5); do [ "$(cnt "$1" "$3")" -gt "$4" ] && { pass "$2 (${i}s)"; return 0; }; sleep 1; done; fail "$2"; return 1; }
shot(){ $1 exec-out screencap -p > "$R/$2.png"; }
tap(){ for i in 1 2 3 4 5 6 7 8; do $1 shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; xy=$($1 exec-out cat /sdcard/u.xml | python3 ci/find.py "$2"); [ -n "$xy" ] && { $1 shell input tap $xy; sleep 2; return 0; }; sleep 3; done; echo "no button: $2"; shot "$1" "missing-$(echo "$2" | tr -cd A-Za-z)"; return 1; }
open_(){ $1 shell am start -W -n $P/.MainActivity >/dev/null; sleep ${2:-6}; }
sleep_(){ $1 shell input keyevent HOME; sleep 1; $1 shell input keyevent 223; sleep 2; }
post(){ $SH shell "su 2000 cmd notification post -S bigtext -t '$1' $2 '$3'" >/dev/null; }
said(){ cnt "$1" 'say: Spoken aloud'; }

echo "== install over the version that is live now"
curl -sSfo "$W/old.apk" https://galla-sumit.vercel.app/galla.apk && $VI install -r -g "$W/old.apk"; open_ "$VI" 10
for d in "$SH" "$VI"; do $d logcat -G 16M; $d install -r -g ci/Galla.apk; $d shell dumpsys deviceidle whitelist +$P >/dev/null; done
$SH shell cmd notification allow_listener $P/$P.Listener
parec -d vivo.monitor --file-format=wav "$W/vivo.wav" & REC1=$!
parec -d shop.monitor --file-format=wav "$W/shop.wav" & REC2=$!
sleep 1; T0=$(date +%s); mark(){ echo "== $* [$(( $(date +%s) - T0 ))s]"; }

mark "link the two phones through the screens"
open_ "$VI" 12; shot "$VI" 1-vivo-home; tap "$VI" "Link phones"; tap "$VI" "Speak payments from another phone"; sleep 4; shot "$VI" 2-vivo-code
$VI root >/dev/null; sleep 4; $VI wait-for-device; CODE=$($VI shell cat /data/data/$P/shared_prefs/galla.xml | sed -n 's/.*name="linkIn">\([A-Z2-7]*\)<.*/\1/p'); [ ${#CODE} = 26 ] && pass "code made" || fail "code made '$CODE'"
$SH root >/dev/null; sleep 4; $SH wait-for-device; open_ "$SH" 12; a=$(cnt "$VI" 'paise=10100 from link'); s=$(said "$VI")
tap "$SH" "Link phones"; tap "$SH" "Pass on this phone’s payments"; sleep 1; shot "$SH" 3-shop-enter
tap "$SH" "Or paste the code"; $SH shell input text "$CODE"; sleep 1; $SH shell input keyevent 111; sleep 1; tap "$SH" "Link"; sleep 3; shot "$SH" 4-shop-linked
want "$VI" "test travels shop to vivo" 'paise=10100 from link' $a 40; want "$VI" "vivo speaks the test" 'say: Spoken aloud' $s 40; shot "$VI" 5-vivo-linked
sleep_ "$SH"; sleep_ "$VI"

both(){ a=$(cnt "$VI" "$2 from link"); s=$(said "$VI"); b=$(said "$SH"); eval "$3"; want "$SH" "$1: shop phone speaks" 'say: Spoken aloud' $b 45; want "$VI" "$1: vivo gets it" "new=true $2 from link" $a 45; want "$VI" "$1: vivo speaks" 'say: Spoken aloud' $s 45; }
mark "UPI app alert, both screens off"; both "app alert 520" paise=52000 "post 'Payment received' p1 'You have received Rs 520 from Ramesh Patil'"
mark "bank SMS of 1 rupee"; both "bank SMS 1" paise=100 "$SH emu sms pdu $SMS1"
mark "money sent from the shop phone"; s=$(cnt "$SH" 'sent new=true paise=300'); v=$(cnt "$VI" 'paise=300 '); $SH emu sms pdu $DR; want "$SH" "sent money recognised" 'sent new=true paise=300' $s 30; sleep 10; [ "$(cnt "$VI" 'paise=300 ')" = "$v" ] && pass "sent money not passed on" || fail "sent money passed on"
mark "fake SMS from an ordinary number"; v=$(cnt "$SH" 'payment new=true'); $SH emu sms send 9876543210 "Rs 5000 credited to your account by UPI"; sleep 15; [ "$(cnt "$SH" 'payment new=true')" = "$v" ] && pass "fake SMS ignored" || fail "fake SMS believed"
mark "same payment from app and bank"; s=$(said "$VI"); post 'SUNITA DEVI paid you ₹75.00' p5 'Tap to view'; sleep 3; $SH emu sms pdu $DUP; sleep 30; n=$(( $(said "$VI") - s )); [ $n = 1 ] && pass "spoken once" || fail "spoken $n times"
mark "shop app killed, then SMS"; for i in $($SH shell pidof $P); do $SH shell kill -9 $i; done; sleep 2; both "after kill 250" paise=25000 "$SH emu sms pdu $KILLS"
mark "vivo app killed, then payment"; for i in $($VI shell pidof $P); do $VI shell kill -9 $i; done; sleep 2; both "vivo killed 260" paise=26000 "$SH emu sms pdu $KILLV"
mark "shop phone offline for a while"; $SH shell svc wifi disable; $SH shell svc data disable; sleep 5; a=$(cnt "$VI" 'paise=27000 from link'); s=$(said "$VI"); $SH emu sms pdu $OFF; sleep 25; [ "$(cnt "$VI" 'paise=27000 from link')" = "$a" ] && echo "waiting, as expected"; $SH shell svc wifi enable; $SH shell svc data enable; want "$VI" "arrives when internet returns" 'new=true paise=27000 from link' $a 120; want "$VI" "and is spoken" 'say: Spoken aloud' $s 45
mark "vivo in deep sleep for 3 minutes"; $VI shell dumpsys battery unplug >/dev/null; $VI shell dumpsys deviceidle force-idle; sleep 180; both "deep sleep 280" paise=28000 "$SH emu sms pdu $DOZE"; $VI shell dumpsys deviceidle unforce >/dev/null; $VI shell dumpsys battery reset
mark "vivo restarted, Galla not opened"; $VI reboot; sleep 20; up "$VI"; sleep 25; both "after restart 290" paise=29000 "$SH emu sms pdu $BOOT"
mark "strict background sound rules"; $VI shell cmd audio set-enable-hardening enable; both "strict sound 300" paise=30000 "$SH emu sms pdu $HARD"
mark "volume goes back"; $VI shell dumpsys audio | grep -A8 'STREAM_MUSIC' | grep -m2 -iE 'streamVolume|Current'
mark "Check everything on both"; open_ "$SH" 10; tap "$SH" "Didn’t hear a payment?"; tap "$SH" "Check everything"; sleep 30; shot "$SH" 6-shop-check
open_ "$VI" 10; shot "$VI" 7-vivo-home; tap "$VI" "Didn’t hear a payment?"; tap "$VI" "Check everything"; sleep 30; shot "$VI" 8-vivo-check
mark "crashes"; for d in "$SH" "$VI"; do $d logcat -d | grep -A7 'FATAL EXCEPTION' | grep -A7 "$P" | head -20; $d logcat -d | grep "ANR in $P" | head -3; done
echo "RESULT $ok passed, $bad failed"
kill $REC1 $REC2; sleep 2
$SH logcat -d -s Galla:V > "$R/shop-galla.txt"; $VI logcat -d -s Galla:V > "$R/vivo-galla.txt"
for n in shop vivo; do ffmpeg -loglevel error -y -i "$W/$n.wav" -b:a 48k "$R/$n.mp3"; ffmpeg -i "$W/$n.wav" -af volumedetect -f null - 2>&1 | grep -E 'mean_volume|max_volume'; done
$SH emu kill; $VI emu kill; sleep 3
