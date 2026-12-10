"""Check the staging SecureString and both project models using a fixed synthetic prompt."""
import json
import re
import subprocess
import urllib.error
import urllib.request

name = "/f2r/codi-staging/openai-api-key"
key = subprocess.check_output([
    "aws", "ssm", "get-parameter", "--region", "ap-northeast-2",
    "--name", name, "--with-decryption", "--query", "Parameter.Value",
    "--output", "text", "--no-cli-pager",
], text=True).strip()
if not re.fullmatch(r"sk-[A-Za-z0-9_-]+", key):
    raise SystemExit("openai_key_format=unavailable")
print("openai_key_decryption=ok", flush=True)


def send(route, body):
    request = urllib.request.Request(
        "https://api.openai.com/v1/responses" + route,
        json.dumps(body).encode(),
        {"Authorization": "Bearer " + key, "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        code = json.loads(error.read()).get("error", {}).get("code")
        if not isinstance(code, str) or not re.fullmatch(r"[A-Za-z0-9_]{1,50}", code):
            code = "unknown"
        print(f"openai_http={error.code} code={code}", flush=True)
        return {}


success = True
for model in ("gpt-6.1-sol", "gpt-6.1-terra"):
    payload = {
        "model": model,
        "input": "Reply with OK.",
        "tools": [{"type": "web_search"}],
        "tool_choice": "none",
        "parallel_tool_calls": False,
    }
    print("openai_test_model=" + model, flush=True)
    count = send("/input_tokens", payload).get("input_tokens")
    if not isinstance(count, int) or not 0 < count <= 272_000:
        success = False
        continue
    reply = send("", {**payload, "store": False, "max_output_tokens": 32})
    usage = reply.get("usage") or {}
    completed = reply.get("status") == "completed"
    print(f"openai_completed={completed} input={usage.get('input_tokens')} "
          f"output={usage.get('output_tokens')} "
          f"cached={(usage.get('input_tokens_details') or {}).get('cached_tokens')}", flush=True)
    success = success and completed
raise SystemExit(0 if success else 1)
