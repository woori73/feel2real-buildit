import importlib.util
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


spec = importlib.util.spec_from_file_location("start_codi", Path(__file__).with_name("start-codi.py"))
launcher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(launcher)


class StagingLaunchTest(unittest.TestCase):
    def setUp(self):
        self.required = {
            "CODI_DB_HOST": "staging-db.internal",
            "CODI_DB_PASSWORD": "test-only",
            "CODI_JWT_SECRET": "x" * 32,
        }

    def test_inherited_production_settings_are_discarded(self):
        inherited = dict(self.required, SPRING_PROFILES_ACTIVE="prd", SPRING_DATASOURCE_URL="production",
                         JAVA_TOOL_OPTIONS="inherited-options", ANTHROPIC_API_KEY="inherited-key")
        with patch.dict(os.environ, inherited, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        _, args, env = launch.call_args.args
        self.assertEqual(args[1], "-jar")
        self.assertEqual(env, {
            **self.required, "CODI_DB_PORT": "3306", "PATH": "/usr/bin:/bin", "LANG": "C.UTF-8",
            "AWS_EC2_METADATA_DISABLED": "true", "SPRING_PROFILES_ACTIVE": "codi-staging",
            "SPRING_CONFIG_LOCATION": "classpath:/config/application-codi-staging.yaml",
        })

    def test_given_staging_credential_when_switching_brain_then_openai_is_opt_in_and_rollback_uses_claude(self):
        with tempfile.TemporaryDirectory() as directory:
            credential = Path(directory) / "codi-openai-key"
            credential.write_text("test-only")
            source = dict(self.required, CREDENTIALS_DIRECTORY=directory, CODI_BRAIN="openai",
                          OPENAI_API_KEY="not-the-staging-credential")
            with patch.dict(os.environ, source, clear=True), patch.object(os, "execve") as launch:
                launcher.main()
            env = launch.call_args.args[2]
            self.assertEqual(env["CODI_OPENAI_KEY_FILE"], str(credential))
            self.assertNotIn("OPENAI_API_KEY", env)
            credential.unlink()
            with patch.dict(os.environ, {**source, "CODI_BRAIN": "claude"}, clear=True), patch.object(os, "execve") as launch:
                launcher.main()
            self.assertNotIn("CODI_OPENAI_KEY_FILE", launch.call_args.args[2])

    def test_given_pilot_academy_when_starting_then_only_that_academy_is_enabled(self):
        with patch.dict(os.environ, dict(self.required, CODI_APP_PILOT_ACADEMY_ID="12"), clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        self.assertEqual(launch.call_args.args[1][-1], "--buildit.codi-app.academy-ids=12")

    def test_given_phone_on_when_key_is_missing_then_refuse_and_when_enrolled_forward(self):
        incoming = dict(self.required, CODI_APP_PILOT_ACADEMY_ID="12",
                        CODI_PHONE_DEMO_ENABLED="true", CODI_PHONE_DEMO_OWNER_ID="46")
        with patch.dict(os.environ, incoming, clear=True), self.assertRaises(SystemExit):
            launcher.main()
        incoming["CODI_PHONE_DEMO_PUBLIC_KEY"] = "A" * 120
        with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        self.assertEqual(launch.call_args.args[2]["CODI_PHONE_DEMO_OWNER_ID"], "46")
        self.assertEqual(launch.call_args.args[2]["CODI_PHONE_DEMO_PUBLIC_KEY"], incoming["CODI_PHONE_DEMO_PUBLIC_KEY"])

    def test_given_rehearsal_when_enabled_then_only_pilot_academy_uses_test_checkout(self):
        incoming = dict(self.required, CODI_APP_PILOT_ACADEMY_ID="12", CODI_DEMO_CARDS="true",
                        CODI_MCP_ENABLED="true", CODI_MCP_TUTOR_USER_IDS="5", CODI_MCP_TRUSTED_PROXIES="127.0.0.1/32")
        with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        args = launch.call_args.args[1]
        self.assertIn("--buildit.codi-demo.academy-id=12", args)
        self.assertIn("--app.payment.card-test=true", args)

    def test_given_multiple_academies_when_starting_then_reject(self):
        with patch.dict(os.environ, dict(self.required, CODI_APP_PILOT_ACADEMY_ID="12,13"), clear=True), self.assertRaises(SystemExit):
            launcher.main()

    def test_mcp_is_closed_without_dedicated_opt_in(self):
        incoming = dict(self.required, APP_MCP_ENABLED="true", APP_MCP_TUTOR_USER_IDS="5",
                        APP_MCP_ALLOWED_SCOPES="easy:read members:read")
        with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        self.assertFalse(any("MCP" in key for key in launch.call_args.args[2]))

    def test_mcp_forwards_only_explicit_pilot_scopes_and_ids(self):
        incoming = dict(self.required, CODI_MCP_ENABLED="true", CODI_MCP_TUTOR_USER_IDS="5",
                        CODI_MCP_TRUSTED_PROXIES="127.0.0.1/32,10.0.1.147/32",
                        APP_MCP_ALLOWED_SCOPES="coord:draft parent-notice:draft offline_access")
        with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        env = launch.call_args.args[2]
        self.assertEqual(env["CODI_MCP_TUTOR_USER_IDS"], "5")
        self.assertEqual(env["APP_MCP_ALLOWED_SCOPES"], incoming["APP_MCP_ALLOWED_SCOPES"])
        self.assertEqual(env["CODI_MCP_TRUSTED_PROXIES"], incoming["CODI_MCP_TRUSTED_PROXIES"])
        self.assertNotIn("APP_MCP_ENABLED", env)

    def test_mcp_rejects_missing_global_and_public_proxy_ranges(self):
        for proxies in ("", "0.0.0.0/0", "10.0.0.0/0", "8.8.8.8/32", "*"):
            incoming = dict(self.required, CODI_MCP_ENABLED="true", CODI_MCP_TUTOR_USER_IDS="5",
                            CODI_MCP_TRUSTED_PROXIES=proxies)
            with self.subTest(proxies=proxies), patch.dict(os.environ, incoming, clear=True), \
                    patch.object(os, "execve") as launch, self.assertRaises(SystemExit):
                launcher.main()
            launch.assert_not_called()

    def test_mcp_rejects_missing_owner_scope_expansion_and_wildcard_redirect(self):
        for values in ({}, {"CODI_MCP_TUTOR_USER_IDS": "*"},
                       {"CODI_MCP_TUTOR_USER_IDS": "5", "APP_MCP_ALLOWED_SCOPES": "members:read"},
                       {"CODI_MCP_TUTOR_USER_IDS": "5", "CODI_MCP_REDIRECT_URIS": "https://chatgpt.com/*"}):
            with self.subTest(values=values), patch.dict(os.environ, {
                    **self.required, "CODI_MCP_ENABLED": "true", "CODI_MCP_TRUSTED_PROXIES": "127.0.0.1/32", **values}, clear=True), \
                    patch.object(os, "execve") as launch, self.assertRaises(SystemExit):
                launcher.main()
            launch.assert_not_called()

    def test_enabled_chat_forwards_only_the_systemd_credential_path(self):
        with tempfile.TemporaryDirectory() as directory:
            credential = Path(directory) / "codi-anthropic-key"
            credential.write_text("unit-test-key")
            incoming = dict(self.required, CODI_CHAT_ENABLED="true", CREDENTIALS_DIRECTORY=directory,
                            ANTHROPIC_API_KEY="wrong-key", ANTHROPIC_BASE_URL="https://wrong.invalid",
                            CODI_CHAT_KEY_FILE="/not-a-systemd-credential")
            with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
                launcher.main()
            env = launch.call_args.args[2]
            self.assertEqual(env["CODI_CHAT_KEY_FILE"], str(credential))
            self.assertEqual(env["CODI_CHAT_ENABLED"], "true")
            self.assertNotIn("ANTHROPIC_API_KEY", env)
            self.assertNotIn("ANTHROPIC_BASE_URL", env)
            self.assertNotIn("unit-test-key", env.values())

    def test_missing_chat_credential_or_invalid_switch_prevents_start(self):
        for values in ({"CODI_CHAT_ENABLED": "true"}, {"CODI_CHAT_ENABLED": "1"},
                       {"CODI_CHAT_ENABLED": "true", "CREDENTIALS_DIRECTORY": "/missing-unit-test-dir"}):
            with self.subTest(values=values), patch.dict(os.environ, {**self.required, **values}, clear=True), \
                    patch.object(os, "execve") as launch, self.assertRaises(SystemExit):
                launcher.main()
            launch.assert_not_called()

    def test_gateway_uses_only_the_explicit_systemd_credential(self):
        with tempfile.TemporaryDirectory() as directory:
            secret = "gateway-test-" + "x" * 32
            credential = Path(directory) / "academycraft-gateway-secret"
            credential.write_text(secret + "\n")
            incoming = dict(self.required, CREDENTIALS_DIRECTORY=directory,
                            ACADEMYCRAFT_GATEWAY_SECRET="inherited-production-value")
            with patch.dict(os.environ, incoming, clear=True), patch.object(os, "execve") as launch:
                launcher.main()
            env = launch.call_args.args[2]
            self.assertEqual(env["ACADEMYCRAFT_GATEWAY_SECRET"], secret)
            self.assertNotIn("inherited-production-value", env.values())

    def test_gateway_stays_disabled_without_credential_and_rejects_short_secret(self):
        inherited = dict(self.required, ACADEMYCRAFT_GATEWAY_SECRET="inherited-production-value")
        with patch.dict(os.environ, inherited, clear=True), patch.object(os, "execve") as launch:
            launcher.main()
        self.assertNotIn("ACADEMYCRAFT_GATEWAY_SECRET", launch.call_args.args[2])
        with tempfile.TemporaryDirectory() as directory:
            (Path(directory) / "academycraft-gateway-secret").write_text("short")
            with patch.dict(os.environ, dict(self.required, CREDENTIALS_DIRECTORY=directory), clear=True), \
                    patch.object(os, "execve") as launch, self.assertRaises(SystemExit):
                launcher.main()
            launch.assert_not_called()

    def test_invalid_connection_settings_stop_before_java(self):
        for name, value in (("CODI_DB_HOST", "host/f2r_db?x="), ("CODI_DB_PORT", "0"),
                            ("CODI_DB_PASSWORD", ""), ("CODI_JWT_SECRET", "short")):
            with self.subTest(name=name), patch.dict(os.environ, {**self.required, name: value}, clear=True), \
                    patch.object(os, "execve") as launch, self.assertRaises(SystemExit):
                launcher.main()
            launch.assert_not_called()


if __name__ == "__main__":
    unittest.main()
