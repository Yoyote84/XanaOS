#!/usr/bin/env bash
set -Eeuo pipefail

ADB="${ADB:-adb}"
PACKAGE="com.pocketnt.app"

command -v "${ADB}" >/dev/null 2>&1 || {
    echo "ERROR: adb was not found. Install Android platform-tools first." >&2
    exit 2
}

STATE="$("${ADB}" get-state 2>/dev/null || true)"
if [[ "${STATE}" != "device" ]]; then
    echo "ERROR: no authorized Android device is available through ADB." >&2
    "${ADB}" devices -l || true
    echo "Enable USB debugging in Android developer options and authorize this computer." >&2
    exit 2
fi

getprop() {
    "${ADB}" shell getprop "$1" 2>/dev/null | tr -d '\r'
}

echo "=== XanaOS / Krane diagnostics ==="
echo "Manufacturer: $(getprop ro.product.manufacturer)"
echo "Model:        $(getprop ro.product.model)"
echo "Device:       $(getprop ro.product.device)"
echo "Android:      $(getprop ro.build.version.release) (API $(getprop ro.build.version.sdk))"
echo "Build:        $(getprop ro.build.display.id)"

PAGE_SIZE="$("${ADB}" shell getconf PAGESIZE 2>/dev/null | tr -d '\r' || true)"
echo "Page size:    ${PAGE_SIZE:-unknown} bytes"

if [[ "${PAGE_SIZE}" != "4096" ]]; then
    echo "BLOCKER: PocketNT 0.3.1 requires 4096-byte memory pages." >&2
    echo "This device build reports '${PAGE_SIZE:-unknown}'. PocketNT will refuse to start." >&2
    exit 10
fi

PKG_PATH="$("${ADB}" shell pm path "${PACKAGE}" 2>/dev/null | tr -d '\r' || true)"
if [[ -n "${PKG_PATH}" ]]; then
    echo "PocketNT APK: ${PKG_PATH}"
else
    echo "PocketNT APK: not installed"
    echo "Install the XanaOS build or the official APK before running PocketNT diagnostics."
fi

MEMORY="$("${ADB}" shell cat /proc/meminfo 2>/dev/null | awk '/^MemTotal:/ {total=$2} /^MemAvailable:/ {available=$2} END {printf "total %.1f MiB, available %.1f MiB", total/1024, available/1024}')"
echo "Memory:       ${MEMORY:-unknown}"

echo "Data storage:"
"${ADB}" shell df -h /data 2>/dev/null || true

echo
if [[ -n "${PKG_PATH}" ]]; then
    echo "Basic checks passed. This does not prove that Vulkan or Windows programs work."
    echo "After launching PocketNT manually, inspect: adb logcat -d -s PocketNT"
else
    echo "Page-size check passed. Install PocketNT before validating its runtime."
fi
