#!/usr/bin/env bash
# 모델 서버를 고른 모델로 다시 켠다: bash serve.sh kanana8b | kanana3b | qwen7b
set -euo pipefail
W=~/f2r-eney; cd "$W"; source repo/training/eney/models.sh
M=${GGUF[${1:?모델 이름}]}
pkill -f llama-server || true; sleep 2
nohup llama.cpp/build/bin/llama-server -m "$M" -t "$(nproc)" -c 6144 -np 1 --host 0.0.0.0 --port 8080 \
  > "results/server_$1.log" 2>&1 &
until curl -sf http://127.0.0.1:8080/health >/dev/null; do sleep 3; done
echo "serving $1 ($M)"
