package com.pocketnt.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * XanaOS Android catalogue. Applications stay native Android activities.
 * Long press opens the management actions for the selected application.
 */
public final class AndroidAppsActivity extends Activity {
    private static final String PREFS = "xanaos_android_apps";
    private static final String FAVORITES = "favorites";

    private final List<AndroidApp> all = new ArrayList<>();
    private final List<AndroidApp> shown = new ArrayList<>();
    private EditText search;
    private GridView grid;
    private TextView count;
    private TextView windowsTab;
    private TextView allTab;
    private TextView favoritesTab;
    private int ink, faint, card, border, selected;
    private AppsAdapter adapter;
    private SharedPreferences preferences;
    private Set<String> favorites = new HashSet<>();
    private boolean favoritesOnly;
    private boolean packageReceiverRegistered;
    private static final long PACKAGE_REFRESH_DELAY_MS = 350L;
    private final Handler packageRefreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshPackageCatalogue = this::loadApps;
    private final BroadcastReceiver packageChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            // PackageManager can briefly return a stale launcher list while the package
            // broadcast is being delivered. Debounce and query after installation settles.
            packageRefreshHandler.removeCallbacks(refreshPackageCatalogue);
            packageRefreshHandler.postDelayed(refreshPackageCatalogue, PACKAGE_REFRESH_DELAY_MS);
        }
    };

    private static final class AndroidApp {
        final String label;
        final String packageName;
        final ComponentName component;
        final Drawable icon;

        AndroidApp(String label, String packageName, ComponentName component, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.component = component;
            this.icon = icon;
        }
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Older.themed(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        favorites = new HashSet<>(preferences.getStringSet(FAVORITES, Collections.emptySet()));

        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int background = dark ? 0xFF17191D : 0xFFF3F5F9;
        card = dark ? 0xFF242832 : 0xFFFFFFFF;
        border = dark ? 0xFF3B414D : 0xFFD9DEE8;
        ink = dark ? 0xFFF4F6FA : 0xFF172033;
        faint = dark ? 0xFFADB6C5 : 0xFF667085;
        selected = dark ? 0xFF334A70 : 0xFFE1EBFF;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(background);
        page.setPadding(dp(18), dp(18), dp(18), dp(10));

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(getString(R.string.xanaos_android_apps), 22, ink);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        TextView subtitle = text(getString(R.string.xanaos_android_apps_subtitle), 12, faint);
        subtitle.setPadding(0, dp(3), 0, 0);
        titles.addView(title);
        titles.addView(subtitle);
        heading.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        count = text("", 12, faint);
        count.setGravity(Gravity.CENTER);
        heading.addView(count, new LinearLayout.LayoutParams(-2, -2));
        page.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        windowsTab = tab(getString(R.string.xanaos_android_apps_windows), false);
        windowsTab.setOnClickListener(v -> startActivity(new Intent(this, AppsActivity.class)));
        allTab = tab(getString(R.string.xanaos_android_apps_all), false);
        favoritesTab = tab(getString(R.string.xanaos_android_apps_favorites), true);
        tabs.addView(windowsTab, new LinearLayout.LayoutParams(0, dp(38), 1));
        LinearLayout.LayoutParams androidLp = new LinearLayout.LayoutParams(0, dp(38), 1);
        androidLp.leftMargin = dp(6);
        tabs.addView(allTab, androidLp);
        LinearLayout.LayoutParams favoriteLp = new LinearLayout.LayoutParams(0, dp(38), 1);
        favoriteLp.leftMargin = dp(6);
        tabs.addView(favoritesTab, favoriteLp);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(-1, dp(38));
        tabsLp.topMargin = dp(14);
        page.addView(tabs, tabsLp);
        updateTabs();

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(14), 0, dp(14), 0);
        searchBox.setBackground(round(card, 13, border));
        TextView magnifier = text("⌕", 21, faint);
        searchBox.addView(magnifier, new LinearLayout.LayoutParams(dp(24), -2));
        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(ink);
        search.setHintTextColor(faint);
        search.setHint(R.string.xanaos_android_apps_search);
        search.setBackgroundColor(0x00000000);
        search.setPadding(dp(8), 0, 0, 0);
        searchBox.addView(search, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, dp(48));
        searchLp.topMargin = dp(12);
        searchLp.bottomMargin = dp(10);
        page.addView(searchBox, searchLp);

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(92));
        grid.setHorizontalSpacing(dp(7));
        grid.setVerticalSpacing(dp(7));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(android.R.color.transparent);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(3), 0, dp(8));
        adapter = new AppsAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> open(shown.get(position)));
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            showActions(shown.get(position));
            return true;
        });
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        View separator = new View(this);
        separator.setBackgroundColor(border);
        page.addView(separator, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        TextView diagnostics = footerButton(getString(R.string.xanaos_gamepad_diagnostics));
        diagnostics.setOnClickListener(v -> startActivity(new Intent(this, GamepadDiagnosticsActivity.class)));
        footer.addView(diagnostics, new LinearLayout.LayoutParams(0, dp(48), 1));

        TextView desktop = footerButton(getString(R.string.xanaos_android_apps_desktop));
        desktop.setOnClickListener(v -> returnToDesktop());
        LinearLayout.LayoutParams desktopLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        desktopLp.leftMargin = dp(8);
        footer.addView(desktop, desktopLp);

        TextView touch = footerButton(getString(R.string.xanaos_android_windows_enable_touch));
        touch.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.xanaos_android_windows_enable_touch)
                .setMessage(R.string.xanaos_android_windows_touch_explanation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) ->
                        XanaOSInputAccessibilityService.openSettings(this))
                .show());
        LinearLayout.LayoutParams touchLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        touchLp.leftMargin = dp(8);
        footer.addView(touch, touchLp);

        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, dp(48));
        footerLp.topMargin = dp(8);
        page.addView(footer, footerLp);

        FrameLayout root = new FrameLayout(this);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { filter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        Older.colourBars(getWindow(), dark);
    }

    private TextView tab(String label, boolean favoritesTabValue) {
        TextView view = text(label, 13, ink);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setBackground(touched());
        view.setOnClickListener(v -> {
            favoritesOnly = favoritesTabValue;
            updateTabs();
            filter();
        });
        return view;
    }

    private void updateTabs() {
        if (windowsTab == null || allTab == null || favoritesTab == null) return;
        windowsTab.setTextColor(faint);
        windowsTab.setBackground(round(card, 11, border));
        allTab.setTextColor(favoritesOnly ? faint : ink);
        favoritesTab.setTextColor(favoritesOnly ? ink : faint);
        allTab.setBackground(round(favoritesOnly ? card : selected, 11, border));
        favoritesTab.setBackground(round(favoritesOnly ? selected : card, 11, border));
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerPackageChanges();
        loadApps();
    }

    @Override
    protected void onPause() {
        packageRefreshHandler.removeCallbacks(refreshPackageCatalogue);
        unregisterPackageChanges();
        super.onPause();
    }

    private void registerPackageChanges() {
        if (packageReceiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packageChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(packageChanges, filter);
        }
        packageReceiverRegistered = true;
    }

    private void unregisterPackageChanges() {
        if (!packageReceiverRegistered) return;
        try {
            unregisterReceiver(packageChanges);
        } catch (IllegalArgumentException ignored) {
            // Lifecycle teardown may race a package broadcast on some Android builds.
        }
        packageReceiverRegistered = false;
    }

    /** Android's launcher visibility gives us every app that exposes a launchable activity. */
    private void loadApps() {
        all.clear();
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> matches = pm.queryIntentActivities(launcher, 0);
        Set<String> seenPackages = new HashSet<>();
        for (ResolveInfo match : matches) {
            if (match.activityInfo == null) continue;
            String packageName = match.activityInfo.packageName;
            if (getPackageName().equals(packageName) || !seenPackages.add(packageName)) continue;
            ComponentName component = new ComponentName(packageName, match.activityInfo.name);
            CharSequence name = match.loadLabel(pm);
            if (name == null || name.length() == 0) name = packageName;
            Drawable icon;
            try {
                icon = match.loadIcon(pm);
            } catch (RuntimeException error) {
                icon = getDrawable(android.R.drawable.sym_def_app_icon);
            }
            all.add(new AndroidApp(name.toString(), packageName, component, icon));
        }
        Collator collator = Collator.getInstance(Locale.getDefault());
        Collections.sort(all, (a, b) -> collator.compare(a.label, b.label));
        filter();
    }

    private void filter() {
        if (search == null) return;
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (AndroidApp app : all) {
            if (favoritesOnly && !favorites.contains(app.packageName)) continue;
            if (query.isEmpty() || app.label.toLowerCase(Locale.ROOT).contains(query)
                    || app.packageName.toLowerCase(Locale.ROOT).contains(query)) {
                shown.add(app);
            }
        }
        count.setText(getString(R.string.xanaos_android_apps_count, shown.size()));
        adapter.notifyDataSetChanged();
    }

    private void open(AndroidApp app) {
        try {
            AndroidAppBridge.launchEmbedded(this, app.packageName, app.component, app.label);
            returnToDesktop();
        } catch (IOException | RuntimeException error) {
            String detail = error.getMessage() == null ? "Erreur inconnue" : error.getMessage();
            Toast.makeText(this, getString(R.string.xanaos_android_windows_launch_failed, detail),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void showActions(AndroidApp app) {
        String favoriteAction = favorites.contains(app.packageName)
                ? getString(R.string.xanaos_android_apps_remove_favorite)
                : getString(R.string.xanaos_android_apps_add_favorite);
        String[] actions = {
                getString(R.string.xanaos_android_apps_open),
                getString(R.string.xanaos_android_apps_open_mode),
                getString(R.string.xanaos_android_apps_settings),
                getString(R.string.xanaos_android_apps_create_shortcut),
                favoriteAction,
                getString(R.string.xanaos_android_apps_uninstall)
        };
        new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setItems(actions, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            open(app);
                            break;
                        case 1:
                            showOpenMode(app);
                            break;
                        case 2:
                            openSettings(app);
                            break;
                        case 3:
                            createDesktopShortcut(app);
                            break;
                        case 4:
                            toggleFavorite(app);
                            break;
                        case 5:
                            askToUninstall(app);
                            break;
                        default:
                            break;
                    }
                })
                .show();
    }

    private void showOpenMode(AndroidApp app) {
        String key = AndroidWindowService.openModePreferenceKey(app.packageName);
        int current = preferences.getInt(key, AndroidWindowService.OPEN_MODE_AUTO);
        if (current < AndroidWindowService.OPEN_MODE_AUTO || current > AndroidWindowService.OPEN_MODE_FULLSCREEN) {
            current = AndroidWindowService.OPEN_MODE_AUTO;
        }
        String[] modes = {
                getString(R.string.xanaos_android_apps_mode_auto),
                getString(R.string.xanaos_android_apps_mode_window),
                getString(R.string.xanaos_android_apps_mode_fullscreen)
        };
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.xanaos_android_apps_open_mode_title, app.label))
                .setSingleChoiceItems(modes, current, (dialog, which) -> {
                    preferences.edit().putInt(key, which).apply();
                    Toast.makeText(this, getString(R.string.xanaos_android_apps_mode_saved, modes[which]),
                            Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openSettings(AndroidApp app) {
        try {
            Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + app.packageName));
            startActivity(settings);
        } catch (RuntimeException error) {
            Toast.makeText(this, getString(R.string.xanaos_android_apps_settings_failed),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void createDesktopShortcut(AndroidApp app) {
        try {
            AndroidAppBridge.createDesktopShortcut(this, app.packageName, app.component, app.label);
            Toast.makeText(this, getString(R.string.xanaos_android_apps_shortcut_created, app.label),
                    Toast.LENGTH_LONG).show();
        } catch (IOException | RuntimeException error) {
            Toast.makeText(this, getString(R.string.xanaos_android_apps_shortcut_failed, error.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void toggleFavorite(AndroidApp app) {
        if (favorites.contains(app.packageName)) favorites.remove(app.packageName);
        else favorites.add(app.packageName);
        preferences.edit().putStringSet(FAVORITES, new HashSet<>(favorites)).apply();
        filter();
    }

    private void askToUninstall(AndroidApp app) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.xanaos_android_apps_uninstall_title, app.label))
                .setMessage(R.string.xanaos_android_apps_uninstall_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.xanaos_android_apps_continue, (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName)));
                    } catch (RuntimeException error) {
                        Toast.makeText(this, getString(R.string.xanaos_android_apps_uninstall_failed),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private TextView footerButton(String label) {
        TextView view = text(label, 13, ink);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setBackground(touched());
        return view;
    }

    private void returnToDesktop() {
        startActivity(new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private final class AppsAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout cell;
            ImageView image;
            TextView label;
            if (recycled instanceof LinearLayout && recycled.getTag() instanceof View[]) {
                cell = (LinearLayout) recycled;
                View[] parts = (View[]) cell.getTag();
                image = (ImageView) parts[0];
                label = (TextView) parts[1];
            } else {
                cell = new LinearLayout(AndroidAppsActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(5), dp(12), dp(5), dp(8));
                cell.setBackground(touched());

                image = new ImageView(AndroidAppsActivity.this);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.addView(image, new LinearLayout.LayoutParams(dp(42), dp(42)));

                label = text("", 12, ink);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(2);
                label.setPadding(dp(2), dp(7), dp(2), 0);
                cell.addView(label, new LinearLayout.LayoutParams(-1, -2));
                cell.setTag(new View[] {image, label});
                cell.setMinimumHeight(dp(88));
            }
            AndroidApp app = shown.get(position);
            image.setImageDrawable(app.icon);
            label.setText(app.label);
            cell.setContentDescription(app.label + (favorites.contains(app.packageName) ? ", " + getString(R.string.xanaos_android_apps_favorite) : ""));
            return cell;
        }
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable round(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(Math.max(1, dp(1)), stroke);
        return shape;
    }

    private RippleDrawable touched() {
        return new RippleDrawable(ColorStateList.valueOf(0x223B82F6), round(card, 12, border), null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
