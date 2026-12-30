#!/usr/bin/env bash
set -Eeuo pipefail

ANDROID_ROOT="${1:-$PWD}"
if [[ ! -d "${ANDROID_ROOT}" ]]; then
    echo "ERROR: Android source directory does not exist: ${ANDROID_ROOT}" >&2
    exit 2
fi
ANDROID_ROOT="$(cd -- "${ANDROID_ROOT}" && pwd)"

XANA_ROOT="${ANDROID_ROOT}/vendor/xana/pocketnt"
KUKUI_SOURCE="${ANDROID_ROOT}/vendor/xana/upstream-kukui"

if [[ ! -f "${ANDROID_ROOT}/build/envsetup.sh" || ! -d "${ANDROID_ROOT}/.repo" ]]; then
    echo "ERROR: expected an initialized LineageOS source tree at ${ANDROID_ROOT}." >&2
    exit 1
fi
if [[ ! -f "${XANA_ROOT}/Android.bp" ]]; then
    echo "ERROR: XanaOS project missing at ${XANA_ROOT}. Run repo sync with manifests/xanaos.xml installed." >&2
    exit 1
fi
if [[ ! -f "${KUKUI_SOURCE}/patches/apply-patches.sh" ]]; then
    echo "ERROR: upstream Kukui source missing at ${KUKUI_SOURCE}." >&2
    exit 1
fi
if [[ ! -f "${ANDROID_ROOT}/.repo/local_manifests/kukui.xml" ]]; then
    echo "ERROR: Kukui dependency manifest is missing. Run scripts/prepare-lineage-tree.sh, then repo sync." >&2
    exit 1
fi

bash "${XANA_ROOT}/scripts/check-build-host.sh" "${ANDROID_ROOT}"

echo
echo "=== Apply the official Kukui device-tree links and LineageOS patches ==="
bash "${KUKUI_SOURCE}/patches/apply-patches.sh" "${ANDROID_ROOT}"

echo
echo "=== Fetch the official PocketNT APK and add its product module ==="
bash "${XANA_ROOT}/scripts/fetch-pocketnt-apk.sh"
bash "${XANA_ROOT}/scripts/integrate-kukui.sh" "${ANDROID_ROOT}"

echo
echo "=== Build LineageOS 23.2 for Krane ==="
cd "${ANDROID_ROOT}"
# shellcheck disable=SC1091
source build/envsetup.sh
lunch lineage_kukui-trunk_staging-userdebug

CPU_CORES="$(getconf _NPROCESSORS_ONLN 2>/dev/null || nproc)"
RAM_GIB="$(awk '/^MemTotal:/ {print int($2 / 1024 / 1024)}' /proc/meminfo)"
MEMORY_JOBS="$((RAM_GIB / 2))"
(( MEMORY_JOBS < 1 )) && MEMORY_JOBS=1
DEFAULT_JOBS="${CPU_CORES}"
(( DEFAULT_JOBS > MEMORY_JOBS )) && DEFAULT_JOBS="${MEMORY_JOBS}"
JOBS="${JOBS:-${DEFAULT_JOBS}}"
if [[ ! "${JOBS}" =~ ^[1-9][0-9]*$ ]]; then
    echo "ERROR: JOBS must be a positive integer; got '${JOBS}'." >&2
    exit 2
fi

echo "Build parallelism: ${JOBS} jobs"
m -j"${JOBS}" superimage kukui-keep kukui-keep-emmc kukui-menu

SUPER_IMAGE="${ANDROID_ROOT}/out/target/product/kukui/super.img"
if [[ ! -s "${SUPER_IMAGE}" ]]; then
    echo "ERROR: build finished without the expected ${SUPER_IMAGE}." >&2
    exit 1
fi

echo
echo "Android build products are ready:"
ls -lh "${SUPER_IMAGE}"
echo
echo "IMPORTANT: this is not yet a bootable USB image. Build the matching Linux 6.18.28 FITs and package the four USB image pieces using the upstream Kukui release scripts."
