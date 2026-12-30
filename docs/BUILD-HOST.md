# Prepare a LineageOS build tree

## Host requirements

Use a Linux x86-64 build machine, not the Lenovo Duet itself. A full Android source
checkout and build needs substantial RAM, CPU, and several hundred gigabytes of free
storage. GitHub-hosted CI is currently used only for source/integration checks, not for a
full ROM compile.

## Prepare the source tree

Initialize the LineageOS 23.2 source tree using the current upstream Kukui build guide.
Clone XanaOS using an authenticated GitHub account because the repository is private.

From the LineageOS source root, install the XanaOS local manifest:

```bash
bash /path/to/XanaOS/scripts/prepare-lineage-tree.sh "$PWD"
```

Then sync all projects:

```bash
repo sync
```

After synchronization, Repo checks out XanaOS at `vendor/xana/pocketnt`. Stay in the
LineageOS source root and fetch the APK, then include its product fragment:

```bash
bash vendor/xana/pocketnt/scripts/fetch-pocketnt-apk.sh
bash vendor/xana/pocketnt/scripts/integrate-kukui.sh "$PWD"
```

## Build is more than `m superimage`

The upstream Kukui port documents a separate Linux 6.18.28 kernel/FIT build. A LineageOS
`super.img` alone is not the bootable USB disk image. The full release packaging also
requires the matching USB/eMMC kernel FITs, boot menu FIT, GRUB, and an 8 GiB raw
`super.img`.

First build the Android system components from the source root:

```bash
source build/envsetup.sh
lunch lineage_kukui-trunk_staging-userdebug
m superimage kukui-keep kukui-keep-emmc kukui-menu
```

Then complete the separate kernel/FIT build and image assembly exactly as described in the
upstream [Kukui build guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/main/docs/build.md)
and [release packaging scripts](https://github.com/alpha-liu-01/android_device_google_kukui/tree/main/bringup/release).
Do not mix kernel modules or FIT images from different kernel builds.

## First boot and device checks

Create the USB image using the upstream `bringup/release/pack-zip.sh` and
`flash-usb.sh` process. Boot via the ChromeOS developer-mode USB path. Do not select
Android-only installation to eMMC until the USB image has been validated.

After Android boots and ADB is authorized:

```bash
bash vendor/xana/pocketnt/scripts/diagnose-device.sh
```

The diagnostic script checks the Android build, 4 KiB page size, PocketNT package path,
RAM, and free data storage. It does not claim that the Vulkan GPU probe or Windows
applications work; those still require interactive tests on the physical Chromebook.
