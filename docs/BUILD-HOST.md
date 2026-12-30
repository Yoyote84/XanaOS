# XanaOS build host and remote build procedure

## The Chromebook is the target, not the compiler host

The Lenovo IdeaPad Duet is supported as the **device being built for**:
- board family: Google Krane / Kukui;
- SoC: MediaTek MT8183;
- Android target architecture: ARM64 (`arm64-v8a`).

That does not make the Duet a suitable machine for compiling this Android source tree. The build host runs the compilers and build tools; it can be a separate Linux workstation or remote server. It does not determine the architecture of the resulting ROM.

The current base is LineageOS 23.2 / Android 16. The normal AOSP build requirements call for a 64-bit x86 Linux workstation, 64 GiB RAM and 400 GiB free disk space. The Kukui port's own build notes confirm LineageOS 23.2 and that the Android tree and Linux kernel are built separately.

LineageOS 23.2 does not provide the native `linux-arm64` host toolchain set needed to simply move this build to the Duet's ARM64 Linux environment. Newer AOSP work on ARM64 build hosts belongs to a later Android development branch; it is not a switch that can be applied to this Android 16 device tree without porting the build system and prebuilts.

Sources:
- [AOSP build requirements](https://source.android.com/docs/setup/start/requirements)
- [Kukui/Krane build guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/build.md)
- [LineageOS 23.2 ARM64-host limitation and porting work](https://github.com/DesktopECHO/ika/blob/main/BuildingOnARM64.md)

## Recommended builder

Use a remote or separate Linux x86-64 machine with:

| Item | Baseline |
| --- | --- |
| Operating system | Ubuntu 24.04 LTS 64-bit |
| CPU | 8 cores recommended; 16 or more preferred |
| RAM | 64 GiB minimum |
| Free storage | 400 GiB minimum on the source/build filesystem |
| Storage type | SSD/NVMe strongly recommended |
| Network | Stable broadband; the initial source checkout is large |

The RAM and disk figures follow the AOSP workstation requirements. A smaller host may be able to perform some incremental tasks, but it is not the documented full-build baseline.

The Lenovo Duet's ARM64 Linux container is not made compatible by installing Ubuntu, Debian, Arch or Gentoo on it: those distributions still run on the same MT8183 ARM64 CPU and the device still has 4 GiB RAM. Do not spend time trying to turn it into an x86-64 machine with QEMU for this full build.

Standard GitHub-hosted runners are also unsuitable for the complete source build: their normal VM images provide much less RAM and only a small amount of local SSD. This repository therefore includes an optional **self-hosted GitHub Actions runner** workflow. It runs the build on your own x86-64 builder while you can launch it from GitHub using the Chromebook.

## Install build dependencies on the Linux x86-64 builder

On Ubuntu 24.04:

```bash
sudo apt-get update
sudo apt-get install -y \
  git git-lfs gnupg flex bison build-essential zip curl rsync \
  zlib1g-dev libc6-dev-i386 x11proto-core-dev libx11-dev \
  lib32z1-dev libgl1-mesa-dev libxml2-utils xsltproc unzip \
  fontconfig python3 python3-pip bc cpio libncurses-dev \
  libssl-dev libelf-dev dwarves device-tree-compiler
```

Install the official [Repo launcher](https://source.android.com/docs/setup/download) and check it with `repo version`. Install GitHub CLI and authenticate the account that can read the private XanaOS repository; run `gh auth setup-git` so Repo can fetch that private project.

## Initialize and prepare LineageOS 23.2

On the x86-64 builder:

```bash
mkdir -p /build/lineage-23.2
cd /build/lineage-23.2
repo init -u https://github.com/LineageOS/android.git -b lineage-23.2 --git-lfs --no-clone-bundle
git clone --branch feat/lineage-kukui-pocketnt https://github.com/Yoyote84/XanaOS.git /opt/XanaOS
bash /opt/XanaOS/scripts/prepare-lineage-tree.sh "$PWD"
repo sync -c -j8
```

The two local manifests install:
- upstream Kukui device sources at `vendor/xana/upstream-kukui`;
- XanaOS PocketNT integration at `vendor/xana/pocketnt`;
- the six additional LineageOS projects used by the upstream Kukui tree.

The upstream device project must stay in its own directory. Its `patches/apply-patches.sh` script links the nested `device/google/kukui` tree into LineageOS and applies the required Android patches. Cloning the whole upstream repository directly into `device/google/kukui` is incorrect.

## Build the Android system

From the LineageOS source root:

```bash
bash vendor/xana/pocketnt/scripts/build-android-system.sh "$PWD"
```

The script:
1. checks that the host is Linux x86-64 with 64 GiB RAM and 400 GiB free;
2. runs the upstream Kukui device-tree link and patch script;
3. downloads and SHA-256 verifies the unmodified PocketNT APK;
4. adds the PocketNT product module without editing the upstream symlinked source file;
5. builds `superimage`, `kukui-keep`, `kukui-keep-emmc`, and `kukui-menu`.

The number of parallel jobs can be set with `JOBS=16` before invoking the script. Otherwise it chooses a conservative value based on available RAM and CPU cores.

## The Android build is not the complete USB image

The Kukui port uses a separate Linux 6.18.28 kernel tree and ordered board-specific patches. Its FIT files and kernel modules must match that exact kernel build. The upstream guide explains those patch dependencies and the four final USB image pieces:
- `kernel.kpart`;
- `android.kpart`;
- `menu.kpart`;
- raw `super.img` (8 GiB).

Only after the Android image and matching kernel FITs have been built can the upstream `bringup/release/build-images.sh` and `pack-zip.sh` create the bootable USB archive. The XanaOS Android build script deliberately stops before claiming this final image is ready.

Follow the pinned [upstream Kukui build guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/build.md) and its [release scripts](https://github.com/alpha-liu-01/android_device_google_kukui/tree/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/bringup/release).

## Launch the build from GitHub

1. On the x86-64 Linux builder, open **Yoyote84/XanaOS → Settings → Actions → Runners → New self-hosted runner**.
2. Select Linux x64 and register the runner with the extra label `xanaos-android-builder`.
3. Keep the LineageOS source tree on persistent storage on that same machine and complete the manifest setup and first `repo sync`.
4. In GitHub Actions, choose **Build Android system (self-hosted x86_64)**, select `Run workflow`, and enter the absolute source-tree path on the runner.

The workflow updates only the XanaOS checkout using its short-lived GitHub Actions token, then invokes the build script. The other LineageOS and upstream Kukui projects must already be synced. The workflow is manual so it cannot unexpectedly consume hours of compute.

A self-hosted runner executes repository workflows on the machine where it is registered: register it only on a trusted machine and do not expose its label to untrusted pull requests.

## If no x86-64 build machine is available yet

Do not try to build the full Android tree on the Duet. The quickest hardware test is to boot the existing upstream LineageOS 23.2 USB release for Krane and install the official PocketNT APK as a normal Android app. See [QUICK-TEST.md](QUICK-TEST.md). That tests PocketNT on the real device without a custom ROM build; it does not preinstall PocketNT into the system image.
