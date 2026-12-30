#!/usr/bin/env bash
set -Eeuo pipefail

if [[ $# -ne 1 ]]; then
    echo "Usage: $0 /path/to/lineage-23.2-source-tree" >&2
    exit 2
fi

ANDROID_ROOT="$(cd -- "$1" && pwd)"
XANA_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
LOCAL_MANIFEST_DIR="${ANDROID_ROOT}/.repo/local_manifests"
SOURCE_MANIFEST="${XANA_ROOT}/manifests/xanaos.xml"
TARGET_MANIFEST="${LOCAL_MANIFEST_DIR}/xanaos.xml"

if [[ ! -d "${ANDROID_ROOT}/.repo" ]]; then
    echo "ERROR: ${ANDROID_ROOT} is not an initialized Repo source tree (.repo is missing)." >&2
    exit 1
fi

if [[ ! -s "${SOURCE_MANIFEST}" ]]; then
    echo "ERROR: XanaOS manifest not found: ${SOURCE_MANIFEST}" >&2
    exit 1
fi

mkdir -p -- "${LOCAL_MANIFEST_DIR}"
if [[ -f "${TARGET_MANIFEST}" ]] && ! cmp -s -- "${SOURCE_MANIFEST}" "${TARGET_MANIFEST}"; then
    echo "ERROR: a different ${TARGET_MANIFEST} already exists." >&2
    echo "Back it up or remove it deliberately before retrying." >&2
    exit 1
fi

install -m 0644 -- "${SOURCE_MANIFEST}" "${TARGET_MANIFEST}"
echo "Installed XanaOS Repo manifest:"
echo "  ${TARGET_MANIFEST}"
echo
echo "Next steps:"
echo "  1. Authenticate Git access to the private Yoyote84/XanaOS repository."
echo "  2. From the Android source root, run: repo sync"
echo "  3. Run: bash vendor/xana/pocketnt/scripts/fetch-pocketnt-apk.sh"
echo "  4. Run: bash vendor/xana/pocketnt/scripts/integrate-kukui.sh \"${ANDROID_ROOT}\""
