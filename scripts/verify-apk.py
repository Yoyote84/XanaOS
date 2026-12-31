#!/usr/bin/env python3
"""Verify the built package name and Android HOME intent filter with Android build-tools."""

from __future__ import annotations

import argparse
import subprocess
from pathlib import Path


def run(command: list[str]) -> str:
    return subprocess.check_output(command, text=True, stderr=subprocess.STDOUT)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--aapt", required=True, help="Path to Android build-tools aapt")
    args = parser.parse_args()

    apk = args.apk.resolve()
    aapt = args.aapt
    badging = run([aapt, "dump", "badging", str(apk)])
    if "package: name='com.xanaos.launcher'" not in badging:
        raise SystemExit("Le package Android n'est pas com.xanaos.launcher.")
    if "application-label:'XanaOS'" not in badging:
        raise SystemExit("Le nom affiché de l'application n'est pas XanaOS.")

    xml = run([aapt, "dump", "xmltree", str(apk), "AndroidManifest.xml"])
    for required in ("android.intent.action.MAIN", "android.intent.category.HOME", "android.intent.category.DEFAULT"):
        if required not in xml:
            raise SystemExit(f"Filtre Android absent : {required}")
    if "android.permission.VIBRATE" not in xml:
        raise SystemExit("Permission Android absente : VIBRATE")
    if "android.permission.REQUEST_INSTALL_PACKAGES" not in xml:
        raise SystemExit("Permission Android absente : REQUEST_INSTALL_PACKAGES")
    if ".UpdateInstallReceiver" not in xml:
        raise SystemExit("Relais PackageInstaller absent de l’APK.")
    for component in (".AndroidAppsActivity", ".GamepadDiagnosticsActivity"):
        if component not in xml:
            raise SystemExit(f"Activité XanaOS absente de l'APK : {component}")
    print("APK vérifiée : XanaOS HOME, catalogue Android et diagnostic manettes présents.")


if __name__ == "__main__":
    main()
