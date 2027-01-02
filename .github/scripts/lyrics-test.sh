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
tap Look 990 215; sleep 2; shot MOTION
for m in Pop "From blur" Flip; do tap "$m"; sleep 1; for k in 1 2 3; do shot "M${m:0:3}$k"; done; adb shell input swipe 900 1905 500 1905 300; sleep 1; done
tap Close; sleep 1; tap Lyrics; sleep 2; shot LINES
tap "Add sentence"; sleep 2; shot LINEADD; adb shell input tap 540 300; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1; tap Close; sleep 1
tap Visualizer 800 215; sleep 3; shot VZ0
for i in 1 2 3; do adb shell input swipe 540 2150 540 1500 500; sleep 1; shot VZ$i; done
for i in 1 2 3; do adb shell input swipe 540 1500 540 2150 300; done; sleep 1
frames() { adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 6; shot $1; sleep 1; shot $1b; adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; }
tap "Glass card"; sleep 1; tap Close; sleep 1; frames GLASS
tap Visualizer 800 215; sleep 2; tap "Mirror bars"; sleep 1; tap Close; sleep 1; frames MIRROR
adb shell input tap 540 300; sleep 1; adb shell input swipe 540 864 540 400 1500; sleep 2; shot VDRAG; adb shell input tap 540 1500; sleep 1
tap Effects; sleep 2; tap Particles; sleep 2; tap Hearts; sleep 1; tap Close; sleep 1
tap Visualizer 800 215; sleep 2; tap "Glass card"; sleep 1; tap Close; sleep 2
tap Part; sleep 2; tap "Only this part"; sleep 1
adb shell input swipe 56 1538 250 1538 800; sleep 1; adb shell input swipe 1020 1538 290 1538 800; sleep 2; shot PARTSET
tap Close; sleep 2; tap Video; sleep 2; shot EXPORT
tap Start; sleep 9; shot FILMING
for k in $(seq 1 24); do sleep 3; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; grep -q "The video is ready" u.xml && break; done; shot FILMED
adb logcat -d | grep -E "VideoExport|ExportException" -A6 | head -30
F=$(adb shell ls "/sdcard/Movies/Boda\\ Lyrics/" | tr -d '\r' | tail -1); echo "FILE $F"; adb pull "/sdcard/Movies/Boda Lyrics/$F" export.mp4
ffprobe -v error -show_entries stream=codec_name,width,height,duration,nb_frames:format=duration,size -of default=nw=1 export.mp4
for k in 1 4 7 10; do ffmpeg -v error -y -ss $k -i export.mp4 -frames:v 1 shot-x.png && python3 - $k <<'PY'
import sys,base64,io
from PIL import Image
im=Image.open('shot-x.png').convert('RGB'); im.thumbnail((640,640)); b=io.BytesIO(); im.save(b,'JPEG',quality=72)
print("IMG_V"+sys.argv[1], base64.b64encode(b.getvalue()).decode())
PY
done
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell cmd locale set-app-locales $PKG --locales ar; sleep 6
open_stage; sleep 1; shot ARCONTROLS; tap "توقيت"; sleep 2; shot SHIFT
tap "[^\"]*٫٥[^\"]*" 400 1800; sleep 1; shot SHIFTED; tap "إغلاق"; sleep 2; shot SHIFTCONTROLS
 tap "التأثيرات"; sleep 3; shot ARFX
tap "إغلاق"; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2; shot ARMUSIC
tap "إعدادات الموسيقى"; sleep 2; shot ARSETTINGS
echo "FOCUS $(adb shell dumpsys activity activities | grep topResumedActivity | head -1)"
adb logcat -d > logcat.txt
grep -E "FATAL EXCEPTION|AndroidRuntime" -A12 logcat.txt | head -60
true
