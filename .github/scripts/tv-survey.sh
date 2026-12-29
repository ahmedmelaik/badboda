#!/bin/bash
# TV survey: a 1080p "TV" screen, TV mode on, and only remote keys (D-pad, OK, back, media).
# After the keys it prints what has the focus, so we can see the remote really gets everywhere.
set +e
shot() { adb exec-out screencap -p > s.png
  python3 - "$1" <<'PY'
import sys,base64,io
from PIL import Image
im=Image.open('s.png').convert('RGB'); im.thumbnail((640,640)); b=io.BytesIO(); im.save(b,'JPEG',quality=72)
print("IMG_"+sys.argv[1], base64.b64encode(b.getvalue()).decode())
PY
}
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; }
cat > fx.py <<'PY'
import sys,re
xml=open('u.xml',encoding='utf-8',errors='ignore').read()
nodes=re.findall(r'<node [^>]*>',xml)
def b(n):
    m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n); return tuple(map(int,m.groups())) if m else None
def a(n,k):
    m=re.search(k+r'="([^"]*)"',n); return m.group(1) if m else ''
f=[n for n in nodes if 'focused="true"' in n]
if not f: print("FOCUS none"); sys.exit(2)
fb=b(f[-1])
inside=[(a(n,'text') or a(n,'content-desc')) for n in nodes if b(n) and fb and b(n)[0]>=fb[0] and b(n)[1]>=fb[1] and b(n)[2]<=fb[2] and b(n)[3]<=fb[3]]
inside=[t for t in inside if t]
print("FOCUS", fb, "|", " / ".join(inside[:4]))
want=sys.argv[1] if len(sys.argv)>1 else ''
sys.exit(0 if (not want or any(want in t for t in inside)) else 1)
PY
foc() { dump; python3 fx.py "$1"; }
key() { adb shell input keyevent $1; sleep ${2:-0.8}; }
# press KEY until the focused item shows TEXT (at most N times)
seek() { for i in $(seq 1 ${3:-12}); do foc "$2" >/dev/null && { foc; return 0; }; key $1; done; foc "$2"; echo "NOT FOUND $2"; return 1; }

adb install -r -g app.apk
adb push test.mp4 /sdcard/Download/test.mp4 >/dev/null
adb push test.mp4 /sdcard/Movies/Trip/day1.mp4 >/dev/null
adb push test-song.m4a /sdcard/Music/test-song.m4a >/dev/null
for i in 1 2 3; do adb push pic$i.jpg /sdcard/DCIM/Camera/IMG_$i.jpg >/dev/null; done
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
# a TV-like screen: 1920x1080 at 320 dpi = 960x540 dp
adb shell wm size 1920x1080
adb shell wm density 320
adb shell settings put system accelerometer_rotation 0
sleep 3
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity --es tv_mode on >/dev/null
sleep 7
shot TV_ONBOARD
foc
echo "== onboarding by D-pad"
seek KEYCODE_DPAD_DOWN Skip 6 || seek KEYCODE_DPAD_RIGHT Skip 6 || seek KEYCODE_TAB Skip 12
key KEYCODE_DPAD_CENTER 4
shot TV_HOME
foc
echo "== into the content"
key KEYCODE_DPAD_RIGHT; foc
shot TV_HOME_FOCUS
seek KEYCODE_DPAD_DOWN Download 14
shot TV_ON_FOLDER
key KEYCODE_DPAD_CENTER 3
shot TV_FOLDER
foc test || echo "FIRST FOCUS MISSING"
shot TV_ON_VIDEO
echo "== long press OK = select"
adb shell input keyevent --longpress KEYCODE_DPAD_CENTER; sleep 2
shot TV_LONGPRESS
key KEYCODE_BACK 2
foc
echo "== play"
key KEYCODE_DPAD_CENTER 5
shot TV_PLAYER
foc
sleep 6
shot TV_PLAYER_HIDDEN
key KEYCODE_DPAD_RIGHT 0.6
shot TV_SEEK_HINT
key KEYCODE_DPAD_CENTER 1.5
shot TV_PAUSED
foc
key KEYCODE_DPAD_DOWN; foc
shot TV_SEEKBAR
key KEYCODE_DPAD_DOWN; foc
shot TV_BOTTOM_ROW
key KEYCODE_DPAD_UP; key KEYCODE_DPAD_UP; key KEYCODE_DPAD_UP; foc
shot TV_TOP_ROW
key KEYCODE_MEDIA_PLAY_PAUSE 1
echo "== back: hide controls, then leave"
key KEYCODE_BACK 1.5
shot TV_BACK1
key KEYCODE_BACK 3
shot TV_BACK2
foc test || echo "RESTORE MISSING"
echo "== back to home: folder gets the focus again"
key KEYCODE_BACK 3
foc Download || echo "HOME RESTORE MISSING"
shot TV_HOME_BACK
echo "== other tabs"
for i in 1 2 3 4; do key KEYCODE_DPAD_LEFT 0.5; done; foc
seek KEYCODE_DPAD_DOWN Music 5 || seek KEYCODE_DPAD_UP Music 6
key KEYCODE_DPAD_CENTER 3
shot TV_MUSIC
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN; foc
shot TV_MUSIC_FOCUS
for i in 1 2 3 4 5; do key KEYCODE_DPAD_LEFT 0.5; done; foc
seek KEYCODE_DPAD_UP Photos 6 || seek KEYCODE_DPAD_DOWN Photos 6
key KEYCODE_DPAD_CENTER 3
shot TV_PHOTOS
sleep 1
key KEYCODE_DPAD_RIGHT; foc || { key KEYCODE_DPAD_RIGHT; foc; }
shot TV_PHOTOS_FOCUS
key KEYCODE_DPAD_CENTER 3
shot TV_PHOTO_VIEW
foc
key KEYCODE_DPAD_RIGHT 1.5
shot TV_PHOTO_NEXT
key KEYCODE_BACK 2
foc
shot TV_PHOTOS_BACK
echo "== settings"
for i in 1 2 3 4 5; do key KEYCODE_DPAD_LEFT 0.5; done
seek KEYCODE_DPAD_UP Videos 6
key KEYCODE_DPAD_CENTER 3
key KEYCODE_DPAD_RIGHT; foc
seek KEYCODE_DPAD_RIGHT Settings 8 && key KEYCODE_DPAD_CENTER 3
shot TV_SETTINGS
foc
key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN; foc
shot TV_SETTINGS_FOCUS
echo "== done"
adb shell wm size reset
adb shell wm density reset
