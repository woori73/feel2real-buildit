"""입시상담 평가 답변 생성(CPU, llama.cpp 서버). generate_hf.py와 같은 입력·출력 형식을 쓴다.

python3 -m training.eney.generate_llamacpp --input training/eney/evalsets/eval_2028.jsonl --output pred.jsonl --label base
- 같은 질문·같은 검색 자료·같은 시스템 지시(training.common.messages_for)를 보낸다.
- 탐욕 디코딩(temperature 0), 최대 768토큰(GPU 실행과 같음).
- 출력: JSONL {id, answer, latency_seconds, finish_reason, prompt_tokens, completion_tokens}. 채점은 counsel_eval.py.
"""
import argparse
import json
import time
import urllib.request
from pathlib import Path

from training.common import messages_for, read_jsonl


def ask(url, messages, max_tokens, timeout):
    body = json.dumps({"messages": messages, "temperature": 0, "max_tokens": max_tokens}).encode("utf-8")
    request = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"})
    start = time.perf_counter()
    with urllib.request.urlopen(request, timeout=timeout) as response:
        data = json.loads(response.read().decode("utf-8"))
    return data, time.perf_counter() - start


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--label", required=True, help="결과에 남길 모델 이름(base, main 등)")
    parser.add_argument("--url", default="http://127.0.0.1:8080/v1/chat/completions")
    parser.add_argument("--max-tokens", type=int, default=768)
    parser.add_argument("--limit", type=int, default=0, help="앞에서 몇 문항만(0이면 전부)")
    parser.add_argument("--timeout", type=int, default=1800)
    args = parser.parse_args()
    rows = read_jsonl(args.input)
    if args.limit:
        rows = rows[:args.limit]
    output = Path(args.output)
    done = set()
    if output.exists():  # 중간에 멈췄으면 이어서 한다
        done = {json.loads(line)["id"] for line in output.read_text(encoding="utf-8").splitlines() if line.strip()}
    with output.open("a", encoding="utf-8") as handle:
        for index, row in enumerate(rows, 1):
            if row["id"] in done:
                continue
            data, seconds = ask(args.url, messages_for(row), args.max_tokens, args.timeout)
            choice = data["choices"][0]
            usage = data.get("usage", {})
            record = {"id": row["id"], "answer": choice["message"]["content"].strip(),
                      "latency_seconds": round(seconds, 2), "finish_reason": choice.get("finish_reason"),
                      "prompt_tokens": usage.get("prompt_tokens"), "completion_tokens": usage.get("completion_tokens"),
                      "model": args.label}
            handle.write(json.dumps(record, ensure_ascii=False) + "\n")
            handle.flush()
            print(f"{index}/{len(rows)} {row['id']} {seconds:.1f}s in={record['prompt_tokens']} out={record['completion_tokens']}",
                  flush=True)


if __name__ == "__main__":
    main()
