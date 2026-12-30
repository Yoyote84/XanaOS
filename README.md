# XanaOS — LineageOS + PocketNT for Lenovo Krane

XanaOS is an experimental Android system integration for the Lenovo IdeaPad Duet Chromebook
(Google **Krane**, MediaTek MT8183).

The first target is a reproducible LineageOS 23.2 / Android 16 build with the **unaltered
upstream PocketNT 0.3.1 APK preinstalled as a normal system application**.

> This milestone integrates the Android application. It does **not** port PocketNT's NT
> kernel into the Linux kernel, does not replace ChromeOS firmware/Depthcharge, and does not
> claim that Windows programs already work on Krane. Hardware validation is still required.

## Hardware and upstream projects

- Target: Lenovo IdeaPad Duet Chromebook, Google Krane (MT8183).
- Android base and device support: [LineageOS 23.2 for Kukui/Krane](https://github.com/alpha-liu-01/android_device_google_kukui).
- Pinned Kukui device-tree snapshot: [815516f7](https://github.com/alpha-liu-01/android_device_google_kukui/commit/815516f7deb81f0694cc34e4fd8e836bbd19a5c3).
- Windows compatibility layer: [PocketNT](https://github.com/everettjf/PocketNT).
- Pinned application: [PocketNT 0.3.1 release](https://github.com/everettjf/PocketNT/releases/tag/v0.3.1).

The upstream Kukui LineageOS project documents tested Krane sku176 and sku0 devices and a
USB-first installation path. Confirm your exact board/SKU and panel before installing an
image to eMMC.

## What's in this repository

- `Android.bp`: imports the official PocketNT APK as a prebuilt Android app.
- `config.mk`: adds that app to the product package list.
- `manifests/xanaos.xml`: Repo manifest for the pinned Kukui device tree, its documented
  dependencies, and this XanaOS integration.
- `scripts/fetch-pocketnt-apk.sh`: downloads the pinned upstream APK and verifies SHA-256.
- `scripts/prepare-lineage-tree.sh`: installs the XanaOS local manifest into an initialized
  LineageOS source tree.
- `scripts/integrate-kukui.sh`: adds one idempotent product include to the Kukui
  `device.mk`.
- `scripts/diagnose-device.sh`: checks the real Android device's page size, app package,
  RAM, and data storage over ADB.
- `docs/`: build notes, limitations, and device validation.

The APK is downloaded during setup rather than committed to this repository. It stays
unaltered and retains the upstream package name, signature, and icon.

## Build outline

A full LineageOS build needs a Linux x86-64 build host with substantial CPU, RAM, and several
hundred gigabytes of free storage. The Duet is the test device, not the recommended build
host. GitHub Actions currently validates the integration; it does not compile a full ROM.

1. Initialize the LineageOS 23.2 source tree using the upstream Kukui build instructions.
2. Clone this private XanaOS repository on the build host and install its local manifest:

   ```bash
   git clone --branch feat/lineage-kukui-pocketnt https://github.com/Yoyote84/XanaOS.git /tmp/XanaOS
   bash /tmp/XanaOS/scripts/prepare-lineage-tree.sh "$PWD"
   ```

   Authenticate Git access to the private repository before running `repo sync`.

3. Synchronize the source:

   ```bash
   repo sync
   ```

4. From the **LineageOS source root**, fetch the official APK and attach it to the Kukui
   product. Do not change directory before running these commands:

   ```bash
   bash vendor/xana/pocketnt/scripts/fetch-pocketnt-apk.sh
   bash vendor/xana/pocketnt/scripts/integrate-kukui.sh "$PWD"
   ```

5. Still from the source root, build the Android system components:

   ```bash
   source build/envsetup.sh
   lunch lineage_kukui-trunk_staging-userdebug
   m superimage kukui-keep kukui-keep-emmc kukui-menu
   ```

**Important:** this does not produce the finished bootable USB disk image by itself. The
upstream Kukui port also requires a separately built Linux 6.18.28 kernel and matching USB,
eMMC, and menu FIT images, then the release packaging scripts. Follow
[`docs/BUILD-HOST.md`](docs/BUILD-HOST.md), the upstream
[Kukui build guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/main/docs/build.md),
and its [release scripts](https://github.com/alpha-liu-01/android_device_google_kukui/tree/main/bringup/release).
Do not mix kernel modules or FIT images from different kernel builds.

## Important compatibility gates

PocketNT 0.3.1 checks for **4 KiB memory pages** and refuses to start if the host page size
is different. After first USB boot, run:

```bash
bash vendor/xana/pocketnt/scripts/diagnose-device.sh
```

PocketNT's Vulkan GPU process needs a suitable Vulkan 1.1-or-newer driver. The Krane
LineageOS tree uses Mesa/Panfrost, but the PocketNT probe must be run on the real device.
If the probe fails, PocketNT has a software-rendering path; performance may be poor.

The Duet's 4 GB RAM is a serious constraint when Android and Windows run together. Windows
installation also needs substantial free storage. Test from USB first, with no eMMC install.

## Development status

- [x] Repository bootstrap and integration branch.
- [x] APK import module and checksum-pinned download script.
- [x] Kukui product integration helper and Repo manifest.
- [x] LineageOS tree-preparation helper and ADB device diagnostics.
- [x] CI validation of scripts, manifest, APK checksum/contents, and product integration idempotence.
- [ ] Build the ROM and matching kernel FIT images on a Linux x86-64 host.
- [ ] Package the bootable USB image.
- [ ] Boot the image from USB on Krane.
- [ ] Verify page size, app launch, Vulkan probe, touch, keyboard, Wi-Fi, sound, and memory use.
- [ ] Test a small Windows ARM64 program.
- [ ] Consider deeper native integration only after the APK-based milestone is proven.

## Security and licensing

PocketNT is GPL-3.0 with additional terms covering its name and icon. XanaOS fetches the
official unmodified APK; it does not rename, rebrand, or modify PocketNT.

PocketNT's own documentation warns that Windows security boundaries are not fully enforced
inside its compatibility environment. Run only trusted Windows software. The upstream
Krane image currently documents SELinux as permissive; treat this as an experimental build,
not a hardened or production-ready system.
