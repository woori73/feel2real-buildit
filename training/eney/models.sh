# 비교할 모델 목록(이름 → GGUF 파일). serve.sh·setup_compare.sh가 읽는다.
declare -A GGUF=(
  [qwen7b]=models/qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf
  [kanana8b]=models/kanana-1.5-8b-instruct-q4_k_m.gguf
  [kanana3b]=models/kanana-2-3b-instruct-q4_k_m.gguf
)
