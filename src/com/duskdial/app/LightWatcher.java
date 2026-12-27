package com.duskdial.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Decides whether the room is dark, and how bright the screen should be to suit it. The level has to stay across the line for a moment, and has to
 * rise well above it to count as light again, so a passing shadow does not make the screen flicker.
 */
final class LightWatcher implements SensorEventListener {
    private static final long SETTLE_MS = 2500;

    private final SensorManager sensors;
    private final Sensor sensor;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable changed, brighter;
    private float target = -1, level = -1; // screen brightness wanted, and on its way there
    private float threshold;
    private boolean dark, known, pending, listening;

    private final Runnable flip = () -> {
        pending = false;
        dark = !dark;
        notifyChange();
    };

    /** Eases towards the room, evenly to the eye, rather than jumping. */
    private final Runnable ease = new Runnable() {
        @Override public void run() {
            boolean there = Math.abs(Math.log(target / level)) < 0.04;
            level = there ? target : (float) (level * Math.pow(target / level, 0.2));
            brighter.run();
            if (!there) handler.postDelayed(this, 50);
        }
    };

    /** Screen brightness, 0 to 1, that is comfortable in this much light. */
    static float comfortable(float lux) {
        double t = Math.log10(1 + Math.max(0, lux)) / Math.log10(3001);
        return (float) Math.min(1, 0.01 + 0.99 * Math.pow(t, 2.2));
    }

    /** The brightness to use now, or -1 before the first reading. */
    float brightness() {
        return level;
    }

    /** `changed` hears about dark and light; `brighter` about every step of brightness. */
    LightWatcher(Context c, Runnable changed, Runnable brighter) {
        this.brighter = brighter;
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
        handler.removeCallbacks(ease);
    }

    private void notifyChange() {
        changed.run();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        float lux = event.values[0], wantedLevel = comfortable(lux);
        if (!known) level = target = wantedLevel;
        // Small wobbles in the light are not worth a change anyone could see.
        if (Math.abs(Math.log(wantedLevel / target)) > 0.2) {
            target = wantedLevel;
            handler.removeCallbacks(ease);
            handler.postDelayed(ease, 600); // a passing hand is gone by then
        }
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
