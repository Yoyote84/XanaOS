# Quick PocketNT test without compiling XanaOS

This path uses the existing upstream LineageOS 23.2 USB image for Krane and installs PocketNT as a regular Android app. It is the fastest way to test PocketNT on the real tablet before paying for or setting up a separate x86-64 Android build host.

## Existing Krane image

The upstream author publishes [LineageOS 23.2 v7 for Kukui/Krane](https://github.com/alpha-liu-01/android_device_google_kukui/releases/tag/lineage23-v7). The release notes say it was tested on Lenovo IdeaPad Duet Krane sku176 and sku0. The archive is:

`lineage-23.2-kukui-20261113o.zip`

SHA-256:
`09422400a1a37a6baf6598fe985ca3b55e1a42e8b7a0b06e616b5c8dbba92d26`

This archive is a bootable USB disk image, not a recovery ZIP. Follow the upstream [USB installation instructions](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/install.md). Use a USB stick of at least 16 GiB. Developer mode and USB boot must be enabled. Enabling ChromeOS developer mode erases local data.

**USB boot only for the first test. Do not open the Install to eMMC app or press any installation button.** The USB boot path leaves the internal disk untouched; the installer inside the ROM can replace or repartition it.

## Install the official PocketNT app

After LineageOS has booted from USB and the Android setup is complete:

1. Connect the tablet to Wi-Fi.
2. Open the browser on the tablet and download the unmodified [PocketNT 0.3.1 APK](https://github.com/everettjf/PocketNT/releases/download/v0.3.1/PocketNT-0.3.1.apk).
3. Open the downloaded APK and allow installation from that browser/file manager if Android asks.
4. Launch PocketNT. This is only an application-level test; it is not the XanaOS preinstalled system-app build.

## Critical checks

PocketNT 0.3.1 refuses to start unless the Android kernel reports 4096-byte memory pages. Check this before setting up Windows. One way is to use a trusted Android terminal app such as Termux and run:

```sh
getconf PAGESIZE
```

Required output:

```
4096
```

If it reports another value, stop: this PocketNT version is not compatible with that Android kernel as-is.

Then test PocketNT's own GPU probe. The Krane tree uses Mesa/Panfrost, but that does not prove that the GPU exposes the Vulkan version and features PocketNT needs. Record whether it uses Vulkan successfully or falls back to software rendering. A software fallback can be too slow.

Also check that the tablet has enough free storage before downloading Windows. PocketNT's own setup guide calls for about 14 GiB free and a Windows 11 licence.

## What this test proves (and does not prove)

- It tests the official PocketNT APK on the existing Android 16 build running on the physical Krane tablet.
- It does not build XanaOS, preinstall PocketNT into the system partition, or validate the future custom USB package.
- It does not prove that every Windows ARM64 program works.
- It does not test the eMMC installer.

If PocketNT fails, save the exact startup error and the page-size/Vulkan results before changing the ROM.
