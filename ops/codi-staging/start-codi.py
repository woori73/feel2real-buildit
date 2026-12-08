"""Start the staging JVM with only its own credentials and configuration."""
import ipaddress
import os
import re
import sys
from pathlib import Path


def main():
    env = {}
    for name in ("CODI_DB_HOST", "CODI_DB_PASSWORD", "CODI_JWT_SECRET"):
        value = os.environ.get(name)
        if not value:
            sys.exit(f"Missing {name}")
        env[name] = value
    # Keep the schema and JDBC options fixed. The hostname may be an RDS endpoint.
    host = env["CODI_DB_HOST"]
    if not re.fullmatch(r"[A-Za-z0-9.-]+", host):
        try:
            ipaddress.IPv6Address(host)
        except ValueError:
            sys.exit("Invalid CODI_DB_HOST")
        env["CODI_DB_HOST"] = f"[{host}]"
    port = os.environ.get("CODI_DB_PORT", "3306")
    if not port.isascii() or not port.isdecimal() or not 1 <= int(port) <= 65535:
        sys.exit("Invalid CODI_DB_PORT")
    env["CODI_DB_PORT"] = port
    if len(env["CODI_JWT_SECRET"].encode()) < 32:
        sys.exit("CODI_JWT_SECRET must be at least 32 bytes")

    # A separate opt-in is required; inherited production MCP variables never enable the pilot.
    mcp = os.environ.get("CODI_MCP_ENABLED", "false")
    if mcp not in ("true", "false"):
        sys.exit("Invalid CODI_MCP_ENABLED")
    if mcp == "true":
        ids = os.environ.get("CODI_MCP_TUTOR_USER_IDS", "")
        if not re.fullmatch(r"[1-9][0-9]*(?:,[1-9][0-9]*)*", ids):
            sys.exit("Explicit CODI_MCP_TUTOR_USER_IDS required")
        proxies = os.environ.get("CODI_MCP_TRUSTED_PROXIES", "")
        try:
            networks = [ipaddress.ip_network(value, strict=False) for value in proxies.split(",")]
        except ValueError:
            sys.exit("Explicit CODI_MCP_TRUSTED_PROXIES required")
        if not networks or any(not value.is_private or value.prefixlen == 0 for value in networks):
            sys.exit("Staging MCP proxies must be explicit private addresses")
        env["CODI_MCP_TRUSTED_PROXIES"] = proxies
        env["CODI_MCP_ENABLED"] = "true"
        env["CODI_MCP_TUTOR_USER_IDS"] = ids
        # Only the academy pilot scopes; no finance collector, factory, member or raw-read scope.
        scopes = os.environ.get("APP_MCP_ALLOWED_SCOPES", "coord:draft parent-notice:draft offline_access")
        if not scopes.split() or not set(scopes.split()) <= {"coord:draft", "parent-notice:draft", "offline_access", "device:control"}:
            sys.exit("Invalid staging MCP scopes")
        env["APP_MCP_ALLOWED_SCOPES"] = scopes
        if "device:control" in scopes.split():
            # Only the keys provisioned for this rehearsal unit may reach the JVM.
            credential_dir = Path(os.environ.get("CREDENTIALS_DIRECTORY", ""))
            if not credential_dir.is_absolute():
                sys.exit("Missing staging ThinQ credential directory")
            for filename, variable in (("codi-staging-vault-key", "CODI_VAULT_KEY"),
                                       ("lg-thinq-app-key", "LG_THINQ_APP_KEY")):
                path = credential_dir / filename
                if not path.is_file():
                    sys.exit("Missing staging ThinQ credential: " + filename)
                env[variable] = path.read_text().strip()
        redirects = os.environ.get("CODI_MCP_REDIRECT_URIS", "https://claude.ai/api/mcp/auth_callback")
        if not all(uri == "https://claude.ai/api/mcp/auth_callback"
                   or uri == "https://chatgpt.com/connector_platform_oauth_redirect"
                   or re.fullmatch(r"https://chatgpt\.com/connector/oauth/[A-Za-z0-9_-]{1,200}", uri)
                   for uri in redirects.split(",")):
            sys.exit("Invalid CODI_MCP_REDIRECT_URIS")
        env["CODI_MCP_REDIRECT_URIS"] = redirects

    chat = os.environ.get("CODI_CHAT_ENABLED", "false")
    if chat not in ("true", "false"):
        sys.exit("Invalid CODI_CHAT_ENABLED")
    if chat == "true":
        directory = os.environ.get("CREDENTIALS_DIRECTORY")
        if not directory or not Path(directory).is_absolute():
            sys.exit("Missing systemd credential directory for Codi chat")
        credential = Path(directory) / "codi-anthropic-key"
        if not credential.is_file():
            sys.exit("Missing Codi chat credential")
        env["CODI_CHAT_ENABLED"] = "true"
        env["CODI_CHAT_KEY_FILE"] = str(credential)

    # Only the staging unit's explicitly provisioned gateway credential may enable AcademyCraft.
    directory = os.environ.get("CREDENTIALS_DIRECTORY")
    if directory:
        if not Path(directory).is_absolute():
            sys.exit("Invalid systemd credential directory")
        gateway_credential = Path(directory) / "academycraft-gateway-secret"
        if gateway_credential.exists():
            try:
                secret = gateway_credential.read_text().strip()
            except (OSError, UnicodeError):
                sys.exit("Cannot read AcademyCraft gateway credential")
            if len(secret.encode("utf-8")) < 32:
                sys.exit("AcademyCraft gateway credential must be at least 32 bytes")
            env["ACADEMYCRAFT_GATEWAY_SECRET"] = secret

    env.update({
        "PATH": "/usr/bin:/bin",
        "LANG": "C.UTF-8",
        "AWS_EC2_METADATA_DISABLED": "true",
        "SPRING_PROFILES_ACTIVE": "codi-staging",
        "SPRING_CONFIG_LOCATION": "classpath:/config/application-codi-staging.yaml",
    })
    java = "/usr/bin/java"
    jar = Path(__file__).resolve().with_name("app.jar")
    args = [java, "-jar", str(jar)]
    academy = os.environ.get("CODI_APP_PILOT_ACADEMY_ID")
    if academy is not None:
        if not re.fullmatch(r"[1-9][0-9]{0,17}", academy):
            sys.exit("Expected one staging academy")
        args.append("--buildit.codi-app.academy-ids=" + academy)
    rehearsal = os.environ.get("CODI_DEMO_CARDS", "false")
    if rehearsal not in ("false", "true"):
        sys.exit("Invalid CODI_DEMO_CARDS")
    if rehearsal == "true":
        if not academy or mcp != "true":
            sys.exit("Rehearsal requires the staging MCP pilot academy")
        args.extend(["--buildit.codi-demo.academy-id=" + academy,
                     "--app.payment.enabled=true", "--app.payment.card-test=true"])
        env["APP_KAKAO_SHARE_JAVASCRIPTKEY"] = os.environ.get("CODI_DEMO_KAKAO_JS_KEY", "")
    os.execve(java, args, env)


if __name__ == "__main__":
    main()
