#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
XANA_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
BUILD_ROOT="${1:-$PWD}"

if [[ ! -d "${BUILD_ROOT}" ]]; then
    echo "ERROR: create the build directory first: ${BUILD_ROOT}" >&2
    exit 2
fi
BUILD_ROOT="$(cd -- "${BUILD_ROOT}" && pwd)"

# Fail before installing anything if this is the Chromebook or an undersized VM.
bash "${XANA_ROOT}/scripts/check-build-host.sh" "${BUILD_ROOT}"

if [[ ! -f /etc/os-release ]]; then
    echo "ERROR: cannot identify the Linux distribution." >&2
    exit 1
fi
. /etc/os-release

if [[ "${ID:-}" != "ubuntu" || ! "${VERSION_ID:-}" =~ ^(22\.04|24\.04)$ ]]; then
    echo "ERROR: use Ubuntu 22.04 LTS or 24.04 LTS x86_64 for this prepared build environment." >&2
    echo "Detected: ${PRETTY_NAME:-unknown}" >&2
    exit 1
fi

if (( EUID == 0 )); then
    SUDO=()
else
    command -v sudo >/dev/null 2>&1 || {
        echo "ERROR: sudo is required to install build dependencies." >&2
        exit 1
    }
    sudo -v
    SUDO=(sudo)
fi

echo "=== Installing AOSP / LineageOS and kernel build dependencies ==="
"${SUDO[@]}" apt-get update
"${SUDO[@]}" apt-get install -y \
    git git-lfs gh gnupg flex bison build-essential zip curl rsync \
    zlib1g-dev libc6-dev-i386 x11proto-core-dev libx11-dev \
    lib32z1-dev libgl1-mesa-dev libxml2-utils xsltproc unzip \
    fontconfig python3 python3-pip bc cpio libncurses-dev \
    libssl-dev libelf-dev dwarves device-tree-compiler lz4

echo "=== Installing Google's Repo launcher ==="
mkdir -p "${HOME}/bin"
curl --fail --location --retry 3 \
    https://storage.googleapis.com/git-repo-downloads/repo \
    --output "${HOME}/bin/repo"
chmod 0755 "${HOME}/bin/repo"

PROFILE="${HOME}/.profile"
touch "${PROFILE}"
PATH_LINE='export PATH="$HOME/bin:$PATH"'
if ! grep -Fqx -- "${PATH_LINE}" "${PROFILE}"; then
    printf '\n%s\n' "${PATH_LINE}" >> "${PROFILE}"
fi
export PATH="${HOME}/bin:${PATH}"

echo
echo "=== Installed versions ==="
repo version
git --version
git-lfs version
gh --version | head -n1
python3 --version

echo
if gh auth status --hostname github.com >/dev/null 2>&1; then
    gh auth setup-git
    echo "GitHub CLI is authenticated; Git credentials are configured."
else
    echo "GitHub authentication is not configured yet."
    echo "Next run: gh auth login --hostname github.com"
    echo "Then run: gh auth setup-git"
    echo "This is required because the XanaOS Repo project is private."
fi

echo
echo "Host preparation complete. Build root: ${BUILD_ROOT}"
echo "Next: initialize LineageOS 23.2, install the two XanaOS manifests, then run repo sync."
