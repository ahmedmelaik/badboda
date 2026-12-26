#!/bin/bash
# Landscape survey: open every screen of the app with the phone turned sideways and take a picture.
set +e
tapb() { local X=$(echo $1 | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
  local Y=$(echo $1 | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}'); adb shell input tap $X $Y; }
shot() { adb exec-out screencap -p > s.png
  python3 - "$1" <<'PY'
import sys,base64,io
from PIL import Image
im=Image.open('s.png').convert('RGB'); im.thumbnail((640,640)); b=io.BytesIO(); im.save(b,'JPEG',quality=72)
print("IMG_"+sys.argv[1], base64.b64encode(b.getvalue()).decode())
PY
}
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; }
tapt() { dump; local B=$(grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); echo "TAP $1: $B"; [ -n "$B" ] && tapb "$B"; }
tapd() { dump; local B=$(grep -o "content-desc=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); echo "TAP $1: $B"; [ -n "$B" ] && tapb "$B"; }
back() { adb shell input keyevent KEYCODE_BACK; sleep ${1:-2}; }

adb install -r -g app.apk
adb push test.mp4 /sdcard/Download/test.mp4 >/dev/null
adb push test-portrait.mp4 "/sdcard/Download/Portrait clip.mp4" >/dev/null
adb push test.mp4 /sdcard/Movies/Trip/day1.mp4 >/dev/null
adb push test-song.m4a /sdcard/Music/test-song.m4a >/dev/null
adb push cover-song.m4a /sdcard/Music/cover-song.m4a >/dev/null 2>&1
for i in 1 2 3 6 7 8; do adb push pic$i.jpg /sdcard/DCIM/Camera/IMG_$i.jpg >/dev/null; done
for i in 4 5; do adb push pic$i.jpg /sdcard/Pictures/Trip/trip_$i.jpg >/dev/null; done
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell wm size

# portrait first launch (onboarding), then turn the phone sideways
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell cmd window user-rotation lock 1
sleep 2
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null
sleep 6
adb shell cmd window user-rotation lock 1
sleep 2
adb shell dumpsys window | grep -iE "mRotation|mCurrentRotation|rotation=" | head -3
shot L_ONBOARD
tapt "Skip"; sleep 4
shot L_HOME
adb shell input swipe 320 260 320 80 400; sleep 2
shot L_HOME_SCROLL
adb shell input swipe 320 80 320 280 400; sleep 1
for i in 1 2 3; do adb shell input swipe 320 280 320 70 300; sleep 1; done
tapt "Download"; sleep 3
shot L_FOLDER
tapd "View"; sleep 2
shot L_LAYOUT_DIALOG
back
dump; V=$(grep -o 'text="Portrait clip"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
if [ -n "$V" ]; then X=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}'); Y=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}'); adb shell input swipe $X $Y $X $Y 900; sleep 2; fi
shot L_SELECT
back
home() { adb shell am force-stop com.melaik.badboda.player; adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; adb shell cmd window user-rotation lock 1; sleep 3; }
home
tapd "Search"; sleep 2
shot L_SEARCH
home
tapt "Settings"; sleep 3
shot L_SETTINGS
tapt "Video player"; sleep 2; shot L_SET_VIDEO; back
tapt "Subtitles"; sleep 2; shot L_SET_SUBS; back
adb shell input swipe 320 280 320 60 300; sleep 1
tapt "Theme"; sleep 2; shot L_SET_THEME; back
adb shell input swipe 320 280 320 60 300; sleep 1
tapt "About"; sleep 2; shot L_SET_ABOUT; back
home
tapt "Playlists"; sleep 3; shot L_PLAYLISTS
home
tapt "Your stats"; sleep 3; shot L_STATS
home
tapt "Locker"; sleep 3; shot L_LOCKER

# music
home
tapd "Music"; sleep 5
shot L_MUSIC
tapt "Albums"; sleep 2; shot L_MUSIC_ALBUMS
tapt "Songs"; sleep 2
for i in 1 2 3; do adb shell input swipe 400 280 400 80 300; sleep 1; done
tapt "Cover Song"; sleep 4
shot L_MUSIC_MINI
dump; M=$(grep -o 'text="Cover Song"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | tail -1); [ -n "$M" ] && tapb "$M"; sleep 3
shot L_NOWPLAYING
adb shell input swipe 320 280 320 80 400; sleep 2
shot L_NOWPLAYING_UPNEXT
home
tapd "Radio"; sleep 6
shot L_RADIO

# photos
home
tapd "Photos"; sleep 4
shot L_PHOTOS
tapt "Albums"; sleep 2; shot L_PHOTO_ALBUMS
tapt "Photos"; sleep 2
adb shell input tap 200 160; sleep 3
adb shell input tap 150 220; sleep 3
shot L_VIEWER
tapd "Edit"; sleep 4
shot L_EDITOR
tapt "Adjust"; sleep 2; shot L_EDITOR_ADJUST

# video player and editor
adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/test.mp4 -t video/mp4 -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity >/dev/null
sleep 6
dump; G=$(grep -o 'text="Got it"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); [ -n "$G" ] && tapb "$G" && sleep 2
adb shell input tap 320 160; sleep 1
shot L_PLAYER
tapd "Cut / GIF"; sleep 3; shot L_CLIP; back
back
adb shell input keyevent KEYCODE_BACK
echo "=== FATAL ==="
adb logcat -d | grep -A12 "FATAL EXCEPTION" | head -40
