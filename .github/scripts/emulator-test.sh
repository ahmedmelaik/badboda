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
SW=$(adb shell wm size | grep -oE "[0-9]+x[0-9]+" | tail -1)
for t in 1 2; do
  adb shell input tap 300 150; sleep 1
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  PB=$(grep -o 'content-desc="Small window"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
  [ -n "$PB" ] && break
done
echo "SEEK FROM PIP BUTTON: $PB  screen $SW"
if [ -n "$PB" ]; then
  PT=$(echo $PB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2/'); PBo=$(echo $PB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\4/')
  PR=$(echo $PB | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\3/')
  Y=$(( (PT+PBo)/2 - 46 )); X1=$(( PR / 4 )); X2=$(( PR * 6 / 10 ))
  sleep 4; adb shell input tap 320 120; sleep 0.6
  adb shell input motionevent DOWN $X1 $Y; sleep 0.3
  adb shell input motionevent MOVE $(( (X1+X2)/2 )) $Y; sleep 0.3
  adb shell input motionevent MOVE $X2 $Y; sleep 2.5
  shot SEEKDRAG
  adb shell input motionevent UP $X2 $Y; sleep 1
fi
# A-B repeat
adb shell input tap 320 120; sleep 0.8
tapd0() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  local B=$(grep -o "content-desc=\"$1\"[^>]*bounds=\"[^\"]*\"" u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1); echo "TAP $1: $B"; [ -n "$B" ] && tapb "$B"; }
tapd0 "A-B"; sleep 1.5
tapd0 "A-B"; sleep 0.5
shot AB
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
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
D=$(grep -o 'text="Download"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "FOLDER: $D"
if [ -n "$D" ]; then
  DX=$(echo $D | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
  DY=$(echo $D | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}')
  adb shell input swipe $DX $DY $DX $DY 900; sleep 2
  shot FOLDERMENU
  tapt "Pin"; sleep 2
  shot PINNED
  adb shell input swipe 300 $DY 120 $DY 300; sleep 2
  shot FOLDERSWIPE
  adb shell input tap 160 80; sleep 1
fi
tapt "Download"; sleep 4
shot FOLDER
adb shell input swipe 300 160 100 160 300; sleep 2
shot VIDEOSWIPE
adb shell input tap 160 520; sleep 1
echo "=== SCROLL SPOT ==="
adb shell input keyevent KEYCODE_BACK; sleep 2
shot BACKSPOT
tapd "Music"; sleep 3
tapd "Videos"; sleep 3
shot TABSPOT
tapt "Download"; sleep 3
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
V=$(grep -o 'text="Portrait clip"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "VIDEO: $V"
if [ -n "$V" ]; then
  X=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \3/' | awk '{print int(($1+$2)/2)}')
  Y=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2 \4/' | awk '{print int(($1+$2)/2)}')
  adb shell input swipe $X $Y $X $Y 900; sleep 2
  shot SELECT
  tapt "Info"; sleep 3
  shot INFO
  adb shell input keyevent KEYCODE_BACK; sleep 1
  tapt "Edit"; sleep 6
  shot EDIT
  adb shell input keyevent KEYCODE_BACK; sleep 2
fi
tapd "View"; sleep 2
shot LAYOUT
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
# ---- Locker: hide the "test" video ----
tapd "Videos"; sleep 3
for i in 1 2 3; do adb shell input swipe 160 560 160 200 300; sleep 1; done
tapt "Download"; sleep 3
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
V=$(grep -o 'text="test"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "TEST VIDEO: $V"
if [ -n "$V" ]; then
  X=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1/'); Y=$(echo $V | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2/')
  adb shell input swipe $((X+5)) $((Y+5)) $((X+5)) $((Y+5)) 900; sleep 2
  tapt "Locker"; sleep 2
  shot PINSET
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  grep -o 'class="android.widget.EditText"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' > fields.txt
  cat fields.txt
  for n in 1 2; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
    F=$(grep -o 'class="android.widget.EditText"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | sed -n "${n}p")
    echo "FIELD $n: $F"; tapb "$F"; sleep 0.8; adb shell input text 1234; sleep 0.8
  done
  adb shell input keyevent KEYCODE_BACK; sleep 1
  tapt "OK"; sleep 6
  shot EXPLAIN
  tapt "Continue"; sleep 3
  shot CONSENT
  tapt "Allow"; sleep 4
  shot LOCKED
fi
adb shell input keyevent KEYCODE_BACK; sleep 2
for i in 1 2 3; do adb shell input swipe 160 200 160 560 300; sleep 1; done
tapt "Locker"; sleep 3
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
F=$(grep -o 'class="android.widget.EditText"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
[ -n "$F" ] && { tapb "$F"; adb shell input text 1234; adb shell input keyevent KEYCODE_BACK; sleep 0.5; tapt "Open"; sleep 3; }
shot LOCKERSCREEN
adb shell input keyevent KEYCODE_BACK; sleep 2
# ---- swipe a folder to the right, then exclude it ----
for i in 1 2 3; do adb shell input swipe 160 560 160 200 300; sleep 1; done
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
D=$(grep -o 'text="Download"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "FOLDER ROW: $D"
if [ -n "$D" ]; then
  X=$(echo $D | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1/'); Y=$(echo $D | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2/')
  adb shell input swipe $((X-40)) $((Y+8)) $((X+150)) $((Y+8)) 400; sleep 2
  shot SWIPE
  tapd "Exclude"; sleep 3
  shot EXCLUDED
fi
# ---- music folders: swipe → exclude / audiobook ----
adb shell mkdir -p /sdcard/Music/Books
adb push test-song.m4a /sdcard/Music/Books/chapter1.m4a >/dev/null
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am force-stop com.melaik.badboda.player
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; sleep 6
tapd "Music"; sleep 4
for i in 1 2 3; do adb shell input swipe 160 500 160 250 300; sleep 1; done
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
grep -o '\(text\|content-desc\)="[^"]*"' u.xml | grep -v '""' | head -40
tapd "Folders"; sleep 1; tapt "Folders"; sleep 3
shot MUSICFOLDERS
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
B=$(grep -o 'text="Books"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "MUSIC FOLDER: $B"
if [ -n "$B" ]; then
  X=$(echo $B | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1/'); Y=$(echo $B | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\2/')
  adb shell input swipe $((X-40)) $((Y+8)) $((X+150)) $((Y+8)) 400; sleep 2
  shot MUSICSWIPE
  tapd "Audiobooks"; sleep 3
  shot MUSICBOOK
fi
tapd "Videos"; sleep 3
tapt "Settings"; sleep 3
shot SETTINGS2
tapt "Video player"; sleep 2
shot SETTINGSVIDEO
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "Subtitles"; sleep 2
shot SETTINGSSUBS
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "Theme"; sleep 2
# ---- pick the Purple Night theme ----
for i in $(seq 1 30); do
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  grep -q 'text="Purple Night"' u.xml && break
  adb shell input swipe 160 520 160 220 300; sleep 1
done
tapt "Purple Night"; sleep 3
shot PURPLESETTINGS
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 3
for i in 1 2 3; do adb shell input swipe 160 200 160 560 300; sleep 1; done
shot PURPLEHOME
adb shell input swipe 160 560 160 200 300; sleep 2
shot PURPLEHOME2
tapd "Music"; sleep 4
shot PURPLEMUSIC
# ---- now playing with a cover in the background ----
adb push cover-song.m4a /sdcard/Music/cover-song.m4a >/dev/null 2>&1
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am force-stop com.melaik.badboda.player
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; sleep 6
tapd "Music"; sleep 4
for i in 1 2 3; do adb shell input swipe 160 500 160 250 300; sleep 1; done
tapt "Cover Song"; sleep 4
shot MINI
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
MB=$(grep -o 'text="Cover Song"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | tail -1)
echo "MINI PLAYER: $MB"; [ -n "$MB" ] && tapb "$MB"; sleep 5
shot NOWPLAYING
# record-player look: tap the cover until it comes (it's the last style)
for i in 1 2 3 4 5; do adb shell input tap 160 230; sleep 0.6; done
sleep 2
shot VINYL1
sleep 1
shot VINYL2
adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE; sleep 2.5
shot VINYL_PAUSED
adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE; sleep 1
tapt "Lyrics"; sleep 6
shot LYRICS_BOX
tapt "Lyrics"; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 2
tapd "Videos"; sleep 3
shot MINIVIDEO
tapd "Photos"; sleep 3
shot MINIPHOTOS
tapd "Close player"; sleep 2
shot MINICLOSED
# ---- resume question when a watched video is opened again ----
adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/test.mp4 -t video/mp4 -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity >/dev/null
sleep 5
shot RESUME
tapt "Continue"; sleep 3
adb shell input tap 320 120; sleep 1
shot PLAYERBAR
adb shell input keyevent KEYCODE_BACK; sleep 2
# ---- photos tab ----
adb shell mkdir -p /sdcard/Pictures/Trip /sdcard/DCIM/Camera
for i in 1 2 3 6 7 8; do adb push pic$i.jpg /sdcard/DCIM/Camera/IMG_$i.jpg >/dev/null; done
for i in 4 5; do adb push pic$i.jpg /sdcard/Pictures/Trip/trip_$i.jpg >/dev/null; done
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am force-stop com.melaik.badboda.player
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; sleep 6
tapd "Photos"; sleep 4
tapt "Allow"; sleep 3
shot PHOTOS
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
M=$(grep -o 'text="[A-Z][a-z]* 20[0-9][0-9]"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
echo "MONTH: $M"
if [ -n "$M" ]; then
  MY=$(echo $M | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\4/')
  adb shell input motionevent DOWN 40 $((MY+40)); sleep 1.2
  adb shell input motionevent MOVE 150 $((MY+40)); sleep 0.4
  adb shell input motionevent MOVE 260 $((MY+40)); sleep 0.4
  adb shell input motionevent MOVE 120 $((MY+120)); sleep 0.8
  shot SELECTDRAG
  adb shell input motionevent UP 120 $((MY+120)); sleep 1
  adb shell input keyevent KEYCODE_BACK; sleep 1
  tapt "Masonry"; sleep 3
  shot MASONRY
  tapt "Metro"; sleep 3
  shot METRO
  tapt "Grid"; sleep 2
  adb shell input tap 40 $((MY+40)); sleep 4
  shot VIEWER
  # ---- photo editor ----
  tapd "Edit"; sleep 5
  shot EDCROP
  tapt "1:1"; sleep 3
  shot EDCROP11
  tapt "Filters"; sleep 3
  tapt "Sepia"; sleep 3
  shot EDFILTER
  tapt "Adjust"; sleep 2
  shot EDADJUST
  tapt "Text"; sleep 2
  tapt "Add text"; sleep 2
  adb shell input text "Badboda"; sleep 1
  tapt "OK"; sleep 3
  tapt "Lobster  أب"; sleep 4
  shot EDTEXT
  tapt "Draw"; sleep 2
  adb shell input swipe 80 250 240 330 600; sleep 2
  shot EDDRAW
  tapt "Save"; sleep 8
  shot EDSAVED
  adb shell input swipe 280 320 40 320 250; sleep 2
  shot VIEWER2
  shot VIEWER2
  adb shell input keyevent KEYCODE_BACK; sleep 2
fi
tapt "Albums"; sleep 3
shot ALBUMS
echo "=== SWIPE VIDEO ==="
tapd "Videos"; sleep 2
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
B=$(grep -o 'text="Download"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | head -1)
[ -n "$B" ] && tapb "$B"; sleep 3
adb shell input swipe 300 160 120 160 300; sleep 2
shot SWIPEVIDEO
adb shell input swipe 160 200 160 600 400; sleep 3
shot PULLREFRESH
adb shell input keyevent KEYCODE_BACK; sleep 2
echo "=== SORT ==="
tapd "Videos"; sleep 3
tapd "Sort by"; sleep 2
tapt "Size"; sleep 1
tapt "↓ Largest first"; sleep 1
shot SORTDIALOG
tapt "OK"; sleep 2
shot SORTED
# ---- Arabic ----
tapd "Videos"; sleep 3
tapt "Settings"; sleep 3
tapt "Language"; sleep 2
for i in $(seq 1 40); do
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
  grep -q "text=\"Phone's language\"" u.xml && break
  adb shell input swipe 160 520 160 220 300; sleep 1
done
shot SUBSETTINGS
AR=$(grep -o 'text="العربية"[^>]*bounds="[^"]*"' u.xml | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | tail -1)
echo "APP LANGUAGE ARABIC: $AR"; [ -n "$AR" ] && tapb "$AR"; sleep 5
for i in 1 2 3 4 5 6; do adb shell input swipe 160 200 160 560 200; done; sleep 1
shot ARSETTINGS
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 3
shot ARHOME
echo "=== VLC (WMV file) ==="
adb push test.wmv /sdcard/Download/test.wmv >/dev/null
adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/test.wmv -t video/x-ms-wmv -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity
sleep 10
shot WMV
adb logcat -d | grep -iE "BadbodaVLC|VLC|libvlc|AndroidRuntime|DEBUG   :" | tail -60
adb shell dumpsys activity activities | grep -o "VlcPlayerActivity" | head -1
adb shell input tap 150 150; sleep 1
shot WMVCONTROLS
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
echo "VLC CONTROLS: $(grep -o 'text="VLC"' u.xml | head -1) $(grep -o 'package="[^"]*"' u.xml | sort -u | tr '\n' ' ')"
adb shell input keyevent KEYCODE_BACK; sleep 2
adb logcat -c -b crash
for f in test.rm test.asf; do
  echo "=== VLC ($f) ==="
  adb push $f /sdcard/Download/$f >/dev/null
  adb shell am start -W -a android.intent.action.VIEW -d file:///sdcard/Download/$f -t video/* -n com.melaik.badboda.player/com.melaik.badboda.player.PlayerActivity
  sleep 10
  shot "VLC_${f%%.*}"
  adb shell dumpsys activity activities | grep -o "VlcPlayerActivity" | head -1
  adb logcat -d | grep "BadbodaVLC" | tail -5
  adb shell input keyevent KEYCODE_BACK; sleep 3
  echo "CRASH LOG ($f):"; adb logcat -d -b crash | tail -40
done
echo "=== VLC THUMBNAILS ==="
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 3
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity >/dev/null; sleep 5
tapd "Videos"; sleep 2
for i in 1 2 3; do adb shell input swipe 160 560 160 200 300; sleep 1; done
tapt "Download"; sleep 20
shot THUMBS1
adb shell input swipe 160 560 160 160 300; sleep 8
shot THUMBS2
adb logcat -d | grep -iE "VlcThumb|FATAL" | tail -12
adb logcat -d | grep -E " VLC" | grep -viE "glBind" | tail -60
adb shell ls -la /sdcard/Download/ | head -20
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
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
