#!/usr/bin/env python3
"""Apply the XanaOS identity and foldable-launcher changes to a pinned PocketNT checkout."""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path


APP_ID = "com.xanaos.launcher"


def require_replace(text: str, old: str, new: str, label: str) -> str:
    """Apply one replacement, or accept a source already patched by XanaOS."""
    if old in text:
        # If the replacement intentionally contains the old block (for example,
        # when adding a method next to an existing one), recognize the completed
        # replacement before trying to apply it again.
        if old in new and new and new in text:
            return text
        return text.replace(old, new, 1)
    if new and new in text:
        return text
    raise SystemExit(f"Patch impossible : motif absent ({label})")


def remove_if_present(text: str, block: str) -> str:
    """Remove an upstream-only block; absence means a previous pass removed it."""
    return text.replace(block, "", 1) if block in text else text


def patch_build_asset_loop(build_text: str) -> str:
    """Add the XanaOS Win32 helper while preserving PocketNT's complete DLL asset set."""
    lines = build_text.splitlines(keepends=True)
    matches: list[tuple[int, str, str, bool]] = []
    prefix = "for f in pntshell.exe "
    suffix = "{,64,32}.dll; do"
    for index, line in enumerate(lines):
        body = line.rstrip(chr(13) + chr(10))
        if not body.startswith(prefix) or not body.endswith(suffix):
            continue
        remainder = body[len(prefix):-len(suffix)]
        has_helper = remainder.startswith("xanaosandroid.exe ")
        if has_helper:
            remainder = remainder[len("xanaosandroid.exe "):]
        if not remainder.startswith("pnt{") or not remainder.endswith("}"):
            continue
        dll_names = remainder[len("pnt{"):-1]
        if not dll_names or any(not name for name in dll_names.split(",")):
            continue
        matches.append((index, line, dll_names, has_helper))

    if len(matches) != 1:
        raise SystemExit("Patch impossible : boucle d'assets PocketNT absente ou ambiguë.")
    index, original, dll_names, has_helper = matches[0]
    dll_families = set(dll_names.split(","))
    if "video" not in dll_families:
        raise SystemExit("PocketNT doit empaqueter les DLL vidéo pntvideo.dll, pntvideo64.dll et pntvideo32.dll.")
    required_drivers = {"camera", "mf", "devenum", "capture"}
    missing_drivers = sorted(required_drivers - dll_families)
    if missing_drivers:
        raise SystemExit(
            "PocketNT doit empaqueter les pilotes caméra/capture : " + ", ".join(missing_drivers)
        )
    if has_helper:
        return build_text

    body = original.rstrip(chr(13) + chr(10))
    newline = original[len(body):]
    lines[index] = prefix + "xanaosandroid.exe " + body[len(prefix):] + newline
    return "".join(lines)


def patch_build_app_label(build_text: str) -> str:
    """Keep the custom XanaOS package label when PocketNT prepares a dev build."""
    old = r"\1PocketNT dev/"
    new = r"\1XanaOS/"
    old_count = build_text.count(old)
    new_count = build_text.count(new)
    if old_count == 1 and new_count == 0:
        return build_text.replace(old, new, 1)
    if old_count == 0 and new_count == 1:
        return build_text
    raise SystemExit(
        "Patch impossible : le remplacement du nom d'application PocketNT dev est absent ou ambigu."
    )


def patch_panel_view_detach(panel_text: str) -> str:
    """Normalize PocketNT's detach hook and persist XanaOS viewport state exactly once."""
    method_pattern = re.compile(
        r"(?ms)^    @Override\n    protected void onDetachedFromWindow\(\) \{.*?^    \}"
    )
    methods = list(method_pattern.finditer(panel_text))
    if not methods:
        raise SystemExit("Patch impossible : onDetachedFromWindow() absent de PanelView.")
    for match in methods:
        body = match.group(0)
        if "getViewTreeObserver().removeOnPreDrawListener(awaits);" not in body or "super.onDetachedFromWindow();" not in body:
            raise SystemExit("Patch impossible : contenu inattendu dans onDetachedFromWindow().")
    patched_method = """    @Override
    protected void onDetachedFromWindow() {
        saveViewport();
        getViewTreeObserver().removeOnPreDrawListener(awaits);  // the window goes on with something else
        super.onDetachedFromWindow();
    }"""
    # Rewrite all original matches in one regex pass. Editing from saved offsets
    # after replacing the first match shifts the offsets of later duplicates.
    canonical_written = False

    def normalize_method(match: re.Match[str]) -> str:
        nonlocal canonical_written
        if canonical_written:
            return ""
        canonical_written = True
        return patched_method

    panel_text = method_pattern.sub(normalize_method, panel_text)
    if len(list(method_pattern.finditer(panel_text))) != 1:
        raise SystemExit("PanelView doit conserver exactement un onDetachedFromWindow().")
    return panel_text

def version_code(version: str) -> int:
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version)
    if not match:
        raise SystemExit(f"Version XanaOS invalide : {version}")
    major, minor, patch = (int(value) for value in match.groups())
    if minor > 999 or patch > 999:
        raise SystemExit("Les composants minor et patch doivent être inférieurs ou égaux à 999.")
    code = major * 1_000_000 + minor * 1_000 + patch + 1
    if code > 2_100_000_000:
        raise SystemExit("versionCode Android trop grand.")
    return code


def patch_manifest(source: Path, config: dict) -> None:
    path = source / "app/AndroidManifest.xml"
    text = path.read_text(encoding="utf-8")
    text = re.sub(r'android:versionCode="\d+"', f'android:versionCode="{version_code(config["xanaos_version"])}"', text, count=1)
    text = re.sub(r'android:versionName="[^"]+"', f'android:versionName="{config["xanaos_version"]}"', text, count=1)
    text = re.sub(r'android:targetSdkVersion="\d+"', f'android:targetSdkVersion="{config["android"]["target_sdk"]}"', text, count=1)
    text = require_replace(text, 'android:icon="@drawable/ic_launcher"', 'android:icon="@drawable/xanaos_launcher"', "icône d'application")
    text = require_replace(text, 'android:screenOrientation="sensorLandscape"', 'android:screenOrientation="fullSensor"', "orientation du launcher")
    launcher = '<category android:name="android.intent.category.LAUNCHER" />'
    if 'android.intent.category.HOME' not in text:
        text = require_replace(
            text,
            launcher,
            launcher + '\n                <category android:name="android.intent.category.HOME" />\n                <category android:name="android.intent.category.DEFAULT" />',
            "filtre HOME",
        )
    if 'android.intent.action.MAIN' not in text or 'android.intent.category.HOME' not in text:
        raise SystemExit("Le manifeste ne déclare pas correctement l'activité d'accueil.")

    if "android.permission.VIBRATE" not in text:
        text = text.replace(
            "    <application",
            '    <uses-permission android:name="android.permission.VIBRATE" />\n\n    <application',
            1,
        )
    if "android.permission.REQUEST_INSTALL_PACKAGES" not in text:
        text = text.replace(
            "    <application",
            '    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n\n    <application',
            1,
        )

    query_intent = (
        '        <intent>\n'
        '            <action android:name="android.intent.action.MAIN" />\n'
        '            <category android:name="android.intent.category.LAUNCHER" />\n'
        '        </intent>\n'
    )
    queries_open = re.search(r"<queries(?:\s[^>]*)?>", text)
    if queries_open:
        queries_end = text.find("</queries>", queries_open.end())
        if queries_end < 0:
            raise SystemExit("Section Android <queries> mal formée.")
        queries_body = text[queries_open.end():queries_end]
        if 'android.intent.action.MAIN' not in queries_body or 'android.intent.category.LAUNCHER' not in queries_body:
            text = text[:queries_open.end()] + "\n" + query_intent + text[queries_open.end():]
    else:
        text = require_replace(
            text,
            "    <application",
            "    <queries>\n" + query_intent + "    </queries>\n\n    <application",
            "visibilité limitée aux applications Android lançables",
        )
    if 'android:name=".AndroidAppsActivity"' not in text:
        text = require_replace(
            text,
            '        <activity\n            android:name=".OldAndroid"',
            '        <activity\n            android:name=".AndroidAppsActivity"\n            android:enabled="@bool/fits"\n            android:exported="false"\n            android:screenOrientation="fullSensor"\n            android:resizeableActivity="true"\n            android:theme="@style/Apps" />\n        <activity\n            android:name=".OldAndroid"',
            "catalogue des applications Android",
        )
    if 'android:name=".GamepadDiagnosticsActivity"' not in text:
        text = require_replace(
            text,
            '        <activity\n            android:name=".OldAndroid"',
            '        <activity\n            android:name=".GamepadDiagnosticsActivity"\n            android:enabled="@bool/fits"\n            android:exported="false"\n            android:screenOrientation="fullSensor"\n            android:resizeableActivity="true"\n            android:theme="@style/Apps" />\n        <activity\n            android:name=".OldAndroid"',
            "page de diagnostic des manettes",
        )
    if 'android:name=".UpdateInstallReceiver"' not in text:
        text = text.replace(
            "    </application>",
            '        <receiver android:name=".UpdateInstallReceiver" android:enabled="true" android:exported="false" />\n    </application>',
            1,
        )
    if 'android:name=".XanaOSInputAccessibilityService"' not in text:
        service = '''        <service
            android:name=".XanaOSInputAccessibilityService"
            android:label="@string/xanaos_accessibility_service_name"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/xanaos_accessibility_service" />
        </service>
'''
        text = require_replace(text, "    </application>", service + "    </application>",
                               "service de contrôle tactile Android")
    path.write_text(text, encoding="utf-8")


def write_icon(source: Path) -> None:
    drawable = source / "app/res/drawable"
    values = source / "app/res/values"
    drawable.mkdir(parents=True, exist_ok=True)
    values.mkdir(parents=True, exist_ok=True)

    (drawable / "xanaos_launcher.xml").write_text(
        """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/xanaos_icon_background" />
    <foreground android:drawable="@drawable/xanaos_launcher_foreground" />
</adaptive-icon>
""",
        encoding="utf-8",
    )
    (drawable / "xanaos_launcher_foreground.xml").write_text(
        """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M25,27 L40,27 L83,81 L68,81 Z" />
    <path
        android:fillColor="#FF54D6C8"
        android:pathData="M83,27 L68,27 L25,81 L40,81 Z" />
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M45,47 L63,47 L63,61 L45,61 Z" />
</vector>
""",
        encoding="utf-8",
    )
    (values / "xanaos_colors.xml").write_text(
        """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="xanaos_icon_background">#101A2C</color>
</resources>
""",
        encoding="utf-8",
    )


def patch_resources(source: Path) -> None:
    res = source / "app/res"
    for path in res.rglob("*.xml"):
        text = path.read_text(encoding="utf-8")
        text = text.replace(
            '<string name="app_name" translatable="false">PocketNT</string>',
            '<string name="app_name" translatable="false">XanaOS</string>',
        )
        text = text.replace("Welcome to PocketNT", "Welcome to XanaOS")
        text = text.replace("PocketNT needs Windows 11 from Microsoft.", "XanaOS uses Windows 11 from Microsoft; Windows is not included in this app.")
        text = text.replace("A newer PocketNT may know", "A newer XanaOS release may know")
        path.write_text(text, encoding="utf-8")


def copy_xanaos_integration_files(source: Path) -> None:
    root = Path(__file__).resolve().parents[1]
    java_source = root / "xanaos/app/src/com/pocketnt/app/AndroidAppsActivity.java"
    bridge_source = root / "xanaos/app/src/com/pocketnt/app/AndroidAppBridge.java"
    diagnostics_source = root / "xanaos/app/src/com/pocketnt/app/GamepadDiagnosticsActivity.java"
    screen_profile_source = root / "xanaos/app/src/com/pocketnt/app/XanaosScreenProfile.java"
    strings_source = root / "xanaos/app/res/values/xanaos_android_apps.xml"
    updates_source = root / "xanaos/app/src/com/pocketnt/app/Updates.java"
    receiver_source = root / "xanaos/app/src/com/pocketnt/app/UpdateInstallReceiver.java"
    update_strings_source = root / "xanaos/app/res/values/xanaos_updates.xml"
    android_window_host_source = root / "xanaos/app/src/com/pocketnt/app/AndroidWindowHost.java"
    android_window_surface_source = root / "xanaos/app/src/com/pocketnt/app/AndroidWindowSurface.java"
    android_virtual_display_source = root / "xanaos/app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java"
    android_window_frame_store_source = root / "xanaos/app/src/com/pocketnt/app/AndroidWindowFrameStore.java"
    android_window_service_source = root / "xanaos/app/src/com/pocketnt/app/AndroidWindowService.java"
    accessibility_service_source = root / "xanaos/app/src/com/pocketnt/app/XanaOSInputAccessibilityService.java"
    android_windows_strings_source = root / "xanaos/app/res/values/xanaos_android_windows.xml"
    accessibility_xml_source = root / "xanaos/app/res/xml/xanaos_accessibility_service.xml"
    java_target = source / "app/src/com/pocketnt/app/AndroidAppsActivity.java"
    bridge_target = source / "app/src/com/pocketnt/app/AndroidAppBridge.java"
    diagnostics_target = source / "app/src/com/pocketnt/app/GamepadDiagnosticsActivity.java"
    screen_profile_target = source / "app/src/com/pocketnt/app/XanaosScreenProfile.java"
    strings_target = source / "app/res/values/xanaos_android_apps.xml"
    updates_target = source / "app/src/com/pocketnt/app/Updates.java"
    receiver_target = source / "app/src/com/pocketnt/app/UpdateInstallReceiver.java"
    update_strings_target = source / "app/res/values/xanaos_updates.xml"
    android_window_host_target = source / "app/src/com/pocketnt/app/AndroidWindowHost.java"
    android_window_surface_target = source / "app/src/com/pocketnt/app/AndroidWindowSurface.java"
    android_virtual_display_target = source / "app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java"
    android_window_frame_store_target = source / "app/src/com/pocketnt/app/AndroidWindowFrameStore.java"
    android_window_service_target = source / "app/src/com/pocketnt/app/AndroidWindowService.java"
    accessibility_service_target = source / "app/src/com/pocketnt/app/XanaOSInputAccessibilityService.java"
    android_windows_strings_target = source / "app/res/values/xanaos_android_windows.xml"
    accessibility_xml_target = source / "app/res/xml/xanaos_accessibility_service.xml"
    for origin, target in (
        (java_source, java_target),
        (bridge_source, bridge_target),
        (diagnostics_source, diagnostics_target),
        (screen_profile_source, screen_profile_target),
        (strings_source, strings_target),
        (updates_source, updates_target),
        (receiver_source, receiver_target),
        (update_strings_source, update_strings_target),
        (android_window_host_source, android_window_host_target),
        (android_window_surface_source, android_window_surface_target),
        (android_virtual_display_source, android_virtual_display_target),
        (android_window_frame_store_source, android_window_frame_store_target),
        (android_window_service_source, android_window_service_target),
        (accessibility_service_source, accessibility_service_target),
        (android_windows_strings_source, android_windows_strings_target),
        (accessibility_xml_source, accessibility_xml_target),
    ):
        if not origin.is_file():
            raise SystemExit(f"Fichier d'intégration XanaOS manquant : {origin}")
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(origin.read_text(encoding="utf-8"), encoding="utf-8")


def patch_java(source: Path) -> None:
    base = source / "app/src/com/pocketnt/app"
    replacements = {
        "MainActivity.java": [
            ('''    private TextView externalTile;''',
             '''    void startWindowsProgram(String command) {
        Link bridge = session == null ? null : session.link();
        if (bridge == null || !session.running()) {
            throw new IllegalStateException("La session PocketNT n'est pas prête.");
        }
        bridge.start(command);
    }

    private TextView externalTile;'''),
            ('return p.getInt("lies", p.getBoolean("turns", false) ? 2 : 0);  // "turns": until 0.2.8',
             'return p.getInt("lies", 2);  // XanaOS follows the phone orientation by default.'),
            ('''        if (seen) Updates.look(this);
        Star.back(this, this::matchStar);''',
             '''        AndroidAppBridge.start(this);
        if (seen) Updates.look(this);
        Star.back(this, this::matchStar);'''),
            ('''        panel.typingHeight(typingHeight());
        panel.post(this::onSize);''',
             '''        panel.screenProfile(displayProfile());
        panel.setSmoothWhenZoomed(savedSmoothZoom());
        panel.setStretched(savedStretch());
        panel.setZoomable(savedZoom());
        panel.typingHeight(typingHeight());
        panel.post(this::onSize);'''),
            ('''        panel.typingHeight(typingHeight());
        makeBar();''',
             '''        panel.screenProfile(displayProfile());
        panel.typingHeight(typingHeight());
        makeBar();'''),
            ('.putInt(PREF_DISPLAY_SCALE, chosen[0])',
             '.putInt(profile + PREF_DISPLAY_SCALE, chosen[0])'),
            ('.putBoolean(PREF_SMOOTH_ZOOM, smooth)',
             '.putBoolean(profile + PREF_SMOOTH_ZOOM, smooth)'),
            ('.putBoolean("display_stretch", stretchBox.isChecked())',
             '.putBoolean(profile + "display_stretch", stretchBox.isChecked())'),
            ('.putBoolean(PREF_ZOOM, zoomBox.isChecked())',
             '.putBoolean(profile + PREF_ZOOM, zoomBox.isChecked())'),
            ('.putBoolean("stay clear", clearBox.isChecked())',
             '.putBoolean(profile + "stay clear", clearBox.isChecked())'),
        ],
        "PanelView.java": [
            ('private float zoom = 1, panX, panY;',
             'private float zoom = 1, panX, panY;\n    private String screenProfile;'),
            ('''    void setSmoothWhenZoomed(boolean smooth) {
        if (smoothWhenZoomed == smooth) return;
        smoothWhenZoomed = smooth;
        invalidate();
    }
''',
             '''    void setSmoothWhenZoomed(boolean smooth) {
        if (smoothWhenZoomed == smooth) return;
        smoothWhenZoomed = smooth;
        invalidate();
    }

    /** Saves and restores the zoom and pan for the active physical panel. */
    void screenProfile(String nextProfile) {
        if (nextProfile == null || nextProfile.equals(screenProfile)) return;
        android.content.SharedPreferences prefs = getContext().getSharedPreferences("app", Context.MODE_PRIVATE);
        saveViewport();
        screenProfile = nextProfile;
        zoom = Math.max(1f, Math.min(5f, prefs.getFloat(screenProfile + "viewport_zoom", 1f)));
        panX = prefs.getFloat(screenProfile + "viewport_pan_x", 0f);
        panY = prefs.getFloat(screenProfile + "viewport_pan_y", 0f);
        invalidate();
    }

    /** Persist the active viewport so Android activity recreation cannot discard it. */
    private void saveViewport() {
        if (screenProfile == null) return;
        getContext().getSharedPreferences("app", Context.MODE_PRIVATE).edit()
                .putFloat(screenProfile + "viewport_zoom", zoom)
                .putFloat(screenProfile + "viewport_pan_x", panX)
                .putFloat(screenProfile + "viewport_pan_y", panY)
                .apply();
    }'''),
        ],
        "Gamepads.java": [
            ('''    static boolean is(InputDevice d) {
        if (d == null || d.isVirtual() || !d.supportsSource(InputDevice.SOURCE_JOYSTICK)) return false;
        return d.supportsSource(InputDevice.SOURCE_GAMEPAD) && d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0];
    }''',
             '''    static boolean is(InputDevice d) {
        if (d == null || d.isVirtual()) return false;
        boolean gamepadSource = d.supportsSource(InputDevice.SOURCE_GAMEPAD);
        boolean joystickSource = d.supportsSource(InputDevice.SOURCE_JOYSTICK);
        if (!gamepadSource && !joystickSource) return false;
        // Some Bluetooth pads omit BUTTON_A from Android's key map while exposing other gamepad keys or analogue axes.
        int[] knownButtons = {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        };
        for (boolean present : d.hasKeys(knownButtons)) if (present) return true;
        return joystickSource
                && d.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_JOYSTICK) != null;
    }'''),
        ],
        "PanelActivity.java": [
            ('''        if (panel != null) {
            panel.setSmoothWhenZoomed(savedSmoothZoom());''',
             '''        if (panel != null) {
            panel.screenProfile(displayProfile());
            panel.setSmoothWhenZoomed(savedSmoothZoom());'''),
            ('int pct = getSharedPreferences("app", MODE_PRIVATE).getInt(PREF_DISPLAY_SCALE, 0);',
             'int pct = displayValue(PREF_DISPLAY_SCALE, 0);'),
            ('return getSharedPreferences("app", MODE_PRIVATE).getBoolean("display_stretch", false);',
             'return displayValue("display_stretch", false);'),
            ('return getSharedPreferences("app", MODE_PRIVATE).getBoolean(PREF_SMOOTH_ZOOM, true);',
             'return displayValue(PREF_SMOOTH_ZOOM, true);'),
            ('return getSharedPreferences("app", MODE_PRIVATE).getBoolean(PREF_ZOOM, true);',
             'return displayValue(PREF_ZOOM, true);'),
            ('return getSharedPreferences("app", MODE_PRIVATE).getBoolean("stay clear", false);',
             'return displayValue("stay clear", false);'),
            ('return portrait() ? "portrait " : "landscape ";',
             'return XanaosScreenProfile.prefix(this) + (portrait() ? "portrait " : "landscape ");'),
            ('return prefs.getInt(displayProfile() + key, prefs.getInt(key, fallback));',
             'String profile = displayProfile();\n        String legacy = portrait() ? "portrait " : "landscape ";\n        return prefs.getInt(profile + key, prefs.getInt(legacy + key, prefs.getInt(key, fallback)));'),
            ('''    protected int displayValue(String key, int fallback) {
        SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
        String profile = displayProfile();
        String legacy = portrait() ? "portrait " : "landscape ";
        return prefs.getInt(profile + key, prefs.getInt(legacy + key, prefs.getInt(key, fallback)));
    }
''',
             '''    protected int displayValue(String key, int fallback) {
        SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
        String profile = displayProfile();
        String legacy = portrait() ? "portrait " : "landscape ";
        return prefs.getInt(profile + key, prefs.getInt(legacy + key, prefs.getInt(key, fallback)));
    }

    /** Reads screen-specific booleans while retaining preferences from older versions. */
    protected boolean displayValue(String key, boolean fallback) {
        SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
        String profile = displayProfile();
        String legacy = portrait() ? "portrait " : "landscape ";
        return prefs.getBoolean(profile + key, prefs.getBoolean(legacy + key, prefs.getBoolean(key, fallback)));
    }
'''),
        ],
        "About.java": [
            ("https://pocketnt.com", "https://github.com/Yoyote84/XanaOS"),
            ("https://github.com/everettjf/PocketNT", "https://github.com/Yoyote84/XanaOS"),
        ],
        "Report.java": [
            ("https://github.com/everettjf/PocketNT/issues/new", "https://github.com/Yoyote84/XanaOS/issues/new"),
            ("PocketNT", "XanaOS"),
        ],
        "Star.java": [
            ("https://github.com/everettjf/PocketNT", "https://github.com/Yoyote84/XanaOS"),
        ],
    }
    for filename, pairs in replacements.items():
        path = base / filename
        text = path.read_text(encoding="utf-8")
        for old, new in pairs:
            text = require_replace(text, old, new, f"{filename}: {old}")
        path.write_text(text, encoding="utf-8")

    panel_path = base / "PanelView.java"
    panel_text = patch_panel_view_detach(panel_path.read_text(encoding="utf-8"))
    panel_path.write_text(panel_text, encoding="utf-8")

    help_path = base / "Help.java"
    help_text = help_path.read_text(encoding="utf-8")
    help_text = remove_if_present(
        help_text,
        '    private static final String DISCORD = "https://discord.gg/GJquA7AbEs";\\n    private static final String TELEGRAM = "https://t.me/pocketnt";\\n',
    )
    help_text = remove_if_present(
        help_text,
        '        names.add(a.getString(R.string.help_discord));\\n        does.add(() -> open(a, DISCORD));\\n        names.add(a.getString(R.string.help_telegram));\\n        does.add(() -> open(a, TELEGRAM));\\n',
    )
    help_path.write_text(help_text, encoding="utf-8")

    main_path = base / "MainActivity.java"
    main_text = main_path.read_text(encoding="utf-8")
    main_text = require_replace(
        main_text,
        "        session.kernel.tidy();",
        "        session.kernel.tidy();\n        session.kernel.updateXanaOSProgram();",
        "mise à jour du helper Android dans un rootfs existant",
    )
    android_apps_tile = '        barTile(R.string.xanaos_android_apps, R.drawable.ic_menu_programs, 0xFF2563EB, () -> startActivity(new android.content.Intent(this, AndroidAppsActivity.class)));'
    if "R.string.xanaos_android_apps" not in main_text:
        main_text = require_replace(
            main_text,
            '        barTile(R.string.bar_programs, R.drawable.ic_menu_programs, 0xFF0F7B4F, () -> Programs.show(this, session.kernel.root()));',
            android_apps_tile + '\n' + '        barTile(R.string.bar_programs, R.drawable.ic_menu_programs, 0xFF0F7B4F, () -> Programs.show(this, session.kernel.root()));',
            "entrée Applications Android dans le menu PocketNT",
        )
    if "AndroidAppBridge.stop(this)" not in main_text:
        main_text = require_replace(
            main_text,
            "    protected void onDestroy() {",
            "    protected void onPause() {" + chr(10)
            + "        AndroidAppBridge.stop(this);" + chr(10)
            + "        super.onPause();" + chr(10)
            + "    }" + chr(10) + chr(10)
            + "    @Override" + chr(10)
            + "    protected void onDestroy() {",
            "arrêt du pont de raccourcis Android",
        )
    gamepad_tile = '        barTile(R.string.xanaos_gamepad_diagnostics, R.drawable.ic_menu_programs, 0xFF0D9488, () -> startActivity(new android.content.Intent(this, GamepadDiagnosticsActivity.class)));'
    if "R.string.xanaos_gamepad_diagnostics" not in main_text:
        main_text = require_replace(
            main_text, android_apps_tile,
            android_apps_tile + chr(10) + gamepad_tile,
            "entrée de diagnostic des manettes",
        )
    main_path.write_text(main_text, encoding="utf-8")

    kernel_path = base / "Kernel.java"
    kernel_text = kernel_path.read_text(encoding="utf-8")
    kernel_text = require_replace(
        kernel_text,
        '{"pntshell.exe", "System32/pntshell.exe"},',
        '{"pntshell.exe", "System32/pntshell.exe"},\n            {"xanaosandroid.exe", "System32/XanaOSAndroid.exe"},',
        "installation du helper Win32 XanaOS dans System32",
    )
    if "void updateXanaOSProgram()" not in kernel_text:
        kernel_text = require_replace(
            kernel_text,
            "    /** Puts the app's own Windows programs into the root, where they are missing or of another version. */",
            '''    /** Refreshes only the XanaOS Android-window helper in an already installed Windows root. */
    void updateXanaOSProgram() {
        File to = new File(root(), "Windows/System32/XanaOSAndroid.exe");
        File parent = to.getParentFile();
        if (!parent.isDirectory()) return;
        File part = new File(to.getPath() + ".new");
        try (InputStream in = ctx.getAssets().open("xanaosandroid.exe")) {
            byte[] now = readAll(in);
            if (to.isFile() && Arrays.equals(now, Files.readAllBytes(to.toPath()))) return;
            Files.write(part.toPath(), now);
            if (!part.renameTo(to)) throw new IOException("rename " + part);
            Log.i(TAG, "updated XanaOSAndroid.exe");
        } catch (IOException error) {
            part.delete();
            Log.i(TAG, "XanaOSAndroid.exe not updated: " + error);
        }
    }

    /** Puts the app's own Windows programs into the root, where they are missing or of another version. */''',
            "actualisation ciblée du helper Win32",
        )
    kernel_path.write_text(kernel_text, encoding="utf-8")

    build_path = source / "scripts/build_apk.sh"
    build_text = build_path.read_text(encoding="utf-8")
    build_text = patch_build_asset_loop(build_text)
    build_text = patch_build_app_label(build_text)
    build_path.write_text(build_text, encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path, help="Checkout source PocketNT")
    parser.add_argument("--config", type=Path, default=Path(__file__).resolve().parents[1] / "upstream/versions.json")
    args = parser.parse_args()

    source = args.source.resolve()
    config = json.loads(args.config.read_text(encoding="utf-8"))
    required = [
        source / "app/AndroidManifest.xml",
        source / "scripts/build_apk.sh",
        source / "app/src/com/pocketnt/app/Updates.java",
    ]
    missing = [str(path) for path in required if not path.is_file()]
    if missing:
        raise SystemExit("Checkout PocketNT incomplet : " + ", ".join(missing))

    copy_xanaos_integration_files(source)
    patch_manifest(source, config)
    write_icon(source)
    patch_resources(source)
    patch_java(source)
    print(
        f"XanaOS {config['xanaos_version']} prêt : package {APP_ID}, "
        f"HOME, orientation fullSensor, fenêtres Android et Android target {config['android']['target_sdk']}."
    )


if __name__ == "__main__":
    main()
