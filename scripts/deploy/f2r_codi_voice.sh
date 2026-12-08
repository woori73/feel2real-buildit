# 코디 무료 목소리(Supertonic F1·M1)를 운영 EC2에 설치·측정하고 켜고 끈다. (원장 결정 2026-12-07)
# deploy-ec2.yml이 EC2 배포 스크립트에 그대로 이어 붙인다 — 함수 정의만 있고 최상위 실행은 없다.
# 배포 입력 codi_voice=on|off일 때만 f2r_codi_voice_apply가 불린다. 시연 모드(CODI_VOICE_DEMO_MODE)와
# ElevenLabs는 여기서 건드리지 않는다.

F2R_CODI_VOICE_DIR=/opt/f2r-voice
# 측정 합격선: 한 문장 생성의 최대 메모리(RSS)와, 생성 중에도 서버에 남겨 둘 여유 메모리(KB).
F2R_CODI_VOICE_MAX_RSS_KB=1500000
F2R_CODI_VOICE_MIN_SPARE_KB=400000

# env 파일의 CODI_SUPERTONIC_* 두 줄만 바꾼다. on이면 켜고 실행 명령을 넣는다. off면 끈다.
f2r_codi_voice_env() {
  local mode="$1" env_file="$2" command="$3"
  touch "$env_file"
  chmod 600 "$env_file"
  sed -i '/^CODI_SUPERTONIC_ENABLED=/d; /^CODI_SUPERTONIC_COMMAND=/d' "$env_file"
  case "$mode" in
    on)
      printf 'CODI_SUPERTONIC_ENABLED=true\n' >> "$env_file"
      printf 'CODI_SUPERTONIC_COMMAND=%s\n' "$command" >> "$env_file"
      ;;
    off)
      printf 'CODI_SUPERTONIC_ENABLED=false\n' >> "$env_file"
      ;;
    *) return 1 ;;
  esac
}

# 측정 결과로 켜도 되는지 판단한다. 0=합격. 숫자가 아니면 불합격.
f2r_codi_voice_measure_ok() {
  local rss_kb="$1" avail_kb="$2"
  case "$rss_kb" in ''|*[!0-9]*) return 1 ;; esac
  case "$avail_kb" in ''|*[!0-9]*) return 1 ;; esac
  [ "$rss_kb" -le "$F2R_CODI_VOICE_MAX_RSS_KB" ] || return 1
  [ $((avail_kb - rss_kb)) -ge "$F2R_CODI_VOICE_MIN_SPARE_KB" ] || return 1
}

# /usr/bin/time -v 출력에서 값 하나를 꺼낸다.
f2r_codi_voice_time_field() {
  grep -F "$1" "$2" | tail -n 1 | sed 's/.*: //'
}

# 설치 → 한 문장 측정(F1·M1) → 합격이면 env 켜기. 실패해도 배포는 계속된다(경고만).
# 인자: 모드(on|off) env 파일. 환경: F2R_TTS_FREE_PY_B64(scripts/lecture/tts_free.py base64).
f2r_codi_voice_apply() {
  local mode="$1" env_file="$2" dir="$F2R_CODI_VOICE_DIR"
  if [ "$mode" = "off" ]; then
    f2r_codi_voice_env off "$env_file" ""
    echo "[DEPLOY] codi voice: off"
    return 0
  fi
  [ "$mode" = "on" ] || { echo "::warning::codi voice mode invalid; env left unchanged"; return 1; }

  command -v python3.11 >/dev/null 2>&1 || dnf install -y python3.11 >/dev/null || return 2
  [ -x /usr/bin/time ] || dnf install -y time >/dev/null || return 2
  install -d -m 755 "$dir"
  install -d -m 755 -o ec2-user -g ec2-user "$dir/home"
  [ -x "$dir/venv/bin/python" ] || python3.11 -m venv "$dir/venv" || return 2
  "$dir/venv/bin/pip" install -q --disable-pip-version-check supertonic==1.3.1 soundfile || return 2
  [ -n "${F2R_TTS_FREE_PY_B64:-}" ] || return 2
  printf '%s' "$F2R_TTS_FREE_PY_B64" | base64 -d > "$dir/tts_free.py.new" || return 2
  chmod 644 "$dir/tts_free.py.new"
  mv "$dir/tts_free.py.new" "$dir/tts_free.py"
  # 모델 캐시 위치를 서비스 계정과 무관하게 고정하고, 8080 서비스보다 낮은 CPU 우선순위로 돌린다.
  cat > "$dir/tts" <<'CODI_VOICE_WRAPPER'
#!/bin/sh
export HOME=/opt/f2r-voice/home HF_HOME=/opt/f2r-voice/home/hf XDG_CACHE_HOME=/opt/f2r-voice/home/.cache
exec nice -n 10 /opt/f2r-voice/venv/bin/python /opt/f2r-voice/tts_free.py "$@"
CODI_VOICE_WRAPPER
  chmod 755 "$dir/tts"

  local work conti voice log ok=1 rss=0 peak=0 avail
  work=$(mktemp -d)
  # 측정은 서비스 계정(ec2-user)으로 돌리므로 결과 wav를 쓸 수 있게 작업 폴더를 넘겨준다.
  chown ec2-user:ec2-user "$work"
  chmod 755 "$work"
  conti="$work/conti.json"
  printf '%s' '{"scenes":[{"no":1,"narration":"안녕하세요, 코디예요. 오늘 수업 세 개 챙겨 드릴게요."}]}' > "$conti"
  chmod 644 "$conti"
  echo "[DEPLOY] codi voice: nproc=$(nproc) $(free -m | awk '/^Mem:/{print "mem_total_mb="$2" mem_available_mb="$7}')"
  # 첫 실행은 모델(약 250MB)을 내려받으므로 따로 돌리고, 그다음 F1·M1을 한 번씩 재서 보고한다.
  runuser -u ec2-user -- "$dir/tts" --conti "$conti" --out "$work/warm.wav" --voice F1 >/dev/null 2>"$work/err-warm.txt" || ok=0
  for voice in F1 M1; do
    log="$work/time-$voice.txt"
    if [ "$ok" = 1 ] && /usr/bin/time -v -o "$log" runuser -u ec2-user -- "$dir/tts" --conti "$conti" \
        --out "$work/$voice.wav" --voice "$voice" >/dev/null 2>>"$work/err-warm.txt" && [ -s "$work/$voice.wav" ]; then
      rss=$(f2r_codi_voice_time_field "Maximum resident set size" "$log")
      echo "[DEPLOY] codi voice: $voice wall=$(f2r_codi_voice_time_field "Elapsed (wall clock)" "$log") max_rss_kb=$rss wav_bytes=$(stat -c %s "$work/$voice.wav")"
      [ "${rss:-0}" -gt "$peak" ] 2>/dev/null && peak=$rss
    else
      ok=0
    fi
  done
  avail=$(awk '/^MemAvailable:/{print $2}' /proc/meminfo)
  # 실패하면 원인을 배포 로그에서 볼 수 있게 오류 끝부분만 남긴다(값·키는 나오지 않는 TTS 출력).
  [ "$ok" = 1 ] || tail -n 15 "$work/err-warm.txt" 2>/dev/null | sed 's/^/[DEPLOY] codi voice err: /'
  rm -rf "$work"
  if [ "$ok" = 1 ] && f2r_codi_voice_measure_ok "$peak" "$avail"; then
    f2r_codi_voice_env on "$env_file" "$dir/tts"
    echo "[DEPLOY] codi voice: on (peak_rss_kb=$peak mem_available_kb=$avail)"
    return 0
  fi
  echo "::warning::codi voice measurement failed or over limit (ok=$ok peak_rss_kb=$peak mem_available_kb=$avail); env left unchanged"
  return 3
}
