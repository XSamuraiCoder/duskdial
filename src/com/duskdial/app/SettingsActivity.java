package com.duskdial.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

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
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        screen = new SettingsScreen(this, Prefs.get(this), ClockView.newFace(this), this);
        setContentView(screen.root);
        if (state == null) screen.enter();
        if (state == null && !askForOverlay() && updatable()) Updater.check(this, false);
    }

    /** Once, explain and ask for permission to draw on top of other apps (the floating clock). */
    private boolean askForOverlay() {
        if (Settings.canDrawOverlays(this) || Prefs.get(this).getBoolean("askedOverlay", false)) return false;
        Prefs.get(this).edit().putBoolean("askedOverlay", true).apply();
        new AlertDialog.Builder(this)
                .setTitle("Show on top of other apps?")
                .setMessage("This lets Duskdial float a small clock over other apps. "
                        + "You can turn the floating clock off at any time.")
                .setPositiveButton("Allow", (dialog, which) -> requestOverlay())
                .setNegativeButton("Not now", null)
                .show();
        return true;
    }

    private void requestOverlay() {
        waitingForPermission = true;
        Toast.makeText(this, "Allow Duskdial to display over other apps, then come back",
                Toast.LENGTH_LONG).show();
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

    @Override protected void onResume() {
        super.onResume();
        screen.sync();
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

    private boolean waitingForPermission;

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
            requestOverlay();
            return;
        }
        // The service starts and stops a moment later.
        screen.root.postDelayed(screen::showFloating, 300);
    }

    @Override public void editWidgets() {
        startActivity(new Intent(this, ClockActivity.class).putExtra("edit", true));
    }

    @Override public void setScreensaver() {
        Toast.makeText(this, "Turn on Screen saver and pick Duskdial", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
        }
    }

    @Override public void choosePhoto() {
        startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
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
        for (Uri uri : chosen) {
            File temp = new File(getCacheDir(), "new" + saved.size());
            try {
                save(uri, temp);
                saved.add(temp);
            } catch (IOException e) {
                Toast.makeText(this, "Could not load one of those pictures", Toast.LENGTH_LONG).show();
            }
        }
        if (saved.isEmpty()) return;
        for (File old : Prefs.photos(this)) old.delete();
        for (int i = 0; i < saved.size(); i++) {
            saved.get(i).renameTo(new File(getFilesDir(), String.format(Locale.ROOT, "photo%02d.jpg", i)));
        }
        Prefs.get(this).edit().putInt("scene", Scenes.PHOTOS).apply();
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
