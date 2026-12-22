#!/usr/bin/env bash
# Run once, on your own computer. Makes the new signing key and saves it as GitHub secrets. Nothing goes into the repo.
# Needs keytool (Java; Android Studio has one) and the GitHub CLI (gh auth login).
set -euo pipefail
repo=AbKathiriya/agni
dir=${1:-$HOME/agni-signing}
ks=$dir/agni-2026.p12
command -v keytool >/dev/null || { echo "keytool not found. Install Java, or add Android Studio's jbr/bin folder to PATH."; exit 1; }
gh auth status >/dev/null || { echo "Run: gh auth login"; exit 1; }
[ ! -e "$ks" ] || { echo "$ks exists. This script never replaces a key."; exit 1; }
umask 077; mkdir -p "$dir"
NEW_KS_PASS=$(openssl rand -hex 24); export NEW_KS_PASS
keytool -genkeypair -storetype PKCS12 -keystore "$ks" -alias agni -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=Agni" -storepass:env NEW_KS_PASS
printf '%s' "$NEW_KS_PASS" > "$dir/password.txt"
base64 < "$ks" | tr -d '\n' | gh secret set AGNI_NEW_KEYSTORE_B64 -R "$repo"
printf '%s' "$NEW_KS_PASS" | gh secret set AGNI_NEW_KEYSTORE_PASSWORD -R "$repo"
echo "Done. Keep a copy of $ks and password.txt in your password manager, then delete password.txt."
echo "If you lose this key, you must uninstall Agni to update it, and that deletes your data."
