#!/usr/bin/env bash
# build-throwaway.sh CODE: the minified release with version code CODE, signed with a key that is gone when this ends.
# For trying the release build only. What is published is signed in release.yml, which never comes here.
set -euo pipefail
code=${1:?usage: build-throwaway.sh CODE}
cd "$(dirname "$(readlink -f "$0")")/../.."
apk=app/build/outputs/apk/release/app-release.apk

keys=$(mktemp -d)
trap 'rm -rf "$keys"' EXIT
export SIGNING_KEYSTORE_FILE=$keys/throwaway.p12 SIGNING_STORE_PASSWORD=throwaway
export SIGNING_KEY_ALIAS=throwaway SIGNING_KEY_PASSWORD=throwaway
keytool -genkeypair -storetype PKCS12 -keystore "$SIGNING_KEYSTORE_FILE" \
    -storepass "$SIGNING_STORE_PASSWORD" -keypass "$SIGNING_KEY_PASSWORD" -alias "$SIGNING_KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 2 -dname CN=throwaway

# checks.yml runs lintVitalRelease.
./gradlew assembleRelease -x lintVitalRelease "-PversionCode=$code"
[ -f "$apk" ] || { echo "build-throwaway.sh: no $apk" >&2; exit 1; }
