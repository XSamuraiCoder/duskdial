package com.duskdial.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Decides whether the room is dark. The level has to stay across the line for a moment, and has to
 * rise well above it to count as light again, so a passing shadow does not make the screen flicker.
 */
final class LightWatcher implements SensorEventListener {
    private static final long SETTLE_MS = 2500;

    private final SensorManager sensors;
    private final Sensor sensor;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable changed;
    private float threshold;
    private boolean dark, known, pending, listening;

    private final Runnable flip = () -> {
        pending = false;
        dark = !dark;
        notifyChange();
    };

    LightWatcher(Context c, Runnable changed) {
        sensors = c.getSystemService(SensorManager.class);
        sensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
        this.changed = changed;
    }

    boolean available() {
        return sensor != null;
    }

    boolean dark() {
        return dark;
    }

    void start(float darkBelowLux) {
        threshold = darkBelowLux;
        if (listening || sensor == null) return;
        listening = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    void stop() {
        if (listening) sensors.unregisterListener(this);
        listening = known = pending = false;
        handler.removeCallbacks(flip);
    }

    private void notifyChange() {
        changed.run();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        float lux = event.values[0];
        if (!known) { // the first reading applies at once
            known = true;
            dark = lux < threshold;
            notifyChange();
            return;
        }
        boolean wanted = dark ? lux < threshold * 2 + 3 : lux < threshold;
        if (wanted != dark && !pending) {
            pending = true;
            handler.postDelayed(flip, SETTLE_MS);
        } else if (wanted == dark && pending) {
            pending = false;
            handler.removeCallbacks(flip);
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
}
