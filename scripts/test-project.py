#!/usr/bin/env python3
"""Repository-level checks that keep XanaOS focused on the Galaxy Z Flip6 launcher."""

from __future__ import annotations

import json
import runpy
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def main() -> None:
    config = json.loads((ROOT / "upstream/versions.json").read_text(encoding="utf-8"))
    assert config["xanaos_version"] == "0.3.0"
    assert config["device"]["model"] == "SM-F741B"
    assert config["device"]["abi"] == "arm64-v8a"
    assert config["upstream"]["repository"] == "everettjf/PocketNT"
    assert config["upstream"]["tag"] == "v0.6.5"
    assert config["upstream"]["commit"] == "e030b4b3ea4328b6d4c7272efcda9c33606b5336"
    assert config["android"]["compile_sdk"] >= config["android"]["target_sdk"]
    assert config["android"]["min_sdk"] == 26
    patcher = runpy.run_path(str(ROOT / "scripts/apply-pocketnt-patches.py"), run_name="xanaos_patcher_test")
    require_replace = patcher["require_replace"]
    patch_build_asset_loop = patcher["patch_build_asset_loop"]
    source_loop = "for f in pntshell.exe pnt{d3d,audio,camera,mf,devenum,capture,sxs,ui,gl,vk,video}{,64,32}.dll; do"
    patched_loop = "for f in pntshell.exe xanaosandroid.exe pnt{d3d,audio,camera,mf,devenum,capture,sxs,ui,gl,vk,video}{,64,32}.dll; do"
    assert patch_build_asset_loop(source_loop) == patched_loop
    assert patch_build_asset_loop(patched_loop) == patched_loop, "PocketNT asset patch must be idempotent."
    for family in ("camera", "mf", "devenum", "capture", "video"):
        assert family in source_loop, "PocketNT 0.6.5 driver family must be preserved: " + family
    try:
        patch_build_asset_loop(source_loop.replace(",capture", ""))
    except SystemExit as error:
        assert "capture" in str(error)
    else:
        raise AssertionError("The PocketNT 0.6.5 asset patch must fail closed when capture DLLs are missing.")
    try:
        patch_build_asset_loop("for f in pntshell.exe pnt{d3d,audio,camera,mf,devenum,capture,sxs,ui,gl,vk}{,64,32}.dll; do")
    except SystemExit as error:
        assert "pntvideo" in str(error)
    else:
        raise AssertionError("The PocketNT 0.6.5 patch must fail closed when video DLL assets are missing.")
    patch_build_app_label = patcher["patch_build_app_label"]
    build_label_source = r'''sed -E "s/(<string name=\"app_name\"[^>]*>)[^<]*/\1PocketNT dev/" "$RES/values/strings.xml" > "$OUT/resrc/values/strings.xml"'''
    build_label_expected = build_label_source.replace(r"\1PocketNT dev/", r"\1XanaOS/")
    assert patch_build_app_label(build_label_source) == build_label_expected
    assert patch_build_app_label(build_label_expected) == build_label_expected, "XanaOS app label patch must be idempotent."
    try:
        patch_build_app_label("build script without the custom app label command")
    except SystemExit as error:
        assert "nom d'application" in str(error)
    else:
        raise AssertionError("The app label patch must fail closed when upstream changes its label command.")
    patch_panel_view_detach = patcher["patch_panel_view_detach"]
    upstream_detach = """    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(awaits);  // the window goes on with something else
        super.onDetachedFromWindow();
    }"""
    patched_detach = """    @Override
    protected void onDetachedFromWindow() {
        saveViewport();
        getViewTreeObserver().removeOnPreDrawListener(awaits);  // the window goes on with something else
        super.onDetachedFromWindow();
    }"""
    assert patch_panel_view_detach(upstream_detach) == patched_detach
    assert patch_panel_view_detach(patched_detach) == patched_detach, "PanelView detach patch must be idempotent."
    duplicate_detach = upstream_detach + "\n\n" + patched_detach
    normalized_detach = patch_panel_view_detach(duplicate_detach)
    assert normalized_detach.count("protected void onDetachedFromWindow()") == 1, \
        "PanelView patch must collapse duplicate lifecycle methods."
    assert "saveViewport();" in normalized_detach, "PanelView must save viewport state before detaching."
    assert normalized_detach.count("getViewTreeObserver().removeOnPreDrawListener(awaits);") == 1
    assert normalized_detach.count("super.onDetachedFromWindow();") == 1
    assert patch_panel_view_detach(normalized_detach) == normalized_detach, \
        "PanelView detach normalization must remain idempotent."
    nested_cases = [
        (
            "private float zoom = 1, panX, panY;",
            """private float zoom = 1, panX, panY;
    private String screenProfile;""",
        ),
        (
            """    void setSmoothWhenZoomed(boolean smooth) {
        if (smoothWhenZoomed == smooth) return;
        smoothWhenZoomed = smooth;
        invalidate();
    }""",
            """    void setSmoothWhenZoomed(boolean smooth) {
        if (smoothWhenZoomed == smooth) return;
        smoothWhenZoomed = smooth;
        invalidate();
    }

    void screenProfile(String nextProfile) { /* profile state */ }""",
        ),
        (
            """    protected int displayValue(String key, int fallback) {
        SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
        return prefs.getInt(displayProfile() + key, prefs.getInt(key, fallback));
    }""",
            """    protected int displayValue(String key, int fallback) {
        SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
        return prefs.getInt(displayProfile() + key, prefs.getInt(key, fallback));
    }

    protected boolean displayValue(String key, boolean fallback) { return fallback; }""",
        ),
    ]
    for old, new in nested_cases:
        once = require_replace(old, old, new, "idempotence test")
        twice = require_replace(once, old, new, "idempotence test")
        assert twice == once, "PocketNT patcher must not duplicate methods or fields on a second pass."
    assert (ROOT / "scripts/apply-pocketnt-patches.py").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidAppsActivity.java").is_file()
    android_apps_activity = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidAppsActivity.java").read_text(encoding="utf-8")
    for feature in ("Intent.ACTION_PACKAGE_ADDED", "Intent.ACTION_PACKAGE_REMOVED", "Intent.ACTION_PACKAGE_REPLACED",
                    "Intent.ACTION_PACKAGE_CHANGED", "registerPackageChanges()", "unregisterPackageChanges()",
                    "packageRefreshHandler.postDelayed(refreshPackageCatalogue, PACKAGE_REFRESH_DELAY_MS)",
                    "packageRefreshHandler.removeCallbacks(refreshPackageCatalogue)",
                    "loadApps();", "AndroidAppBridge.launchEmbedded"):
        assert feature in android_apps_activity, "Android catalogue must refresh on package changes and open apps in windows: " + feature
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidAppBridge.java").is_file()
    app_bridge = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidAppBridge.java").read_text(encoding="utf-8")
    for feature in ("pendingWindowsCommand", "dispatchPendingWindow(host)",
                    "host.startWindowsProgram(command)", "MAX_PENDING_LAUNCH_ATTEMPTS"):
        assert feature in app_bridge, "Android window launch must wait for the foreground desktop: " + feature
    launch_start = app_bridge.index("static void launchEmbedded")
    launch_end = app_bridge.index("private static void dispatchPendingWindow", launch_start)
    assert "host.startWindowsProgram(command)" not in app_bridge[launch_start:launch_end], \
        "Do not send Win32 launch commands while the desktop Activity is paused."
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowHost.java").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowSurface.java").is_file()
    for path in (
        "xanaos/app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java",
        "xanaos/app/src/com/pocketnt/app/AndroidWindowFrameStore.java",
        "xanaos/app/src/com/pocketnt/app/AndroidWindowService.java",
        "xanaos/app/src/com/pocketnt/app/XanaOSInputAccessibilityService.java",
        "xanaos/app/res/values/xanaos_android_windows.xml",
        "xanaos/app/res/xml/xanaos_accessibility_service.xml",
        "xanaos/windows/XanaOSAndroidWindow.cpp",
    ):
        assert (ROOT / path).is_file(), "Missing Android native-window integration source: " + path
    window_provider = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java").read_text(encoding="utf-8")
    frame_store = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowFrameStore.java").read_text(encoding="utf-8")
    window_service = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowService.java").read_text(encoding="utf-8")
    accessibility = (ROOT / "xanaos/app/src/com/pocketnt/app/XanaOSInputAccessibilityService.java").read_text(encoding="utf-8")
    accessibility_xml = (ROOT / "xanaos/app/res/xml/xanaos_accessibility_service.xml").read_text(encoding="utf-8")
    native_helper = (ROOT / "xanaos/windows/XanaOSAndroidWindow.cpp").read_text(encoding="utf-8")
    for feature in ("createVirtualDisplay(", "setLaunchDisplayId(displayId)", "isActivityStartAllowedOnDisplay", "setSurface(output)"):
        assert feature in window_provider, "VirtualDisplay provider is incomplete: " + feature
    for feature in ("setLaunchActivity(Activity activity)", "activity.startActivity(intent, options)",
                    "isLaunchAllowed(activity, displayId, launch)", "CountDownLatch", "Looper.getMainLooper()"):
        assert feature in window_provider, "Secondary-display launch must use the visible Activity on the main thread: " + feature
    assert "context.startActivity(launch" not in window_provider, "Do not start a secondary-display activity from the application Context."
    assert "current.setLaunchActivity(context);" in window_service, "Pass the active PocketNT Activity to the virtual-display provider."
    patcher_source = (ROOT / "scripts/apply-pocketnt-patches.py").read_text(encoding="utf-8")
    assert "session.kernel.updateXanaOSProgram();" in patcher_source
    assert "void updateXanaOSProgram()" in patcher_source
    assert 'getAssets().open("xanaosandroid.exe")' in patcher_source
    for feature in ("0x58414E41", "MAX_WIDTH = 1920", "MAX_HEIGHT = 1600", "mapped.putLong(8, complete)"):
        assert feature in frame_store, "Shared Android frame store is incomplete: " + feature
    for feature in ("new AndroidVirtualDisplayProvider(context)", "host.open(", "dispatchTouch", "case \"R\"", "case \"C\"",
                    "OPEN_MODE_AUTO", "OPEN_MODE_WINDOW", "OPEN_MODE_FULLSCREEN",
                    "launchFullscreenFallback", "previouslyIncompatible", "WINDOW_RENDER_TIMEOUT_MS",
                    "rememberWindowCompatibility", "confirmUsableWindow",
                    "session.fallbackStarted || session.windowConfirmed"):
        assert feature in window_service, "Android hybrid window/fullscreen service is incomplete: " + feature
    provider_source = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java").read_text(encoding="utf-8")
    for feature in ("launchFullscreen(ComponentName component)", "setComponent(component)",
                    "FLAG_ACTIVITY_RESET_TASK_IF_NEEDED"):
        assert feature in provider_source, "Default-display Android fallback is incomplete: " + feature
    window_host = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowHost.java").read_text(encoding="utf-8")
    window_surface = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowSurface.java").read_text(encoding="utf-8")
    for feature in ("hasVisibleContent()",):
        assert feature in window_surface, "Rendered-content detection is incomplete: " + feature
    assert "window.hasUsableFrame" in window_host
    android_strings = (ROOT / "xanaos/app/res/values/xanaos_android_apps.xml").read_text(encoding="utf-8")
    for feature in ("xanaos_android_apps_mode_auto", "xanaos_android_apps_mode_window",
                    "xanaos_android_apps_mode_fullscreen", "xanaos_android_apps_open_mode"):
        assert feature in android_strings, "Per-app open mode labels are missing: " + feature
    assert "showOpenMode(app)" in android_apps_activity
    assert "AndroidWindowService.openModePreferenceKey(app.packageName)" in android_apps_activity
    assert "status == 5" in native_helper, "The provisional HWND must close after fullscreen fallback."
    assert window_service.index('new RandomAccessFile(events, "r")') < window_service.index("host.open("), "Open the close-event mailbox before launching Android."
    for feature in ('getMethod("setDisplayId", int.class)', "setDisplay.invoke(builder, displayId)", "dispatchGesture("):
        assert feature in accessibility, "Touch routing service is incomplete: " + feature
    assert "catch (ReflectiveOperationException | RuntimeException error)" in accessibility, "Reflective API errors must be handled on the touch bridge."
    assert "output.isValid()" in window_provider and "output.isValid;" not in window_provider, "Surface validity must use the Android method API."
    assert 'android:canPerformGestures="true"' in accessibility_xml
    assert 'android:canRetrieveWindowContent="false"' in accessibility_xml
    for feature in ("CreateWindowExW", "CreateFileMappingW", "StretchDIBits", "WM_LBUTTONDOWN", "WM_SIZE"):
        assert feature in native_helper, "Win32 app-window helper is incomplete: " + feature
    assert "LoadImageW" in native_helper and "WM_SETICON" in native_helper
    assert "writeApplicationIcon(request)" in window_service
    assert "LONG lastStatus = -1;" in native_helper, "Win32 helper status cache is missing."
    assert not native_helper.startswith("#define UNICODE"), "Unicode macros must be supplied by the compiler command line."
    window_host = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowHost.java").read_text(encoding="utf-8")
    window_surface = (ROOT / "xanaos/app/src/com/pocketnt/app/AndroidWindowSurface.java").read_text(encoding="utf-8")
    for feature in ("interface Provider", "open(ComponentName", "dispatchMotionEvent", "dispatchKeyEvent", "provider.launch", "provider.resize", "provider.focus"):
        assert feature in window_host, "Android window host contract is incomplete: " + feature
    for feature in ("ImageReader.newInstance", "PixelFormat.RGBA_8888", "acquireLatestImage", "rowStride", "pixelStride", "close()"):
        assert feature in window_surface, "Android window frame bridge is incomplete: " + feature
    assert window_surface.index("if (image != null) image.close();") < window_surface.index("listener.onFrame(frame);"), "Release Android buffers before forwarding frames."
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/GamepadDiagnosticsActivity.java").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/Updates.java").is_file()
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/UpdateInstallReceiver.java").is_file()
    assert (ROOT / "xanaos/app/res/values/xanaos_updates.xml").is_file()
    updater = (ROOT / "xanaos/app/src/com/pocketnt/app/Updates.java").read_text(encoding="utf-8")
    assert "static String read(String address)" in updater, "Keep the upstream reader API used by PocketNT Newest.java"
    for feature in ("releases/latest", "SHA256SUMS.txt", "PackageInstaller.SessionParams",
                    "canRequestPackageInstalls", "MessageDigest.getInstance", "USER_ACTION_REQUIRED",
                    "without a direct API-31 method reference"):
        assert feature in updater, "Updater integration is missing: " + feature
    assert "setRequireUserAction(" not in updater, "Keep PackageInstaller source compatible with API 26."
    assert (ROOT / "docs/GAMEPADS.md").is_file()
    screen_profile = (ROOT / "xanaos/app/src/com/pocketnt/app/XanaosScreenProfile.java").read_text(encoding="utf-8")
    assert 'Class.forName("android.view.WindowMetrics")' in screen_profile
    assert '"getCurrentWindowMetrics"' in screen_profile
    assert "getCurrentWindowMetrics()" not in screen_profile
    assert ".getBounds()" not in screen_profile
    assert (ROOT / "xanaos/app/src/com/pocketnt/app/XanaosScreenProfile.java").is_file()
    assert (ROOT / "xanaos/app/res/values/xanaos_android_apps.xml").is_file()
    android_strings = (ROOT / "xanaos/app/res/values/xanaos_android_apps.xml").read_text(encoding="utf-8")
    assert 'name="xanaos_android_apps_windows">Windows</string>' in android_strings
    assert (ROOT / "docs/DUAL-SCREEN.md").is_file()
    assert (ROOT / "docs/ANDROID-APPS.md").is_file()
    assert (ROOT / ".github/workflows/build-apk.yml").is_file()
    build_workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
    assert "Prepare persistent signing key" in build_workflow
    assert "if: github.event_name != 'pull_request' && github.ref == 'refs/heads/main'" in build_workflow
    assert "Prepare isolated pull-request signing key" in build_workflow
    assert "if: github.event_name == 'pull_request' || github.ref != 'refs/heads/main'" in build_workflow
    assert (ROOT / ".github/workflows/upstream-update.yml").is_file()
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    assert "Galaxy Z Flip6" in readme
    assert "application d’accueil par défaut" in readme
    assert "Applications Android" in readme
    assert "catalogue à trois onglets" in readme
    assert "**Windows**" in readme
    assert "**Android**" in readme
    assert "**Favoris**" in readme
    assert "gestion des applications Android" in readme
    assert "Diagnostic manettes" in readme
    assert "Chromebook" not in readme
    assert "LineageOS" not in readme
    for path in (ROOT / ".github/workflows").glob("*.yml"):
        content = path.read_text(encoding="utf-8")
        assert "vendor/xana" not in content
    print("XanaOS project checks passed: Z Flip6 launcher only, upstream tracking and Android SDK policy present.")


if __name__ == "__main__":
    main()
