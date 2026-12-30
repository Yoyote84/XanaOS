#!/usr/bin/env bash
set -Eeuo pipefail

if [[ $# -ne 1 ]]; then
    echo "Usage: $0 /path/to/lineage-23.2-source-tree" >&2
    exit 2
fi

ANDROID_ROOT="$(cd -- "$1" && pwd)"
XANA_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
LOCAL_MANIFEST_DIR="${ANDROID_ROOT}/.repo/local_manifests"

if [[ ! -d "${ANDROID_ROOT}/.repo" ]]; then
    echo "ERROR: ${ANDROID_ROOT} is not an initialized Repo source tree (.repo is missing)." >&2
    exit 1
fi

install_manifest() {
    local source="$1"
    local target="$2"
    if [[ ! -s "${source}" ]]; then
        echo "ERROR: manifest not found: ${source}" >&2
        exit 1
    fi
    if [[ -f "${target}" ]] && ! cmp -s -- "${source}" "${target}"; then
        echo "ERROR: a different ${target} already exists." >&2
        echo "Back it up or reconcile it before retrying; it was not overwritten." >&2
        exit 1
    fi
    install -m 0644 -- "${source}" "${target}"
}

mkdir -p -- "${LOCAL_MANIFEST_DIR}"
install_manifest "${XANA_ROOT}/manifests/xanaos.xml" "${LOCAL_MANIFEST_DIR}/xanaos.xml"
install_manifest "${XANA_ROOT}/manifests/kukui.xml" "${LOCAL_MANIFEST_DIR}/kukui.xml"

echo "Installed XanaOS and Kukui Repo manifests:"
echo "  ${LOCAL_MANIFEST_DIR}/xanaos.xml"
echo "  ${LOCAL_MANIFEST_DIR}/kukui.xml"
echo
echo "Next steps from the LineageOS source root:"
echo "  1. Authenticate Git access to the private Yoyote84/XanaOS repository."
echo "  2. Run: repo sync"
echo "  3. Run: bash vendor/xana/upstream-kukui/patches/apply-patches.sh \"${ANDROID_ROOT}\""
echo "  4. Run: bash vendor/xana/pocketnt/scripts/build-android-system.sh \"${ANDROID_ROOT}\""
