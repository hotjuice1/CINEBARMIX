#!/usr/bin/env bash
set -euo pipefail
: "${CINEBARMIX_TEST_KEYSTORE_B64:?Missing CINEBARMIX_TEST_KEYSTORE_B64 Actions secret}"
umask 077
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
printf '%s' "$CINEBARMIX_TEST_KEYSTORE_B64" | tr -d '\r\n' | base64 --decode > "$tmp/debug.keystore"
unset CINEBARMIX_TEST_KEYSTORE_B64
apk=app/build/outputs/apk/debug/app-debug.apk
signer="$ANDROID_HOME/build-tools/35.0.0/apksigner"
# Standard Android debug key format. Only the test keystore is secret.
"$signer" sign --ks "$tmp/debug.keystore" --ks-key-alias androiddebugkey \
    --ks-pass pass:android --key-pass pass:android --v4-signing-enabled false \
    --out "$tmp/signed.apk" "$apk"
"$signer" verify --print-certs "$tmp/signed.apk"
mv "$tmp/signed.apk" "$apk"
rm -f "$apk.idsig"
