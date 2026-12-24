#!/bin/bash
# One Android phone at full speed. First it is the shop phone, then it is the vivo. ci/peer.py is the other phone.
API=$1; P=com.sumit.galla; R=$PWD/$2; W=$(mktemp -d); mkdir -p "$R"
source ci/pdu.sh
export PATH=$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
export ANDROID_AVD_HOME=$HOME/.android/avd; mkdir -p "$ANDROID_AVD_HOME"
exec > "$R/log.txt" 2>&1
IMG=$(sdkmanager --list 2>/dev/null | grep -oE "system-images;android-$API[^ ;]*;google_apis(_ps16k)?;x86_64" | sort -u | head -1); echo "image $IMG"
yes 2>/dev/null | sdkmanager "$IMG" emulator platform-tools >/dev/null 2>&1
echo no | avdmanager create avd -f -n p -k "$IMG" -d pixel_4 >/dev/null 2>&1
emulator -avd p -port 5554 -no-window -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > "$R/emu.log" 2>&1 &
D="adb -s emulator-5554"
up(){ timeout 420 bash -c "until [ \"\$($D shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')\" = 1 ]; do sleep 3; done"; sleep 20; $D shell input keyevent 82; $D shell wm dismiss-keyguard; }
up; [ "$($D shell getprop sys.boot_completed | tr -d '\r')" = 1 ] || { echo "PHONE DID NOT START"; exit 1; }
$D root; sleep 5; $D wait-for-device; echo "BOOTED android $($D shell getprop ro.build.version.release)"
for s in window_animation_scale transition_animation_scale animator_duration_scale; do $D shell settings put global $s 0; done
ok=0; bad=0; pass(){ ok=$((ok+1)); echo "PASS  $*"; }; fail(){ bad=$((bad+1)); echo "FAIL  $*"; }
cnt(){ $D logcat -d -s Galla:V 2>/dev/null | grep -cE "$1"; }
want(){ for i in $(seq 1 $4); do [ "$(cnt "$2")" -gt "$3" ] && { pass "$1 (${i}s)"; return 0; }; sleep 1; done; fail "$1"; return 1; }
got(){ for i in $(seq 1 $4); do n=$(grep -cE "$2" "$W/got" 2>/dev/null); [ "${n:-0}" -gt "$3" ] && { pass "$1 (${i}s)"; return 0; }; sleep 1; done; fail "$1"; return 1; }
shot(){ $D exec-out screencap -p > "$R/$1.png"; }
ui(){ $D shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $D exec-out cat /sdcard/u.xml; }
tap(){ for i in 1 2 3 4 5 6; do xy=$(ui | python3 ci/find.py "$1" $2); [ -n "$xy" ] && { $D shell input tap $xy; sleep 2; return 0; }; [ $i -gt 2 ] && $D shell input swipe 540 1500 540 900 300; sleep 2; done; echo "no button: $1"; shot "missing-$(echo "$1" | tr -cd A-Za-z)"; return 1; }
open_(){ $D shell am start -W -n $P/.MainActivity >/dev/null; sleep ${1:-6}; }
dark(){ $D shell input keyevent HOME; sleep 1; $D shell input keyevent 223; sleep 2; }
wake(){ $D shell input keyevent 224; $D shell wm dismiss-keyguard; sleep 1; }
post(){ $D shell "su 2000 cmd notification post -S bigtext -t '$1' $2 '$3'" >/dev/null; }
die(){ for i in $($D shell pidof $P); do $D shell kill -9 $i; done; sleep 2; }
SAY='say: Spoken aloud'; MODE=
# bank <rupees> <ref digits> <pdu>: the bank SMS, by whichever road this emulator really delivers
bank(){ T="Your A/c No XX1234 has been credited by Rs. $1.00 on 24-DEC-2026 by UPI Ref No 6357123456$2. A/c Bal is Rs. 2501.00 CR-Bank of Maharashtra"
  case $MODE in pdu) $D emu sms pdu $3;; name) $D emu sms send AX-MAHABK-S "$T";; *) post 'Payment received' n$2 "You have received Rs $1 from Ramesh Patil. UPI Ref 6357123456$2";; esac; }
road(){ for m in pdu name; do n=$(cnt 'paise=100 from sms'); MODE=$m; bank 1 71 $SMS1; for i in $(seq 1 15); do [ "$(cnt 'paise=100 from sms')" -gt "$n" ] && return; sleep 1; done; done; MODE=app; }

echo "== install over the version that is live now"
curl -sSfo "$W/old.apk" https://galla-sumit.vercel.app/galla.apk && $D install -r -g "$W/old.apk" && open_ 8
$D logcat -G 16M; $D install -r -g ci/Galla.apk; $D shell dumpsys deviceidle whitelist +$P >/dev/null
$D shell cmd notification allow_listener $P/$P.Listener
curl -sSfL https://github.com/Genymobile/scrcpy/releases/download/v3.3.1/scrcpy-linux-x86_64-v3.3.1.tar.gz | tar xz -C "$W"
rec(){ (cd "$W"/scrcpy-*; exec ./scrcpy --no-video --no-playback --no-window --no-control --audio-source=output --record="$R/sound-$1.opus" > "$R/rec-$1.log" 2>&1) & REC=$!; sleep 6; }
K=0; keep(){ K=$((K+1)); $D logcat -d -b all | grep -E "Galla|sumit.galla|FATAL|ActivityTaskManager: START|am_crash|am_proc_died|am_kill|lowmemory|input_focus" | tail -4000 > "$R/full-$K.txt"; }
stop_(){ pkill -INT -f 'scrcpy --no-video'; sleep 4; }
ver(){ $D shell dumpsys package $P | grep -oE 'versionCode=[0-9]+' | head -1 | cut -d= -f2; }
BASE="https://raw.githubusercontent.com/Sumit607/adaa/$GITHUB_SHA/ci/up/"
old5(){ $D shell am force-stop $P; $D install -r -d -g ci/Galla6.apk; $D shell cmd notification allow_listener $P/$P.Listener; open_ 6; $D shell cmd notification disallow_listener $P/$P.Listener; sleep 1; $D shell am force-stop $P; sleep 2
  $D shell "sed -i 's#</map>#<string name=\"base\">$BASE</string><boolean name=\"selfup\" value=\"$1\" /></map>#' /data/data/$P/shared_prefs/galla.xml"; $D shell cmd notification allow_listener $P/$P.Listener; }
yes_(){ for i in 1 2 3 4 5 6; do for b in Update UPDATE Install INSTALL; do xy=$(ui | python3 ci/find.py $b); [ -n "$xy" ] && { $D shell input tap $xy; return; }; done; sleep 2; done; }
is6(){ for i in $(seq 1 ${1:-60}); do [ "$(ver)" = 7 ] && return 0; sleep 2; done; return 1; }
echo "== updates itself, nobody touching it"; $D shell appops set $P REQUEST_INSTALL_PACKAGES allow; old5 true; echo "now $(ver)"; open_ 4; [ $API -ge 31 ] && dark
[ $API -lt 31 ] && { sleep 35; shot u1-ask; yes_; }
is6 && pass "updated by itself" || fail "updated by itself: $(ver)"; sleep 12
[ -n "$($D shell pidof $P)" ] && pass "running again without being opened" || fail "running again without being opened"
a=$(cnt 'paise=61000'); s=$(cnt "$SAY"); post 'Money received' z1 'You have received Rs 610 from Kavita'; want "hears after updating" 'paise=61000' $a 40; want "speaks after updating" "$SAY" $s 40
echo "== Update button"; wake; old5 false; echo "now $(ver)"; open_ 15; shot u2-ready; tap "Update now"; [ $API -lt 31 ] && { sleep 10; yes_; }; is6 && pass "Update button works" || fail "Update button: $(ver)"
$D logcat -d -s Galla:V | grep update: | tail -12
$D shell am force-stop $P; $D shell "sed -i '/name=\"base\"/d' /data/data/$P/shared_prefs/galla.xml"; open_ 10; shot u3-after
rec 1
T0=$(date +%s); mark(){ echo "== $* [$(( $(date +%s) - T0 ))s]"; }

echo; echo "######## AS THE SHOP PHONE"
CODE=$(python3 ci/peer.py code); python3 ci/peer.py listen $CODE "$W/got" 2> "$R/peer.txt" & PEER=$!; sleep 4
mark "link through the screens"; open_ 45; open_ 10; shot s1-home; keep; tap "This phone" || keep; tap "Enter the code"; sleep 1
xy=$(ui | python3 ci/edit.py); $D shell input tap $xy; sleep 1; $D shell input text "$CODE"; sleep 1; $D shell input keyevent 111; sleep 1; shot s2-code; tap "Link"; sleep 2; shot s3-linked
got "test reaches the other phone" 'paise=10100 kind=1' 0 40
dark
shop(){ a=$(cnt "new=true $2 "); s=$(cnt "$SAY"); g=$(grep -c "$2 " "$W/got"); eval "$3"; want "$1: heard" "new=true $2 " $a 40; want "$1: spoken" "$SAY" $s 40; got "$1: passed on" "$2 " ${g:-0} 40; }
mark "UPI app alert, screen off"; shop "app alert 520" paise=52000 "post 'Payment received' p1 'You have received Rs 520 from Ramesh Patil'"
mark "bank SMS of 1 rupee, screen off"; road; echo "SMS road: $MODE"; [ $MODE = app ] || pass "bank SMS heard"; sleep 12; got "bank SMS passed on" 'paise=100 ' 0 20
$D shell content query --uri content://sms/inbox --projection address:body | cut -c1-160 | tail -3
mark "money sent"; s=$(cnt 'sent new=true paise=300'); if [ $MODE = app ]; then post 'Bank' d1 'A/c XX1234 debited by Rs. 3.00; GURUKRUPA AGRO credited'; elif [ $MODE = name ]; then $D emu sms send AX-MAHABK-S 'A/c XX1234 debited by Rs. 3.00 on 24-DEC-26; GURUKRUPA AGRO credited. UPI Ref 635712345673'; else $D emu sms pdu $DR; fi; want "recognised as sent" 'sent new=true paise=300' $s 30; sleep 8; grep -q 'paise=300 ' "$W/got" && fail "sent money was passed on" || pass "sent money not passed on"
mark "fake SMS from an ordinary number"; s=$(cnt 'skipped from sms: SMS is not from a bank'); $D emu sms send 9876543210 "Rs 5000 credited to your account by UPI"; want "fake SMS refused" 'skipped from sms: SMS is not from a bank' $s 30
mark "same payment from app and bank"; s=$(cnt "$SAY"); post 'SUNITA DEVI paid you ₹75.00' p5 'Tap to view'; sleep 3; bank 75 72 $DUP; sleep 25; n=$(( $(cnt "$SAY") - s )); [ $n = 1 ] && pass "spoken once" || fail "spoken $n times"
mark "app killed, then SMS"; die; shop "after kill 250" paise=25000 "bank 250 74 $KILLS"
mark "no internet for a while"; $D shell svc wifi disable; $D shell svc data disable; sleep 5; g=$(grep -c 'paise=27000 ' "$W/got"); s=$(cnt "$SAY"); post 'Money received' p9 'You have received Rs 270 from Kavita'; want "spoken without internet" "$SAY" $s 40; sleep 10; $D shell svc wifi enable; $D shell svc data enable; got "passed on when internet returns" 'paise=27000 ' ${g:-0} 120
mark "deep sleep for 3 minutes"; dark; $D shell dumpsys battery unplug; $D shell dumpsys deviceidle force-idle; sleep 180; shop "deep sleep 280" paise=28000 "bank 280 77 $DOZE"; $D shell dumpsys deviceidle unforce >/dev/null; $D shell dumpsys battery reset
mark "phone restarted, Galla not opened"; stop_; keep; $D reboot; sleep 15; up; $D root; sleep 5; $D wait-for-device; sleep 15; dark; shop "after restart 290" paise=29000 "bank 290 78 $BOOT"
rec 2; mark "Check everything"; wake; open_ 10; shot s4-home; tap "Didn’t hear a payment?"; tap "Check everything" last; sleep 25; shot s5-check

echo; echo "######## THE BANK'S OWN WORDING"
# Google Messages and Gmail are played by the shell app, so the rules on this phone get its name added
rules(){ python3 - "$1" "$2" > "$W/rules.txt" <<'PY'
import sys,zipfile
t=zipfile.ZipFile('ci/Galla.apk').read('assets/rules.txt').decode()
if sys.argv[1]=='sms': t=t.replace('\nsms=','\nsms=com.android.shell,')
if sys.argv[1]=='mail': t=t.replace('\nmail=','\nmail=com.android.shell,')
sys.stdout.reconfigure(encoding='utf-8'); print(t,end='')
PY
 $D push "$W/rules.txt" /data/local/tmp/rules.txt >/dev/null; $D shell "am force-stop $P; cp /data/local/tmp/rules.txt /data/data/$P/files/rules.txt; chmod 666 /data/data/$P/files/rules.txt; restorecon /data/data/$P/files/rules.txt; touch /data/data/$P/files/rules.txt"; open_ 10; dark; }
line(){ echo "A/c X1234 credited with Rs. $1.00 on 24-Dec-26 from $2 RRN: $3 -Bank of Maharashtra"; }
chat(){ $D shell "su 2000 cmd notification post -S messaging --conversation 'Bank of Maharashtra' --message 'Bank of Maharashtra:$1' $2 'x'" >/dev/null; }
mail_(){ timeout 25 $D shell "su 2000 cmd notification post -S bigtext -t '$1' $2 '$3'" >/dev/null; }
rules sms
if [ $API -ge 35 ]; then mark "does Android hide it, and does the setting cure it"; NAS=$($D shell cmd notification get_approved_assistant | tr -d '\r' | grep / | sed -E 's/.*\{([^}]*)\}.*/\1/'); $D shell dumpsys notification | grep -i -m5 assistant; echo "assistant $NAS"
a=$(cnt 'Android hid a message'); chat "$(line 740 'RAJ DEVIDAS S' 276300000001)" c0; want "Android hides Business Chat" 'Android hid a message' $a 15; sleep 12
wake; open_ 6; $D shell cat /data/data/$P/shared_prefs/galla.xml | grep -E 'hidAt'; shot n1-card; tap "Open the setting"; sleep 3; shot n2-setting; $D shell dumpsys activity activities | grep -m1 topResumed
$D shell cmd notification disallow_assistant $NAS; sleep 3; echo "assistant now $($D shell settings get secure enabled_notification_assistant)"; open_ 5; shot n3-after; dark; fi
mark "Business Chat message"; shop2(){ a=$(cnt "$2"); s=$(cnt "$SAY"); eval "$3"; want "$1: heard" "$2" $a ${4:-40}; want "$1: spoken" "$SAY" $s 60; }
shop2 "business chat 741" 'new=true paise=74100' "chat '$(line 741 'RAJ DEVIDAS S' 276300000002)' c1"
mark "same message as SMS and Business Chat"; s=$(cnt "$SAY"); chat "$(line 742 'RAJ DEVIDAS S' 276300000009)" c2; sleep 2; $D emu sms send MAHABK "$(line 742 'RAJ DEVIDAS S' 276300000009)"; sleep 25; n=$(( $(cnt "$SAY") - s )); [ $n = 1 ] && pass "spoken once" || fail "spoken $n times"
mark "Android hides a Business Chat message"; sleep 16; chat 'Sensitive notification content hidden' c3; want "hidden noticed" 'Android hid a message' 0 20; sleep 12; $D shell cat /data/data/$P/shared_prefs/galla.xml | grep -q hidAt && pass "warning set" || fail "warning set"
if [ $MODE != app ]; then
mark "bank SMS by its own wording"; shop2 "sms 743" 'new=true paise=74300 from sms' "$D emu sms send MAHABK '$(line 743 'AMIT MANOHAR G' 886167000007)'"
mark "SMS never announced to Galla, only in the list"; $D shell pm disable $P/$P.Sms >/dev/null; $D shell cmd notification disallow_listener $P/$P.Listener; sleep 3; shop2 "list only 744" 'new=true paise=74400 from sms' "$D emu sms send MAHABK '$(line 744 ASHAA 776263000005)'"; $D shell cmd notification allow_listener $P/$P.Listener; $D shell pm enable $P/$P.Sms >/dev/null
mark "Galla fully stopped, SMS comes, then opened"; a=$(cnt "paise=74500 from sms"); s=$(cnt "$SAY"); $D shell am force-stop $P; $D emu sms send MAHABK "$(line 745 ASHAA 776263000006)"; sleep 8; wake; open_ 5; want "caught up 745: heard" "paise=74500 from sms" $a 40; want "caught up 745: spoken" "$SAY" $s 60; dark
s=$(cnt "$SAY"); die; wake; open_ 25; dark; n=$(( $(cnt "$SAY") - s )); [ $n = 0 ] && pass "nothing repeated after reopening" || fail "repeated $n"
fi
rules mail
mark "bank email only"; shop2 "email 746" 'new=true paise=74600 from mail' "mail_ 'Bank of Maharashtra' m1 'Transaction with Bank of Maharashtra Dear Customer, Your A/c No xx 1234 credited by INR 746.00'" 60
mark "email after SMS"; s=$(cnt "$SAY"); [ $MODE = app ] || { $D emu sms send MAHABK "$(line 747 ASHAA 776263000007)"; sleep 10; mail_ 'Bank of Maharashtra' m2 'Dear Customer, Your A/c No xx 1234 credited by INR 747.00'; sleep 45; n=$(( $(cnt "$SAY") - s )); [ $n = 1 ] && pass "spoken once" || fail "spoken $n times"; }
mark "email from someone else"; a=$(cnt 'waiting for the SMS'); mail_ 'Rahul' m3 'Your A/c No xx 1234 credited by INR 5000.00'; sleep 5; [ "$(cnt 'waiting for the SMS')" = "$a" ] && pass "ignored" || fail "ignored"

echo; echo "######## THE SHOP'S GMAIL SCRIPT (real script, pretend mailbox, real relay)"
$D shell rm -f /data/data/$P/files/rules.txt; G="node gmail.js $W/box.json"; g(){ (cd ci; $G "$@"); }
MC=$(g start | tail -1); echo "code ${#MC}"; [ ${#MC} = 26 ] && pass "script gives a code" || fail "script gives a code"
wake; open_ 8; shot s6-home; tap "Settings"; tap "Connect shop Gmail"; xy=$(ui | python3 ci/edit.py); $D shell input tap $xy; sleep 1; $D shell input text "$MC"; sleep 1; $D shell input keyevent 111; sleep 1; shot g1-code; tap "Connect"
want "Galla hears the script" 'mail script says hello' 0 40; sleep 2; shot g2-connected; $D shell input keyevent 4; sleep 1; dark
mark "small payment, no SMS at all"; a=$(cnt 'paise=11000 from gmail'); s=$(cnt "$SAY"); g check 110; want "script mail 110: heard" 'new=true paise=11000 from gmail' $a 30; want "script mail 110: spoken" "$SAY" $s 40
mark "two customers pay the same"; a=$(cnt 'new=true paise=11000 from gmail'); g check 110; want "second 110 is a new payment" 'new=true paise=11000 from gmail' $a 30; sleep 8
mark "forged bank email"; a=$(cnt 'paise=999900'); g check fake; sleep 12; [ "$(cnt 'paise=999900')" = "$a" ] && pass "forged email ignored" || fail "forged email ignored"
mark "someone posts junk to the relay"; a=$(cnt 'not ours'); s=$(cnt "$SAY"); T=$(python3 -c "import hashlib;print('gallamail'+hashlib.sha256(b'mail-topic:$MC').hexdigest()[:32])"); curl -s -o /dev/null -d "$(head -c 120 /dev/urandom | base64 -w0)" https://ntfy.sh/$T; want "junk refused" 'mail link: not ours' $a 20
OLD=$(curl -s "https://ntfy.sh/$T/json?poll=1&since=1h" | python3 -c "import sys,json;m=[json.loads(l) for l in sys.stdin if l.strip()];m=[x['message'] for x in m if len(x['message'])>200];print(m[0])"); curl -s -o /dev/null -d "$OLD" https://ntfy.sh/$T; want "replayed payment refused" 'already had it' 0 20
[ "$(cnt "$SAY")" = "$s" ] && pass "nothing spoken for junk or replay" || fail "nothing spoken for junk or replay"
if [ $MODE != app ]; then mark "SMS and script mail for one payment"; s=$(cnt "$SAY"); $D emu sms send MAHABK "$(line 748 ASHAA 776263000008)"; sleep 8; g check 748; sleep 14; n=$(( $(cnt "$SAY") - s )); [ $n = 1 ] && pass "spoken once" || fail "spoken $n times"
mark "one-time password SMS"; $D emu sms send MAHABK "482913 is OTP for txn of Rs. 500.00 on your A/c X1234. Do not share. -Bank of Maharashtra"; want "password not kept" 'one-time password, not kept' 0 20; $D shell "strings /data/data/$P/databases/* 2>/dev/null; cat /data/data/$P/databases/*" 2>/dev/null | grep -a -c 482913 | grep -qx 0 && pass "password is nowhere in storage" || fail "password found in storage"; fi
mark "app killed, then a small payment"; die; sleep 3; a=$(cnt 'paise=13000 from gmail'); s=$(cnt "$SAY"); g check 130; want "after kill 130: heard" 'new=true paise=13000 from gmail' $a 60; want "after kill 130: spoken" "$SAY" $s 40
if [ $API -ge 31 ]; then mark "asleep, then a small payment"; $D shell dumpsys deviceidle force-idle >/dev/null; sleep 90; a=$(cnt 'paise=14000 from gmail'); s=$(cnt "$SAY"); g check 140; want "asleep 140: heard" 'new=true paise=14000 from gmail' $a 60; want "asleep 140: spoken" "$SAY" $s 40; $D shell dumpsys deviceidle unforce >/dev/null; fi
wake; open_ 8; shot g3-home; tap "Settings"; shot s7-settings

echo; echo "######## AS THE VIVO (no alerts of its own)"
kill $PEER; $D shell am force-stop $P; $D shell pm clear $P; $D shell cmd notification disallow_listener $P/$P.Listener
for x in POST_NOTIFICATIONS RECEIVE_SMS READ_SMS; do $D shell pm grant $P android.permission.$x 2>/dev/null; done; $D shell dumpsys deviceidle whitelist +$P >/dev/null
mark "link the other way"; open_ 10; shot v1-home; tap "Another phone"; sleep 5; shot v2-code
CODE=$(ui | grep -oE '([A-Z2-7]{4} ){6}[A-Z2-7]{2}' | head -1 | tr -d ' '); [ ${#CODE} = 26 ] && pass "code shown" || fail "code shown: '$CODE'"
s=$(cnt "$SAY"); python3 ci/peer.py send $CODE 101 'Galla Test' 1; want "test arrives" 'new=true paise=10100 from link' 0 40; want "test spoken" "$SAY" $s 40; sleep 2; shot v3-linked
$D shell input keyevent 4; dark
vivo(){ a=$(cnt "new=true $2 from link"); s=$(cnt "$SAY"); eval "$3"; want "$1: arrives" "new=true $2 from link" $a ${4:-40}; want "$1: spoken" "$SAY" $s 40; }
mark "payment, screen off"; vivo "linked 1" paise=100 "python3 ci/peer.py send $CODE 1 'RAMESH PATIL'"
mark "two equal payments"; s=$(cnt "$SAY"); python3 ci/peer.py send $CODE 40 'Asha'; sleep 1; python3 ci/peer.py send $CODE 40 'Mohan'; sleep 30; n=$(( $(cnt "$SAY") - s )); [ $n = 2 ] && pass "both spoken" || fail "spoken $n times"
mark "app killed, then payment"; die; vivo "vivo killed 260" paise=26000 "python3 ci/peer.py send $CODE 260 Anil"
mark "no internet for a while"; $D shell svc wifi disable; $D shell svc data disable; sleep 5; vivo "back online 270" paise=27000 "python3 ci/peer.py send $CODE 270 Kavita; sleep 20; $D shell svc wifi enable; $D shell svc data enable" 120
mark "deep sleep for 5 minutes"; dark; $D shell dumpsys battery unplug; $D shell dumpsys deviceidle force-idle; sleep 300; vivo "deep sleep 280" paise=28000 "python3 ci/peer.py send $CODE 280 Suresh"; $D shell dumpsys deviceidle unforce >/dev/null; $D shell dumpsys battery reset
mark "phone restarted, Galla not opened"; stop_; keep; $D reboot; sleep 15; up; $D root; sleep 5; $D wait-for-device; sleep 15; dark; vivo "after restart 290" paise=29000 "python3 ci/peer.py send $CODE 290 Vijay"
rec 3; mark "strict background sound rules"; $D shell cmd audio set-enable-hardening enable; vivo "strict sound 300" paise=30000 "python3 ci/peer.py send $CODE 300 Priya"
mark "Marathi"; $D shell am force-stop $P; $D shell "sed -i 's#</map>#<string name=\"lang\">mr</string></map>#' /data/data/$P/shared_prefs/galla.xml"; wake; open_ 8; vivo "Marathi 500" paise=50000 "python3 ci/peer.py send $CODE 500 'Ganesh Kale'"; $D shell cat /data/data/$P/shared_prefs/galla.xml | grep -E 'lang|voiceMissing'
mark "Check everything"; tap "Didn’t hear a payment?"; tap "Check everything" last; sleep 25; shot v4-check; $D shell input keyevent 4; sleep 1; shot v5-home
mark "voice engine stuck"; for i in $($D shell pidof com.google.android.tts); do $D shell kill -STOP $i; done; s=$(cnt "$SAY"); python3 ci/peer.py send $CODE 360 Priya; sleep 9; for i in $($D shell pidof com.google.android.tts); do $D shell kill -CONT $i; done; want "voice recovered" "$SAY" $s 40
mark "crashes"; $D logcat -d | grep -A9 'FATAL EXCEPTION' | grep -B1 -A8 "$P" | head -30; $D logcat -d | grep "ANR in $P" | head -3
echo "RESULT $ok passed, $bad failed"
stop_; keep; $D logcat -d -s Galla:V > "$R/galla.txt"
for f in "$R"/sound-*.opus; do echo "$f"; ffmpeg -i "$f" -af volumedetect -f null - 2>&1 | grep -E "Duration|max_volume"; done
$D emu kill; sleep 3
