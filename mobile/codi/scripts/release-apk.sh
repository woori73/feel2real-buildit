#!/usr/bin/env bash
set +x
set -euo pipefail
umask 077

mobile_dir=$(cd "$(dirname "$0")/.." && pwd -P)
sdk_dir=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk_dir:?Android SDK 경로를 ANDROID_HOME에 지정하세요.}"
# Build Tools 35.0.0 is the default for this project's Android Gradle Plugin.
signer="$sdk_dir/build-tools/35.0.0/lib/apksigner.jar"
[[ -f "$signer" ]] || { echo 'Android SDK Build Tools 35.0.0이 필요합니다.' >&2; exit 1; }
java_bin=${JAVA_HOME:+$JAVA_HOME/bin/}java

certificates() {
  local fingerprints
  fingerprints=$("$java_bin" -jar "$signer" verify --print-certs "$1" |
    awk '/^Signer #[0-9]+ certificate SHA-256 digest: / {print $NF}' | tr -d '\r' | sort) || return 1
  [[ "$fingerprints" =~ ^[0-9a-fA-F]{64}($|[[:space:]]) ]] || return 1
  printf '%s\n' "$fingerprints"
}

verify_pair() {
  local previous current
  previous=$(certificates "$1") || { echo '기존 APK 서명을 확인할 수 없습니다.' >&2; return 1; }
  current=$(certificates "$2") || { echo '새 APK 서명을 확인할 수 없습니다.' >&2; return 1; }
  [[ "$previous" == "$current" ]] || { echo '서명 인증서 불일치' >&2; return 1; }
  echo '서명 인증서 일치'
}

if [[ ${1:-} == verify && $# == 3 ]]; then
  verify_pair "$2" "$3"
  exit
fi
if [[ ${1:-} != build || $# -lt 3 || $# -gt 4 ]]; then
  echo '사용법: release-apk.sh build <기존 APK> <외부 keystore> [alias] | verify <기존 APK> <새 APK>' >&2
  exit 2
fi
# Resolve paths before changing directory, including symlinks and Windows drive paths.
old_apk=$(node -e 'console.log(require("fs").realpathSync(process.argv[1]))' "$2")
key_file=$(node -e 'console.log(require("fs").realpathSync(process.argv[1]))' "$3")
key_dir=$(node -e 'console.log(require("path").dirname(process.argv[1]))' "$key_file")
if git -C "$key_dir" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo '저장소 밖에 있는 기존 keystore를 지정하세요.' >&2
  exit 1
fi
if [[ $# == 4 ]]; then set -- --ks-key-alias "$4"; else set --; fi
certificates "$old_apk" >/dev/null
cd "$mobile_dir"
npm run build:web
npx --no-install cap sync android
(cd android && bash ./gradlew assembleRelease)

out=android/app/build/outputs/apk/release
temp_dir=$(mktemp -d "$out/.sign-XXXXXX")
trap 'rm -rf "$temp_dir"' EXIT
read -r -s -p '기존 keystore 비밀번호: ' store_password
printf '\n' >&2
read -r -s -p '키 비밀번호 (같으면 Enter): ' key_password
printf '\n' >&2
printf '%s\n' "$store_password" "${key_password:-$store_password}" |
  "$java_bin" -jar "$signer" sign --ks "$key_file" "$@" \
    --ks-pass stdin --key-pass stdin --v4-signing-enabled false \
    --out "$temp_dir/signed.apk" "$out/app-release-unsigned.apk"
unset store_password key_password
verify_pair "$old_apk" "$temp_dir/signed.apk"
mv "$temp_dir/signed.apk" "$out/app-release.apk"
echo "설치할 APK: mobile/codi/$out/app-release.apk"
