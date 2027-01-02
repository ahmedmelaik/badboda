#!/bin/bash
# opens Boda Lyrics on the emulator, plays a song and photographs the lyrics page
set +e
PKG=com.melaik.badboda.lyrics
shot() {
  adb exec-out screencap -p > "shot-$1.png"
  python3 - "$1" <<'PY'
import sys,base64,io
from PIL import Image
im=Image.open(f'shot-{sys.argv[1]}.png').convert('RGB'); im.thumbnail((640,640)); b=io.BytesIO(); im.save(b,'JPEG',quality=72)
print("IMG_"+sys.argv[1], base64.b64encode(b.getvalue()).decode())
PY
}
tap() { # tap a node by text or description; falls back to the given point
  rm -f u.xml; adb shell rm -f /sdcard/u.xml
  timeout 20 adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  local B=$(grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml 2>/dev/null | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
  echo "TAP $1: ${B:-none, fallback $2 $3}"
  if [ -n "$B" ]; then adb shell input tap $(echo "$B" | tr '][,' '   ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  elif [ -n "$2" ]; then adb shell input tap $2 $3; fi
}
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed; sleep 20; adb shell am force-stop com.google.android.apps.nexuslauncher
adb install -r -g app.apk
adb push test-song.mp3 /sdcard/Music/test-song.mp3; adb push clip.mp4 /sdcard/Movies/clip.mp4
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary
adb logcat -c
adb shell am start -W -n $PKG/com.melaik.badboda.MainActivity; sleep 8
for i in 1 2 3; do tap Skip; sleep 5; grep -q "\"Skip\"" u.xml || break; done
shot MUSIC
tap "Play now" 375 1245; sleep 5
shot PLAY
open_stage() { # the mini player is the lowest "Test Song" on the page
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  grep -qE 'content-desc="(Look|الشكل)"' u.xml && return
  local B=$(grep -oE 'text="Test Song"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | tr '][,' '   ' | sort -k2 -n | tail -1)
  echo "MINI $B"; [ -n "$B" ] && adb shell input tap $(echo $B | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  sleep 2
}
open_stage
shot STAGE
sleep 9; shot CLEAN; for m in 1 2 3 4; do shot MARK$m; sleep 0.3; done; shot CLEAN2
# pull the lyrics up and to the right, photograph with the finger still down, then after
adb shell input swipe 540 1900 760 900 3000 & sleep 2.2; shot DRAG; wait; sleep 3; shot DRAGGED
# paused, the buttons stay on the page and the page holds still
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
tap Look 990 215; sleep 2; for i in 1 2 3; do adb shell input swipe 30 2200 30 1500 400; sleep 1; done; shot MARKEDIT
tap "Melaik art  -  fb.com/melaik" 540 2000; sleep 2; adb shell input keyevent KEYCODE_MOVE_END; adb shell input text "%sTEST"; sleep 2; shot MARKTYPED
adb shell input keyevent KEYCODE_BACK; sleep 1; tap Close 991 1146; sleep 2; shot MARKNEW
tap Effects; sleep 4; shot FX0
# every effect once, as its tile on the real device
for i in $(seq 1 24); do adb shell input swipe 540 2200 540 1420 500; sleep 1; [ $i -ge 9 ] && [ $((i % 2)) = 0 ] && shot FX$i; done
tap Particles; sleep 2; tap Hearts; sleep 3; shot HEARTS
tap Close 990 1001; sleep 2; tap Look 990 215; sleep 3; tap Video 733 1538; sleep 6; adb shell input tap 180 1580; sleep 8
tap Close 991 1146; sleep 2; adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 9; shot VIDEOFX; sleep 4; shot VIDEOFX2
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
adb shell cmd locale set-app-locales $PKG --locales ar; sleep 6
open_stage; sleep 1; tap "التأثيرات"; sleep 3; shot ARFX
tap "إغلاق"; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2; shot ARMUSIC
tap "إعدادات الموسيقى"; sleep 2; shot ARSETTINGS
echo "FOCUS $(adb shell dumpsys activity activities | grep topResumedActivity | head -1)"
adb logcat -d > logcat.txt
grep -E "FATAL EXCEPTION|AndroidRuntime" -A12 logcat.txt | head -60
true
