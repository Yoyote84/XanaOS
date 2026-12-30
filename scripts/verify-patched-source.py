#!/usr/bin/env python3
"""Fail the build if the upstream checkout was not transformed into the XanaOS launcher."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("--config", type=Path, default=Path(__file__).resolve().parents[1] / "upstream/versions.json")
    args = parser.parse_args()

    src = args.source.resolve()
    cfg = json.loads(args.config.read_text(encoding="utf-8"))
    manifest = (src / "app/AndroidManifest.xml").read_text(encoding="utf-8")
    updates = (src / "app/src/com/pocketnt/app/Updates.java").read_text(encoding="utf-8")
    main_activity = (src / "app/src/com/pocketnt/app/MainActivity.java").read_text(encoding="utf-8")
    about = (src / "app/src/com/pocketnt/app/About.java").read_text(encoding="utf-8")
    strings = (src / "app/res/values/strings.xml").read_text(encoding="utf-8")
    xanaos_strings = (src / "app/res/values/xanaos_android_apps.xml").read_text(encoding="utf-8")
    android_apps = (src / "app/src/com/pocketnt/app/AndroidAppsActivity.java").read_text(encoding="utf-8")

    required_manifest = [
        'android:screenOrientation="fullSensor"',
        'android:icon="@drawable/xanaos_launcher"',
        'android.intent.action.MAIN',
        'android.intent.category.HOME',
        'android.intent.category.DEFAULT',
        '<queries>',
        '<category android:name="android.intent.category.LAUNCHER" />',
        'android:name=".AndroidAppsActivity"',
        f'android:versionName="{cfg["xanaos_version"]}"',
        f'android:targetSdkVersion="{cfg["android"]["target_sdk"]}"',
    ]
    for item in required_manifest:
        if item not in manifest:
            raise SystemExit(f"Manifeste incomplet : {item}")
    if 'android:screenOrientation="sensorLandscape"' in manifest:
        raise SystemExit("Le verrouillage paysage amont n'a pas été retiré.")
    if 'return p.getInt("lies", 2);' not in main_activity:
        raise SystemExit("XanaOS ne suit pas l'orientation naturelle du téléphone par défaut.")
    if 'private static final String REPO = "Yoyote84/XanaOS";' not in updates:
        raise SystemExit("Le vérificateur de mises à jour ne pointe pas vers XanaOS.")
    if "XanaOS-" not in updates or "PocketNT-" in updates:
        raise SystemExit("Le nom de l'APK téléchargée n'est pas celui de XanaOS.")
    if "https://github.com/Yoyote84/XanaOS" not in about:
        raise SystemExit("La page À propos ne pointe pas vers le dépôt XanaOS.")
    if '<string name="app_name" translatable="false">XanaOS</string>' not in strings:
        raise SystemExit("Le nom d'application Android n'est pas XanaOS.")
    if not (src / "app/res/drawable/xanaos_launcher.xml").is_file():
        raise SystemExit("L'icône XanaOS n'a pas été créée.")
    if '<string name="xanaos_android_apps">Applications Android</string>' not in xanaos_strings:
        raise SystemExit("Les libellés du catalogue Android n'ont pas été ajoutés.")
    if "R.string.xanaos_android_apps" not in main_activity:
        raise SystemExit("Le menu PocketNT ne donne pas accès au catalogue Android.")
    if "queryIntentActivities(launcher, 0)" not in android_apps or "Intent.CATEGORY_LAUNCHER" not in android_apps:
        raise SystemExit("Le catalogue Android ne récupère pas toutes les activités lançables.")
    if "QUERY_ALL_PACKAGES" in manifest:
        raise SystemExit("Le manifeste demande un accès trop large aux applications installées.")

    print("Vérification réussie : HOME, identité, mises à jour et catalogue Android.")


if __name__ == "__main__":
    main()
