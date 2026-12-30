# Krane device validation checklist

Run these checks while booted from the USB image, before installing anything to eMMC.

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
adb shell monkey -p com.pocketnt.app 1
adb logcat -d -s PocketNT
```

Expected package path should be under the system partition. Complete PocketNT's own Windows
setup only after confirming sufficient free storage and a valid Windows 11 license.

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
