#!/usr/bin/env bash
# gcube 컨테이너(pytorch/pytorch:2.6.0-cuda12.4-cudnn9-devel, 포트 8188)용
# ComfyUI + Wan 2.2 I2V 14B fp8 + lightx2v 4스텝 설치 후 ComfyUI를 8188로 띄운다.
# 사용(웹 터미널 한 줄):
#   curl -fsSL <이 파일 raw URL> -o /workspace/s.sh && nohup bash /workspace/s.sh > /workspace/setup.log 2>&1 &
# 비밀값 없음. 진행은 /workspace/setup.log, ComfyUI 로그는 /workspace/comfy.log.
set -euo pipefail
cd /workspace
export DEBIAN_FRONTEND=noninteractive
apt-get update -y >/dev/null && apt-get install -y git ffmpeg aria2 >/dev/null
nvidia-smi --query-gpu=name,memory.total --format=csv

[ -d ComfyUI ] || git clone -q https://github.com/comfyanonymous/ComfyUI
cd ComfyUI
git checkout -q e9afbcc   # 2026-11-26 codi 포드에서 동작 확인한 커밋

# Blackwell(5090, compute_cap 12.0 이상)은 컨테이너 torch 2.6 cu124에 sm_120 커널이 없어
# "no kernel image" 오류 → cu128 최신 torch로 올린다. 4080S/4090(8.x·8.9)은 그대로 둔다.
CAP=$(nvidia-smi --query-gpu=compute_cap --format=csv,noheader | head -1 | tr -d '. ')
if [ "${CAP:-0}" -ge 100 ]; then
  echo "Blackwell GPU (cap=$CAP) → torch cu128 업그레이드"
  pip install -q --upgrade torch torchvision torchaudio --index-url https://download.pytorch.org/whl/cu128
fi
pip install -q -r requirements.txt
[ -d custom_nodes/ComfyUI-VideoHelperSuite ] || git clone -q --depth 1 https://github.com/Kosinkadink/ComfyUI-VideoHelperSuite custom_nodes/ComfyUI-VideoHelperSuite
pip install -q -r custom_nodes/ComfyUI-VideoHelperSuite/requirements.txt

# torch 2.6 infer_schema가 PEP585 `list[int]` 주석을 거부해 comfy_kitchen import가 깨지는 문제 우회
CK=$(python -c "import importlib.util,os;s=importlib.util.find_spec('comfy_kitchen');print(os.path.dirname(s.origin) if s else '')")
if [ -n "$CK" ]; then
  grep -rl ': list\[' "$CK" --include=*.py | xargs -r sed -i 's/: list\[/: __import__("typing").List[/g'
  echo "patched comfy_kitchen at $CK"
fi

R=https://huggingface.co/Comfy-Org/Wan_2.2_ComfyUI_Repackaged/resolve/main/split_files
dl(){ mkdir -p "$2"; [ -s "$2/$(basename "$1")" ] || aria2c -q -x 16 -s 16 -d "$2" -o "$(basename "$1")" "$1"; }
dl $R/diffusion_models/wan2.2_i2v_high_noise_14B_fp8_scaled.safetensors models/diffusion_models &
dl $R/diffusion_models/wan2.2_i2v_low_noise_14B_fp8_scaled.safetensors models/diffusion_models &
dl $R/text_encoders/umt5_xxl_fp8_e4m3fn_scaled.safetensors models/text_encoders &
dl $R/vae/wan_2.1_vae.safetensors models/vae &
dl $R/loras/wan2.2_i2v_lightx2v_4steps_lora_v1_high_noise.safetensors models/loras &
dl $R/loras/wan2.2_i2v_lightx2v_4steps_lora_v1_low_noise.safetensors models/loras &
wait
ls -la models/diffusion_models models/text_encoders models/vae models/loras

nohup python main.py --listen 0.0.0.0 --port 8188 > /workspace/comfy.log 2>&1 &
echo "=== SETUP DONE $(date)"
