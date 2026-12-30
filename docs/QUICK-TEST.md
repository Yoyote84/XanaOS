# Free Krane + PocketNT compatibility test (no Android build host)

This is the zero-cost path to test the real Lenovo Duet before compiling a custom XanaOS ROM.
It uses the already-built upstream LineageOS 23.2 / Android 16 image. It does **not** build
XanaOS and it does **not** install anything on the internal eMMC.

## Verified upstream release

GitHub's latest release for the upstream Kukui/Krane project is **LineageOS 23.2 v7**,
published 14 November 2026. Its author says it was tested on Lenovo IdeaPad Duet Krane
sku176 and sku0.

- [Release page and download](https://github.com/alpha-liu-01/android_device_google_kukui/releases/tag/lineage23-v7)
- File: `lineage-23.2-kukui-20261113o.zip`
- Download size: 1,116,320,185 bytes (about 1.04 GiB)
- SHA-256: `09422400a1a37a6baf6598fe985ca3b55e1a42e8b7a0b06e616b5c8dbba92d26`
- [Upstream USB installation guide](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/install.md)

The ZIP contains a bootable GPT disk image, not a recovery ZIP or an ADB sideload package.
The expanded image is about 10.9 GiB. Use a USB flash drive of at least 16 GB; 32 GB is a
more comfortable choice.

## Write the USB stick using the Galaxy Z Flip6

The Z Flip6 can write the USB stick so a separate computer is not needed. Samsung documents
USB-C flash drives and USB-A drives connected through a USB-C OTG adapter. EtchDroid is a
free, open-source Android image writer that needs no root. Its documented supported media
includes USB flash drives (not USB docks or external SSDs).

1. On the Z Flip6, download the release ZIP above. Keep the SHA-256 value shown here for
   verification.
2. In Samsung **My Files**, open Downloads, tap the ZIP, and choose **Extract**. Select the
   extracted `.img` disk image. Make sure the phone has at least 13 GB free before
   extracting; the ZIP and the expanded image coexist temporarily.
3. Install [EtchDroid from F-Droid](https://f-droid.org/packages/eu.depau.etchdroid/).
   The [EtchDroid documentation](https://etchdroid.app/) describes it as a free, open-source
   writer for USB flash drives, without root.
4. Connect a USB flash drive (not an external SSD) to the Z Flip6 using USB-C directly or
   a USB-C OTG adapter. In EtchDroid choose **Write raw image or ISO**, select the extracted
   Kukui `.img`, then select the USB flash drive.
5. Check the drive name and capacity carefully. Writing erases the entire USB stick. Start
   the write and wait for EtchDroid to report completion before disconnecting it.

EtchDroid documents support for modern Linux OS disk images and raw USB writing, but the
Kukui release does not name EtchDroid as its official writer. If EtchDroid refuses the image,
do not force it: use the upstream Rufus/BalenaEtcher procedure on a computer instead.

Optional SHA-256 verification before writing (Termux on the Z Flip6):

```sh
pkg install coreutils
cd /storage/emulated/0/Download
sha256sum lineage-23.2-kukui-20261113o.zip
```

The result must exactly match the SHA-256 above.

## Boot the Duet from USB — do not install to eMMC

The upstream port uses the factory ChromeOS depthcharge boot firmware; it does not ask you to
flash UEFI. USB boot requires ChromeOS Developer Mode and the USB-boot flag.

- If the Lenovo already shows the white **OS verification is OFF** developer screen, insert
  the USB and press **Ctrl+U**.
- If the device is still on the ordinary recovery screen, do **not** assume USB boot is
  enabled. On standard ChromeOS hardware, Ctrl+D from recovery begins the Developer Mode
  transition; this performs a Mode Transition Wipe and erases the ChromeOS stateful data.
  Stop before doing that if there is anything on the internal storage that must be preserved.
  The USB boot flag may also need to be enabled from a working Developer Mode shell using
  `crossystem dev_boot_usb=1`.

Because this Duet has previously been used with another Linux system and is currently known
to have shown a ChromeOS recovery screen, do not press Ctrl+D or accept any internal install
until its current boot state and any data you need to keep have been checked.

When the developer screen offers USB boot, press **Ctrl+U**. The first boot starts Android's
setup wizard. Connect Wi-Fi and complete the setup. The upstream release has separate FIT
entries for Krane sku176 and sku0; depthcharge selects the board configuration.

**Important: keep this as a USB-only test. Do not open the “Install to eMMC” application.
Do not press Android only, Android and Linux, or Update system.** The USB boot itself is the
non-destructive test; the eMMC installer can replace or repartition the internal storage.

## Install and test the official PocketNT APK

After Android 16 has booted from USB:

1. Open the Android browser and download the official
   [PocketNT 0.3.1 APK](https://github.com/everettjf/PocketNT/releases/download/v0.3.1/PocketNT-0.3.1.apk). The
   expected SHA-256, also checked by this repository's fetch script, is:

   `28aeab8a30e9c9ba6a70acf99d901b37c48753729af05cb7f104d1a99f62ce23`.
2. Open the downloaded APK. Permit that browser to install apps when Android asks.
3. Start PocketNT and record the first compatibility result. The application is installed
   as a normal user app for this test; it is not preinstalled in the system partition.

PocketNT requires Android 10 or later, ARM64, 4 KiB memory pages and about 14 GB of free
storage to download and install Windows. It also requires a valid Windows 11 licence.

### Important limitation: USB userdata is too small for Windows setup

The published v7 disk image has a **2.4 GiB userdata partition**, and the upstream install
guide explicitly says it is not expanded to fill a larger USB stick when the disk image is
written directly. That is enough to boot Android and test APK installation/launch, but it is
not the 14 GB free space PocketNT asks for to install Windows.

The upstream source also has a separate `bringup/release/flash-usb.sh` writer which can give
the userdata partition the remaining space on a 32–256 GB USB drive. However, it expects the
separate `images/` directory (`MANIFEST`, three FIT files and `super.img`), not the single
prebuilt disk-image ZIP linked above. This guide does not pretend that those build outputs are
inside the public release ZIP. Do not manually repartition the USB or internal eMMC during
this initial test.

So the free test below confirms Android boot, PocketNT app launch, page-size compatibility
and the GPU/software-rendering path. It does **not** yet complete the Windows download.

## What to check and report

- Does Android reach the launcher and connect to Wi-Fi?
- Does PocketNT install and open?
- Does PocketNT report an unsupported memory page size? It requires 4096-byte pages; 16 KB
  pages cannot run Windows.
- Does its graphics log identify the Mali-G72 driver, or does it fall back to software
  rendering?
- Does the app stay open, or does Android close it under memory pressure?

The Krane maintainer's Vulkan notes identify the Mali-G72 / Panfrost driver as Vulkan
**1.0.328**, while PocketNT's GPU backend is written for Vulkan 1.1. Therefore GPU
acceleration is not guaranteed on this release. PocketNT can use a software-rendering path
when the GPU is unsuitable, but it may be slow. See the upstream
[Vulkan notes](https://github.com/alpha-liu-01/android_device_google_kukui/blob/815516f7deb81f0694cc34e4fd8e836bbd19a5c3/docs/vulkan.md)
and [PocketNT architecture notes](https://github.com/everettjf/PocketNT/blob/main/docs/architecture.md).

## What this free test proves

- The existing prebuilt Android 16 image boots on the physical Krane board.
- The official PocketNT APK can be installed and launched under that Android build.
- The real kernel's page size and graphics fallback can be observed.

It does not build XanaOS, install PocketNT into the system image, install Windows, certify
every Windows ARM64 program, or test the eMMC installer. Keep the internal storage untouched
until the USB test has passed and its current contents have been accounted for.
