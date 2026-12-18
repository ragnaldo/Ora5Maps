#!/usr/bin/env bash
# Instala o Android SDK mínimo para compilar o Ora5Maps fora do Android Studio.
# Uso: bash scripts/setup-android-sdk.sh   (grava sdk.dir em local.properties)
set -euo pipefail

SDK="${ANDROID_SDK_ROOT:-$HOME/android-sdk}"
ZIP="commandlinetools-linux-11076708_latest.zip"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  curl -fsSL "https://dl.google.com/android/repository/$ZIP" -o "$tmp/$ZIP"
  unzip -q "$tmp/$ZIP" -d "$tmp"
  mkdir -p "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -rf "$tmp"
fi

SM="$SDK/cmdline-tools/latest/bin/sdkmanager"
PROXY_ARGS=()
if [ -n "${HTTPS_PROXY:-}" ]; then
  hp="${HTTPS_PROXY#*://}"; hp="${hp%/}"
  PROXY_ARGS=(--proxy=http "--proxy_host=${hp%:*}" "--proxy_port=${hp##*:}")
fi

yes | "$SM" --sdk_root="$SDK" "${PROXY_ARGS[@]}" --licenses >/dev/null || true
"$SM" --sdk_root="$SDK" "${PROXY_ARGS[@]}" "platforms;android-35" "build-tools;35.0.0" "platform-tools"

echo "sdk.dir=$SDK" > "$ROOT/local.properties"
echo "Android SDK pronto em $SDK"
