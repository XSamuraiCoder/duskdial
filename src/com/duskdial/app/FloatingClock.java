package com.duskdial.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextClock;

/**
 * A small clock drawn over other apps. Drag to move, tap to open the full clock, hold to close.
 * TextClock only redraws when the minute changes, so it costs next to nothing.
 */
public class FloatingClock extends Service {
    static boolean running;

    private WindowManager windows;
    private TextClock view;
    private WindowManager.LayoutParams place;
    private final SharedPreferences.OnSharedPreferenceChangeListener settings = (p, key) -> {
        if ("h24".equals(key)) format();
    };

    /** Follows the phone's 12 or 24-hour setting until one is chosen in the app. */
    private void format() {
        SharedPreferences prefs = Prefs.get(this);
        boolean chosen = prefs.contains("h24"), h24 = prefs.getBoolean("h24", true);
        view.setFormat12Hour(chosen && h24 ? "HH:mm" : "h:mm");
        view.setFormat24Hour(chosen && !h24 ? "h:mm" : "HH:mm");
    }

    /** Without this a drag past the edge has to be undone before the clock moves again. */
    private void keepOnScreen() {
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        int w = Math.max(view.getWidth(), Ui.dp(this, 80)), h = Math.max(view.getHeight(), Ui.dp(this, 40));
        place.x = Math.max(0, Math.min(place.x, screen.widthPixels - w));
        place.y = Math.max(0, Math.min(place.y, screen.heightPixels - h));
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        // Android requires a notification for anything that stays on screen.
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("float", "Floating clock",
                NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "float")
                .setSmallIcon(R.drawable.icon_front)
                .setContentTitle("Floating clock is on")
                .setContentText("Hold the clock to close it")
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build());
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (view == null) show();
        return START_STICKY;
    }

    private void show() {
        final SharedPreferences prefs = Prefs.get(this);
        windows = getSystemService(WindowManager.class);
        view = new TextClock(this);
        format();
        prefs.registerOnSharedPreferenceChangeListener(settings);
        view.setTextSize(20);
        view.setTextColor(Ui.TEXT);
        view.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        view.setBackground(Ui.box(0xD9131315, Ui.dp(this, 24)));

        place = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        place.gravity = Gravity.TOP | Gravity.LEFT;
        place.x = prefs.getInt("floatX", Ui.dp(this, 16));
        place.y = prefs.getInt("floatY", Ui.dp(this, 40));
        keepOnScreen();

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        final Runnable close = () -> {
            stopSelf();
        };
        view.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startX, startY;
            private boolean moved, held;
            private final Runnable hold = () -> {
                held = true;
                close.run();
            };

            @Override public boolean onTouch(View v, MotionEvent e) {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = place.x;
                        startY = place.y;
                        moved = held = false;
                        v.postDelayed(hold, 700);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (held || !moved && Math.hypot(dx, dy) < slop) return true;
                        moved = true;
                        v.removeCallbacks(hold);
                        place.x = startX + (int) dx;
                        place.y = startY + (int) dy;
                        keepOnScreen();
                        windows.updateViewLayout(v, place);
                        return true;
                    default:
                        v.removeCallbacks(hold);
                        if (held) return true;
                        if (moved) {
                            prefs.edit().putInt("floatX", place.x).putInt("floatY", place.y).apply();
                        } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                            startActivity(new Intent(FloatingClock.this, ClockActivity.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                        }
                        return true;
                }
            }
        });
        windows.addView(view, place);
        running = true;
    }

    // Keep it on screen after rotating.
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (view == null) return;
        keepOnScreen();
        windows.updateViewLayout(view, place);
    }

    @Override public void onDestroy() {
        if (view != null && view.isAttachedToWindow()) windows.removeView(view);
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(settings);
        view = null;
        running = false;
        super.onDestroy();
    }
}
