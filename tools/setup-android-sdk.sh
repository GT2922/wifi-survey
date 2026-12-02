#!/usr/bin/env bash
# Installs the Android SDK pieces this project compiles against.
# Debug builds do not need a release keystore. This script never prints secrets.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/android-sdk}}"
CMD_TOOLS_ZIP_URL="https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip"

mkdir -p "$SDK/cmdline-tools"
if [[ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]]; then
  tmp="$(mktemp)"
  curl -fL --retry 3 -o "$tmp" "$CMD_TOOLS_ZIP_URL"
  rm -rf /tmp/cmdtools-extract
  unzip -q "$tmp" -d /tmp/cmdtools-extract
  rm -rf "$SDK/cmdline-tools/latest"
  mv /tmp/cmdtools-extract/cmdline-tools "$SDK/cmdline-tools/latest"
  rm -f "$tmp"
fi

SDKMANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
yes | "$SDKMANAGER" --sdk_root="$SDK" --licenses >/dev/null || true
"$SDKMANAGER" --sdk_root="$SDK" --install \
  "platforms;android-37.1" \
  "build-tools;36.0.0" \
  "platform-tools"

printf 'sdk.dir=%s\n' "$SDK" > "$ROOT/local.properties"

if [[ -n "${GITHUB_ENV:-}" ]]; then
  printf 'ANDROID_HOME=%s\n' "$SDK" >> "$GITHUB_ENV"
  printf 'ANDROID_SDK_ROOT=%s\n' "$SDK" >> "$GITHUB_ENV"
fi

echo "Android SDK ready at $SDK"
