#!/usr/bin/env bash
# 에네이 서버에서 평가를 끝까지 돌리고 채점한다. 중간에 끊겨도 다시 실행하면 이어서 한다.
# 사용: bash ~/f2r-eney/repo/training/eney/serve.sh kanana8b && bash ~/f2r-eney/repo/training/eney/run_eval.sh kanana8b
# 결과: ~/f2r-eney/results/pred_<이름>_2028.jsonl, .score.json (2028 69문항 → 171문항 순)
set -euo pipefail
NAME=${1:?모델 이름(kanana8b·kanana3b·qwen7b) — serve.sh로 띄운 것과 같게}
W=~/f2r-eney; R=$W/results; cd "$W/repo"
for SET in eval_2028 eval; do
  P=$R/pred_${NAME}_${SET#eval}.jsonl; P=${P/_.jsonl/_171.jsonl}
  python3 -m training.eney.generate_llamacpp --input training/eney/evalsets/$SET.jsonl --output "$P" --label "$NAME"
  python3 -m training.admissions.counsel_eval --gold training/eney/evalsets/$SET.jsonl --predictions "$P" \
    --output "${P%.jsonl}.score.json" --model-version "$NAME Q4_K_M CPU(에네이 4코어)" --show-failures reform | tail -40
done
