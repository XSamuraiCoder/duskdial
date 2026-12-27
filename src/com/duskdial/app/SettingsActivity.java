package com.duskdial.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends Activity
        implements SettingsScreen.Actions, SensorEventListener {
    private static final int MAX_PHOTOS = 20;
    private SettingsScreen screen;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // The 1.1.0 prototype could leave the screensaver switched off; put it back to normal.
        getPackageManager().setComponentEnabledSetting(new ComponentName(this, ClockDream.class),
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        // The rounded font of the Bubble digits, a little lighter.
        Ui.brand = new Typeface.Builder(getAssets(), "round.ttf")
                .setFontVariationSettings("'wght' 500, 'wdth' 100").build();
        screen = new SettingsScreen(this, Prefs.get(this), ClockView.newFace(this), this);
        setContentView(screen.root);
        if (state == null) screen.enter();
        if (state == null) asking = askForOverlay();
    }

    /** Once, explain and ask for permission to draw on top of other apps (the floating clock). */
    private boolean askForOverlay() {
        if (Settings.canDrawOverlays(this) || Prefs.get(this).getBoolean("askedOverlay", false)) return false;
        Prefs.get(this).edit().putBoolean("askedOverlay", true).apply();
        Sheet.ask(this, "Show on top of other apps?",
                "This lets OpenStandby float a small clock over other apps. On the next screen, "
                        + "allow OpenStandby, then come back. You can turn the clock off at any time.",
                "Allow", this::requestOverlay);
        return true;
    }

    private void requestOverlay() {
        waitingForPermission = true;
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    @Override public String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?"; // cannot happen for our own package
        }
    }

    @Override public boolean updatable() {
        return checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void checkUpdate() {
        Updater.check(this, true);
    }

    /** Every time the app is opened or brought back, look for a newer version. */
    @Override protected void onStart() {
        super.onStart();
        // Not on top of the first-run question.
        if (updatable() && !asking) Updater.check(this, false);
    }

    @Override protected void onResume() {
        super.onResume();
        screen.sync();
        if (ChargeWatcher.choice(this) != 0) ChargeWatcher.follow(this); // in case Android stopped it
        // Not on top of the first-run question.
        if (updatable() && !asking) Updater.resume(this);
        asking = false;
        if (waitingForPermission) {
            waitingForPermission = false;
            if (Settings.canDrawOverlays(this)) toggleFloating();
        }
        SensorManager sensors = getSystemService(SensorManager.class);
        Sensor light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
        if (light == null) screen.showLight(-1);
        else sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_UI);
    }

    @Override protected void onPause() {
        Updater.pause(this);
        getSystemService(SensorManager.class).unregisterListener(this);
        super.onPause();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        screen.showLight(event.values[0]);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    @Override public void open() {
        startActivity(new Intent(this, ClockActivity.class));
    }

    private boolean waitingForPermission, asking;

    @Override public boolean allowed(boolean installs) {
        return installs ? getPackageManager().canRequestPackageInstalls()
                : Settings.canDrawOverlays(this);
    }

    @Override public void openPermission(boolean installs) {
        startActivity(new Intent(installs ? Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
                : Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    @Override public boolean floating() {
        return FloatingClock.running;
    }

    @Override public void toggleFloating() {
        Intent service = new Intent(this, FloatingClock.class);
        if (FloatingClock.running) {
            stopService(service);
        } else if (Settings.canDrawOverlays(this)) {
            startForegroundService(service);
        } else {
            Sheet.ask(this, "Permission needed", "Allow OpenStandby to display over other apps, "
                    + "then come back.", "Open settings", this::requestOverlay);
            return;
        }
        // The service starts and stops a moment later.
        screen.root.postDelayed(screen::showFloating, 300);
    }

    @Override public void editWidgets() {
        startActivity(new Intent(this, ClockActivity.class).putExtra("edit", true));
    }

    @Override public void addWidget(int type) {
        List<Widget> widgets = Widget.load(Prefs.get(this));
        if (widgets.size() >= Widget.MAX) {
            Sheet.tell(this, "Widgets", "The screen is full. Remove one first.");
            return;
        }
        Widget widget = Widget.fresh(type);
        widget.y = widget.py = 0.5f + (widgets.size() % 4 - 1.5f) * 0.09f;
        widgets.add(widget);
        Widget.save(Prefs.get(this), widgets);
        editWidgets(); // go and put it where it belongs
    }

    @Override public void restyle() {
        int scrolled = screen.scroll.getScrollY();
        screen = new SettingsScreen(this, Prefs.get(this), ClockView.newFace(this), this);
        Ui.scrollWhenLaidOut(screen.scroll, scrolled);
        setContentView(screen.root);
        if (getSystemService(SensorManager.class).getDefaultSensor(Sensor.TYPE_LIGHT) == null) {
            screen.showLight(-1);
        }
    }

    @Override public void setScreensaver() {
        Sheet.ask(this, "Set as screensaver", "On the next screen, turn on Screen saver and pick "
                + "OpenStandby.", "Open settings", () -> {
            try {
                startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
            }
        });
    }

    @Override public void choosePhoto() {
        startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1);
    }

    @Override public void chargeChanged() {
        ChargeWatcher.follow(this);
        if (ChargeWatcher.choice(this) != 0 && !Settings.canDrawOverlays(this)) {
            Sheet.ask(this, "Permission needed", "Android only lets an app open by itself if it may display over "
                    + "other apps.", "Open settings", () -> openPermission(false));
        }
    }

    @Override public void addFont() {
        ClockActivity.pickFont(this);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request == ClockActivity.FONT && result == RESULT_OK && data != null && data.getData() != null) {
            try { // one added here is meant for everything
                Prefs.get(this).edit().putString("font", Fonts.add(this, data.getData())).apply();
                screen.sync();
            } catch (IOException e) {
                Sheet.tell(this, "Fonts", "That file could not be used. Pick a .ttf or .otf font.");
            }
            return;
        }
        if (request != 1 || result != RESULT_OK || data == null) return;
        List<Uri> chosen = new ArrayList<>();
        ClipData many = data.getClipData();
        if (many != null) {
            for (int i = 0; i < many.getItemCount() && i < MAX_PHOTOS; i++) {
                chosen.add(many.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            chosen.add(data.getData());
        }
        // Decode to temporary files first so a failure leaves the old pictures in place.
        List<File> saved = new ArrayList<>();
        boolean failed = false;
        for (Uri uri : chosen) {
            File temp = new File(getCacheDir(), "new" + saved.size());
            try {
                save(uri, temp);
                saved.add(temp);
            } catch (IOException e) {
                failed = true;
            }
        }
        if (failed) Sheet.tell(this, "Photos", "Some of those pictures could not be loaded.");
        if (saved.isEmpty()) return;
        for (File old : Prefs.photos(this)) old.delete();
        for (int i = 0; i < saved.size(); i++) {
            saved.get(i).renameTo(new File(getFilesDir(), String.format(Locale.ROOT, "photo%02d.jpg", i)));
        }
        Prefs.get(this).edit().putInt("saver", Scenes.PHOTOS).apply();
        screen.sync();
    }

    /** Keep our own downscaled, correctly rotated copy so the screensaver can always read it. */
    private void save(Uri uri, File file) throws IOException {
        Bitmap photo = ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(getContentResolver(), uri),
                (decoder, info, source) -> {
                    int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    decoder.setTargetSampleSize(Math.max(1, longest / 1600));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
        try (OutputStream out = new FileOutputStream(file)) {
            photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
    }
}
