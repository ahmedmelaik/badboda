#!/bin/bash
set +e
tapb() { # tap the centre of bounds like [l,t][r,b]
  local X=$(echo $1 | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
  local Y=$(echo $1 | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}')
  adb shell input tap $X $Y
}
shot() { # print a small jpeg of the screen as base64
  adb exec-out screencap -p > s.png
  python3 - "$1" <<'PY'
import sys,base64,io
from PIL import Image
im=Image.open('s.png').convert('RGB'); im.thumbnail((360,360)); b=io.BytesIO(); im.save(b,'JPEG',quality=70)
print("IMG_"+sys.argv[1], base64.b64encode(b.getvalue()).decode())
PY
}
adb install -r -g app.apk
adb push test.mp4 /sdcard/Download/test.mp4
adb logcat -c
adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/test.mp4 -t video/mp4 -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity
sleep 8
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
G=$(grep -o 'text="Got it"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
[ -n "$G" ] && tapb "$G" && sleep 2
shot FULL
# drag the seek bar and hold: the preview picture should sit above the knob
adb shell input tap 300 150; sleep 1
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
SB=$(grep -o 'class="android.widget.SeekBar"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
if [ -z "$SB" ]; then adb shell input tap 300 150; sleep 1; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; SB=$(grep -o 'class="android.widget.SeekBar"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); fi
[ -z "$SB" ] && grep -o 'class="[^"]*"' u.xml | sort | uniq -c
echo "SEEKBAR: $SB"
if [ -n "$SB" ]; then
  L=$(echo $SB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1/'); R=$(echo $SB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\3/')
  T=$(echo $SB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2/'); B=$(echo $SB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\4/')
  Y=$(( (T+B)/2 )); X1=$(( L + (R-L)/10 )); X2=$(( L + (R-L)*6/10 ))
  adb shell input motionevent DOWN $X1 $Y; sleep 0.3
  adb shell input motionevent MOVE $(( (X1+X2)/2 )) $Y; sleep 0.3
  adb shell input motionevent MOVE $X2 $Y; sleep 2.5
  shot SEEKDRAG
  adb shell input motionevent UP $X2 $Y
fi
SIZE=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1)
adb shell input tap 300 150; sleep 1.5
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
P=$(grep -o 'content-desc="Small window"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
if [ -z "$P" ]; then adb shell input tap 300 150; sleep 1.5; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; P=$(grep -o 'content-desc="Small window"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); fi
echo "PIP BUTTON: $P"
[ -n "$P" ] && tapb "$P"
sleep 3
adb shell dumpsys activity activities | grep -q "mode=pinned" || { echo "button missed, using HOME"; adb shell input keyevent KEYCODE_HOME; }
sleep 6
shot PIP
adb shell dumpsys activity activities | grep -E "mode=pinned|topResumedActivity" | head -3
# ---- main app: onboarding, video home, music tab, settings ----
adb shell am force-stop com.melaik.badboda.player
adb push test.mp4 /sdcard/Music/test-song.mp4 >/dev/null 2>&1
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity
sleep 6
shot ONBOARD
tapt() { # tap a node by its text
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  local B=$(grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
  echo "TAP $1: $B"; [ -n "$B" ] && tapb "$B"
}
tapt "Skip"; sleep 4
shot HOME
adb shell input swipe 500 1600 500 600 400; sleep 2
shot HOME2
adb shell input swipe 500 600 500 1600 400; sleep 1
tapd() { # tap a node by its content description
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  local B=$(grep -o "content-desc=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
  echo "TAP $1: $B"; [ -n "$B" ] && tapb "$B"
}
tapd "Music"; sleep 5
shot MUSIC
tapd "Videos"; sleep 3
tapt "Settings"; sleep 3
shot SETTINGS
adb shell input keyevent KEYCODE_BACK; sleep 2
# ---- library: folder, selection, list view, search, portrait video ----
adb push test-portrait.mp4 /sdcard/Download/Portrait\ clip.mp4 >/dev/null
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am force-stop com.melaik.badboda.player
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; sleep 6
for i in 1 2 3; do adb shell input swipe 160 560 160 200 300; sleep 1; done
tapt "Download"; sleep 4
shot FOLDER
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
V=$(grep -o 'text="Portrait clip"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "VIDEO: $V"
if [ -n "$V" ]; then
  X=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
  Y=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}')
  adb shell input swipe $X $((Y-60)) $X $((Y-60)) 900; sleep 2
  shot SELECT
  tapt "Info"; sleep 3
  shot INFO
  adb shell input keyevent KEYCODE_BACK; sleep 1
  tapt "Edit"; sleep 6
  shot EDIT
  adb shell input keyevent KEYCODE_BACK; sleep 2
fi
tapd "View"; sleep 2
tapt "List with details"; sleep 1
tapt "Folder list with details"; sleep 1
tapt "OK"; sleep 3
shot LIST
tapt "Portrait clip"; sleep 8
shot PORTRAIT
adb shell dumpsys window | grep -m2 -E "mCurrentRotation|mRotation="
adb shell input keyevent KEYCODE_BACK; sleep 3
shot AFTERPLAY
adb shell run-as com.melaik.badboda.player cat shared_prefs/playback_memory.xml 2>/dev/null | head -20
tapd "Search"; sleep 2
adb shell input text "portrait"; sleep 3
shot SEARCH
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input swipe 160 560 160 150 300; sleep 2
shot FOLDERLIST
tapd "Radio"; sleep 4
shot RADIOTAB
echo "=== FFMPEG (AC3 file) ==="
adb push test-ac3.mkv /sdcard/Download/test-ac3.mkv >/dev/null
adb logcat -c
adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/test-ac3.mkv -t video/x-matroska -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity
sleep 10
shot AC3
PID=$(adb shell pidof com.melaik.badboda.player); echo "pid $PID"; adb logcat -d --pid=$PID | grep -vE "ApkAssets|StatusBar" | tail -60
adb shell am force-stop com.melaik.badboda.player
echo "=== FATAL ==="
adb logcat -d | grep -A12 "FATAL EXCEPTION" | head -40
echo "=== APP LOG ==="
adb logcat -d | grep -iE "ExoPlayer|MediaCodec.*(E|W) |PlayerSurface|Surface.*abandon|pip" | grep -vE "ApkAssets|bounds" | tail -40
