# Krane device validation checklist

Run these checks while booted from the USB image, before installing anything to eMMC.

## Automated checks

From the LineageOS source root, with the tablet connected and ADB authorized:

```bash
bash vendor/xana/pocketnt/scripts/diagnose-device.sh
```

The script verifies the Android identity, PocketNT package path, memory page size, RAM,
and data partition free space. It exits with an error when the page size is not 4096 bytes,
because PocketNT 0.3.1 refuses to start on other page sizes.

## Identify the board and Android runtime

```bash
adb shell cat /proc/device-tree/model
adb shell cat /proc/device-tree/compatible
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell getconf PAGESIZE
```

Record the exact Krane SKU, panel, Android version, and page size. PocketNT requires 4096-byte
memory pages.

## Confirm the app is preinstalled and launchable

```bash
adb shell pm path com.pocketnt.app
adb shell dumpsys package com.pocketnt.app
```

The package path should be under the system partition. Launch PocketNT manually from the
launcher, grant only the permissions it requests and understands, and do not start Windows
installation until storage is confirmed and a valid Windows 11 license is available.

After launching, inspect:

```bash
adb logcat -d -s PocketNT
```

## Check basic hardware after Android first boot

- [ ] Internal display works at native resolution.
- [ ] Touch input has the correct orientation.
- [ ] Detachable keyboard and trackpad work.
- [ ] Wi-Fi connects and remains connected after suspend/resume.
- [ ] Bluetooth works.
- [ ] Speaker and microphone work.
- [ ] Battery and charging state are reported.
- [ ] Stylus works, where present.

## Check PocketNT

- [ ] Page size is exactly 4096.
- [ ] PocketNT setup completes.
- [ ] Windows desktop starts and remains alive.
- [ ] Vulkan probe reports a usable driver, or software fallback is explicitly recorded.
- [ ] A small Windows ARM64 console application runs.
- [ ] A small Windows ARM64 GUI application opens.
- [ ] Memory pressure, thermal behavior, and suspend/resume are recorded.
- [ ] Logs are saved for every failure.

Do not install to eMMC until the USB boot and all critical device checks have been completed.
