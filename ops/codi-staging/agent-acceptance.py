"""Codi staging exclusively. The SSM tunnel terminates at the instance's loopback:8083."""
import http.client
import json
import os
from pathlib import Path
from http.cookies import SimpleCookie

HOST = "codi-staging.feel2real.co.kr"
cookies = {}

def request(method, path, payload=None):
    conn = http.client.HTTPConnection("127.0.0.1", 8083, timeout=150)
    headers = {"Host": HOST, "Origin": "https://" + HOST, "X-Forwarded-Proto": "https",
               "Cookie": "; ".join(f"{k}={v}" for k, v in cookies.items())}
    data = None
    if payload is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(payload, ensure_ascii=False).encode()
    try:
        conn.request(method, path, data, headers)
        response = conn.getresponse()
        for key, value in response.getheaders():
            if key.lower() == "set-cookie":
                jar = SimpleCookie(value)
                cookies.update({k: v.value for k, v in jar.items()})
        return response.status, response.read()
    finally:
        conn.close()

def report(message):
    print(message)
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
        print(message, file=out)

def main():
    status, _ = request("POST", "/api/auth/login", {"loginId": "codi-env-pilot", "password": Path(os.environ["CODI_LOGIN_FILE"]).read_text().rstrip("\n")})
    report(f"시험 원장 로그인 HTTP {status}")
    if status != 200 or "STAGING_ACCESS_TOKEN" not in cookies:
        raise SystemExit(1)
    status, body = request("GET", "/academycraft/api/rea/integration/context")
    report(f"시험 학원 연결 HTTP {status}")
    if status == 200:
        context = json.loads(body)
        if context.get("role") == "ACADEMY_OWNER" and isinstance(context.get("builditAcademyId"), int):
            report(f"시험 원장의 F2R 학원 번호 {context['builditAcademyId']}")
    status, _ = request("GET", "/api/dashboard/codi-agent/session")
    report(f"코디 대화 접근 HTTP {status}")

if __name__ == "__main__":
    main()
