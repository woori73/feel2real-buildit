#!/usr/bin/env bash
# 런유어AI GPU(Ubuntu 24.04 템플릿)에서 Kanana-2 3B 입시상담 학습을 한 번에 건다(2026-12-01).
# 사용: curl -fsSL https://raw.githubusercontent.com/woori73/feel2real-buildit/exp/runyour-kanana/training/admissions/run_runyour.sh | bash
# 백그라운드로 돈다. 진행 확인: tail -f ~/f2r/run.log   결과: ~/f2r/feel2real-buildit/training/outputs/admissions_kanana3b/
set -uo pipefail
W=~/f2r; mkdir -p "$W"; cd "$W"
cat > "$W/job.sh" <<'JOB'
set -euo pipefail
cd ~/f2r
export DEBIAN_FRONTEND=noninteractive
command -v git >/dev/null || (apt-get update -qq && apt-get install -y -qq git python3-venv python3-pip >/dev/null)
python3 -m venv --help >/dev/null 2>&1 || (apt-get update -qq && apt-get install -y -qq python3-venv >/dev/null)
nvidia-smi
[ -d feel2real-buildit ] || git clone -q https://github.com/woori73/feel2real-buildit.git
[ -d buildit-admissions ] || git clone -q https://github.com/woori73/buildit-admissions.git
[ -d venv ] || python3 -m venv venv
. venv/bin/activate
pip install -q --upgrade pip
pip install -q -r feel2real-buildit/training/requirements.txt
cd feel2real-buildit
echo "=== trial start $(date)"
bash training/admissions/run_gpu.sh trial
echo "=== main start $(date)"
bash training/admissions/run_gpu.sh main
echo "=== ALL DONE $(date)"
for f in training/outputs/admissions_kanana3b/*.score.json; do echo "== $f"; python3 -c "import json,sys;d=json.load(open('$f'));print({k:v for k,v in d.items() if not isinstance(v,(list,dict))})"; done
JOB
nohup bash "$W/job.sh" > "$W/run.log" 2>&1 &
echo "학습을 백그라운드로 시작했습니다. 진행 확인: tail -f ~/f2r/run.log"
