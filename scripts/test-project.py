#!/usr/bin/env python3
"""Repository-level checks that keep XanaOS focused on the Galaxy Z Flip6 launcher."""

from __future__ import annotations

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def main() -> None:
    config = json.loads((ROOT / "upstream/versions.json").read_text(encoding="utf-8"))
    assert config["device"]["model"] == "SM-F741B"
    assert config["device"]["abi"] == "arm64-v8a"
    assert config["upstream"]["repository"] == "everettjf/PocketNT"
    assert config["android"]["compile_sdk"] >= config["android"]["target_sdk"]
    assert config["android"]["min_sdk"] == 26
    assert (ROOT / "scripts/apply-pocketnt-patches.py").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidAppsActivity.java").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/XanaosScreenProfile.java").is_file()
    assert (ROOT / "xanaos/app/res/values/xanaos_android_apps.xml").is_file()
    assert (ROOT / "docs/DUAL-SCREEN.md").is_file()
    assert (ROOT / "docs/ANDROID-APPS.md").is_file()
    assert (ROOT / ".github/workflows/build-apk.yml").is_file()
    assert (ROOT / ".github/workflows/upstream-update.yml").is_file()
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    assert "Galaxy Z Flip6" in readme
    assert "application d’accueil par défaut" in readme
    assert "Applications Android" in readme
    assert "Chromebook" not in readme
    assert "LineageOS" not in readme
    for path in (ROOT / ".github/workflows").glob("*.yml"):
        content = path.read_text(encoding="utf-8")
        assert "vendor/xana" not in content
    print("XanaOS project checks passed: Z Flip6 launcher only, upstream tracking and Android SDK policy present.")


if __name__ == "__main__":
    main()
