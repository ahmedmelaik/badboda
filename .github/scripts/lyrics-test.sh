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
sleep 9; shot CLEAN; sleep 3; shot CLEAN2
# paused, the buttons stay on the page and the page holds still
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
pick() { tap "$1"; sleep 1; }
tap Effects; sleep 3; shot FXALL
tap Weather; sleep 2; shot FXWEATHER
pick Rain; sleep 2; shot RAIN
pick Fog; sleep 2; shot RAINFOG
tap None; sleep 1; tap "Light and shadow"; sleep 2; pick "Sun rays"; sleep 1; shot SUN
adb shell input swipe 900 1500 150 1500 300; sleep 1; tap Particles; sleep 2; tap None; sleep 1; pick Hearts; shot HEARTS
tap Close; sleep 1; adb shell input tap 540 900; adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 8; shot HEARTSCLEAN
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
tap Look; sleep 2; tap Video; sleep 6; adb shell input tap 180 1580; sleep 8; tap Close; sleep 2; shot VIDEOFX
adb shell cmd locale set-app-locales $PKG --locales ar; sleep 6
open_stage; sleep 1; tap "التأثيرات"; sleep 3; shot ARFX
tap "إغلاق"; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2; shot ARMUSIC
tap "إعدادات الموسيقى"; sleep 2; shot ARSETTINGS
echo "FOCUS $(adb shell dumpsys activity activities | grep topResumedActivity | head -1)"
adb logcat -d > logcat.txt
grep -E "FATAL EXCEPTION|AndroidRuntime" -A12 logcat.txt | head -60
true
