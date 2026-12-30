#!/usr/bin/env bash
set -Eeuo pipefail

VERSION="0.3.1"
FILE="PocketNT-${VERSION}.apk"
URL="https://github.com/everettjf/PocketNT/releases/download/v${VERSION}/${FILE}"
EXPECTED_SHA256="28aeab8a30e9c9ba6a70acf99d901b37c48753729af05cb7f104d1a99f62ce23"

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
OUTPUT_DIR="${ROOT_DIR}/prebuilts"
OUTPUT="${1:-${OUTPUT_DIR}/${FILE}}"
OUTPUT_PARENT="$(dirname -- "${OUTPUT}")"
TMP_FILE="${OUTPUT}.download"

command -v curl >/dev/null 2>&1 || { echo "ERROR: curl is required." >&2; exit 1; }
command -v sha256sum >/dev/null 2>&1 || { echo "ERROR: sha256sum is required." >&2; exit 1; }
mkdir -p -- "${OUTPUT_PARENT}"
rm -f -- "${TMP_FILE}"
trap 'rm -f -- "${TMP_FILE}"' EXIT

echo "Downloading official PocketNT ${VERSION} APK..."
curl --location --fail --retry 3 --connect-timeout 20 "${URL}" --output "${TMP_FILE}"

ACTUAL_SHA256="$(sha256sum "${TMP_FILE}" | awk '{print $1}')"
if [[ "${ACTUAL_SHA256}" != "${EXPECTED_SHA256}" ]]; then
    echo "ERROR: SHA-256 mismatch." >&2
    echo "Expected: ${EXPECTED_SHA256}" >&2
    echo "Actual:   ${ACTUAL_SHA256}" >&2
    exit 1
fi

mv -- "${TMP_FILE}" "${OUTPUT}"
trap - EXIT
echo "Verified PocketNT ${VERSION}: ${OUTPUT}"
echo "SHA-256: ${ACTUAL_SHA256}"
