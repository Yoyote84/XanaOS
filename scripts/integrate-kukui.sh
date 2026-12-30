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
    echo "Sync the Kukui device tree before running this script." >&2
    exit 1
fi

if grep -Fqx -- "${INCLUDE_LINE}" "${DEVICE_MK}"; then
    echo "XanaOS PocketNT integration is already present."
    exit 0
fi

cat >> "${DEVICE_MK}" <<'EOF'

# XanaOS: preinstall the upstream PocketNT Android application.
$(call inherit-product, vendor/xana/pocketnt/config.mk)
EOF

if ! grep -Fqx -- "${INCLUDE_LINE}" "${DEVICE_MK}"; then
    echo "ERROR: failed to add the XanaOS product include." >&2
    exit 1
fi

echo "Added PocketNT product integration to ${DEVICE_MK}"
echo "To undo: remove the final XanaOS include block from that file."
