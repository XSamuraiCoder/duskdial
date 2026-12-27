package com.duskdial.app;

import android.provider.Settings;
import android.os.Looper;
import android.os.Handler;
import android.database.ContentObserver;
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

    /** The brightness for saving power. */
    static final float FAINT = 0.01f;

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
        /** The clock was touched while the phone is locked: time to unlock it. */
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
    private Widget introOnly;
    private Widget selected, previous; // previous: what was selected before this touch
    /** While editing, the view zooms so that the selected widget sits clear of the sidebar. */
    private float camX, camY, camScale = 1;
    private int insetRight, insetBottom; // what the sidebar covers
    private boolean holding; // a finger is down: keep the camera still under it
    /** Earlier arrangements from this editing session, newest first; "" is the untouched default. */
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private boolean dragging, pinched;
    private boolean grabbed; // the touch landed on the selected widget, not beside it
    private boolean lockedTouch; // began on the lock screen, where any touch means unlocking
    private boolean hidden;  // nobody can see the window: stop ticking
    private float grabX, grabY;

    private int axis; // 0 undecided, 1 sideways, 2 vertical
    private VelocityTracker velocity;
    private ValueAnimator slide, blend;
    private float pull; // how far a vertical swipe has faded in the next theme (up, positive) or the last
    private int oldTheme = -1;
    private long fadeStart, infoAt;
    private int lastStep = -1;
    private boolean wasRunning;
    private Power power;
    private File[] photos;
    private File shown;
    private boolean eco, blank, extreme, dream;
    private long savingSince, introStart;
    private int sentLevel = -1;
    private float sentBrightness;

    private final BroadcastReceiver plug = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent event) {
            Intent now = battery();
            if (saving(now) != eco || extremeCharging(now) != extreme) restart();
        }
    };

    /** Power settings take effect at once, not at the next tick, which can be a minute away. */
    private final SharedPreferences.OnSharedPreferenceChangeListener settings = (p, key) -> {
        if ("extreme".equals(key) || "eco".equals(key) || "blankMin".equals(key)
                || "keepBrightness".equals(key) || "autoBright".equals(key)
                || "roomPercent".equals(key)) {
            restart();
        }
    };

    /** Android's Extreme Charging is watched rather than polled, so it costs nothing while idle. */
    private final ContentObserver charging = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean self) {
            restart();
        }
    };

    private final Runnable longPress = () -> {
        if (axis == 0 && velocity != null) {
            velocity.recycle();
            velocity = null; // swallow the rest of this touch
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (locked()) return; // locked during this very touch
            edit(true);
            pickUp(downX, downY); // the same touch can go on to drag what it held
            if (listener != null) listener.onEdit();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean now = saving(battery());
            if (now && !eco) savingSince = SystemClock.uptimeMillis();
            eco = now;
            extreme = extremeCharging(battery());
            int minutes = blankMinutes();
            blank = eco && minutes > 0 && !state.editing && !Pomodoro.running(prefs) && prefs.getLong("watchFrom", 0) == 0
                    && SystemClock.uptimeMillis() - savingSince >= minutes * 60_000L;
            infoAt = 0;
            watchLight();
            updateScreen();
            invalidate();
            // A black screen never changes: stop waking up until a touch or unplugging.
            removeCallbacks(this);
            if (!blank && !hidden) postDelayed(this, nextDraw());
        }
    };

    ClockView(Context c, SharedPreferences prefs, Face face, boolean interactive) {
        super(c);
        this.prefs = prefs;
        this.face = face;
        this.interactive = interactive;
        widgets = Widget.load(prefs);
        light = new LightWatcher(c, this::restart, this::updateScreen);
        pinch = interactive ? new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                if (selected == null) return false;
                selected.resize(getWidth() > getHeight(), detector.getScaleFactor());
                invalidate();
                return true;
            }
        }) : null;
        // Otherwise a double tap and drag resizes and moves the widget at the same time.
        if (pinch != null) pinch.setQuickScaleEnabled(false);
        reloadPhoto();
    }

    /** Only a clock that owns the screen saves power; the settings preview never does. */
    void setPower(Power p) {
        power = p;
    }

    /** Android's own screensaver: pictures and other art stay behind the widgets even while charging. */
    void asScreensaver() {
        dream = true;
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
        if (power != null && !hidden && !extreme 
                && (Prefs.autoBright(prefs) || Prefs.dimMode(prefs) == Prefs.DIM_SENSOR)) {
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

    /** The brightness that suits the room, times what the user likes; negative before the first reading. */
    private float room() {
        float nits = light.nits();
        return nits < 0 ? -1 : Nits.toBrightness(nits * prefs.getInt("roomPercent", 100) / 100f);
    }

    private void updateScreen() {
        if (power == null) return;
        // With the room, or else the phone's own unless asked otherwise (a black screen aside).
        float brightness = blank ? 0 : state.editing ? -1 : extreme ? FAINT
                : Prefs.autoBright(prefs) && light.available() ? room()
                : prefs.getBoolean("keepBrightness", true) ? -1
                : eco ? FAINT : dimmed() ? prefs.getInt("dimPercent", 5) / 100f : -1;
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
        if (!extreme && has(Widget.STOPWATCH) && prefs.getLong("watchFrom", 0) != 0) return 1000 - ms % 1000;
        if (Pomodoro.running(prefs)) {
            if (!extreme && has(Widget.FOCUS)) return 1000 - ms % 1000;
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
        hidden = visibility != VISIBLE;
        if (hidden) {
            removeCallbacks(tick);
            removeCallbacks(frame);
            light.stop();
        } else {
            savingSince = SystemClock.uptimeMillis();
            restart();
        }
    }

    /** Someone is using the clock, so count the time to a black screen from now. */
    void used() {
        if (!blank) savingSince = SystemClock.uptimeMillis();
    }

    /** The focus timer was changed by hand: that is not a finished phase, so no chime. */
    void timerChanged() {
        wasRunning = false;
        restart();
    }

    private void restart() {
        removeCallbacks(tick);
        if (attached) tick.run();
    }

    static Face newFace(Context c) {
        Fonts.open(c);
        android.content.res.AssetManager assets = c.getApplicationContext().getAssets();
        Face.shapes = (weight, width) -> new Typeface.Builder(assets, "round.ttf")
                .setFontVariationSettings("'wght' " + weight + ", 'wdth' " + width).build();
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
        savingSince = SystemClock.uptimeMillis(); // time spent arranging is not idle time
        dragging = pinched = grabbed = false;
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
        replay(widget);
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

    /** Puts the selected widget behind the others. */
    void lowerSelected() {
        if (widgets.remove(selected)) widgets.add(0, selected);
        widgetsChanged();
    }

    void copySelected() {
        if (selected == null || widgets.size() >= Widget.MAX || selected.type == Widget.APP) return;
        Widget copy = selected.copy();
        copy.x = keepIn(copy.x + 0.05f);
        copy.y = keepIn(copy.y + 0.08f);
        copy.px = keepIn(copy.px + 0.08f);
        copy.py = keepIn(copy.py + 0.05f);
        widgets.add(copy);
        selected = copy;
        widgetsChanged();
    }

    private static float keepIn(float at) {
        return Math.max(0.03f, Math.min(0.97f, at));
    }

    /** Moves the selected widget by a few pixels' worth, in the way the phone is held now. */
    void nudge(int right, int down) {
        if (selected == null) return;
        boolean wide = getWidth() > getHeight();
        float step = Ui.dp(getContext(), 4);
        float dx = right * step / Math.max(1, getWidth()), dy = down * step / Math.max(1, getHeight());
        if (wide) {
            selected.x = keepIn(selected.x + dx);
            selected.y = keepIn(selected.y + dy);
        } else {
            selected.px = keepIn(selected.px + dx);
            selected.py = keepIn(selected.py + dy);
        }
        widgetsChanged();
    }

    /** The other way of holding the phone takes this one's place, size and turn. */
    void matchOther() {
        if (selected == null) return;
        selected.matchOther(getWidth() > getHeight());
        widgetsChanged();
    }

    void center(boolean across) {
        if (selected == null) return;
        boolean wide = getWidth() > getHeight();
        if (wide && across) selected.x = 0.5f;
        else if (wide) selected.y = 0.5f;
        else if (across) selected.px = 0.5f;
        else selected.py = 0.5f;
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
            prefs.registerOnSharedPreferenceChangeListener(settings);
            try {
                getContext().getContentResolver().registerContentObserver(
                        Settings.Global.getUriFor(Prefs.EXTREME_CHARGING), false, charging);
            } catch (SecurityException e) {
                // The next tick still reads it.
            }
        }
        tick.run();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        if (power != null) {
            getContext().unregisterReceiver(plug);
            prefs.unregisterOnSharedPreferenceChangeListener(settings);
            getContext().getContentResolver().unregisterContentObserver(charging);
        }
        removeCallbacks(tick);
        removeCallbacks(frame);
        light.stop();
        if (music != null) music.stop();
        super.onDetachedFromWindow();
    }

    /** Plays the entrance animation again. */
    void replay() {
        replay(null);
    }

    /** The entrance of one widget, or of all of them. */
    void replay(Widget only) {
        introOnly = only;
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
        if (extreme && !state.editing && has(Widget.CLOCK)) { // just the time
            state.widgets = new ArrayList<>();
            for (Widget w : widgets) if (w.type == Widget.CLOCK) state.widgets.add(w);
        }
        // At night and in extreme charging every screensaver is the plain dim clock.
        state.art = dream && !extreme && !state.night && Scenes.clockless(state.scene)
                && (state.scene != Scenes.PHOTOS || photos.length > 0);
        state.selected = selected;
        state.h24 = Prefs.h24(c, prefs);
        state.seconds = prefs.getBoolean("seconds", false);
        if (state.scene == Scenes.PHOTOS || has(Widget.PHOTO)) pickPhoto();
        state.eventName = prefs.getString("eventName", null);
        state.eventDays = prefs.getLong("eventDay", 0) - LocalDate.now().toEpochDay();
        state.eco = eco;
        state.strength = prefs.getInt("anim", 2);
        state.arrive = prefs.getBoolean("animArrive", true);
        state.change = prefs.getBoolean("animMinute", true);
        state.speed = prefs.getInt("animSpeed", 100) / 100f;
        state.font = prefs.getString("font", "");
        state.sceneSpeed = prefs.getInt("sceneSpeed", 100) / 100f;
        state.backdrop = prefs.getInt("backdrop", 100) / 100f;
        state.shine = prefs.getBoolean("shine", true);
        state.wander = prefs.getBoolean("wander", true);
        state.animate = !eco || prefs.getBoolean("animSaving", false) && !extreme;
        if (eco) state.seconds = false;
        state.millis = SystemClock.uptimeMillis();
        state.motion = !eco && !dimmed() && !state.editing && prefs.getBoolean("motion", true);
        // Only a view on screen animates; the off-screen preview tool draws the finished frame.
        state.intro = !state.animate || !attached ? 1 : Math.min(1, (state.millis - introStart) * state.speed / 1100f);
        state.introOnly = introOnly;

        state.focusLeft = Pomodoro.left(prefs); // first: may advance the step
        state.focusLength = Pomodoro.length(prefs);
        state.focusRunning = Pomodoro.running(prefs);
        state.focusStep = Pomodoro.step(prefs);
        state.focusDone = prefs.getInt("pomoDone", 0);

        long from = prefs.getLong("watchFrom", 0);
        state.watchRunning = from != 0;
        state.watch = prefs.getLong("watchSum", 0) + (from == 0 ? 0 : Math.max(0, System.currentTimeMillis() - from));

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
        // Outlined digits belong to Android's Extreme Charging, not to the setting of ours.
        state.extreme = power != null && plugged(battery)
                && Boolean.TRUE.equals(Prefs.systemExtreme(c));
        measure(c, battery);
        if (attached && (has(Widget.AGENDA) || has(Widget.APP))) state.locked = locked();
        if (attached && has(Widget.WEATHER)) {
            for (Widget w : widgets) if (w.type == Widget.WEATHER) Weather.follow(c, w.text, this::refresh);
        }
        if (attached && has(Widget.AGENDA)) {
            state.agendaAllowed = Agenda.allowed(c);
            state.events = state.agendaAllowed ? Agenda.next(c, this::refresh) : new ArrayList<>();
        }
        if (attached && has(Widget.MUSIC)) {
            state.musicAllowed = Music.allowed(c);
            if (music == null) music = new Music(c, this::refreshMusic);
            state.music = state.musicAllowed ? music.now() : null;
        } else if (music != null) {
            music.stop();
        }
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
        if (pull != 0) { // the theme being swiped to appears under the finger
            int theme = state.theme;
            face.draw(canvas, w, h, state);
            state.theme = themeAfter(theme, pull);
            canvas.saveLayerAlpha(0, 0, w, h, (int) (255 * Math.min(1, Math.abs(pull))));
            face.draw(canvas, w, h, state);
            canvas.restore();
            state.theme = theme;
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

        boolean rolling = state.animate && Face.intoMinute(state.now) < Face.rollMs(state);
        if (fade < 1 || rolling || state.intro < 1) {
            postInvalidateOnAnimation();
        } else if (state.motion && !state.night) {
            long delay = Scenes.frameDelay(state.scene);
            // One pending frame at a time, or every extra redraw would start another chain of them.
            removeCallbacks(frame);
            if (delay > 0) postDelayed(frame, delay);
            else if (restless()) postDelayed(frame, 50);
        }
    }

    /** Whether a clock moves between ticks, over a screensaver that does not. */
    private boolean restless() {
        for (Widget w : state.widgets) {
            if (w.type == Widget.CLOCK && (w.style == Widget.FLOAT || w.option(3) == 1 && w.applies(3)
                    || (w.style == Widget.ANALOG || w.style == Widget.ROMAN) && (w.option(1) == 1 || w.option(1) == 0 && state.seconds))) {
                return true;
            }
        }
        return false;
    }

    private final Runnable frame = this::invalidate;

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
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) lockedTouch = locked();
        if (lockedTouch) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && blank) {
                savingSince = SystemClock.uptimeMillis(); // back from black, should unlocking fail
                restart();
            }
            // On letting go, so that pulling down Android's own bars, which cancels, does not count.
            if (e.getActionMasked() == MotionEvent.ACTION_UP && listener != null) listener.onLocked();
            return true;
        }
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
                if (blend != null) blend.end();
                if (slide != null) slide.end(); // null once finished: ending twice would swipe again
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
                    // From the very top or bottom it is a swipe for Android's own bars. And the red
                    // night looks the same in every theme, so a change there would go unseen.
                    float edge = Ui.dp(getContext(), 32);
                    if (axis == 2 && (state.night || downY < edge || downY > getHeight() - edge)) {
                        velocity.recycle();
                        velocity = null;
                        return true;
                    }
                }
                if (axis == 1) {
                    dragX = dx;
                    invalidate();
                } else if (axis == 2) {
                    pull = pulled(dy, slop);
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
                } else if (axis == 2) {
                    pull = pulled(dy, slop);
                    // Past halfway, or a clear flick the same way; sliding back cancels.
                    boolean flick = Math.abs(vy) > Ui.dp(getContext(), 600) && vy * dy > 0;
                    blendTo(!cancelled && (Math.abs(pull) > 0.5f || flick) ? Math.signum(pull) : 0);
                } else if (axis == 0 && !cancelled) {
                    tap(e.getX(), e.getY());
                }
                return true;
        }
        return true;
    }

    private Widget at(float x, float y) {
        // A direct hit wins over a near miss, even on a widget further back.
        Widget hit = at(x, y, 0);
        return hit != null ? hit : at(x, y, Ui.dp(getContext(), 14) / camScale);
    }

    private Widget at(float x, float y, float pad) {
        for (int i = widgets.size() - 1; i >= 0; i--) { // topmost first
            Widget w = widgets.get(i);
            RectF b = w.bounds;
            float[] p = unturned(w, x, y);
            float tx = p[0], ty = p[1];
            if (!b.isEmpty() && tx > b.left - pad && tx < b.right + pad && ty > b.top - pad
                    && ty < b.bottom + pad) return w;
        }
        return null;
    }

    /** Starts a touch while editing, on whatever is at this point of the arrangement. */
    private void pickUp(float x, float y) {
        boolean wide = getWidth() > getHeight();
        downX = x;
        downY = y;
        dragging = pinched = false;
        holding = true;
        previous = selected;
        Widget hit = at(x, y);
        grabbed = hit != null;
        // Beside every widget: it may be the first finger of a pinch, so deselect only on letting go.
        if (!grabbed) return;
        selected = hit;
        grabX = (wide ? hit.x : hit.px) * getWidth() - x;
        grabY = (wide ? hit.y : hit.py) * getHeight() - y;
        invalidate();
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
                pickUp(x, y);
                if (selected != previous && listener != null) listener.onEdit();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (!dragging && !pinched) {
                    // What is between the fingers is meant, not what the first one happened to hit.
                    Widget was = selected, between = at(
                            ((e.getX(0) + e.getX(1)) / 2 - camX) / camScale,
                            ((e.getY(0) + e.getY(1)) / 2 - camY) / camScale);
                    selected = between != null ? between : previous != null ? previous : selected;
                    if (selected != was && listener != null) listener.onEdit();
                }
                pinched = true; // no dragging for the rest of this touch
                state.guideX = state.guideY = -1;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (selected == null || pinched || !grabbed) return true;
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
                if (dragging || pinched) {
                    widgetsChanged();
                } else if (!grabbed && selected != null && e.getActionMasked() == MotionEvent.ACTION_UP
                        && Math.hypot(x - downX, y - downY) * camScale < slop) {
                    select(null);
                }
                dragging = pinched = grabbed = false;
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

    /** Turns a touch back the way the widget was turned, about the same point. */
    private float[] unturned(Widget w, float x, float y) {
        boolean wide = getWidth() > getHeight();
        float cx = getWidth() * (wide ? w.x : w.px), cy = getHeight() * (wide ? w.y : w.py);
        double angle = Math.toRadians(-w.turn(wide));
        float dx = x - cx, dy = y - cy;
        return new float[] {cx + (float) (dx * Math.cos(angle) - dy * Math.sin(angle)),
                cy + (float) (dx * Math.sin(angle) + dy * Math.cos(angle))};
    }

    private void tap(float x, float y) {
        Widget hit = at(x, y);
        if (hit != null && hit.type == Widget.FOCUS && state.widgets.contains(hit)) { // the timer starts and pauses where it is
            Pomodoro.toggle(prefs);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            timerChanged();
        } else if (hit != null && hit.type == Widget.STOPWATCH && state.widgets.contains(hit)) {
            toggleWatch();
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            restart();
            invalidate();
        } else if (hit != null && hit.type == Widget.APP && apps != null && AppWidgets.id(hit) >= 0
                && state.widgets.contains(hit)) {
            float[] p = unturned(hit, x, y);
            apps.tap(hit, (p[0] - hit.bounds.left) / hit.bounds.width(), (p[1] - hit.bounds.top) / hit.bounds.height());
        } else if (hit != null && hit.type == Widget.MUSIC && state.music != null && state.widgets.contains(hit)) {
            float[] p = unturned(hit, x, y);
            RectF b = hit.bounds;
            float across = ((p[0] - b.left) / b.width() - Face.KEYS_LEFT) / (1 - Face.KEYS_LEFT);
            boolean keys = across > 0 && (p[1] - b.top) / b.height() > Face.KEYS_TOP - 0.08f;
            music.press(!keys ? 0 : across < 1 / 3f ? -1 : across < 2 / 3f ? 0 : 1);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } else if (listener != null) {
            listener.onTap();
        }
    }

    private float pulled(float dy, int slop) {
        float far = Math.max(0, Math.abs(dy) - slop) / Ui.dp(getContext(), 140);
        return -Math.signum(dy) * Math.min(1, far);
    }

    private static int themeAfter(int theme, float direction) {
        int n = Face.THEMES.length;
        return (theme % n + (direction > 0 ? 1 : n - 1)) % n;
    }

    /** Finishes a vertical swipe: on to the new theme at 1 or -1, or back at 0. */
    private void blendTo(final float target) {
        blend = ValueAnimator.ofFloat(pull, target);
        blend.setDuration(180);
        blend.setInterpolator(new DecelerateInterpolator());
        blend.addUpdateListener(a -> {
            pull = (float) a.getAnimatedValue();
            invalidate();
        });
        blend.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                blend = null;
                pull = 0;
                if (target != 0) {
                    oldTheme = -1; // it has already faded in
                    prefs.edit().putInt("theme",
                            themeAfter(prefs.getInt("theme", Face.PAPER), target)).apply();
                    changed();
                }
                invalidate();
            }
        });
        blend.start();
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
                slide = null;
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

    private Music music;
    private AppWidgets apps;

    /** The layer holding other apps' widgets, to be put in the same window. */
    AppWidgets appWidgets() {
        if (apps == null) apps = new AppWidgets(getContext(), this);
        state.apps = apps;
        return apps;
    }

    /** Told of every change by the player itself, so it need not be asked. */
    private void refreshMusic() {
        if (attached && !hidden) refresh();
    }

    /** Starts or pauses the stopwatch. */
    private void toggleWatch() {
        long from = prefs.getLong("watchFrom", 0), now = System.currentTimeMillis();
        prefs.edit().putLong("watchFrom", from == 0 ? now : 0)
                .putLong("watchSum", prefs.getLong("watchSum", 0) + (from == 0 ? 0 : Math.max(0, now - from))).apply();
    }

    void refresh() {
        infoAt = 0;
        if (attached) invalidate();
    }
}
