# XanaOS — LineageOS + PocketNT for Lenovo Krane

XanaOS is an experimental Android 16 system integration for the Lenovo IdeaPad Duet Chromebook
(Google **Krane**, MediaTek MT8183).

The target device is ARM64. The build host is separate: this LineageOS 23.2 source tree needs
a Linux **x86-64** build machine. The final ROM remains ARM64 and is intended for the Duet.

> This milestone integrates the official, unmodified PocketNT 0.3.1 APK as a normal Android
> system application. It does not port PocketNT's NT kernel into Linux, replace ChromeOS
> firmware/Depthcharge, or guarantee Windows application compatibility.

## Hardware and upstream projects

- Target: Lenovo IdeaPad Duet Chromebook, Google Krane / MT8183.
- Android base and device support: [LineageOS 23.2 for Kukui/Krane](https://github.com/alpha-liu-01/android_device_google_kukui).
- Pinned Kukui device-tree snapshot: [815516f7](https://github.com/alpha-liu-01/android_device_google_kukui/commit/815516f7deb81f0694cc34e4fd8e836bbd19a5c3).
- Windows compatibility layer: [PocketNT](https://github.com/everettjf/PocketNT).
- Pinned application: [PocketNT 0.3.1 release](https://github.com/everettjf/PocketNT/releases/tag/v0.3.1).

The upstream Kukui project documents tests on Krane sku176 and sku0. Confirm the exact SKU
and panel before installing an image to eMMC.

## Why the Chromebook is not the build host

The Duet is supported as the Android **target**, but its MT8183 is an ARM64 CPU and the
machine has 4 GiB RAM. The current build is LineageOS 23.2 / Android 16; the Android build
toolchain for this branch expects an x86-64 Linux host. The AOSP workstation baseline is
64 GB RAM and 400 GB free disk.

Installing a different ARM64 Linux distribution on the Duet does not change its CPU
architecture or add memory. Emulating x86-64 on this tablet is not a realistic full-ROM
build strategy. Use a separate Linux x86-64 workstation or remote server to compile the
ARM64 ROM. See [docs/BUILD-HOST.md](docs/BUILD-HOST.md).

## What's in this repository

- `Android.bp` and `config.mk`: import the official PocketNT APK as a non-privileged app.
- `manifests/xanaos.xml`: checks out the upstream Kukui source separately from the real
  `device/google/kukui` destination, plus the private XanaOS repo.
- `manifests/kukui.xml`: the six LineageOS dependencies used by the upstream Kukui tree.
- `scripts/bootstrap-build-host.sh`: checks and prepares an Ubuntu x86-64 build server.
- `scripts/check-build-host.sh`: rejects unsuitable build hosts before compiling.
- `scripts/prepare-lineage-tree.sh`: installs both local Repo manifests.
- `scripts/build-android-system.sh`: applies the upstream device patches, adds PocketNT,
  and builds the Android system targets.
- `scripts/integrate-kukui.sh`: makes a local copy of the symlinked device product file
  before adding the PocketNT include, leaving the upstream checkout untouched.
- `scripts/diagnose-device.sh`: checks Android identity, page size, PocketNT package path,
  RAM, and data storage over ADB.
- `docs/`: build-host, quick-test, runtime validation, and compatibility notes.

The APK is downloaded during setup, SHA-256 verified and not committed to source control.

## Build outline

Use a separate Linux x86-64 machine with the memory and free disk space documented in
[BUILD-HOST.md](docs/BUILD-HOST.md). From a terminal on that remote server:

```bash
git clone --branch feat/lineage-kukui-pocketnt https://github.com/Yoyote84/XanaOS.git /opt/XanaOS
mkdir -p /build/lineage-23.2
bash /opt/XanaOS/scripts/bootstrap-build-host.sh /build/lineage-23.2
cd /build/lineage-23.2
repo init -u https://github.com/LineageOS/android.git -b lineage-23.2 --git-lfs --no-clone-bundle
bash /opt/XanaOS/scripts/prepare-lineage-tree.sh "$PWD"
repo sync -c -j8
```

The bootstrap script rejects the Chromebook's ARM64/4GB environment before installing any
packages. On a suitable Ubuntu x86-64 server, it installs build dependencies, GitHub CLI,
and Google's official Repo launcher. Authenticate with `gh auth login` and
`gh auth setup-git` before syncing the private XanaOS project.

From the same LineageOS source root, run:

```bash
bash vendor/xana/pocketnt/scripts/build-android-system.sh "$PWD"
```

That script checks the x86-64 host, runs the upstream
`vendor/xana/upstream-kukui/patches/apply-patches.sh`, fetches the official APK, integrates
it into the product and builds the Android system targets.

## Building the complete USB image

The command above does **not** create a bootable USB image by itself. The Kukui port uses a
separate Linux 6.18.28 kernel tree and ordered board-specific patches. Its FIT files and
kernel modules must come from the same kernel build.

The finished USB image contains `kernel.kpart`, `android.kpart`, `menu.kpart`, and the
8 GiB raw `super.img`. Follow the pinned
[Kukui build guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/build.md)
and [release scripts](https://github.com/alpha-liu-01/android_device_google_kukui/tree/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/bringup/release)
to build the separate kernel/FITs and package the USB archive.

## Launch a build from GitHub

An optional manually triggered workflow is provided for a registered self-hosted Linux
x86-64 runner labelled `xanaos-android-builder`. It can be controlled from the GitHub
Actions page while you use the Chromebook as your client. It requires a prepared persistent
LineageOS source tree on that builder. See [BUILD-HOST.md](docs/BUILD-HOST.md).

## Test PocketNT before compiling a custom ROM

The upstream author has already published a LineageOS 23.2 USB release for Krane. You can
boot that existing image from USB and install PocketNT as a normal app to test page size
and Vulkan before paying for or setting up a build host. This does not preinstall PocketNT
into the system image. See [QUICK-TEST.md](docs/QUICK-TEST.md).

## Important runtime gates

PocketNT 0.3.1 requires **4 KiB memory pages** and refuses to start on another page size.
Its GPU process requires a suitable Vulkan 1.1-or-newer driver. The Krane port uses
Mesa/Panfrost, but the PocketNT GPU probe must be tested on the real device. Software
rendering may be too slow.

The Duet's 4 GiB RAM is a serious constraint when Android and Windows run together.
PocketNT's Windows setup also needs substantial free storage and a Windows 11 licence.
Test from USB first; do not install to eMMC until the USB build is fully validated.

## Development status

- [x] PocketNT APK import and pinned checksum.
- [x] Separate upstream Kukui source checkout and correct device-tree linking workflow.
- [x] Kukui dependency manifest and XanaOS local manifest.
- [x] Safe product integration that does not edit upstream symlink targets.
- [x] Build-host bootstrap, architecture/resource preflight, and Android build wrapper.
- [x] Manual self-hosted builder workflow and mock-based CI validation.
- [ ] Full LineageOS 23.2 Android system build on a qualifying x86-64 host.
- [ ] Separate Linux 6.18.28 kernel/FIT build.
- [ ] Bootable USB image packaging and USB boot on Krane.
- [ ] Verify 4 KiB pages, Vulkan, hardware, thermal behavior, and Windows ARM64 apps.

## Security and licensing

PocketNT is GPL-3.0 with additional terms covering its name and icon. XanaOS downloads the
official unmodified APK and does not rename, rebrand, or modify it.

PocketNT's documentation warns that Windows security boundaries are not fully enforced
inside its compatibility environment. The upstream Krane ROM currently documents SELinux
as permissive. Treat this as experimental software, not a hardened daily-use system.
