#!/usr/bin/env bash
# 에네이 CPU(4코어·16GB, Ubuntu 22.04)에서 입시상담 모델 속도·정답률을 재는 실험 (2026-12-01). 운영 홈페이지는 Meta 그대로이고, ADMISSIONS_LLM_PRIMARY=eney일 때만 이 서버를 쓴다.
# 사용: curl -fsSL https://raw.githubusercontent.com/woori73/feel2real-buildit/exp/eney-cpu-llm/training/eney/setup.sh | bash
# 결과: ~/f2r-eney/results/ (속도 측정 bench.txt, 예측 pred_*.jsonl, 채점 *.score.json)
set -euo pipefail
W=~/f2r-eney; mkdir -p "$W/results" "$W/models"; cd "$W"
LLAMA_TAG=b12885
GGUF_REPO=Qwen/Qwen2.5-7B-Instruct-GGUF
GGUF_REV=bb5d59e06d9551d752d08b292a50eb208b07ab1f

echo "== 1. 패키지"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq && apt-get install -y -qq build-essential cmake git curl python3 libcurl4-openssl-dev >/dev/null

echo "== 2. 실험 코드(공개 저장소의 실험 브랜치에서 training 폴더만)"
if [ ! -d repo ]; then
  git clone -q --depth 1 --filter=blob:none --sparse -b exp/eney-cpu-llm https://github.com/woori73/feel2real-buildit.git repo
  git -C repo sparse-checkout set training
fi

echo "== 3. llama.cpp 빌드($LLAMA_TAG, 이 CPU에 맞춰)"
if [ ! -x llama.cpp/build/bin/llama-server ]; then
  git clone -q --depth 1 -b "$LLAMA_TAG" https://github.com/ggml-org/llama.cpp.git
  cmake -S llama.cpp -B llama.cpp/build -DGGML_NATIVE=ON -DLLAMA_CURL=OFF -DCMAKE_BUILD_TYPE=Release >/dev/null
  cmake --build llama.cpp/build -j"$(nproc)" --target llama-server llama-bench >/dev/null
fi

echo "== 4. 기본 모델 Qwen2.5-7B-Instruct 4비트(Q4_K_M, 약 4.7GB)"
for part in 00001 00002; do
  f=models/qwen2.5-7b-instruct-q4_k_m-$part-of-00002.gguf
  [ -s "$f" ] || curl -fL --retry 3 -o "$f" "https://huggingface.co/$GGUF_REPO/resolve/$GGUF_REV/$(basename "$f")"
done
M=models/qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf

echo "== 5. 속도 측정(입력 3,000토큰 읽기 / 답 300토큰 쓰기, 4스레드)"
lscpu | grep -E "Model name|^CPU\(s\)|Flags" | cut -c1-200 > results/cpu.txt
llama.cpp/build/bin/llama-bench -m "$M" -t "$(nproc)" -p 3000 -n 300 -r 1 | tee results/bench.txt

echo "== 6. 모델 서버(0.0.0.0:8080 — 에네이 방화벽이 홈페이지 서버 43.200.97.162만 허용)"
pkill -f llama-server || true
nohup llama.cpp/build/bin/llama-server -m "$M" -t "$(nproc)" -c 6144 -np 1 --host 0.0.0.0 --port 8080 > results/server_base.log 2>&1 &
until curl -sf http://127.0.0.1:8080/health >/dev/null; do sleep 3; done

echo "== 7. 2028 평가 앞 5문항으로 실제 답변 시간 확인"
cd repo
python3 -m training.eney.generate_llamacpp --input training/eney/evalsets/eval_2028.jsonl \
  --output "$W/results/pred_base_2028_first5.jsonl" --label base --limit 5
echo
echo "끝났습니다. 아래 결과를 클로드에게 붙여 주세요:"
echo "cat ~/f2r-eney/results/bench.txt ~/f2r-eney/results/cpu.txt; tail -c 3000 ~/f2r-eney/results/pred_base_2028_first5.jsonl"
