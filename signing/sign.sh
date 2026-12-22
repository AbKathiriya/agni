#!/usr/bin/env bash
# Signs an APK with the new key and includes the proof that it replaces the old key (Android key rotation).
# Android 9+ then installs it over an app that has the old key, keeps the data, and no longer trusts the old key.
#
#   signing/sign.sh in.apk out.apk
# Needs: OLD_KS OLD_KS_PASS NEW_KS NEW_KS_PASS (both keystores use the alias "agni" and one password)
set -euo pipefail
in=$1 out=$2
: "${OLD_KS:?}" "${OLD_KS_PASS:?}" "${NEW_KS:?}" "${NEW_KS_PASS:?}"
export OLD_KS_PASS NEW_KS_PASS
apksigner=$(ls -d "${ANDROID_HOME:?}"/build-tools/*/apksigner | sort -V | tail -1)
old=(--ks "$OLD_KS" --ks-key-alias agni --ks-pass env:OLD_KS_PASS)
new=(--ks "$NEW_KS" --ks-key-alias agni --ks-pass env:NEW_KS_PASS)
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT

# --set-rollback false: an APK that has only the old key can't replace the app again.
"$apksigner" rotate --out "$tmp/lineage" --old-signer "${old[@]}" --set-rollback false --new-signer "${new[@]}"
# 28: use the new key on every Android version that supports rotation (the default starts at 33).
"$apksigner" sign "${old[@]}" --next-signer "${new[@]}" --lineage "$tmp/lineage" --rotation-min-sdk-version 28 --out "$out" "$in"

want=$(keytool -exportcert -keystore "$NEW_KS" -alias agni -storepass:env NEW_KS_PASS 2>/dev/null | sha256sum | cut -d' ' -f1)
"$apksigner" verify --min-sdk-version 28 --print-certs "$out" | tee "$tmp/certs"
grep -q "$want" "$tmp/certs" || { echo "ERROR: $out is not signed with the new key"; exit 1; }
echo "OK: $out is signed with the new key"
