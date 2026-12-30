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
if want.startswith('='):
    # exact: a small focused item (a button), whose own text is the wanted one
    want=want[1:]
    small=(fb[2]-fb[0])<900 and (fb[3]-fb[1])<300
    sys.exit(0 if small and any(t==want for t in inside) else 1)
sys.exit(0 if (not want or any(want in t for t in inside)) else 1)
PY
foc() { dump; python3 fx.py "$1"; }
key() { adb shell input keyevent $1; sleep ${2:-0.8}; }
# press KEY until the focused item shows TEXT (at most N times)
seek() { for i in $(seq 1 ${3:-12}); do foc "$2" >/dev/null && { foc; return 0; }; key $1; done; foc "$2"; echo "NOT FOUND $2"; return 1; }

adb install -r -g app.apk
adb shell mkdir -p /sdcard/Movies/Ep
adb push test.mp4 /sdcard/Movies/Ep/ep1.mp4 >/dev/null
adb push test.mp4 /sdcard/Movies/Ep/ep2.mp4 >/dev/null
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary >/dev/null 2>&1
adb shell wm size 1920x1080; adb shell wm density 320
sleep 2
adb shell am start -W -n com.melaik.badboda.player/com.melaik.badboda.MainActivity --es tv_mode on >/dev/null
sleep 8
seek KEYCODE_DPAD_DOWN Skip 6 || seek KEYCODE_TAB Skip 12
key KEYCODE_DPAD_CENTER 4
key KEYCODE_DPAD_RIGHT
seek KEYCODE_DPAD_DOWN Ep 14
key KEYCODE_DPAD_CENTER 3
seek KEYCODE_DPAD_DOWN ep1 4
key KEYCODE_DPAD_CENTER 6
echo "== watched ep1 a bit, back home"
# back until the home screen (the folder's name "Ep" shows as a folder tile there)
for i in 1 2 3 4; do dump; grep -q 'text="Recently added"' u.xml && break; key KEYCODE_BACK 2.5; done
shot END_HOME
echo "== continue watching card"
key KEYCODE_DPAD_RIGHT
seek KEYCODE_DPAD_DOWN "Continue watching" 6 || seek KEYCODE_DPAD_UP "Continue watching" 8 || echo "CARD NOT REACHED"
key KEYCODE_DPAD_CENTER 4
sleep 3
dump; grep -q 'Start over' u.xml && { seek KEYCODE_DPAD_DOWN "=Continue" 4 || seek KEYCODE_DPAD_RIGHT "=Continue" 4; key KEYCODE_DPAD_CENTER 3; }
sleep 8
echo "== jump to the end of ep1"
for i in $(seq 1 18); do adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 0.3; done
sleep 15
key KEYCODE_DPAD_UP 1
shot END_AFTER
adb shell dumpsys window | grep mCurrentFocus
dump; if adb shell dumpsys window | grep -q "mCurrentFocus.*PlayerActivity" && grep -q 'text="ep2"' u.xml; then echo "NEXT IN FOLDER: OK (ep2 playing)"; else echo "NEXT IN FOLDER: FAILED"; grep -o 'text="[^"]*"' u.xml | head -20; fi
echo "== done"
adb shell wm size reset; adb shell wm density reset
