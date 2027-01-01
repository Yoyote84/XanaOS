#!/usr/bin/env bash
set -Eeuo pipefail

if [[ $# -ne 1 ]]; then
  echo "Usage: $0 /path/to/PocketNT-checkout" >&2
  exit 2
fi

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
SOURCE="$(cd -- "$1" && pwd)"
CONFIG="$ROOT/upstream/versions.json"
VERSION="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["xanaos_version"])' "$CONFIG")"

python3 "$ROOT/scripts/apply-pocketnt-patches.py" "$SOURCE" --config "$CONFIG"
python3 "$ROOT/scripts/verify-patched-source.py" "$SOURCE" --config "$CONFIG"

# Build the small ARM64 Windows GUI process that owns a real PocketNT HWND for each Android app.
command -v zig >/dev/null || { echo "zig est requis pour compiler XanaOSAndroid.exe." >&2; exit 1; }
mkdir -p "$SOURCE/build/guest"
zig c++ -std=c++20 -target aarch64-windows-gnu -O2 -s -fno-exceptions -fno-rtti -municode \
  -Wl,--subsystem,windows -DUNICODE -D_UNICODE \
  -Wall -Wno-unused-parameter -Wno-missing-field-initializers \
  -o "$SOURCE/build/guest/xanaosandroid.exe" \
  "$ROOT/xanaos/windows/XanaOSAndroidWindow.cpp" \
  -luser32 -lgdi32 -lshell32

export POCKETNT_APP_ID="com.xanaos.launcher"
(
  cd "$SOURCE"
  bash scripts/build_apk.sh
)

APK="$SOURCE/build-apk/PocketNT.apk"
if [[ ! -s "$APK" ]]; then
  echo "APK attendue introuvable : $APK" >&2
  exit 1
fi

mkdir -p "$ROOT/dist"
cp "$APK" "$ROOT/dist/XanaOS-$VERSION.apk"
(
  cd "$ROOT/dist"
  sha256sum "XanaOS-$VERSION.apk" > SHA256SUMS.txt
)
echo "APK XanaOS prête : $ROOT/dist/XanaOS-$VERSION.apk"
