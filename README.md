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
- Windows compatibility layer: [PocketNT](https://github.com/everettjf/PocketNT).
- Pinned application: [PocketNT 0.3.1 release](https://github.com/everettjf/PocketNT/releases/tag/v0.3.1).

The upstream Kukui LineageOS project documents tested Krane sku176 and sku0 devices and a
USB-first installation path. Confirm your exact board/SKU and panel before installing an
image to eMMC.

## What's in this repository

- `Android.bp`: imports the official PocketNT APK as a prebuilt Android app.
- `config.mk`: adds that app to the product package list.
- `manifests/xanaos.xml`: Repo manifest for the Kukui device tree, its documented
  dependencies, and this XanaOS integration.
- `scripts/fetch-pocketnt-apk.sh`: downloads the pinned upstream APK and verifies SHA-256.
- `scripts/integrate-kukui.sh`: adds one idempotent product include to the Kukui
  `device.mk`.
- `docs/`: build notes, limitations, and device validation.

The APK is downloaded during setup rather than committed to this repository. It stays
unaltered and retains the upstream package name, signature, and icon.

## Build outline

Use a Linux x86-64 build host with the disk space and RAM required by an Android/LineageOS
source build. The Chromebook itself is the test target, not the recommended build host.

1. Initialize the LineageOS 23.2 source tree using the upstream Kukui build instructions.
2. Clone this XanaOS branch so you can install its local Repo manifest:

   ```bash
   git clone --branch feat/lineage-kukui-pocketnt https://github.com/Yoyote84/XanaOS.git /tmp/XanaOS
   mkdir -p .repo/local_manifests
   cp /tmp/XanaOS/manifests/xanaos.xml .repo/local_manifests/xanaos.xml
   ```

   The XanaOS repository is private; authenticate Git for the build host before cloning
   and syncing it.

3. Run `repo sync`.
4. Fetch and verify the APK:

   ```bash
   cd vendor/xana/pocketnt
   bash scripts/fetch-pocketnt-apk.sh
   cd -
   ```

5. Add the product include to the checked-out Kukui device tree:

   ```bash
   bash ./vendor/xana/pocketnt/scripts/integrate-kukui.sh "$PWD"
   ```

6. Build using the Kukui target documented by the upstream device tree:

   ```bash
   source build/envsetup.sh
   lunch lineage_kukui-trunk_staging-userdebug
   m superimage kukui-keep kukui-keep-emmc kukui-menu
   ```

Follow the upstream Kukui repository's current build and USB-image packaging instructions;
the commands above are a starting sequence, not a claim that this integration has already
passed a complete ROM build.

## Important compatibility gates

PocketNT 0.3.1 checks for **4 KiB memory pages** and refuses to start if the host page size
is different. Confirm with `adb shell getconf PAGESIZE` on the actual device.

PocketNT's Vulkan GPU process needs a suitable Vulkan 1.1-or-newer driver. The Krane
LineageOS tree uses Mesa/Panfrost, but the PocketNT probe must be run on the real device.
If the probe fails, PocketNT has a software-rendering path; performance may be poor.

The Duet's 4 GB RAM is a serious constraint when Android and Windows run together. Windows
installation also needs substantial free storage. Test from USB first, with no eMMC install.

## Development status

- [x] Repository bootstrap and integration branch.
- [x] APK import module and checksum-pinned download script.
- [x] Kukui product integration helper and Repo manifest.
- [ ] Build the ROM on a Linux x86-64 host.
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
not a hardened daily-use system.
