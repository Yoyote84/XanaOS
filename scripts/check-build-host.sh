#!/usr/bin/env bash
set -Eeuo pipefail

BUILD_ROOT="${1:-$PWD}"
if [[ ! -d "${BUILD_ROOT}" ]]; then
    echo "ERROR: build directory does not exist: ${BUILD_ROOT}" >&2
    exit 2
fi
BUILD_ROOT="$(cd -- "${BUILD_ROOT}" && pwd)"

fail=0
warn() { printf 'WARNING: %s\n' "$*" >&2; }
fail_check() { printf 'BLOCKER: %s\n' "$*" >&2; fail=1; }

echo "=== XanaOS Android build-host check ==="
echo "Build directory: ${BUILD_ROOT}"
echo "Operating system: $(uname -s)"
echo "Host architecture: $(uname -m)"
echo "CPU cores: $(getconf _NPROCESSORS_ONLN 2>/dev/null || nproc)"

if [[ "$(uname -s)" != "Linux" ]]; then
    fail_check "The LineageOS 23.2 build must run on Linux."
fi

HOST_ARCH="$(uname -m)"
if [[ "${HOST_ARCH}" != "x86_64" ]]; then
    fail_check "This Android 16 / LineageOS 23.2 host toolchain requires x86_64. This machine is ${HOST_ARCH}. The ROM target itself remains ARM64."
fi

GLIBC_INFO="$(getconf GNU_LIBC_VERSION 2>/dev/null || true)"
echo "C library: ${GLIBC_INFO:-unknown}"
if [[ "${GLIBC_INFO}" =~ ^glibc[[:space:]]+([0-9]+\.[0-9]+)$ ]]; then
    GLIBC_VERSION="${BASH_REMATCH[1]}"
    OLDEST="$(printf '%s\n' "2.17" "${GLIBC_VERSION}" | sort -V | head -n1)"
    if [[ "${OLDEST}" != "2.17" ]]; then
        fail_check "AOSP requires glibc 2.17 or newer; detected ${GLIBC_VERSION}."
    fi
else
    warn "Could not identify glibc. Check that the host provides glibc 2.17 or newer."
fi

RAM_KIB="$(awk '/^MemTotal:/ {print $2}' /proc/meminfo)"
RAM_BYTES="$((RAM_KIB * 1024))"
RAM_GIB="$((RAM_BYTES / 1024 / 1024 / 1024))"
echo "Host RAM: ${RAM_GIB} GiB"

FREE_BYTES="$(df -P -B1 "${BUILD_ROOT}" | awk 'NR==2 {print $4}')"
FREE_GIB="$((FREE_BYTES / 1024 / 1024 / 1024))"
echo "Free space on build filesystem: ${FREE_GIB} GiB"

CPU_CORES="$(getconf _NPROCESSORS_ONLN 2>/dev/null || nproc)"
# AOSP specifies decimal GB. Compare bytes so a nominal 64 GB machine
# is not incorrectly rejected just because Linux reports GiB.
if (( RAM_BYTES < 64000000000 )); then
    fail_check "At least 64 GB RAM is the documented AOSP build-host baseline; detected ${RAM_GIB} GiB."
fi
if (( FREE_BYTES < 400000000000 )); then
    fail_check "Keep at least 400 GB free for Android source and build output; detected ${FREE_GIB} GiB."
fi
if (( CPU_CORES < 8 )); then
    warn "Fewer than 8 CPU cores detected. A build may be extremely slow."
fi

if [[ -f /etc/os-release ]]; then
    . /etc/os-release
    echo "Distribution: ${PRETTY_NAME:-unknown}"
fi

missing=()
for command_name in git curl python3 rsync zip unzip make gcc g++ flex bison bc patch; do
    command -v "${command_name}" >/dev/null 2>&1 || missing+=("${command_name}")
done
if (("${#missing[@]}" > 0)); then
    warn "Missing build tools: ${missing[*]}. Install the Android and kernel build dependencies before compiling."
else
    echo "Build tools: basic toolchain commands found"
fi

if (( fail != 0 )); then
    echo
    echo "This host is not suitable for the documented full Android build."
    echo "Use a Linux x86_64 builder with glibc >= 2.17, 64 GB RAM and 400 GB free storage."
    exit 10
fi

echo
echo "PASS: host architecture, C library, RAM, and free-disk checks meet the documented baseline."
