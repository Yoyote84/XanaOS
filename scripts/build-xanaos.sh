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
sha256sum "$ROOT/dist/XanaOS-$VERSION.apk" | tee "$ROOT/dist/SHA256SUMS.txt"
echo "APK XanaOS prête : $ROOT/dist/XanaOS-$VERSION.apk"
