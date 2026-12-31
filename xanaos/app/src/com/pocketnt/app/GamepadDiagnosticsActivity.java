package com.pocketnt.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/** Live diagnostic of Android controllers and the input filter used by PocketNT. */
public final class GamepadDiagnosticsActivity extends Activity
        implements InputManager.InputDeviceListener {
    private InputManager inputManager;
    private LinearLayout deviceList;
    private TextView event;
    private int ink, faint, card, border;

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
        inputManager = getSystemService(InputManager.class);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(18), dp(18), dp(12));
        page.setBackgroundColor(background);

        TextView title = text(getString(R.string.xanaos_gamepad_diagnostics), 22, ink);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        page.addView(title);

        TextView subtitle = text(getString(R.string.xanaos_gamepad_subtitle), 13, faint);
        subtitle.setPadding(0, dp(5), 0, dp(14));
        page.addView(subtitle);

        event = text(getString(R.string.xanaos_gamepad_waiting), 14, ink);
        event.setPadding(dp(14), dp(13), dp(14), dp(13));
        event.setBackground(round(card, 12, border));
        page.addView(event, new LinearLayout.LayoutParams(-1, -2));

        TextView section = text(getString(R.string.xanaos_gamepad_connected), 16, ink);
        section.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        section.setPadding(0, dp(16), 0, dp(8));
        page.addView(section);

        deviceList = new LinearLayout(this);
        deviceList.setOrientation(LinearLayout.VERTICAL);
        page.addView(deviceList, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView back = text(getString(R.string.xanaos_gamepad_back), 14, ink);
        back.setGravity(Gravity.CENTER);
        back.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        back.setBackground(round(card, 12, border));
        back.setMinHeight(dp(48));
        back.setOnClickListener(v -> returnToDesktop());
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(-1, dp(48));
        backLp.topMargin = dp(10);
        page.addView(back, backLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page, new ViewGroup.LayoutParams(-1, -1));
        setContentView(scroll);
        Older.colourBars(getWindow(), dark);
    }

    @Override
    protected void onStart() {
        super.onStart();
        inputManager.registerInputDeviceListener(this, null);
        refreshDevices();
    }

    @Override
    protected void onStop() {
        inputManager.unregisterInputDeviceListener(this);
        super.onStop();
    }

    @Override
    public void onInputDeviceAdded(int id) {
        refreshDevices();
    }

    @Override
    public void onInputDeviceRemoved(int id) {
        refreshDevices();
    }

    @Override
    public void onInputDeviceChanged(int id) {
        refreshDevices();
    }

    private void refreshDevices() {
        if (deviceList == null || inputManager == null) return;
        deviceList.removeAllViews();
        int[] ids = inputManager.getInputDeviceIds();
        int visible = 0;
        for (int id : ids) {
            InputDevice device = inputManager.getInputDevice(id);
            if (device == null || device.isVirtual()) continue;
            visible++;
            addDevice(device);
        }
        if (visible == 0) {
            TextView empty = text(getString(R.string.xanaos_gamepad_none), 14, faint);
            empty.setPadding(dp(14), dp(16), dp(14), dp(16));
            empty.setBackground(round(card, 12, border));
            deviceList.addView(empty);
        }
    }

    private void addDevice(InputDevice device) {
        boolean gamepadSource = device.supportsSource(InputDevice.SOURCE_GAMEPAD);
        boolean joystickSource = device.supportsSource(InputDevice.SOURCE_JOYSTICK);
        boolean accepted = Gamepads.is(device);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        panel.setBackground(round(card, 12, border));

        TextView name = text(device.getName(), 16, ink);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        panel.addView(name);

        TextView status = text(accepted
                ? getString(R.string.xanaos_gamepad_supported)
                : getString(R.string.xanaos_gamepad_not_supported), 13, accepted ? 0xFF16834A : 0xFFB45309);
        status.setPadding(0, dp(5), 0, dp(7));
        panel.addView(status);

        String details = getString(R.string.xanaos_gamepad_ids, device.getVendorId(), device.getProductId())
                + "\n" + getString(R.string.xanaos_gamepad_sources, hex(device.getSources()))
                + "\n" + getString(R.string.xanaos_gamepad_source_flags, gamepadSource ? "oui" : "non",
                        joystickSource ? "oui" : "non");
        panel.addView(text(details, 12, faint));

        StringBuilder ranges = new StringBuilder();
        List<InputDevice.MotionRange> motionRanges = device.getMotionRanges();
        for (InputDevice.MotionRange range : motionRanges) {
            if ((range.getSource() & InputDevice.SOURCE_JOYSTICK) == 0) continue;
            if (ranges.length() > 0) ranges.append("  ·  ");
            ranges.append(MotionEvent.axisToString(range.getAxis()))
                    .append(" [")
                    .append(String.format(Locale.ROOT, "%.1f", range.getMin()))
                    .append("…")
                    .append(String.format(Locale.ROOT, "%.1f", range.getMax()))
                    .append("]");
        }
        if (ranges.length() == 0) ranges.append(getString(R.string.xanaos_gamepad_no_axes));
        TextView axes = text(ranges.toString(), 12, faint);
        axes.setPadding(0, dp(7), 0, dp(8));
        panel.addView(axes);

        Vibrator vibrator = device.getVibrator();
        TextView vibrate = text(getString(R.string.xanaos_gamepad_test_vibration), 13, ink);
        vibrate.setGravity(Gravity.CENTER);
        vibrate.setBackground(round(0x223B82F6, 9, border));
        vibrate.setMinHeight(dp(38));
        boolean canVibrate = vibrator != null && vibrator.hasVibrator();
        vibrate.setAlpha(canVibrate ? 1f : .45f);
        vibrate.setEnabled(canVibrate);
        vibrate.setOnClickListener(v -> {
            try {
                vibrator.vibrate(VibrationEffect.createOneShot(180, 160));
                Toast.makeText(this, R.string.xanaos_gamepad_vibration_sent, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException error) {
                Toast.makeText(this, R.string.xanaos_gamepad_vibration_failed, Toast.LENGTH_SHORT).show();
            }
        });
        panel.addView(vibrate);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(9);
        deviceList.addView(panel, lp);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent motion) {
        InputDevice device = motion.getDevice();
        if (device != null && !device.isVirtual() && motion.isFromSource(InputDevice.SOURCE_JOYSTICK)
                && motion.getActionMasked() == MotionEvent.ACTION_MOVE) {
            String values = getString(R.string.xanaos_gamepad_axis_values, device.getName(),
                    axis(motion, MotionEvent.AXIS_X), axis(motion, MotionEvent.AXIS_Y),
                    axis(motion, MotionEvent.AXIS_RX), axis(motion, MotionEvent.AXIS_RY),
                    axis(motion, MotionEvent.AXIS_LTRIGGER), axis(motion, MotionEvent.AXIS_RTRIGGER),
                    axis(motion, MotionEvent.AXIS_HAT_X), axis(motion, MotionEvent.AXIS_HAT_Y));
            event.setText(values);
            return true;
        }
        return super.onGenericMotionEvent(motion);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent key) {
        InputDevice device = key.getDevice();
        if (device != null && !device.isVirtual()
                && (device.supportsSource(InputDevice.SOURCE_GAMEPAD)
                    || device.supportsSource(InputDevice.SOURCE_JOYSTICK))) {
            event.setText(getString(R.string.xanaos_gamepad_button_value,
                    device.getName(), KeyEvent.keyCodeToString(keyCode), getString(R.string.xanaos_gamepad_pressed)));
            return true;
        }
        return super.onKeyDown(keyCode, key);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent key) {
        InputDevice device = key.getDevice();
        if (device != null && !device.isVirtual()
                && (device.supportsSource(InputDevice.SOURCE_GAMEPAD)
                    || device.supportsSource(InputDevice.SOURCE_JOYSTICK))) {
            event.setText(getString(R.string.xanaos_gamepad_button_value,
                    device.getName(), KeyEvent.keyCodeToString(keyCode), getString(R.string.xanaos_gamepad_released)));
            return true;
        }
        return super.onKeyUp(keyCode, key);
    }

    private String axis(MotionEvent event, int axis) {
        return String.format(Locale.ROOT, "%.2f", event.getAxisValue(axis));
    }

    private String hex(int value) {
        return "0x" + Integer.toHexString(value);
    }

    private void returnToDesktop() {
        startActivity(new android.content.Intent(this, MainActivity.class)
                .setAction(android.content.Intent.ACTION_MAIN)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
