#!/usr/bin/env bash
# 에네이 서버에서 평가를 끝까지 돌리고 채점한다. 중간에 끊겨도 다시 실행하면 이어서 한다.
# 사용: bash ~/f2r-eney/repo/training/eney/run_eval.sh base      (학습 전 기본 모델)
#      bash ~/f2r-eney/repo/training/eney/run_eval.sh main      (학습한 어댑터를 붙인 모델 — adapter.sh 먼저)
# 결과: ~/f2r-eney/results/pred_<이름>_2028.jsonl, .score.json (2028 69문항 → 171문항 순)
set -euo pipefail
NAME=${1:?base 또는 main}
W=~/f2r-eney; R=$W/results; cd "$W/repo"
git pull -q || true
for SET in eval_2028 eval; do
  P=$R/pred_${NAME}_${SET#eval}.jsonl; P=${P/_.jsonl/_171.jsonl}
  python3 -m training.eney.generate_llamacpp --input training/eney/evalsets/$SET.jsonl --output "$P" --label "$NAME"
  python3 -m training.admissions.counsel_eval --gold training/eney/evalsets/$SET.jsonl --predictions "$P" \
    --output "${P%.jsonl}.score.json" --model-version "Qwen2.5-7B Q4_K_M CPU $NAME" --show-failures reform | tail -40
done
