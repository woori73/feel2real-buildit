#!/usr/bin/env bash
# 학습한 LoRA 어댑터(11월 GPU 학습 main)를 llama.cpp용 GGUF로 바꿔 모델 서버에 붙인다.
# 준비: 학원 PC에서  scp -r training/outputs/admissions_v2/main/adapter root@110.44.53.105:~/f2r-eney/adapter
# 사용: bash ~/f2r-eney/repo/training/eney/adapter.sh
set -euo pipefail
W=~/f2r-eney; cd "$W"
A=$W/adapter
[ -f "$A/adapter_config.json" ] || { echo "어댑터가 없습니다: $A/adapter_config.json"; exit 1; }
echo "== 1. 변환 도구(CPU용 torch 포함)"
apt-get install -y -qq python3-pip >/dev/null
python3 -m pip install -q --index-url https://download.pytorch.org/whl/cpu torch
python3 -m pip install -q -r llama.cpp/requirements/requirements-convert_lora_to_gguf.txt --extra-index-url https://download.pytorch.org/whl/cpu
echo "== 2. 어댑터 → GGUF (기본 모델 설정은 Hugging Face에서 받는다)"
python3 llama.cpp/convert_lora_to_gguf.py "$A" --base-model-id Qwen/Qwen2.5-7B-Instruct --outtype f16 --outfile models/admissions_main_lora.gguf
echo "== 3. 모델 서버를 어댑터와 함께 다시 켜기"
pkill -f llama-server || true; sleep 2
M=models/qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf
nohup llama.cpp/build/bin/llama-server -m "$M" --lora models/admissions_main_lora.gguf -t "$(nproc)" -c 6144 -np 1 \
  --host 0.0.0.0 --port 8080 > results/server_main.log 2>&1 &
until curl -sf http://127.0.0.1:8080/health >/dev/null; do sleep 3; done
echo "어댑터를 붙였습니다. 평가: nohup bash ~/f2r-eney/repo/training/eney/run_eval.sh main > ~/f2r-eney/results/run_main.log 2>&1 &"
