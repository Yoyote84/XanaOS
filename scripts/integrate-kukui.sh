#!/usr/bin/env bash
set -Eeuo pipefail

if [[ $# -ne 1 ]]; then
    echo "Usage: $0 /path/to/lineage-23.2-source-tree" >&2
    exit 2
fi

ANDROID_ROOT="$(cd -- "$1" && pwd)"
DEVICE_MK="${ANDROID_ROOT}/device/google/kukui/device.mk"
INCLUDE_LINE='$(call inherit-product, vendor/xana/pocketnt/config.mk)'

if [[ ! -f "${DEVICE_MK}" ]]; then
    echo "ERROR: ${DEVICE_MK} was not found." >&2
    echo "Run vendor/xana/upstream-kukui/patches/apply-patches.sh first." >&2
    exit 1
fi

# The upstream Kukui script links device-tree files into the LineageOS tree.
# Never append through a symlink: that would modify the upstream checkout.
TMP_FILE="$(mktemp "${DEVICE_MK}.xanaos.XXXXXX")"
cleanup() {
    rm -f -- "${TMP_FILE}"
}
trap cleanup EXIT

cat -- "${DEVICE_MK}" > "${TMP_FILE}"

if ! grep -Fqx -- "${INCLUDE_LINE}" "${TMP_FILE}"; then
    cat >> "${TMP_FILE}" <<'EOF'

# XanaOS: preinstall the upstream PocketNT Android application.
$(call inherit-product, vendor/xana/pocketnt/config.mk)
EOF
fi

chmod --reference="${DEVICE_MK}" "${TMP_FILE}" 2>/dev/null || chmod 0644 "${TMP_FILE}"
mv -f -- "${TMP_FILE}" "${DEVICE_MK}"
trap - EXIT

if [[ -L "${DEVICE_MK}" ]]; then
    echo "ERROR: device.mk is still a symlink; refusing to modify upstream source." >&2
    exit 1
fi

count="$(grep -Fxc -- "${INCLUDE_LINE}" "${DEVICE_MK}")"
if [[ "${count}" -ne 1 ]]; then
    echo "ERROR: expected exactly one XanaOS product include, found ${count}." >&2
    exit 1
fi

echo "PocketNT product integration is ready in ${DEVICE_MK}"
echo "The upstream Kukui checkout was left unchanged."
