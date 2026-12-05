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
SIZE=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1)
adb shell input tap 300 150; sleep 1.5
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
P=$(grep -o 'content-desc="Small window"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
if [ -z "$P" ]; then adb shell input tap 300 150; sleep 1.5; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; P=$(grep -o 'content-desc="Small window"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); fi
echo "PIP BUTTON: $P"
if [ -n "$P" ]; then tapb "$P"; else adb shell input keyevent KEYCODE_HOME; fi
sleep 8
shot PIP
adb shell dumpsys activity activities | grep -E "mode=pinned|topResumedActivity" | head -3
# ---- main app: onboarding, video home, music tab, settings ----
adb shell am force-stop com.melaik.badboda.player
adb push test.mp4 /sdcard/Music/test-song.mp4 >/dev/null 2>&1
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
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
M=$(grep -o 'bounds="[^"]*"' u.xml | tail -1)
W=${SIZE%x*}; H=${SIZE#*x}
adb shell input tap $((W/2)) $((H-140)); sleep 4
shot MUSIC
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "Settings"; sleep 3
shot SETTINGS
echo "=== FATAL ==="
adb logcat -d | grep -A12 "FATAL EXCEPTION" | head -40
echo "=== APP LOG ==="
adb logcat -d | grep -iE "ExoPlayer|MediaCodec.*(E|W) |PlayerSurface|Surface.*abandon|pip" | grep -vE "ApkAssets|bounds" | tail -40
