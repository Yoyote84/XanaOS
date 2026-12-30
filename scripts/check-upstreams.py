#!/usr/bin/env python3
"""Check PocketNT releases and stable Android SDK platforms; update pins and open a PR."""

from __future__ import annotations

import json
import os
import re
import urllib.request
import xml.etree.ElementTree as ET
from datetime import date
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "upstream/versions.json"
CHANGELOG = ROOT / "CHANGELOG.md"
USER_AGENT = "XanaOS-upstream-monitor"


def get(url: str) -> bytes:
    headers = {"User-Agent": USER_AGENT, "Accept": "application/vnd.github+json"}
    token = os.environ.get("GITHUB_TOKEN")
    if token and "api.github.com" in url:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def latest_pocketnt(repo: str) -> tuple[str, str]:
    release = json.loads(get(f"https://api.github.com/repos/{repo}/releases/latest"))
    if release.get("draft") or release.get("prerelease"):
        raise RuntimeError("La release PocketNT trouvée n'est pas stable.")
    tag = release.get("tag_name", "")
    if not re.fullmatch(r"v\d+\.\d+\.\d+", tag):
        raise RuntimeError(f"Tag PocketNT inattendu : {tag}")
    commit = json.loads(get(f"https://api.github.com/repos/{repo}/commits/{tag}"))["sha"]
    return tag, commit


def latest_stable_android_api() -> int:
    xml = get("https://dl.google.com/android/repository/repository2-1.xml")
    root = ET.fromstring(xml)
    found: list[int] = []
    for package in root.iter():
        if not package.tag.endswith("remotePackage"):
            continue
        path = package.attrib.get("path", "")
        match = re.fullmatch(r"platforms;android-(\d+)", path)
        if not match:
            continue
        # channel-0 is the stable SDK channel. Inspect descendants: the
        # channelRef can be nested below package metadata, not necessarily
        # be a direct child of remotePackage.
        channels = [
            node.attrib.get("ref", "")
            for node in package.iter()
            if node.tag.endswith("channelRef")
        ]
        if "channel-0" not in channels:
            continue
        found.append(int(match.group(1)))
    if not found:
        raise RuntimeError("Aucune plateforme Android stable n'a été détectée dans le dépôt SDK.")
    return max(found)


def bump_patch(version: str) -> str:
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version)
    if not match:
        raise RuntimeError(f"Version XanaOS incorrecte : {version}")
    major, minor, patch = (int(part) for part in match.groups())
    return f"{major}.{minor}.{patch + 1}"


def main() -> None:
    data = json.loads(CONFIG.read_text(encoding="utf-8"))
    old_upstream = data["upstream"].copy()
    old_android = data["android"]["compile_sdk"]

    tag, commit = latest_pocketnt(data["upstream"]["repository"])
    sdk = latest_stable_android_api()
    changes: list[str] = []

    if tag != old_upstream["tag"] or commit != old_upstream["commit"]:
        data["upstream"]["tag"] = tag
        data["upstream"]["commit"] = commit
        changes.append(f"Source PocketNT : {old_upstream['tag']} → {tag}")

    if sdk > old_android:
        data["android"]["compile_sdk"] = sdk
        changes.append(f"SDK Android stable de compilation : API {old_android} → API {sdk}")
    elif sdk < old_android:
        raise RuntimeError(f"Le dépôt SDK Android annonce API {sdk}, inférieur au pin {old_android}; aucune régression automatique.")

    if not changes:
        print("Aucune mise à jour amont : les pins XanaOS sont déjà à jour.")
        output = os.environ.get("GITHUB_OUTPUT")
        if output:
            with open(output, "a", encoding="utf-8") as stream:
                stream.write("changed=false\\n")
        return

    old_version = data["xanaos_version"]
    data["xanaos_version"] = bump_patch(old_version)
    CONFIG.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    note = "\n".join(f"- {item}" for item in changes)
    previous = CHANGELOG.read_text(encoding="utf-8") if CHANGELOG.exists() else "# Historique XanaOS\n"
    section = f"\n## {data['xanaos_version']} — {date.today().isoformat()}\n\n{note}\n"
    CHANGELOG.write_text(previous.replace("# Historique XanaOS", "# Historique XanaOS" + section, 1), encoding="utf-8")
    print(f"XanaOS {old_version} → {data['xanaos_version']}")
    print(note)
    print(f"Android target SDK conservé à {data['android']['target_sdk']} : validation explicite requise avant de l'augmenter.")
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as stream:
            stream.write("changed=true\\n")


if __name__ == "__main__":
    main()
