#!/usr/bin/env bash
set -euo pipefail

KEYSTORE_PATH="${1:-purecast-release.jks}"
KEY_ALIAS="${2:-purecast-release}"
BASE64_PATH="${KEYSTORE_PATH}.base64.txt"

if ! command -v keytool >/dev/null 2>&1; then
  echo "ERROR: keytool was not found. Install JDK 17 or newer first." >&2
  exit 1
fi

if [ -e "$KEYSTORE_PATH" ] || [ -e "$BASE64_PATH" ]; then
  echo "ERROR: Output already exists. Choose a new path or move the existing files first." >&2
  exit 1
fi

echo "Creating the permanent PureCast APK signing key."
echo "Keep the keystore and both passwords in a safe offline backup."
echo "When keytool asks for the private-key password, press Enter to reuse the keystore password."
echo

keytool -genkeypair -v \
  -keystore "$KEYSTORE_PATH" \
  -storetype JKS \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -dname "CN=PureCast Android Release"

base64 "$KEYSTORE_PATH" | tr -d '\r\n' > "$BASE64_PATH"
chmod 600 "$KEYSTORE_PATH" "$BASE64_PATH"

echo
echo "Created signing files:"
echo "  Keystore: $KEYSTORE_PATH"
echo "  Base64:   $BASE64_PATH"
echo "  Alias:    $KEY_ALIAS"
echo
echo "Add the Base64 file contents and the passwords as GitHub Actions repository secrets."
echo "Never commit either file to Git."
