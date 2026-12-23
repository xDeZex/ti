#!/usr/bin/env bash
# verify-apk.sh APK CODE: signed by the committed certificate, and carrying version code CODE.
set -euo pipefail
apk=${1:?usage: verify-apk.sh APK CODE} code=${2:?usage: verify-apk.sh APK CODE}
expected=$(tr -d '[:space:]' < "$(dirname "$(readlink -f "$0")")/../../signing/cert-sha256.txt")
tools=$(printf '%s\n' "${ANDROID_HOME:?}"/build-tools/* | sort -V | tail -n 1)
fail() { echo "verify-apk.sh: $*" >&2; exit 1; }

certs=$("$tools/apksigner" verify --print-certs "$apk") || fail "apksigner rejects $apk"
actual=$(grep -oP 'certificate SHA-256 digest: \K[0-9a-f]{64}' <<<"$certs" | sort -u)
[ "$actual" = "$expected" ] || fail "certificate is '$actual', signing/cert-sha256.txt says '$expected'"

badging=$("$tools/aapt2" dump badging "$apk")
built=$(sed -n "s/^package:.* versionCode='\([0-9]*\)'.*/\1/p" <<<"$badging")
[ "$built" = "$code" ] || fail "version code is '$built', expected $code"
echo "verify-apk.sh: certificate $actual, version code $built"
