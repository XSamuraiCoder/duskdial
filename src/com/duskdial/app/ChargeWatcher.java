package com.duskdial.app;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

/**
 * Opens the clock when the phone is put on the charger. Android tells only running apps about the
 * charger, so this has to stay running; it does nothing at all until then.
 *
 * The approach, and the use of gravity to tell which way the phone lies, come from Nightstand by
 * Ian Dela Cruz (MIT licence, see THIRD_PARTY.md).
 */
public class ChargeWatcher extends Service implements SensorEventListener {
    /** In the order of Prefs.ON_CHARGE. */
    private static final int OFF = 0, ALWAYS = 1, SIDEWAYS = 2, LOCKED = 3, WIRELESS = 4;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::plugged;
    private boolean feeling; // which way is down
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent change) {
            handler.removeCallbacks(check);
            stopFeeling();
            // How it is charging, and the lock, take a moment to be known.
            if (Intent.ACTION_POWER_CONNECTED.equals(change.getAction())) handler.postDelayed(check, 1000);
        }
    };

    static int choice(Context c) {
        return Prefs.get(c).getInt("onCharge", OFF);
    }

    /** Starts or stops it, whichever the setting asks for. */
    static void follow(Context c) {
        Intent service = new Intent(c, ChargeWatcher.class);
        try {
            if (choice(c) == OFF) c.stopService(service);
            else c.startForegroundService(service);
        } catch (IllegalStateException e) {
            // Not allowed at this moment; opening the app tries again.
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        IntentFilter changes = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        changes.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(power, changes); // only Android itself can send these
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("charge", "Open when charging",
                NotificationManager.IMPORTANCE_MIN));
        startForeground(2, new Notification.Builder(this, "charge")
                .setSmallIcon(R.drawable.icon_front)
                .setContentTitle("Waiting for the charger")
                .setContentText("The clock opens when the phone charges")
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build());
        return START_STICKY;
    }

    private void plugged() {
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int source = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (source == 0) return; // taken off again
        switch (choice(this)) {
            case ALWAYS:
                open();
                break;
            case SIDEWAYS: {
                SensorManager sensors = getSystemService(SensorManager.class);
                Sensor gravity = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                if (gravity == null) open();
                else feeling = sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_NORMAL);
                break;
            }
            case LOCKED:
                if (getSystemService(KeyguardManager.class).isKeyguardLocked()) open();
                break;
            case WIRELESS:
                if (source == BatteryManager.BATTERY_PLUGGED_WIRELESS) open();
                break;
            default:
        }
    }

    /** Most of its weight along the short side: it stands or leans on its long edge. */
    @Override public void onSensorChanged(SensorEvent e) {
        if (!feeling || Math.abs(e.values[0]) < 7) return;
        stopFeeling();
        open();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void stopFeeling() {
        if (feeling) getSystemService(SensorManager.class).unregisterListener(this);
        feeling = false;
    }

    private void open() {
        // Android lets an app open itself only if it may draw over others.
        if (!Settings.canDrawOverlays(this)) return;
        startActivity(new Intent(this, ClockActivity.class).putExtra("charge", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(check);
        stopFeeling();
        unregisterReceiver(power);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    /** Starts it again after the phone restarts or the app is updated. */
    public static class Restart extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent intent) {
            if (choice(c) != OFF) follow(c);
        }
    }
}
