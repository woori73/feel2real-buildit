#!/usr/bin/env bash
# 에네이 CPU(4코어·16GB)에서 Qwen2.5-7B · Kanana 1.5 8B · Kanana-2 3B를 같은 조건으로 비교한다(학습 전 기본 모델).
# 사용: curl -fsSL https://raw.githubusercontent.com/woori73/feel2real-buildit/exp/eney-kanana/training/eney/setup_compare.sh | bash
# 결과: ~/f2r-eney/results/  bench_<모델>.txt(속도), pred_<모델>_2028_first5.jsonl(실제 답 5개)
set -euo pipefail
W=~/f2r-eney; mkdir -p "$W/results" "$W/models"; cd "$W"
LLAMA_TAG=b12885
QWEN_REV=bb5d59e06d9551d752d08b292a50eb208b07ab1f
K8_REV=c963a5f4f6496c749f94064a20b33028b0db9f19
K3_REV=6a5d7889964c4c590299d16e309eabab1f73f8a9

echo "== 1. 패키지"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq && apt-get install -y -qq build-essential cmake git curl python3 python3-pip libcurl4-openssl-dev >/dev/null

echo "== 2. 실험 코드"
if [ ! -d repo/.git ]; then
  rm -rf repo
  git clone -q --depth 1 --filter=blob:none --sparse -b exp/eney-kanana https://github.com/woori73/feel2real-buildit.git repo
  git -C repo sparse-checkout set training
else
  git -C repo fetch -q --depth 1 origin exp/eney-kanana && git -C repo checkout -q FETCH_HEAD
fi
source repo/training/eney/models.sh

echo "== 3. llama.cpp($LLAMA_TAG) 빌드"
if [ ! -x llama.cpp/build/bin/llama-quantize ]; then
  [ -d llama.cpp ] || git clone -q --depth 1 -b "$LLAMA_TAG" https://github.com/ggml-org/llama.cpp.git
  cmake -S llama.cpp -B llama.cpp/build -DGGML_NATIVE=ON -DLLAMA_CURL=OFF -DCMAKE_BUILD_TYPE=Release >/dev/null
  cmake --build llama.cpp/build -j"$(nproc)" --target llama-server llama-bench llama-quantize >/dev/null
fi

echo "== 4. Qwen2.5-7B 4비트(공식 GGUF)"
for part in 00001 00002; do
  f=models/qwen2.5-7b-instruct-q4_k_m-$part-of-00002.gguf
  [ -s "$f" ] || curl -fL --retry 3 -o "$f" "https://huggingface.co/Qwen/Qwen2.5-7B-Instruct-GGUF/resolve/$QWEN_REV/$(basename "$f")"
done

convert() {  # $1 저장소, $2 커밋, $3 결과 GGUF — 카카오 공식 가중치를 받아 직접 4비트로 바꾼다
  [ -s "$3" ] && return
  python3 -m pip install -q --index-url https://download.pytorch.org/whl/cpu torch
  python3 -m pip install -q -r llama.cpp/requirements/requirements-convert_hf_to_gguf.txt --extra-index-url https://download.pytorch.org/whl/cpu
  local d=models/hf_$(basename "$1"); mkdir -p "$d"
  for f in $(curl -s "https://huggingface.co/api/models/$1/revision/$2" | python3 -c "import sys,json;print(' '.join(s['rfilename'] for s in json.load(sys.stdin)['siblings'] if not s['rfilename'].startswith(('assets/','.git'))))"); do
    [ -s "$d/$f" ] || curl -fL --retry 3 -o "$d/$f" "https://huggingface.co/$1/resolve/$2/$f"
  done
  python3 llama.cpp/convert_hf_to_gguf.py "$d" --outtype q8_0 --outfile "${3%.gguf}.q8.gguf"
  rm -rf "$d"
  llama.cpp/build/bin/llama-quantize --allow-requantize "${3%.gguf}.q8.gguf" "$3" Q4_K_M >/dev/null
  rm -f "${3%.gguf}.q8.gguf"
}
echo "== 5. Kanana 1.5 8B → 4비트"
convert kakaocorp/kanana-1.5-8b-instruct-2505 "$K8_REV" "${GGUF[kanana8b]}"
echo "== 6. Kanana-2 3B → 4비트"
convert kakaocorp/kanana-2-3b-instruct "$K3_REV" "${GGUF[kanana3b]}"

lscpu | grep -E "Model name|^CPU\(s\)" > results/cpu.txt
for name in kanana3b kanana8b qwen7b; do
  echo "== 7. 속도 측정 $name (입력 3,000토큰 / 답 300토큰)"
  llama.cpp/build/bin/llama-bench -m "${GGUF[$name]}" -t "$(nproc)" -p 3000 -n 300 -r 1 | tee "results/bench_$name.txt"
  echo "== 8. $name 2028 평가 앞 5문항"
  bash repo/training/eney/serve.sh "$name"
  (cd repo && python3 -m training.eney.generate_llamacpp --input training/eney/evalsets/eval_2028.jsonl \
    --output "$W/results/pred_${name}_2028_first5.jsonl" --label "$name" --limit 5)
done
bash repo/training/eney/serve.sh kanana3b   # 기본 모델(2026-12-01 결정)
echo
echo "끝났습니다. 아래 한 줄 결과를 클로드에게 붙여 주세요:"
echo "cd ~/f2r-eney/results && cat cpu.txt bench_*.txt && for f in pred_*first5.jsonl; do echo \$f; python3 -c \"import json,sys;[print(r['id'],r['latency_seconds'],r['prompt_tokens'],r['completion_tokens'],r['answer'][:150].replace(chr(10),' ')) for r in map(json.loads,open('\$f'))]\"; done"
