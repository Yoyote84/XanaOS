package com.pocketnt.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A Windows-style app catalogue for Android apps installed on the phone.
 * Apps remain native Android activities; they are launched above the PocketNT desktop.
 */
public final class AndroidAppsActivity extends Activity {
    private final List<AndroidApp> all = new ArrayList<>();
    private final List<AndroidApp> shown = new ArrayList<>();
    private EditText search;
    private GridView grid;
    private TextView count;
    private int ink, faint, card, border;
    private AppsAdapter adapter;

    private static final class AndroidApp {
        final String label;
        final ComponentName component;
        final Drawable icon;

        AndroidApp(String label, ComponentName component, Drawable icon) {
            this.label = label;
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

        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int background = dark ? 0xFF17191D : 0xFFF3F5F9;
        card = dark ? 0xFF242832 : 0xFFFFFFFF;
        border = dark ? 0xFF3B414D : 0xFFD9DEE8;
        ink = dark ? 0xFFF4F6FA : 0xFF172033;
        faint = dark ? 0xFFADB6C5 : 0xFF667085;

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

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(14), 0, dp(14), 0);
        searchBox.setBackground(round(card, 13, border));
        TextView magnifier = text("\u2315", 21, faint);
        searchBox.addView(magnifier, new LinearLayout.LayoutParams(dp(24), -2));
        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(ink);
        search.setHintTextColor(faint);
        search.setHint(R.string.xanaos_android_apps_search);
        search.setBackgroundColor(0x00000000);
        search.setPadding(dp(8), 0, 0, 0);
        search.setSelectAllOnFocus(false);
        searchBox.addView(search, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, dp(48));
        searchLp.topMargin = dp(18);
        searchLp.bottomMargin = dp(12);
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
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        View separator = new View(this);
        separator.setBackgroundColor(border);
        page.addView(separator, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

        TextView desktop = text(getString(R.string.xanaos_android_apps_desktop), 14, ink);
        desktop.setGravity(Gravity.CENTER);
        desktop.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        desktop.setBackground(touched());
        desktop.setMinHeight(dp(48));
        desktop.setOnClickListener(v -> returnToDesktop());
        LinearLayout.LayoutParams desktopLp = new LinearLayout.LayoutParams(-1, dp(48));
        desktopLp.topMargin = dp(8);
        page.addView(desktop, desktopLp);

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

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
    }

    /** Only activities that Android itself exposes as launchable apps are listed. */
    private void loadApps() {
        all.clear();
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> matches = pm.queryIntentActivities(launcher, PackageManager.MATCH_DEFAULT_ONLY);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo match : matches) {
            if (match.activityInfo == null) continue;
            String packageName = match.activityInfo.packageName;
            if (getPackageName().equals(packageName)) continue;
            ComponentName component = new ComponentName(packageName, match.activityInfo.name);
            if (!seen.add(component.flattenToString())) continue;
            CharSequence name = match.loadLabel(pm);
            if (name == null || name.length() == 0) name = match.activityInfo.name;
            Drawable icon;
            try {
                icon = match.loadIcon(pm);
            } catch (RuntimeException error) {
                icon = getDrawable(android.R.drawable.sym_def_app_icon);
            }
            all.add(new AndroidApp(name.toString(), component, icon));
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
            if (query.isEmpty() || app.label.toLowerCase(Locale.ROOT).contains(query)
                    || app.component.getPackageName().toLowerCase(Locale.ROOT).contains(query)) {
                shown.add(app);
            }
        }
        count.setText(getString(R.string.xanaos_android_apps_count, shown.size()));
        adapter.notifyDataSetChanged();
    }

    private void open(AndroidApp app) {
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component);
        try {
            startActivity(launch);
        } catch (Exception error) {
            Toast.makeText(this, getString(R.string.xanaos_android_apps_unavailable, app.label),
                    Toast.LENGTH_LONG).show();
            loadApps();
        }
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
            cell.setContentDescription(app.label);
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
