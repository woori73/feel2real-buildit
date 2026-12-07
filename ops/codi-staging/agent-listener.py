"""Read public ALB routing for only the named pilot host; never modify listeners."""
import json
import re
import subprocess

def describe(operation, **args):
    cmd = ["aws", "elbv2", "describe-" + operation, "--output", "json"]
    for key, value in args.items():
        cmd.extend(["--" + key.replace("_","-"), value])
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode:
        code = re.search(r"\(([a-zA-Z0-9.]+)\)", proc.stderr)
        print("ELB read", operation, code[1] if code else "unavailable")
        return {}
    return json.loads(proc.stdout)

for alb in describe("load-balancers").get("LoadBalancers",[]):
    if alb["Type"] != "application" or alb["Scheme"] != "internet-facing":
        continue
    for listener in describe("listeners",load_balancer_arn=alb["LoadBalancerArn"]).get("Listeners",[]):
        if listener["Port"] != 443:
            continue
        rules = describe("rules",listener_arn=listener["ListenerArn"]).get("Rules",[])
        for rule in rules:
            conditions = {c["Field"]:c.get("Values",[]) for c in rule["Conditions"]}
            if "codi-staging.feel2real.co.kr" not in conditions.get("host-header",[]):
                continue
            print("staging HTTPS priority",rule["Priority"],"conditions",list(conditions),
                  "paths",conditions.get("path-pattern"),"actions",
                  [(a["Type"],a.get("FixedResponseConfig",{}).get("StatusCode")) for a in rule["Actions"]])
