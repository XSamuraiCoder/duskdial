package com.duskdial.app;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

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
        root.addView(clock);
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

            @Override public void style(int style) {
                widget.style = style;
                clock.widgetsChanged();
            }

            @Override public void color(int color) {
                widget.color = color;
                clock.widgetsChanged();
            }

            @Override public void size(float scale, boolean done) {
                widget.scale = scale;
                clock.hold(!done); // zooming while sliding would hide the change in size
                // Rebuilding the bar mid-drag would drop the slider from under the finger.
                if (done) clock.widgetsChanged();
            }

            @Override public void option(int index, int choice) {
                widget.setOption(index, choice);
                clock.widgetsChanged();
            }

            @Override public void action(String name) {
                widgetAction(widget, name);
            }

            @Override public void front() {
                clock.raiseSelected();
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
        tools.setVisibility(View.VISIBLE);
    }

    private void widgetAction(Widget widget, String name) {
        switch (name) {
            case "Edit text":
                editNote(widget);
                break;
            case "Change city":
                chooseCity(widget);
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

    private void addWidget() {
        Sheet sheet = new Sheet(this, "Add a widget");
        sheet.add(Ui.gallery(this, ClockView.newFace(this), prefs.getInt("theme", Face.PAPER), type -> {
            sheet.close();
            clock.add(type);
        })).show();
    }

    private void editNote(Widget widget) {
        Sheet.input(this, "Note", "Write something", widget.text, text -> {
            widget.text = text;
            clock.widgetsChanged();
        });
    }

    private void chooseCity(Widget widget) {
        String[] names = new String[Widget.ZONES.length];
        int checked = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = Widget.ZONES[i].substring(Widget.ZONES[i].indexOf('/') + 1).replace('_', ' ');
            if (Widget.ZONES[i].equals(widget.text)) checked = i;
        }
        Sheet.list(this, "City", names, checked, which -> {
            widget.text = Widget.ZONES[which];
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
