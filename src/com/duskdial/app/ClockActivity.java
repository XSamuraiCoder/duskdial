package com.duskdial.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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
    private TextView hint, lockedNote;
    private LinearLayout tools;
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
        sheet.setBackground(Ui.box(0xF2141419, Ui.dp(this, 24)));
        sheet.addView(scenes, new LinearLayout.LayoutParams(-2, -2));
        sheet.addView(themes, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.addView(Ui.button(this, "Edit widgets", true, v -> {
            show(false);
            clock.edit(true);
        }), new LinearLayout.LayoutParams(0, -2, 1.4f));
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
            hint.setBackground(Ui.box(0xE6202028, Ui.dp(this, 24)));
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
        tools.setBackground(Ui.box(0xF2141419, Ui.dp(this, 24)));
        tools.setVisibility(View.GONE);
        FrameLayout.LayoutParams edge = new FrameLayout.LayoutParams(-2, -2);
        edge.setMargins(pad, pad, pad, pad);
        root.addView(tools, edge);
        setContentView(root);
        if (getIntent().getBooleanExtra("edit", false)) clock.edit(true);
    }

    @Override protected void onResume() {
        super.onResume();
        // Another window may have rearranged things; don't later save an old layout over it.
        if (!clock.editing()) clock.reloadWidgets();
        // Coming back after the screen locked: put the menu and editor away.
        if (clock.locked()) {
            if (clock.editing()) clock.edit(false);
            show(false);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (clock.editing()) clock.widgetsChanged(); // don't lose an arrangement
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
        dropHint();
        tools.removeAllViews();
        if (!clock.editing()) {
            tools.setVisibility(View.GONE);
            return;
        }
        final Widget widget = clock.selected();
        int gap = Ui.dp(this, 4);
        if (widget != null) {
            LinearLayout look = new LinearLayout(this);
            look.addView(chip(widget.styles()[widget.style % widget.styles().length], v -> {
                widget.style = (widget.style + 1) % widget.styles().length;
                clock.widgetsChanged();
            }), cell(gap));
            look.addView(chip(Widget.COLORS[widget.color % Widget.COLORS.length], v -> {
                widget.color = (widget.color + 1) % Widget.COLORS.length;
                clock.widgetsChanged();
            }), cell(gap));
            if (widget.type == Widget.NOTE) look.addView(chip("Text", v -> editNote(widget)), cell(gap));
            if (widget.type == Widget.CITY) look.addView(chip("City", v -> chooseCity(widget)), cell(gap));
            if (widget.type == Widget.FOCUS) {
                look.addView(chip("Reset timer", v -> {
                    Pomodoro.reset(prefs);
                    clock.refresh();
                }), cell(gap));
            }
            tools.addView(look, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout size = new LinearLayout(this);
            size.addView(chip("Smaller", v -> {
                widget.resize(1 / 1.15f);
                clock.widgetsChanged();
            }), cell(gap));
            size.addView(chip("Bigger", v -> {
                widget.resize(1.15f);
                clock.widgetsChanged();
            }), cell(gap));
            size.addView(chip("To front", v -> clock.raiseSelected()), cell(gap));
            size.addView(chip("Remove", v -> clock.removeSelected()), cell(gap));
            tools.addView(size, new LinearLayout.LayoutParams(-1, -2));
        } else {
            TextView help = Ui.text(this, "Drag to move. Tap to change. Pinch to resize.", 13, Ui.DIM);
            help.setGravity(Gravity.CENTER);
            help.setPadding(gap * 3, 0, gap * 3, gap);
            tools.addView(help);
        }
        LinearLayout main = new LinearLayout(this);
        if (clock.widgetCount() < Widget.MAX) main.addView(chip("+ Add", v -> addWidget()), cell(gap));
        main.addView(chip("Layouts", v -> chooseLayout()), cell(gap));
        main.addView(Ui.button(this, "Done", true, v -> {
            clock.edit(false);
            if (getIntent().getBooleanExtra("edit", false)) finish();
        }), cell(gap));
        tools.addView(main, new LinearLayout.LayoutParams(-1, -2));

        boolean lower = widget != null && widget.bounds.centerY() > clock.getHeight() / 2f;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) tools.getLayoutParams();
        // With nothing picked, sit in the middle so no widget is hidden underneath.
        place.gravity = (widget == null ? Gravity.CENTER_VERTICAL : lower ? Gravity.TOP : Gravity.BOTTOM)
                | Gravity.CENTER_HORIZONTAL;
        tools.setLayoutParams(place);
        tools.setVisibility(View.VISIBLE);
    }

    private TextView chip(String name, View.OnClickListener click) {
        TextView b = Ui.button(this, name, false, click);
        b.setTextSize(14);
        b.setSingleLine();
        return b;
    }

    private LinearLayout.LayoutParams cell(int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(gap, gap, gap, 0);
        p.width = -2;
        return p;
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

    @Override public void onLocked() {
        dropHint();
        if (lockedNote != null) return; // already saying so
        int pad = Ui.dp(this, 10);
        TextView note = Ui.text(this, "Unlock your phone to customize", 14, Ui.TEXT);
        note.setPadding(pad * 2, pad, pad * 2, pad);
        note.setBackground(Ui.box(0xE6202028, Ui.dp(this, 24)));
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        low.setMargins(pad, pad, pad, pad * 6);
        lockedNote = note;
        root.addView(note, low);
        note.postDelayed(() -> {
            root.removeView(note);
            lockedNote = null;
        }, 2500);
    }

    @Override public void onTap() {
        dropHint();
        if (clock.locked()) {
            show(false);
            onLocked();
            return;
        }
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
