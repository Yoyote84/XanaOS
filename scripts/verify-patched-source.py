#!/usr/bin/env python3
"""Fail the build if the upstream checkout was not transformed into the XanaOS launcher."""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path


def activity_block(manifest: str, name: str) -> str:
    """Return one activity element by its android:name, including self-closing elements."""
    pattern = r'<activity\b(?=[^>]*android:name="' + re.escape(name) + r'")[^>]*(?:/>|>.*?</activity>)'
    match = re.search(pattern, manifest, flags=re.DOTALL)
    if not match:
        raise SystemExit(f"Activité absente du manifeste : {name}")
    return match.group(0)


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
    panel_activity = (src / "app/src/com/pocketnt/app/PanelActivity.java").read_text(encoding="utf-8")
    panel_view = (src / "app/src/com/pocketnt/app/PanelView.java").read_text(encoding="utf-8")
    screen_profile = (src / "app/src/com/pocketnt/app/XanaosScreenProfile.java").read_text(encoding="utf-8")
    about = (src / "app/src/com/pocketnt/app/About.java").read_text(encoding="utf-8")
    strings = (src / "app/res/values/strings.xml").read_text(encoding="utf-8")
    xanaos_strings = (src / "app/res/values/xanaos_android_apps.xml").read_text(encoding="utf-8")
    android_apps = (src / "app/src/com/pocketnt/app/AndroidAppsActivity.java").read_text(encoding="utf-8")
    app_bridge = (src / "app/src/com/pocketnt/app/AndroidAppBridge.java").read_text(encoding="utf-8")
    android_window_provider = (src / "app/src/com/pocketnt/app/AndroidVirtualDisplayProvider.java").read_text(encoding="utf-8")
    android_window_frame_store = (src / "app/src/com/pocketnt/app/AndroidWindowFrameStore.java").read_text(encoding="utf-8")
    android_window_service = (src / "app/src/com/pocketnt/app/AndroidWindowService.java").read_text(encoding="utf-8")
    accessibility_service = (src / "app/src/com/pocketnt/app/XanaOSInputAccessibilityService.java").read_text(encoding="utf-8")
    android_windows_strings = (src / "app/res/values/xanaos_android_windows.xml").read_text(encoding="utf-8")
    accessibility_xml = (src / "app/res/xml/xanaos_accessibility_service.xml").read_text(encoding="utf-8")
    kernel = (src / "app/src/com/pocketnt/app/Kernel.java").read_text(encoding="utf-8")
    native_build = (src / "scripts/build_apk.sh").read_text(encoding="utf-8")
    android_window_host = (src / "app/src/com/pocketnt/app/AndroidWindowHost.java").read_text(encoding="utf-8")
    android_window_surface = (src / "app/src/com/pocketnt/app/AndroidWindowSurface.java").read_text(encoding="utf-8")
    gamepad_diagnostics = (src / "app/src/com/pocketnt/app/GamepadDiagnosticsActivity.java").read_text(encoding="utf-8")
    update_receiver = (src / "app/src/com/pocketnt/app/UpdateInstallReceiver.java").read_text(encoding="utf-8")
    update_strings = (src / "app/res/values/xanaos_updates.xml").read_text(encoding="utf-8")
    gamepads = (src / "app/src/com/pocketnt/app/Gamepads.java").read_text(encoding="utf-8")

    required_manifest = [
        'android:icon="@drawable/xanaos_launcher"',
        'android.permission.VIBRATE',
        'android.permission.REQUEST_INSTALL_PACKAGES',
        'android:name=".UpdateInstallReceiver"',
        'android:name=".XanaOSInputAccessibilityService"',
        'android.intent.action.MAIN',
        'android.intent.category.HOME',
        'android.intent.category.DEFAULT',
        '<queries>',
        '<category android:name="android.intent.category.LAUNCHER" />',
        f'android:versionName="{cfg["xanaos_version"]}"',
        f'android:targetSdkVersion="{cfg["android"]["target_sdk"]}"',
    ]
    for item in required_manifest:
        if item not in manifest:
            raise SystemExit(f"Manifeste incomplet : {item}")

    main_block = activity_block(manifest, ".MainActivity")
    android_apps_block = activity_block(manifest, ".AndroidAppsActivity")
    gamepad_diagnostics_block = activity_block(manifest, ".GamepadDiagnosticsActivity")
    for label, block in (("MainActivity", main_block), ("AndroidAppsActivity", android_apps_block),
                         ("GamepadDiagnosticsActivity", gamepad_diagnostics_block)):
        if 'android:screenOrientation="fullSensor"' not in block:
            raise SystemExit(f"{label} doit accepter toutes les orientations.")
        if 'android:resizeableActivity="true"' not in block:
            raise SystemExit(f"{label} doit être redimensionnable pour le FlexWindow.")
    if 'android.intent.category.LAUNCHER' not in main_block:
        raise SystemExit("XanaOS doit rester visible comme application lançable par MultiStar.")
    if 'android.intent.category.HOME' not in main_block:
        raise SystemExit("XanaOS doit rester déclarée comme application d'accueil Android.")
    if 'android:screenOrientation="sensorLandscape"' in manifest:
        raise SystemExit("Le verrouillage paysage amont n'a pas été retiré.")
    if 'return p.getInt("lies", 2);' not in main_activity:
        raise SystemExit("XanaOS ne suit pas l'orientation naturelle du téléphone par défaut.")
    if 'private static final String REPO = "Yoyote84/XanaOS";' not in updates:
        raise SystemExit("Le vérificateur de mises à jour ne pointe pas vers XanaOS.")
    if "XanaOS-" not in updates or "PocketNT-" in updates:
        raise SystemExit("Le nom de l'APK téléchargée n'est pas celui de XanaOS.")
    if "static String read(String address)" not in updates:
        raise SystemExit("La méthode read(String) utilisée par le catalogue de configuration Windows a été supprimée.")
    for feature in ("releases/latest", "SHA256SUMS.txt", "PackageInstaller.SessionParams",
                    "canRequestPackageInstalls", "MessageDigest.getInstance", "PackageInstaller",
                    "USER_ACTION_REQUIRED"):
        if feature not in updates:
            raise SystemExit("Le mécanisme de mise à jour intégré est incomplet : " + feature)
    if "setRequireUserAction(" in updates:
        raise SystemExit("Le setter API 31 ne doit pas introduire de référence directe sur les appareils Android 10.")
    for feature in ("STATUS_PENDING_USER_ACTION", "startActivity(confirmation)", "STATUS_SUCCESS"):
        if feature not in update_receiver:
            raise SystemExit("Le relais vers l'installateur Android est incomplet : " + feature)
    for feature in ("xanaos_update_permission_title", "xanaos_update_downloading",
                    "xanaos_update_install_success"):
        if feature not in update_strings:
            raise SystemExit("Libellé du programme de mise à jour absent : " + feature)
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
    for feature in ("packageRefreshHandler.postDelayed(refreshPackageCatalogue, PACKAGE_REFRESH_DELAY_MS)",
                    "packageRefreshHandler.removeCallbacks(refreshPackageCatalogue)"):
        if feature not in android_apps:
            raise SystemExit("Le catalogue doit actualiser les installations après le traitement du paquet : " + feature)
    for feature in ("pendingWindowsCommand", "dispatchPendingWindow(host)",
                    "host.startWindowsProgram(command)", "MAX_PENDING_LAUNCH_ATTEMPTS"):
        if feature not in app_bridge:
            raise SystemExit("L'ouverture d'une application Android doit attendre le retour au bureau actif : " + feature)
    launch_start = app_bridge.index("static void launchEmbedded")
    launch_end = app_bridge.index("private static void dispatchPendingWindow", launch_start)
    if "host.startWindowsProgram(command)" in app_bridge[launch_start:launch_end]:
        raise SystemExit("La commande de fenêtre ne doit pas être envoyée pendant que MainActivity est en pause.")
    if "QUERY_ALL_PACKAGES" in manifest:
        raise SystemExit("Le manifeste demande un accès trop large aux applications installées.")
    if "XanaosScreenProfile.prefix(this)" not in panel_activity:
        raise SystemExit("Les préférences PocketNT ne sont pas séparées entre écran intérieur et couverture.")
    if "panel.screenProfile(displayProfile())" not in main_activity:
        raise SystemExit("L'activité principale ne bascule pas le profil de vue au changement d'écran.")
    if "panel.screenProfile(displayProfile())" not in panel_activity:
        raise SystemExit("Le profil actif doit aussi être restauré au retour de l'application au premier plan.")
    for key in ("viewport_zoom", "viewport_pan_x", "viewport_pan_y"):
        if key not in panel_view:
            raise SystemExit("Le zoom/cadrage tactile n'est pas mémorisé par écran : " + key)
    if panel_view.count("void screenProfile(String nextProfile)") != 1:
        raise SystemExit("Le profil de cadrage doit être déclaré exactement une fois.")
    if panel_view.count("private void saveViewport()") != 1 or "onDetachedFromWindow()" not in panel_view:
        raise SystemExit("Le cadrage doit être sauvegardé lorsque la vue est détruite/recréée.")
    if panel_activity.count("protected boolean displayValue(String key, boolean fallback)") != 1:
        raise SystemExit("La lecture des préférences booléennes par écran est dupliquée ou absente.")
    for call in ("panel.setSmoothWhenZoomed(savedSmoothZoom())", "panel.setStretched(savedStretch())", "panel.setZoomable(savedZoom())"):
        if call not in main_activity:
            raise SystemExit("Le profil visuel de l'écran actif n'est pas rechargé après pliage/dépliage : " + call)
    for key in ("PREF_DISPLAY_SCALE", "PREF_SMOOTH_ZOOM", "PREF_ZOOM", '"display_stretch"', '"stay clear"'):
        if "profile + " + key not in main_activity:
            raise SystemExit(f"Le réglage {key} n'est pas enregistré par profil d'écran.")
    if 'Class.forName("android.view.WindowMetrics")' not in screen_profile or '"getCurrentWindowMetrics"' not in screen_profile or '"getBounds"' not in screen_profile:
        raise SystemExit("Les métriques de fenêtre API 30+ doivent être utilisées par réflexion.")
    if "getCurrentWindowMetrics()" in screen_profile or ".getBounds()" in screen_profile:
        raise SystemExit("Une référence directe API 30+ ferait échouer la compatibilité API 29.")
    if "WindowMetrics" not in screen_profile or "SM-F741B" not in screen_profile:
        raise SystemExit("La détection publique du FlexWindow du Galaxy Z Flip6 est absente.")
    if "COVER_MIN_SHORT_LONG_RATIO" not in screen_profile:
        raise SystemExit("La détection du panneau de couverture n'a pas son seuil de ratio.")

    for feature in ("interface Provider", "open(ComponentName", "provider.launch", "provider.resize",
                    "provider.focus", "dispatchMotionEvent", "dispatchKeyEvent"):
        if feature not in android_window_host:
            raise SystemExit("Le contrat de fenêtres Android est incomplet : " + feature)
    for feature in ("createVirtualDisplay(", "ActivityOptions.makeBasic()", "setLaunchDisplayId(displayId)",
                    'getMethod("isActivityStartAllowedOnDisplay"', "setSurface(output)",
                    "VIRTUAL_DISPLAY_FLAG_PUBLIC", "VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY",
                    "setLaunchActivity(Activity activity)", "activity.startActivity(intent, options)",
                    "isLaunchAllowed(activity, displayId, launch)", "CountDownLatch", "Looper.getMainLooper()"):
        if feature not in android_window_provider:
            raise SystemExit("Le fournisseur d'écran virtuel doit lancer depuis l'activité XanaOS visible : " + feature)
    if "context.startActivity(launch" in android_window_provider:
        raise SystemExit("Le lancement Android ne doit pas utiliser le contexte global de l'application.")
    if "current.setLaunchActivity(context);" not in android_window_service:
        raise SystemExit("L'activité active de XanaOS n'est pas transmise au service de fenêtres.")
    for feature in ("OPEN_MODE_AUTO", "OPEN_MODE_WINDOW", "OPEN_MODE_FULLSCREEN",
                    "launchFullscreenFallback", "previouslyIncompatible", "WINDOW_RENDER_TIMEOUT_MS",
                    "rememberWindowCompatibility", "confirmUsableWindow"):
        if feature not in android_window_service:
            raise SystemExit("Le mode hybride Android fenêtre/plein écran est incomplet : " + feature)
    if "launchFullscreen(ComponentName component)" not in android_window_provider or \
       "FLAG_ACTIVITY_RESET_TASK_IF_NEEDED" not in android_window_provider:
        raise SystemExit("Le lancement Android de repli sur l'écran principal est absent.")
    if "hasVisibleContent()" not in android_window_surface:
        raise SystemExit("La détection du contenu visible des écrans virtuels est absente.")
    if "window.hasUsableFrame" not in android_window_host:
        raise SystemExit("Le gestionnaire de fenêtres ne remonte pas les trames réellement exploitables.")
    for feature in ("showOpenMode(app)", "AndroidWindowService.openModePreferenceKey(app.packageName)"):
        if feature not in android_apps:
            raise SystemExit("Le choix du mode d'ouverture par application est absent : " + feature)
    for feature in ("xanaos_android_apps_mode_auto", "xanaos_android_apps_mode_window",
                    "xanaos_android_apps_mode_fullscreen", "xanaos_android_apps_open_mode"):
        if feature not in xanaos_strings:
            raise SystemExit("Un libellé du mode hybride est absent : " + feature)
    for feature in ("AndroidWindowFrameStore", "AndroidWindowHost", "AndroidWindowSurface",
                    "new AndroidVirtualDisplayProvider(context)", "host.open(", "dispatchTouch",
                    'case "R"', 'case "C"'):
        if feature not in android_window_service:
            raise SystemExit("Le service de fenêtres Android est incomplet : " + feature)
    for feature in ("0x58414E41", "MAX_WIDTH = 1920", "MAX_HEIGHT = 1600", "mapped.putLong(8, complete)"):
        if feature not in android_window_frame_store:
            raise SystemExit("Le stockage d'images des fenêtres Windows est incomplet : " + feature)
    if "import java.lang.invoke.VarHandle" in android_window_frame_store or "VarHandle.releaseFence()" in android_window_frame_store:
        raise SystemExit("La barrière mémoire ne doit pas introduire une référence DEX directe non disponible sur API 26.")
    for feature in ("GestureDescription.Builder()", 'getMethod("setDisplayId", int.class)',
                    "setDisplay.invoke(builder, displayId)", "dispatchGesture("):
        if feature not in accessibility_service:
            raise SystemExit("Le routage tactile Android est incomplet : " + feature)
    if "catch (ReflectiveOperationException | RuntimeException error)" not in accessibility_service:
        raise SystemExit("Les erreurs de réflexion du routage tactile doivent être interceptées.")
    if "output.isValid()" not in android_window_provider or "output.isValid;" in android_window_provider:
        raise SystemExit("La validité de Surface doit utiliser la méthode publique isValid().")
    for feature in ('android:canPerformGestures="true"', 'android:canRetrieveWindowContent="false"'):
        if feature not in accessibility_xml:
            raise SystemExit("La configuration du service tactile est incorrecte : " + feature)
    if 'android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"' not in manifest:
        raise SystemExit("Le service tactile doit être lié exclusivement par le système Android.")
    if "xanaos_accessibility_service_description" not in android_windows_strings:
        raise SystemExit("Les libellés du service d'accessibilité XanaOS sont absents.")
    if 'void startWindowsProgram(String command)' not in main_activity:
        raise SystemExit("Le shell PocketNT ne sait pas lancer le helper Windows.")
    if "session.kernel.updateXanaOSProgram();" not in main_activity:
        raise SystemExit("Le helper Win32 n'est pas actualisé dans les rootfs Windows déjà installés.")
    for feature in ("void updateXanaOSProgram()", 'getAssets().open("xanaosandroid.exe")',
                    "System32/XanaOSAndroid.exe"):
        if feature not in kernel:
            raise SystemExit("La mise à jour ciblée du helper Windows est incomplète : " + feature)
    if 'android.permission.BIND_ACCESSIBILITY_SERVICE' not in manifest:
        raise SystemExit("Le service de gestes tactiles n'est pas déclaré.")
    if 'xanaosandroid.exe' not in kernel or 'xanaosandroid.exe' not in native_build:
        raise SystemExit("Le helper Win32 n'est pas copié dans Windows/System32 et les assets APK.")
    driver_asset_lines = [
        line.strip() for line in native_build.splitlines()
        if line.strip().startswith("for f in pntshell.exe xanaosandroid.exe pnt{")
        and line.strip().endswith("{,64,32}.dll; do")
    ]
    if len(driver_asset_lines) != 1:
        raise SystemExit("La boucle d'assets PocketNT avec le helper XanaOS est absente ou ambiguë.")
    driver_names = set(driver_asset_lines[0].split("pnt{", 1)[1].split("}", 1)[0].split(","))
    required_driver_families = {"video", "camera", "mf", "devenum", "capture"}
    missing_driver_families = sorted(required_driver_families - driver_names)
    if missing_driver_families:
        raise SystemExit(
            "Les pilotes PocketNT caméra/vidéo/capture sont absents des assets APK : "
            + ", ".join(missing_driver_families)
        )
    for family in ("video", "camera", "mf", "devenum", "capture"):
        for suffix, source_name, target_dir, target_name in (
            ("", f"pnt{family}.dll", "System32", f"pnt{family}.dll"),
            ("64", f"pnt{family}64.dll", "System32", f"pnt{family}64.dll"),
            ("32", f"pnt{family}32.dll", "SysWOW64", f"pnt{family}.dll"),
        ):
            entry = f'{{"{source_name}", "{target_dir}/{target_name}"}}'
            if entry not in kernel:
                raise SystemExit(
                    "Kernel.updatePrograms() ne préserve pas le pilote dans les rootfs existants : " + entry
                )
    if 'cp "$ROOT/build/android/pntvideo" "$OUT/apk/lib/arm64-v8a/libpntvideo.so"' not in native_build:
        raise SystemExit("La bibliothèque native de décodage vidéo pntvideo.so n'est pas empaquetée.")
    for feature in ("ImageReader.newInstance", "PixelFormat.RGBA_8888", "acquireLatestImage",
                    "getRowStride", "getPixelStride", "image.close()"):
        if feature not in android_window_surface:
            raise SystemExit("Le transport de trames Android est incomplet : " + feature)
    for feature in ("setOnItemLongClickListener", "new Intent(this, AppsActivity.class)",
                    "ACTION_APPLICATION_DETAILS_SETTINGS", "Intent.ACTION_DELETE",
                    "AndroidAppBridge.launchEmbedded", "AndroidAppBridge.createDesktopShortcut",
                    "Intent.ACTION_PACKAGE_ADDED", "Intent.ACTION_PACKAGE_REMOVED",
                    "Intent.ACTION_PACKAGE_REPLACED", "Intent.ACTION_PACKAGE_CHANGED",
                    "registerPackageChanges()", "unregisterPackageChanges()"):
        if feature not in android_apps:
            raise SystemExit("Le catalogue doit détecter les nouvelles applications Android et les lancer en fenêtre : " + feature)
    for feature in ("xanaos_android_apps_windows", "xanaos_android_apps_add_favorite",
                    "xanaos_android_apps_remove_favorite"):
        if feature not in xanaos_strings:
            raise SystemExit("Libellé de favori manquant : " + feature)
    for feature in ("Users/user/Desktop", "XanaOSAndroid.exe", "launchEmbedded", "AndroidWindowService.poll(host)",
                    "component.flattenToString()", ".bat", "safePackage"):
        if feature not in app_bridge:
            raise SystemExit("Le pont vers le bureau Windows est incomplet : " + feature)
    for feature in ("AndroidAppBridge.start(this)", "AndroidAppBridge.stop(this)", "R.string.xanaos_gamepad_diagnostics"):
        if feature not in main_activity:
            raise SystemExit("Le pont ou le diagnostic n'est pas raccordé : " + feature)
    for feature in ("knownButtons", "d.hasKeys(knownButtons)", "getMotionRange(MotionEvent.AXIS_X"):
        if feature not in gamepads:
            raise SystemExit("Le filtre de manettes est incomplet : " + feature)
    for feature in ("Gamepads.is(device)", "onGenericMotionEvent", "onKeyDown", "onKeyUp", "getMotionRanges"):
        if feature not in gamepad_diagnostics:
            raise SystemExit("Le diagnostic des manettes est incomplet : " + feature)

    native_helper = Path(__file__).resolve().parents[1] / "xanaos/windows/XanaOSAndroidWindow.cpp"
    if not native_helper.is_file():
        raise SystemExit("Le helper natif Win32 des fenêtres Android est absent.")
    helper_text = native_helper.read_text(encoding="utf-8")
    for feature in ("CreateWindowExW", "CreateFileMappingW", "StretchDIBits", "XanaOSAndroidWindow",
                    "WM_LBUTTONDOWN", "WM_SIZE", "ProgramData\\\\XanaOS\\\\windows"):
        if feature not in helper_text:
            raise SystemExit("Le helper Win32 ne possède pas son pont fenêtre/image/entrée : " + feature)
    if "status == 5" not in helper_text:
        raise SystemExit("Le helper Win32 ne ferme pas la fenêtre provisoire après le repli plein écran.")
    print("Vérification réussie : catalogue Android hybride, repli plein écran, fenêtres Win32, écran virtuel et tactile facultatif.")


if __name__ == "__main__":
    main()
