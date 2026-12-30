# PocketNT integration notes

## What this milestone does

This repository imports the official, unmodified PocketNT 0.3.1 APK into the Kukui
LineageOS product as a normal system application. It does not turn PocketNT into a Linux
kernel, init, bootloader, or firmware component.

The application contains its ARM64 native libraries. At runtime its Java code starts
`libpocketnt.so` as a child process from the app's native library directory. The NT kernel
is therefore still a user-mode process hosted by Android.

## Android build integration

- `Android.bp` defines an `android_app_import` module named `PocketNT`.
- `presigned: true` retains the upstream APK signature; do not re-sign it.
- `config.mk` adds the module to `PRODUCT_PACKAGES`.
- `scripts/integrate-kukui.sh` includes that product fragment from
  `device/google/kukui/device.mk`.

The application is deliberately not marked `privileged`. This first milestone does not
grant extra Android privileges or bypass Android's permission model. The user may still
need to grant Android's all-files-access permission from Settings where PocketNT asks for it.

## Runtime gates to test

### Memory page size

PocketNT checks `Os.sysconf(_SC_PAGESIZE)` and refuses to start unless it is 4096 bytes.
Run on the actual Chromebook:

```bash
adb shell getconf PAGESIZE
```

Expected result: `4096`. A ROM that reports 16384 is not compatible with this PocketNT
build without a deeper port.

### GPU / Vulkan

PocketNT's `pntgpu` process is built against the Android API 33 NDK interfaces and probes
the device's Vulkan implementation. Its code requires at least Vulkan 1.1. The Krane
LineageOS build uses Mesa/Panfrost, but a working Mesa OpenGL stack does not prove that the
Vulkan driver exposes the features PocketNT needs.

After first launch, inspect the app log:

```bash
adb logcat -d -s PocketNT
```

A successful probe reports the GPU and Vulkan version. If the driver is absent, too old, or
lacks required capabilities, PocketNT may use its software rendering path. That fallback
can be too slow for demanding software.

### Memory and storage

The Lenovo Duet's 4 GB RAM is constrained. Android, the PocketNT host, Windows services,
and a Windows application all compete for the same memory. Measure real idle and peak use
before claiming application compatibility.

PocketNT's installation guide also requires about 14 GB free storage and a Windows 11
license. Confirm available eMMC/USB space before downloading Windows.

### Security

PocketNT's own README explains that Windows security boundaries are not fully enforced
inside its compatibility environment. Run trusted Windows software only.

The upstream Krane ROM describes SELinux as permissive. This is a material security
limitation and must remain visible in any XanaOS release notes. Do not describe this
experimental image as hardened or production-ready.

## Licensing

PocketNT is GPL-3.0 with additional terms for its name and icon. XanaOS downloads the
unaltered release APK directly from the official upstream release, verifies its SHA-256,
and preserves its package identity, signature, name, and icon. No PocketNT source or binary
is modified by this integration.
