package com.duskdial.app;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Full-screen clock. Tap for a control sheet, swipe sideways for screensavers, up or down for colors. */
public class ClockActivity extends Activity implements ClockView.Listener {
    private SharedPreferences prefs;
    private ClockView clock;
    private LinearLayout sheet;
    private Ui.Row scenes, themes;
    private TextView hint;
    private boolean unlocking;
    private LinearLayout tools;
    private TextView editButton;
    private String saved; // the arrangement as this window left it
    private FrameLayout root;
    private Widget fontFor; // waiting for the user to pick a font file
    private final Runnable hideSheet = () -> show(false);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        prefs = Prefs.get(this);
        Ui.accentFrom(prefs.getInt("theme", Face.PAPER));
        // Stay visible when the phone locks, so waking it shows the clock without unlocking.
        setShowWhenLocked(prefs.getBoolean("overLock", true));
        Face face = ClockView.newFace(this);
        clock = new ClockView(this, prefs, face, true);
        clock.setListener(this);
        clock.setPower((level, brightness) -> {
            ClockView.apply(getWindow(), getWindowManager().getDefaultDisplay(), level, brightness);
            if (level == ClockView.BLANK && sheet != null) show(false);
            // On battery, or in extreme charging, let the phone turn a black screen right off.
            if (level == ClockView.BLANK && (!clock.pluggedIn() || clock.extreme())) {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        });

        scenes = Ui.scenes(this, face, prefs.getInt("theme", Face.PAPER), i -> {
            clock.changeScene(i);
            keep();
        });
        themes = Ui.themes(this, i -> {
            clock.changeTheme(i);
            sync();
            keep();
        });
        sheet = new LinearLayout(this) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                keep(); // any touch on the sheet keeps it open
                return super.dispatchTouchEvent(e);
            }
        };
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.setClickable(true);
        int pad = Ui.dp(this, 10);
        sheet.setPadding(pad, pad, pad, pad);
        sheet.setBackground(Ui.box(0xF2131315, Ui.dp(this, 24)));
        sheet.addView(scenes, new LinearLayout.LayoutParams(-2, -2));
        sheet.addView(themes, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout bottomRow = new LinearLayout(this);
        editButton = Ui.button(this, "Edit widgets", true, v -> {
            show(false);
            clock.edit(true);
        });
        bottomRow.addView(editButton, new LinearLayout.LayoutParams(0, -2, 1.4f));
        LinearLayout.LayoutParams done = new LinearLayout.LayoutParams(0, -2, 1);
        done.leftMargin = pad;
        bottomRow.addView(Ui.button(this, "Done", false, v -> finish()), done);
        sheet.addView(bottomRow, new LinearLayout.LayoutParams(-1, -2));
        sheet.setVisibility(View.GONE);

        root = new FrameLayout(this);
        root.addView(clock.appWidgets());
        root.addView(clock);
        if (state == null) AppWidgets.tidy(this, clock.widgets());
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottom.setMargins(pad, pad, pad, pad);
        root.addView(sheet, bottom);

        // Gestures are invisible, so say what they are the first couple of times.
        int seen = prefs.getInt("hints", 0);
        if (seen < 2 && !clock.locked()) {
            prefs.edit().putInt("hints", seen + 1).apply();
            hint = Ui.text(this, "Swipe to change   \u2022   Tap for menu   \u2022   Hold to edit",
                    14, Ui.TEXT);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(pad * 2, pad, pad * 2, pad);
            hint.setBackground(Ui.box(0xE6202023, Ui.dp(this, 24)));
            FrameLayout.LayoutParams middle = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            middle.setMargins(pad, pad, pad, pad * 6);
            root.addView(hint, middle);
            hint.postDelayed(this::dropHint, 5000);
        }
        tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setClickable(true);
        tools.setPadding(pad, pad, pad, pad);
        tools.setBackgroundColor(0xF2131315);
        tools.setVisibility(View.GONE);
        FrameLayout.LayoutParams edge = new FrameLayout.LayoutParams(-2, -2);
        root.addView(tools, edge);
        setContentView(root);
        // Rotating turns the sidebar into a bottom panel and back.
        clock.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) v.post(this::onEdit);
        });
        // Turning the phone right round moves the camera hole without changing the size.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.post(this::onEdit);
            return v.onApplyWindowInsets(insets);
        });
        if (getIntent().getBooleanExtra("edit", false)) clock.edit(true);
        if (getIntent().getBooleanExtra("charge", false)) { // opened by itself, so it also leaves by itself
            setTurnScreenOn(true);
            registerReceiver(unplugged, new IntentFilter(Intent.ACTION_POWER_DISCONNECTED));
            listening = true;
        }
    }

    private boolean listening;
    private final BroadcastReceiver unplugged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent change) {
            if (prefs.getBoolean("offCharge", true) && !clock.editing()) finish();
        }
    };

    @Override protected void onDestroy() {
        if (listening) unregisterReceiver(unplugged);
        super.onDestroy();
    }

    static void pickFont(Activity from) {
        // File managers rarely know fonts by type, so anything may be picked and is checked after.
        from.startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE), FONT);
    }

    static final int FONT = 2;

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request == BIND || request == SETUP) {
            if (appId < 0) return;
            if (result != RESULT_OK) dropApp();
            else if (request == BIND) setUp();
            else placeApp();
            return;
        }
        if (request != FONT || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String name = Fonts.add(this, data.getData());
            if (fontFor != null && clock.widgets().contains(fontFor)) {
                fontFor.face = name;
                fontFor.setLook(Widget.FONT, 0);
                clock.widgetsChanged();
                saved = prefs.getString("layout", ""); // ours, so not to be loaded over what is being edited
            }
            onEdit();
        } catch (IOException e) {
            Sheet.tell(this, "Fonts", "That file could not be used. Pick a .ttf or .otf font.");
        }
        fontFor = null;
    }

    @Override protected void onResume() {
        super.onResume();
        // Another window may have rearranged things; don't later save an old layout over it.
        if (!clock.editing() || !prefs.getString("layout", "").equals(saved)) {
            clock.reloadWidgets();
            onEdit();
        }
        clock.reloadPhoto(); // new ones may have been chosen
        // Coming back after the screen locked: put the menu and editor away.
        if (clock.locked()) {
            if (clock.editing()) clock.edit(false);
            show(false);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (clock.editing()) clock.widgetsChanged(); // don't lose an arrangement
        saved = prefs.getString("layout", "");
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        if (clock != null) clock.used();
    }

    @Override public void onBackPressed() {
        if (clock.editing() && !getIntent().getBooleanExtra("edit", false)) clock.edit(false);
        else {
            if (clock.editing()) clock.edit(false);
            super.onBackPressed();
        }
    }

    /** The editing bar, rebuilt for whatever is selected. It keeps out of that widget's way. */
    @Override public void onEdit() {
        if (tools == null) return;
        if (!clock.editing()) {
            tools.removeAllViews();
            tools.setVisibility(View.GONE);
            return;
        }
        dropHint();
        show(false); // holding the clock can start editing with the menu still up
        Ui.accentFrom(prefs.getInt("theme", Face.PAPER));
        final Widget widget = clock.selected();
        // A sidebar down the right when the screen is wide, along the bottom when it is tall.
        DisplayMetrics screen = getResources().getDisplayMetrics();
        int across = root.getWidth() > 0 ? root.getWidth() : screen.widthPixels;
        int down = root.getHeight() > 0 ? root.getHeight() : screen.heightPixels;
        boolean wide = across > down;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) tools.getLayoutParams();
        // Sideways, the camera hole may be on the sidebar's side: keep the buttons clear of it.
        WindowInsets insets = root.getRootWindowInsets();
        int hole = !wide || insets == null || insets.getDisplayCutout() == null ? 0
                : insets.getDisplayCutout().getSafeInsetRight();
        int pad = Ui.dp(this, 10);
        tools.setPadding(pad, pad, pad + hole, pad);
        place.width = wide ? Math.min(Ui.dp(this, 290) + hole, across / 2) : -1;
        place.height = wide ? -1 : down / 2;
        place.gravity = wide ? Gravity.RIGHT : Gravity.BOTTOM;
        tools.setLayoutParams(place);
        clock.setInsets(wide ? place.width : 0, wide ? 0 : place.height);

        EditBar.fill(tools, clock.widgets(), widget,
                Face.THEMES[prefs.getInt("theme", Face.PAPER) % Face.THEMES.length],
                clock.widgetCount() < Widget.MAX, clock.canUndo(), wide, new EditBar.Actions() {
            @Override public void select(Widget chosen) {
                clock.select(chosen);
            }

            @Override public void changed(boolean done) {
                clock.hold(!done); // zooming while a slider moves would hide what it does
                // Rebuilding the bar mid-drag would drop the slider from under the finger.
                if (done) clock.widgetsChanged();
            }

            @Override public void replay() {
                clock.replay(widget);
            }

            @Override public void page() {
                onEdit();
            }

            @Override public void action(String name) {
                widgetAction(widget, name);
            }

            @Override public void addFont() {
                fontFor = widget;
                pickFont(ClockActivity.this);
            }

            @Override public void front() {
                clock.raiseSelected();
            }

            @Override public void back() {
                clock.lowerSelected();
            }

            @Override public void copy() {
                clock.copySelected();
            }

            @Override public void match() {
                clock.matchOther();
            }

            @Override public void nudge(int right, int down) {
                clock.nudge(right, down);
            }

            @Override public void center(boolean across) {
                clock.center(across);
            }

            @Override public void remove() {
                clock.removeSelected();
            }

            @Override public void undo() {
                clock.undo();
            }

            @Override public void add() {
                addWidget();
            }

            @Override public void layouts() {
                chooseLayout();
            }

            @Override public void done() {
                clock.edit(false);
                if (getIntent().getBooleanExtra("edit", false)) finish();
            }
        });
        if (tools.getVisibility() != View.VISIBLE) { // slides in from its own edge
            tools.setVisibility(View.VISIBLE);
            tools.setTranslationX(wide ? place.width : 0);
            tools.setTranslationY(wide ? 0 : place.height);
            tools.animate().translationX(0).translationY(0).setDuration(380)
                    .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.2f, 1));
        }
    }

    private void widgetAction(Widget widget, String name) {
        switch (name) {
            case "Edit text":
                editNote(widget);
                break;
            case "Change city":
                chooseCity(widget, 0);
                break;
            case "First city":
                chooseCity(widget, 0);
                break;
            case "Second city":
                chooseCity(widget, 1);
                break;
            case "Third city":
                chooseCity(widget, 2);
                break;
            case "Choose city":
                chooseWeather(widget);
                break;
            case "Choose widget":
                chooseApp(widget);
                break;
            case "Allow calendar":
                allowCalendar();
                break;
            case "Allow music":
                allowMusic();
                break;
            case "Clear":
                prefs.edit().remove("watchFrom").remove("watchSum").apply();
                clock.refresh();
                break;
            case "Change event":
                Sheet.event(this, prefs, clock::refresh);
                break;
            case "Open alarms":
                try {
                    startActivity(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                } catch (ActivityNotFoundException | SecurityException e) {
                    Sheet.tell(this, "Alarms", "Open your Clock app to change alarms.");
                }
                break;
            case "Choose photos":
                SettingsScreen.tab = SettingsScreen.PHOTOS_TAB;
                startActivity(new Intent(this, SettingsActivity.class));
                break;
            case "Focus length":
                minutes(name, "focusMin", 25, 90);
                break;
            case "Short break":
                minutes(name, "shortMin", 5, 30);
                break;
            case "Long break":
                minutes(name, "longMin", 15, 60);
                break;
            case "Skip":
                Pomodoro.skip(prefs);
                clock.timerChanged();
                break;
            default:
                Pomodoro.reset(prefs);
                clock.timerChanged();
        }
    }

    private void minutes(String title, String key, int standard, int most) {
        Sheet sheet = new Sheet(this, title);
        sheet.add(Ui.slider(this, "Minutes", Ui.range(1, most), prefs.getInt(key, standard),
                n -> n + " min", n -> {
                    prefs.edit().putInt(key, n).apply();
                    clock.refresh();
                })).button("Done", true, null).show();
    }

    private static final int CALENDAR = 3;

    private void allowCalendar() {
        requestPermissions(new String[] {Manifest.permission.READ_CALENDAR}, CALENDAR);
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] answers) {
        if (request != CALENDAR || names.length == 0) return;
        Agenda.forget();
        clock.refresh();
        onEdit();
        // After two refusals Android no longer asks.
        if (!Agenda.allowed(this) && !shouldShowRequestPermissionRationale(names[0])) {
            Sheet.ask(this, "Calendar", "Android has turned this off for OpenStandby. Allow Calendar under "
                    + "Permissions.", "Open settings", () -> startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        }
    }

    private void chooseWeather(Widget widget) {
        if (widget == null) return;
        if (!Weather.possible(this)) {
            Sheet.tell(this, "Weather", "This version has no internet access, so it cannot get the weather.");
            return;
        }
        Sheet.input(this, "Weather in", "City", Weather.city(widget.text), name -> {
            if (name.trim().isEmpty()) return;
            Weather.find(name.trim(), found -> {
                if (isFinishing() || isDestroyed()) return;
                if (found == null || found[0].length == 0) {
                    Sheet.tell(this, "Weather", found == null ? "Could not reach open-meteo.com. Are you online?"
                            : "No city of that name was found.");
                    return;
                }
                Sheet.list(this, "Which one?", found[0], -1, i -> {
                    widget.text = found[1][i];
                    clock.widgetsChanged();
                    clock.refresh();
                });
            });
        });
    }

    // ---- Widgets of other apps: choose, allow, set up ----

    private static final int BIND = 4, SETUP = 5;
    private Widget appFor;
    private int appId = -1;

    private void chooseApp(Widget widget) {
        if (widget == null) return;
        PackageManager apps = getPackageManager();
        List<AppWidgetProviderInfo> all = new ArrayList<>(AppWidgetManager.getInstance(this).getInstalledProviders());
        all.removeIf(info -> info.provider.getPackageName().equals(getPackageName()));
        Map<AppWidgetProviderInfo, String> names = new HashMap<>();
        for (AppWidgetProviderInfo info : all) {
            String app;
            try {
                app = apps.getApplicationInfo(info.provider.getPackageName(), 0).loadLabel(apps).toString();
            } catch (PackageManager.NameNotFoundException e) {
                app = info.provider.getPackageName();
            }
            String label = info.loadLabel(apps);
            names.put(info, label == null || label.equals(app) ? app : app + "  \u00B7  " + label);
        }
        if (all.isEmpty()) {
            Sheet.tell(this, "Widgets", "No other app here has a widget.");
            return;
        }
        all.sort((a, b) -> names.get(a).compareToIgnoreCase(names.get(b)));
        String[] list = new String[all.size()];
        for (int i = 0; i < list.length; i++) list[i] = names.get(all.get(i));
        Sheet.list(this, "Widgets of other apps", list, -1, i -> {
            appFor = widget;
            appId = AppWidgets.host(this).allocateAppWidgetId();
            AppWidgetProviderInfo info = all.get(i);
            if (AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(appId, info.getProfile(), info.provider,
                    null)) {
                setUp();
                return;
            }
            try {
                startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appId)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile()), BIND);
            } catch (ActivityNotFoundException e) {
                dropApp();
                Sheet.tell(this, "Widgets", "This phone does not let other apps show widgets.");
            }
        });
    }

    /** Some widgets have a screen of their own to go through first. */
    private void setUp() {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(appId);
        // 4 is WIDGET_FEATURE_CONFIGURATION_OPTIONAL, which came with Android 12.
        int optional = 4 | AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE;
        if (info != null && info.configure != null && (info.widgetFeatures & optional) != optional) {
            try {
                AppWidgets.host(this).startAppWidgetConfigureActivityForResult(this, appId, 0, SETUP, null);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // It will not be set up from here; show it as it comes.
            }
        }
        placeApp();
    }

    private void placeApp() {
        if (appFor != null && clock.widgets().contains(appFor)) {
            appFor.text = String.valueOf(appId); // the one before is given back when the clock next opens
            clock.widgetsChanged();
            saved = prefs.getString("layout", "");
            onEdit();
        } else {
            dropApp();
        }
        appFor = null;
        appId = -1;
    }

    private void dropApp() {
        if (appId >= 0) AppWidgets.host(this).deleteAppWidgetId(appId);
        appFor = null;
        appId = -1;
    }

    private void allowMusic() {
        Sheet.ask(this, "Music", "Android shows what is playing only to apps with notification access. OpenStandby "
                + "does not read your notifications. If the switch is grey, open App info for OpenStandby, tap the "
                + "three dots and allow restricted settings.", "Open settings", () -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (ActivityNotFoundException e) {
                Sheet.tell(this, "Music", "This phone has no such setting.");
            }
        });
    }

    private void addWidget() {
        Sheet sheet = new Sheet(this, "Add a widget");
        sheet.add(Ui.gallery(this, ClockView.newFace(this), prefs.getInt("theme", Face.PAPER), type -> {
            sheet.close();
            clock.add(type);
            // Ask at once, as the widget is empty without.
            if (type == Widget.AGENDA && !Agenda.allowed(this)) allowCalendar();
            if (type == Widget.MUSIC && !Music.allowed(this)) allowMusic();
            if (type == Widget.WEATHER) chooseWeather(clock.selected());
            if (type == Widget.APP) chooseApp(clock.selected());
        })).show();
    }

    private void editNote(Widget widget) {
        Sheet.input(this, "Note", "Write something", widget.text, text -> {
            widget.text = text;
            clock.widgetsChanged();
        });
    }

    /** `place` is which of the widget's cities, for one that shows several. */
    private void chooseCity(Widget widget, int place) {
        String[] cities = widget.text.split("\\|");
        String[] names = new String[Widget.ZONES.length];
        int checked = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = Widget.ZONES[i].substring(Widget.ZONES[i].indexOf('/') + 1).replace('_', ' ');
            if (Widget.ZONES[i].equals(cities[place])) checked = i;
        }
        Sheet.list(this, "City", names, checked, which -> {
            cities[place] = Widget.ZONES[which];
            widget.text = String.join("|", cities);
            clock.widgetsChanged();
        });
    }

    private void chooseLayout() {
        Sheet.list(this, "Replace widgets with a layout", Widget.LAYOUTS, -1, clock::useLayout);
    }

    private void dropHint() {
        if (hint == null) return;
        final View h = hint;
        hint = null;
        h.animate().alpha(0).setDuration(400).withEndAction(() -> h.setVisibility(View.GONE));
    }

    private void sync() {
        int theme = prefs.getInt("theme", Face.PAPER) % Face.THEMES.length;
        Ui.accentFrom(theme);
        Ui.press(editButton, Ui.ACCENT, Ui.dp(this, 26));
        scenes.select(ClockView.scene(prefs));
        ((Ui.Thumb) scenes.items.getChildAt(Scenes.PHOTOS)).setPhoto(Prefs.thumbnail(this));
        themes.select(theme);
        for (int i = 0; i < scenes.items.getChildCount(); i++) {
            ((Ui.Thumb) scenes.items.getChildAt(i)).setTheme(theme);
        }
    }

    private void show(boolean visible) {
        sheet.removeCallbacks(hideSheet);
        sheet.animate().cancel();
        float away = Ui.dp(this, 40);
        if (visible) {
            sync();
            sheet.setVisibility(View.VISIBLE);
            sheet.setAlpha(0);
            sheet.setTranslationY(away);
            sheet.animate().alpha(1).translationY(0).setDuration(200).withEndAction(null);
            keep();
        } else if (sheet.getVisibility() == View.VISIBLE) {
            sheet.animate().alpha(0).translationY(away).setDuration(160)
                    .withEndAction(() -> sheet.setVisibility(View.GONE));
        }
    }

    private void keep() {
        sheet.removeCallbacks(hideSheet);
        sheet.postDelayed(hideSheet, 6000);
    }

    /** Touched on the lock screen: ask to unlock, and close like Android's own screensaver does. */
    @Override public void onLocked() {
        if (unlocking) return;
        unlocking = true;
        getSystemService(KeyguardManager.class).requestDismissKeyguard(this,
                new KeyguardManager.KeyguardDismissCallback() {
                    @Override public void onDismissSucceeded() {
                        finish();
                    }

                    @Override public void onDismissCancelled() {
                        finish(); // back to the lock screen
                    }

                    @Override public void onDismissError() {
                        finish();
                    }
                });
    }

    @Override public void onTap() {
        dropHint();
        show(sheet.getVisibility() != View.VISIBLE);
    }

    @Override public void onChanged() {
        dropHint();
        if (sheet.getVisibility() == View.VISIBLE) sync();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        // Locked while the menu or editor was open: put them away.
        if (clock.locked()) {
            if (clock.editing()) clock.edit(false);
            show(false);
        }
        if (focused) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }
}
