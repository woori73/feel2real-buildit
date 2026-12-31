#!/usr/bin/env bash
# 에뮬레이터에서: 옛 버전(79)을 켜고 「업데이트」 → 안내 창의 「업데이트」를 누르면 새 버전(80)이 되고 다시 열리는지 본다.
# 쓰는 법: check-update.sh <old.apk> <new.apk> <기록 폴더>
set -euo pipefail
old=$1; new=$2; out=$3; app=kr.co.feel2real.codi; port=18790
mkdir -p "$out/web"
cp "$new" "$out/web/codi.apk"
printf '{"versionCode":80,"versionName":"0.4.70","sha256":"%s"}' "$(sha256sum "$new" | cut -d' ' -f1)" > "$out/web/codi.json"
python3 -m http.server $port --bind 127.0.0.1 --directory "$out/web" > "$out/update-web.log" 2>&1 &
server=$!
finish() { kill $server || true; adb exec-out screencap -p > "$out/update-end.png" || true; adb logcat -d | grep -iE "PackageInstaller|AndroidRuntime|$app" | tail -60 > "$out/update-logcat.txt" || true; }
trap finish EXIT
adb reverse tcp:$port tcp:$port
adb uninstall $app > /dev/null 2>&1 || true
adb install "$old" > /dev/null
# 사람이 처음 한 번 켜는 「이 출처 허용」·「다른 앱 위에 표시」·「알림」.
adb shell appops set $app REQUEST_INSTALL_PACKAGES allow
adb shell appops set $app SYSTEM_ALERT_WINDOW allow
adb shell pm grant $app android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $app/.MainActivity > /dev/null
code() { adb shell dumpsys package $app | grep -o 'versionCode=[0-9]*' | head -1; }
echo "켠 버전: $(code)"
# 화면에서 글자 조건(정규식)에 맞는 첫 단추의 자리를 찾아 누른다. 40초 안에 없으면 실패.
press() {
  local at=""
  for _ in $(seq 40); do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
    at=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep 'text="업데이트"' | grep -E "$1" | grep -o 'bounds="[^"]*"' | grep -o '[0-9]*' | tr '\n' ' ' || true)
    [ -n "$at" ] && break
    sleep 1
  done
  adb exec-out screencap -p > "$out/$2.png"
  [ -n "$at" ] || { echo "$3"; exit 1; }
  local x1 y1 x2 y2
  read -r x1 y1 x2 y2 _ <<< "$at"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
press 'class="android.widget.Button"' update-button "「업데이트」가 보이지 않습니다."
# 코디 손이 든 앱은 할 일을 먼저 알려 준다(2026-12-26). 안내에 「일시중지」와 「검사 없이 설치」가 있고, 거기서 다시 누른다.
press 'resource-id="android:id/button1"' update-guide "업데이트 안내 창이 보이지 않습니다."
adb shell cat /sdcard/ui.xml | grep '일시중지' | grep '검사 없이 설치' | grep -q 'Play 프로텍트 열기' || { echo "안내 창에 할 일이 빠졌습니다."; exit 1; }
for _ in $(seq 60); do [ "$(code)" = "versionCode=80" ] && break; sleep 1; done
[ "$(code)" = "versionCode=80" ] || { echo "새 버전이 되지 않았습니다: $(code)"; exit 1; }
for _ in $(seq 20); do adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "$app/.MainActivity" && break; sleep 1; done
adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "$app/.MainActivity" || { echo "새 버전이 다시 열리지 않았습니다."; exit 1; }
echo "통과: 안내를 보고 「업데이트」를 눌러 새 버전($(code))이 되고 다시 열렸습니다."
