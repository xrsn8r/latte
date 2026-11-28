#!/usr/bin/env bash
# Creates the release signing key and uploads it to GitHub Actions secrets.
#
# Run this ONCE on your own computer (needs a JDK for keytool, and optionally the GitHub CLI `gh`).
# Keep the generated .jks file and password somewhere safe (e.g. a password manager):
# every future update must be signed with the same key, or phones will refuse to install it.
set -euo pipefail

out="${1:-latte-release.jks}"
alias="latte"
[[ -e "$out" ]] && { echo "$out already exists; refusing to overwrite."; exit 1; }

read -r -s -p "Choose a keystore password (min 6 chars): " pass; echo
read -r -s -p "Repeat password: " pass2; echo
[[ "$pass" == "$pass2" ]] || { echo "Passwords don't match."; exit 1; }
[[ ${#pass} -ge 6 ]] || { echo "Password too short."; exit 1; }

# PKCS12 keystores use the store password for the key as well.
keytool -genkeypair -v \
  -keystore "$out" -storetype PKCS12 -storepass "$pass" \
  -alias "$alias" -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Latte, O=Latte"

echo
echo "Created $out (alias '$alias')."

if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  read -r -p "Upload as secrets to this repo's GitHub Actions now with gh? [y/N] " yn
  if [[ "$yn" =~ ^[Yy]$ ]]; then
    base64 < "$out" | tr -d '\n' | gh secret set LATTE_KEYSTORE_BASE64
    printf '%s' "$pass" | gh secret set LATTE_KEYSTORE_PASSWORD
    printf '%s' "$alias" | gh secret set LATTE_KEY_ALIAS
    printf '%s' "$pass" | gh secret set LATTE_KEY_PASSWORD
    echo "Secrets uploaded."
    exit 0
  fi
fi

cat <<MSG
Add these at GitHub → your repo → Settings → Secrets and variables → Actions → New repository secret:
  LATTE_KEYSTORE_BASE64   the output of:  base64 < $out | tr -d '\n'
  LATTE_KEYSTORE_PASSWORD the password you just chose
  LATTE_KEY_ALIAS         $alias
  LATTE_KEY_PASSWORD      the same password
MSG
