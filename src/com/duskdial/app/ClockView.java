package com.duskdial.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The running clock. In the activity it slides between screensavers under your
 * finger, cross-fades themes and reports taps; the screensaver and preview just display.
 */
final class ClockView extends View {
    static final int NORMAL = 0, SAVING = 1, BLANK = 2;

    /** Told when the screen should change: power level, and brightness (negative: the phone's own). */
    interface Power {
        void screen(int level, float brightness);
    }

    /** Brightness and refresh rate for a power level. */
    static void apply(Window window, Display display, int level, float brightness) {
        WindowManager.LayoutParams p = window.getAttributes();
        p.screenBrightness = brightness < 0 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                : brightness;
        float slowest = 0;
        if (level != NORMAL && display != null) {
            for (Display.Mode mode : display.getSupportedModes()) {
                if (slowest == 0 || mode.getRefreshRate() < slowest) slowest = mode.getRefreshRate();
            }
        }
        p.preferredRefreshRate = slowest; // 0 means no preference
        window.setAttributes(p);
    }

    interface Listener {
        /** Widget editing started, or a widget was picked, moved or deselected. */
        void onEdit();
        void onTap();
        void onChanged();
        /** Someone tried to change something while the phone is locked. */
        void onLocked();
    }

    private final SharedPreferences prefs;
    private final Face face;
    private final Face.State state = new Face.State();
    private final boolean interactive;
    private final LightWatcher light;
    private final ScaleGestureDetector pinch;
    private Listener listener;
    private boolean attached;

    private float downX, downY, dragX;
    private List<Widget> widgets;
    private Widget selected;
    /** While editing, the view zooms so that the selected widget sits clear of the sidebar. */
    private float camX, camY, camScale = 1;
    private int insetRight, insetBottom; // what the sidebar covers
    private boolean holding; // a finger is down: keep the camera still under it
    /** Earlier arrangements from this editing session, newest first; "" is the untouched default. */
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private boolean dragging, pinched;
    private float grabX, grabY;

    private int axis; // 0 undecided, 1 sideways, 2 vertical
    private VelocityTracker velocity;
    private ValueAnimator slide;
    private int oldTheme = -1;
    private long fadeStart, infoAt;
    private int lastStep = -1;
    private boolean wasRunning;
    private Power power;
    private File[] photos;
    private File shown;
    private boolean eco, blank, extreme, clockOnly;
    private long savingSince, introStart;
    private int sentLevel = -1;
    private float sentBrightness;

    private final BroadcastReceiver plug = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent event) {
            Intent now = battery();
            if (saving(now) != eco || extremeCharging(now) != extreme) restart();
        }
    };

    private final Runnable longPress = () -> {
        if (axis == 0 && velocity != null) {
            velocity.recycle();
            velocity = null; // swallow the rest of this touch
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (!locked()) edit(true);
            else if (listener != null) listener.onLocked();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean now = saving(battery());
            if (now && !eco) savingSince = SystemClock.uptimeMillis();
            eco = now;
            extreme = extremeCharging(battery());
            int minutes = blankMinutes();
            blank = eco && minutes > 0 && !state.editing && !Pomodoro.running(prefs)
                    && SystemClock.uptimeMillis() - savingSince >= minutes * 60_000L;
            infoAt = 0;
            watchLight();
            updateScreen();
            invalidate();
            // A black screen never changes: stop waking up until a touch or unplugging.
            if (!blank) postDelayed(this, nextDraw());
        }
    };

    ClockView(Context c, SharedPreferences prefs, Face face, boolean interactive) {
        super(c);
        this.prefs = prefs;
        this.face = face;
        this.interactive = interactive;
        widgets = Widget.load(prefs);
        light = new LightWatcher(c, this::restart);
        pinch = interactive ? new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                if (selected == null) return false;
                selected.resize(detector.getScaleFactor());
                invalidate();
                return true;
            }
        }) : null;
        reloadPhoto();
    }

    /** Only a clock that owns the screen saves power; the settings preview never does. */
    void setPower(Power p) {
        power = p;
    }

    /** The screensaver shows only the clock, or only the art for a clockless one. */
    void showClockOnly() {
        clockOnly = true;
    }

    private Intent battery() {
        return getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    /** Low-power mode: while charging, or whenever Android's own Battery Saver is on. */
    private boolean saving(Intent battery) {
        if (power == null) return false;
        if (extremeCharging(battery)) return true;
        PowerManager manager = getContext().getSystemService(PowerManager.class);
        if (manager.isPowerSaveMode()) return true;
        return prefs.getBoolean("eco", true) && plugged(battery);
    }

    /** The least this app can use while charging: dim clock only, then the screen off. */
    private boolean extremeCharging(Intent battery) {
        return power != null && prefs.getBoolean("extreme", false) && plugged(battery);
    }

    boolean extreme() {
        return extreme;
    }

    private static boolean plugged(Intent battery) {
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    boolean pluggedIn() {
        return plugged(battery());
    }

    private int level() {
        return blank ? BLANK : eco ? SAVING : NORMAL;
    }

    /** The sensor only runs on a clock that owns the screen and is set to use it. */
    private void watchLight() {
        if (power != null && !extreme && Prefs.dimMode(prefs) == Prefs.DIM_SENSOR) {
            light.start(prefs.getInt("darkLux", 10));
        } else {
            light.stop();
        }
    }

    private boolean dimmed() {
        int mode = Prefs.dimMode(prefs);
        // A phone without a light sensor falls back to the schedule.
        if (mode == Prefs.DIM_SENSOR && light.available()) return light.dark();
        return mode != Prefs.DIM_OFF && Prefs.isNight(prefs);
    }

    private void updateScreen() {
        if (power == null) return;
        // Unless asked otherwise, leave the phone's own brightness alone (a black screen aside).
        float brightness = blank ? 0 : extreme ? 0.01f : prefs.getBoolean("keepBrightness", true) ? -1
                : eco ? 0.01f : dimmed() ? prefs.getInt("dimPercent", 5) / 100f : -1;
        if (level() == sentLevel && brightness == sentBrightness) return;
        sentLevel = level();
        sentBrightness = brightness;
        power.screen(sentLevel, brightness);
    }

    private boolean has(int type) {
        for (Widget w : widgets) if (w.type == type) return true;
        return false;
    }

    /** Once a second normally; once a minute when saving, unless a countdown is visible or due. */
    private long nextDraw() {
        long ms = System.currentTimeMillis();
        if (!eco) return 1000 - ms % 1000;
        long wait = 60_000 - ms % 60_000;
        if (Pomodoro.running(prefs)) {
            if (!extreme && !clockOnly && has(Widget.FOCUS)) return 1000 - ms % 1000;
            wait = Math.min(wait, Pomodoro.left(prefs) + 50);
        }
        // Wake when the screen is due to go black, not at the minute after.
        long untilBlank = savingSince + blankMinutes() * 60_000L - SystemClock.uptimeMillis();
        if (blankMinutes() > 0 && untilBlank > 0) wait = Math.min(wait, untilBlank + 50);
        return wait;
    }

    private int blankMinutes() {
        return extreme ? 1 : prefs.getInt("blankMin", 5);
    }

    /** Waking a screen that was switched off must show the clock, not the black it went out on. */
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && blank) {
            savingSince = SystemClock.uptimeMillis();
            restart();
        }
    }

    private void restart() {
        removeCallbacks(tick);
        if (attached) tick.run();
    }

    static Face newFace(Context c) {
        Typeface round = new Typeface.Builder(c.getAssets(), "round.ttf")
                .setFontVariationSettings("'wght' 700, 'wdth' 100").build();
        return new Face(round, Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    static int scene(SharedPreferences p) {
        if (p.contains("saver")) return p.getInt("saver", Scenes.CITY) % Scenes.NAMES.length;
        // Up to 0.10 there were eleven; keep the choice where that screensaver still exists.
        int[] now = {Scenes.PLAIN, Scenes.COLORS, Scenes.PHOTOS, Scenes.RAIN, Scenes.CITY, Scenes.CITY,
                Scenes.PLAIN, Scenes.PLAIN, Scenes.WAVES, Scenes.AQUARIUM, Scenes.PLAIN};
        if (!p.contains("scene")) return Scenes.PLAIN; // nothing chosen yet
        int old = p.getInt("scene", 0);
        return old >= 0 && old < now.length ? now[old] : Scenes.CITY;
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** Re-reads things the settings screen or another clock may have changed. */
    void reloadWidgets() {
        widgets = Widget.load(prefs);
        selected = null;
        history.clear();
        invalidate();
    }

    /** The clock can show over the lock screen; changing it there is not allowed. */
    boolean locked() {
        KeyguardManager keyguard = getContext().getSystemService(KeyguardManager.class);
        return keyguard != null && keyguard.isKeyguardLocked();
    }

    boolean editing() {
        return state.editing;
    }

    void edit(boolean on) {
        if (on && locked()) return;
        state.editing = on;
        selected = null;
        holding = false;
        history.clear();
        state.guideX = state.guideY = -1;
        if (!on) Widget.save(prefs, widgets);
        restart();
        if (listener != null) listener.onEdit();
    }

    Widget selected() {
        return selected;
    }

    int widgetCount() {
        return widgets.size();
    }

    void add(int type) {
        if (widgets.size() >= Widget.MAX) return;
        Widget widget = Widget.fresh(type);
        // Step new ones apart so they don't land exactly on top of each other.
        widget.y = widget.py = 0.5f + (widgets.size() % 4 - 1.5f) * 0.09f;
        widgets.add(widget);
        selected = widget;
        widgetsChanged();
    }

    void removeSelected() {
        widgets.remove(selected);
        selected = null;
        widgetsChanged();
    }

    /** Draws the selected widget over the others. */
    void raiseSelected() {
        if (widgets.remove(selected)) widgets.add(selected);
        widgetsChanged();
    }

    void useLayout(int index) {
        widgets = Widget.layout(index);
        selected = null;
        widgetsChanged();
        replay();
    }

    void setInsets(int right, int bottom) {
        insetRight = right;
        insetBottom = bottom;
        invalidate();
    }

    void hold(boolean held) {
        holding = held;
        invalidate();
    }

    void select(Widget widget) {
        selected = widget;
        invalidate();
        if (listener != null) listener.onEdit();
    }

    List<Widget> widgets() {
        return widgets;
    }

    /** Eases the camera towards where it should be. True while still on the way. */
    private boolean moveCamera(int w, int h) {
        float scale = 1, x = 0, y = 0;
        if (state.editing) {
            float wide = w - insetRight, tall = h - insetBottom;
            float all = Math.min(wide / w, tall / h) * 0.96f;
            RectF b = selected == null ? null : selected.bounds;
            if (b == null || b.isEmpty()) {
                scale = all;
                x = (wide - w * scale) / 2;
                y = (tall - h * scale) / 2;
            } else {
                scale = Math.max(all, Math.min(1.8f,
                        Math.min(wide * 0.7f / b.width(), tall * 0.6f / b.height())));
                x = wide / 2 - b.centerX() * scale;
                y = tall / 2 - b.centerY() * scale;
            }
        }
        if (holding) return false;
        if (Math.abs(scale - camScale) < 0.003f && Math.abs(x - camX) < 0.7f && Math.abs(y - camY) < 0.7f) {
            camScale = scale;
            camX = x;
            camY = y;
            return false;
        }
        camScale += (scale - camScale) * 0.25f;
        camX += (x - camX) * 0.25f;
        camY += (y - camY) * 0.25f;
        return true;
    }

    boolean canUndo() {
        return !history.isEmpty();
    }

    void undo() {
        if (history.isEmpty()) return;
        String before = history.pop();
        if (before.isEmpty()) prefs.edit().remove("layout").apply();
        else prefs.edit().putString("layout", before).apply();
        int index = widgets.indexOf(selected);
        Widget was = selected;
        widgets = Widget.load(prefs);
        // Stay on the same widget where that still makes sense.
        selected = index >= 0 && index < widgets.size() && widgets.get(index).type == was.type
                ? widgets.get(index) : null;
        invalidate();
        if (listener != null) listener.onEdit();
    }

    void widgetsChanged() {
        String before = prefs.getString("layout", "");
        Widget.save(prefs, widgets);
        if (!before.equals(prefs.getString("layout", ""))) {
            history.push(before);
            if (history.size() > 30) history.removeLast();
        }
        invalidate();
        if (listener != null) listener.onEdit();
    }

    void reloadPhoto() {
        photos = Prefs.photos(getContext());
        shown = null;
        state.photo = null;
        invalidate();
    }

    /** With several pictures, show the next one each minute. */
    private void pickPhoto() {
        if (photos.length == 0) return;
        File next = photos[(int) (System.currentTimeMillis() / 60_000 % photos.length)];
        if (next.equals(shown)) return;
        shown = next;
        state.photo = BitmapFactory.decodeFile(next.getPath());
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        replay();
        if (power != null) {
            IntentFilter changes = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            changes.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            getContext().registerReceiver(plug, changes);
        }
        tick.run();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        if (power != null) getContext().unregisterReceiver(plug);
        removeCallbacks(tick);
        light.stop();
        super.onDetachedFromWindow();
    }

    /** Plays the entrance animation again. */
    void replay() {
        introStart = SystemClock.uptimeMillis();
        invalidate();
    }

    private void fill() {
        Context c = getContext();
        state.now = Calendar.getInstance();
        state.scene = scene(prefs);
        state.theme = prefs.getInt("theme", Face.PAPER);
        // "night" is the red palette; dimming can also keep the theme's own colours.
        state.night = dimmed() && prefs.getInt("dimColor", 0) == 0;
        state.widgets = widgets;
        if ((clockOnly || extreme) && !state.editing && has(Widget.CLOCK)) { // just the time
            state.widgets = new ArrayList<>();
            for (Widget w : widgets) if (w.type == Widget.CLOCK) state.widgets.add(w);
        }
        // At night and in extreme charging every screensaver is the plain dim clock.
        state.art = clockOnly && !extreme && !state.night && Scenes.clockless(state.scene)
                && (state.scene != Scenes.PHOTOS || photos.length > 0);
        if (state.art) state.widgets = new ArrayList<>();
        state.selected = selected;
        state.h24 = Prefs.h24(c, prefs);
        state.seconds = prefs.getBoolean("seconds", false);
        if (state.scene == Scenes.PHOTOS || has(Widget.PHOTO)) pickPhoto();
        state.eventName = prefs.getString("eventName", null);
        state.eventDays = prefs.getLong("eventDay", 0) - LocalDate.now().toEpochDay();
        state.eco = eco;
        state.extreme = extreme;
        state.animate = !eco;
        if (eco) state.seconds = false;
        state.millis = SystemClock.uptimeMillis();
        state.motion = !eco && !dimmed() && !state.editing && prefs.getBoolean("motion", true);
        // Only a view on screen animates; the off-screen preview tool draws the finished frame.
        state.intro = eco || !attached ? 1 : Math.min(1, (state.millis - introStart) / 800f);

        state.focusLeft = Pomodoro.left(prefs); // first: may advance the step
        state.focusLength = Pomodoro.length(prefs);
        state.focusRunning = Pomodoro.running(prefs);
        state.focusStep = Pomodoro.step(prefs);
        state.focusDone = prefs.getInt("pomoDone", 0);

        // These ask other processes, so not on every animation frame.
        if (state.millis - infoAt < 1000) return;
        infoAt = state.millis;
        state.battery = -1;
        Intent battery = battery();
        if (battery != null) {
            state.battery = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
                    / Math.max(1, battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            state.charging = plugged(battery);
        }
        measure(c, battery);
        state.freeBytes = c.getFilesDir().getUsableSpace();
        state.totalBytes = c.getFilesDir().getTotalSpace();
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        AlarmManager.AlarmClockInfo next = alarms == null ? null : alarms.getNextAlarmClock();
        long until = next == null ? -1 : next.getTriggerTime() - System.currentTimeMillis();
        state.alarmIn = until > 86_400_000L ? -1 : until;
        // Past a day the time alone is misleading, so name the day too.
        String time = state.h24 ? "HH:mm" : "h:mm a";
        state.alarm = next == null ? null : DateFormat.format(
                until > 86_400_000L ? "EEE " + time : time, next.getTriggerTime()).toString();
    }

    /** Charging figures for the widgets that show them. */
    private void measure(Context c, Intent battery) {
        state.fullIn = -1;
        state.watts = -1;
        state.celsius = Integer.MIN_VALUE;
        BatteryManager manager = c.getSystemService(BatteryManager.class);
        if (battery == null || manager == null) return;
        if (state.charging) state.fullIn = manager.computeChargeTimeRemaining();
        int tenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        if (tenths != Integer.MIN_VALUE) state.celsius = Math.round(tenths / 10f);
        // Microamps by the documentation; the sign differs between phones.
        int current = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int millivolts = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        if (current != Integer.MIN_VALUE && current != 0 && millivolts > 0) {
            state.watts = Math.abs(current) / 1_000_000f * millivolts / 1000f;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (blank) {
            canvas.drawColor(Color.BLACK);
            return;
        }
        fill();
        announcePhaseEnd();

        if (dragX != 0) { // the screensaver slides; widgets stay where they are
            int count = Scenes.NAMES.length;
            int other = (state.scene + (dragX < 0 ? 1 : count - 1)) % count;
            page(canvas, other, dragX + (dragX < 0 ? w : -w), w, h);
            page(canvas, state.scene, dragX, w, h);
            face.widgets(canvas, w, h, state);
            return;
        }
        float fade = oldTheme < 0 || eco || state.editing ? 1 : (System.currentTimeMillis() - fadeStart) / 280f;
        if (fade < 1) {
            int theme = state.theme;
            state.theme = oldTheme;
            face.draw(canvas, w, h, state);
            state.theme = theme;
            canvas.saveLayerAlpha(0, 0, w, h, (int) (255 * Math.max(0, fade)));
            face.draw(canvas, w, h, state);
            canvas.restore();
        } else {
            oldTheme = -1;
            if (state.editing || camScale != 1 || camX != 0 || camY != 0) {
                canvas.drawColor(Color.BLACK);
                canvas.save();
                canvas.translate(camX, camY);
                canvas.scale(camScale, camScale);
                canvas.save();
                canvas.clipRect(0, 0, w, h);
                face.draw(canvas, w, h, state);
                canvas.restore();
                if (state.editing) { // the edge of the screen being arranged
                    outline.setStrokeWidth(Ui.dp(getContext(), 1) / camScale);
                    canvas.drawRect(0, 0, w, h, outline);
                }
                canvas.restore();
                if (moveCamera(w, h)) postInvalidateOnAnimation();
            } else {
                face.draw(canvas, w, h, state);
            }
        }

        boolean rolling = state.animate && state.now.get(Calendar.SECOND) == 0
                && state.now.get(Calendar.MILLISECOND) < 500;
        if (fade < 1 || rolling || state.intro < 1) {
            postInvalidateOnAnimation();
        } else if (state.motion && !state.night) {
            long frame = Scenes.frameDelay(state.scene);
            postInvalidateDelayed(frame > 0 ? frame : 50);
        }
    }

    private final Paint outline = new Paint();
    {
        outline.setStyle(Paint.Style.STROKE);
        outline.setColor(0x55FFFFFF);
    }

    private void page(Canvas canvas, int scene, float offset, int w, int h) {
        canvas.save();
        canvas.translate(offset, 0);
        canvas.clipRect(0, 0, w, h);
        face.background(canvas, w, h, state, scene);
        canvas.restore();
    }

    /** Chime and buzz when a focus or break runs out while the clock is on screen. */
    private void announcePhaseEnd() {
        boolean ended = wasRunning && !state.focusRunning && state.focusStep != lastStep;
        wasRunning = state.focusRunning;
        lastStep = state.focusStep;
        if (!ended || !interactive) return;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        Ringtone tone = RingtoneManager.getRingtone(getContext(),
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        if (tone != null) tone.play();
    }

    void changeTheme(int theme) {
        oldTheme = prefs.getInt("theme", Face.PAPER);
        fadeStart = System.currentTimeMillis();
        prefs.edit().putInt("theme", theme).apply();
        invalidate();
    }

    void changeScene(int index) {
        prefs.edit().putInt("saver", index).apply();
        restart();
    }

    private void changed() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (listener != null) listener.onChanged();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!interactive) return super.onTouchEvent(e);
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        if (state.editing) return editTouch(e, slop);
        float dx = e.getX() - downX, dy = e.getY() - downY;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (blank) { // the first touch only brings the clock back
                    savingSince = SystemClock.uptimeMillis();
                    restart();
                    replay();
                    return true;
                }
                if (slide != null) slide.end();
                downX = e.getX();
                downY = e.getY();
                axis = 0;
                velocity = VelocityTracker.obtain();
                velocity.addMovement(e);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (velocity == null) return true;
                velocity.addMovement(e);
                if (axis == 0 && Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                    axis = Math.abs(dx) > Math.abs(dy) ? 1 : 2;
                    removeCallbacks(longPress);
                    if (locked()) { // swipes change the screensaver and theme
                        velocity.recycle();
                        velocity = null;
                        if (listener != null) listener.onLocked();
                        return true;
                    }
                }
                if (axis == 1) {
                    dragX = dx;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if (velocity == null) return true;
                velocity.computeCurrentVelocity(1000);
                float vx = velocity.getXVelocity(), vy = velocity.getYVelocity();
                velocity.recycle();
                velocity = null;
                boolean cancelled = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                if (axis == 1) {
                    boolean turn = !cancelled && (Math.abs(dx) > getWidth() * 0.3f
                            || Math.abs(vx) > 900 && vx * dx > 0);
                    settle(turn ? Math.signum(dx) * getWidth() : 0);
                } else if (axis == 2 && !cancelled
                        && (Math.abs(dy) > getHeight() * 0.12f || Math.abs(vy) > 900)) {
                    int n = Face.THEMES.length;
                    changeTheme((prefs.getInt("theme", Face.PAPER) + (dy < 0 ? 1 : n - 1)) % n);
                    changed();
                } else if (axis == 0 && !cancelled) {
                    tap(e.getX(), e.getY());
                }
                return true;
        }
        return true;
    }

    private Widget at(float x, float y) {
        float pad = Ui.dp(getContext(), 14);
        for (int i = widgets.size() - 1; i >= 0; i--) { // topmost first
            RectF b = widgets.get(i).bounds;
            if (!b.isEmpty() && x > b.left - pad && x < b.right + pad && y > b.top - pad
                    && y < b.bottom + pad) return widgets.get(i);
        }
        return null;
    }

    /** In edit mode a touch picks up a widget, which snaps into line; two fingers resize it. */
    private boolean editTouch(MotionEvent e, int slop) {
        pinch.onTouchEvent(e);
        // Back from the screen to the arrangement, which the camera has moved and scaled.
        float x = (e.getX() - camX) / camScale, y = (e.getY() - camY) / camScale;
        int w = getWidth(), h = getHeight();
        boolean wide = w > h;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = x;
                downY = y;
                dragging = pinched = false;
                holding = true;
                selected = at(x, y);
                if (selected != null) {
                    grabX = (wide ? selected.x : selected.px) * w - x;
                    grabY = (wide ? selected.y : selected.py) * h - y;
                }
                invalidate();
                if (listener != null) listener.onEdit();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                pinched = true; // no dragging for the rest of this touch
                state.guideX = state.guideY = -1;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (selected == null || pinched) return true;
                if (!dragging && Math.hypot(x - downX, y - downY) * camScale < slop) return true;
                dragging = true;
                float nx = snap(x + grabX, w, true), ny = snap(y + grabY, h, false);
                nx = Math.max(0.03f, Math.min(0.97f, nx / w));
                ny = Math.max(0.03f, Math.min(0.97f, ny / h));
                if (wide) {
                    selected.x = nx;
                    selected.y = ny;
                } else {
                    selected.px = nx;
                    selected.py = ny;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                holding = false;
                state.guideX = state.guideY = -1;
                if (dragging || pinched) widgetsChanged();
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private float snap(float position, int size, boolean horizontal) {
        float reach = Ui.dp(getContext(), 8) / camScale, best = -1;
        boolean wide = getWidth() > getHeight();
        if (Math.abs(position - size / 2f) < reach) best = size / 2f;
        for (Widget other : widgets) {
            if (other == selected || best >= 0) continue;
            float at = size * (horizontal ? (wide ? other.x : other.px) : (wide ? other.y : other.py));
            if (Math.abs(position - at) < reach) best = at;
        }
        if (horizontal) state.guideX = best;
        else state.guideY = best;
        return best >= 0 ? best : position;
    }

    private void tap(float x, float y) {
        Widget hit = at(x, y);
        if (hit != null && hit.type == Widget.FOCUS) { // the timer starts and pauses where it is
            Pomodoro.toggle(prefs);
            wasRunning = false; // a manual change is not a finished phase
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            restart();
        } else if (listener != null) {
            listener.onTap();
        }
    }

    private void settle(final float target) {
        slide = ValueAnimator.ofFloat(dragX, target);
        slide.setDuration(240);
        slide.setInterpolator(new DecelerateInterpolator());
        slide.addUpdateListener(a -> {
            dragX = (float) a.getAnimatedValue();
            invalidate();
        });
        slide.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                dragX = 0;
                if (target != 0) {
                    int n = Scenes.NAMES.length;
                    changeScene((scene(prefs) + (target < 0 ? 1 : n - 1)) % n);
                    changed();
                }
                invalidate();
            }
        });
        slide.start();
    }

    void refresh() {
        infoAt = 0;
        if (attached) invalidate();
    }
}
