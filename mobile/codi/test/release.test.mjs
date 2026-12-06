import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';

const script = fileURLToPath(new URL('../scripts/release-apk.sh', import.meta.url));

test('given signer output when verifying a pair then require successful verification and identical certificates', t => {
  // given: simulate the apksigner process, including failure with a partial digest on stdout.
  const root = mkdtempSync(path.join(tmpdir(), 'codi-sign-'));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  mkdirSync(path.join(root, 'bin'));
  mkdirSync(path.join(root, 'build-tools/35.0.0/lib'), { recursive: true });
  writeFileSync(path.join(root, 'build-tools/35.0.0/lib/apksigner.jar'), '');
  const java = path.join(root, 'bin/java');
  writeFileSync(java, [
    '#!/usr/bin/env bash',
    'case "$5" in',
    "  different) digit=b ;;",
    '  empty) exit 0 ;;',
    "  *) digit=a ;;",
    'esac',
    'printf "Signer #1 certificate SHA-256 digest: "',
    'printf "$digit%.0s" {1..64}',
    'echo',
    '[[ "$5" != invalid ]]'
  ].join('\n'));
  chmodSync(java, 0o700);
  for (const [apk, success] of [['same', true], ['different', false], ['empty', false], ['invalid', false]]) {
    // when
    const result = spawnSync('bash', [script, 'verify', 'original', apk], {
      env: { ...process.env, ANDROID_HOME: root, JAVA_HOME: root }, encoding: 'utf8'
    });
    // then
    assert.equal(result.status === 0, success, result.stderr);
    assert.doesNotMatch(result.stdout + result.stderr, /[ab]{64}/);
  }
});
