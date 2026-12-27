package com.duskdial.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** The settings layout, separate from the activity so tools/Preview.java can render it. */
final class SettingsScreen {
    interface Actions {
        void open();
        void setScreensaver();
        void choosePhoto();
        void addFont();
        void chargeChanged();
        void editWidgets();
        void addWidget(int type);
        /** The theme changed: build the screen again in its colours. */
        void restyle();
        boolean floating();
        void toggleFloating();
        String version();
        /** False in a store build, which must leave updating to the store. */
        boolean updatable();
        void checkUpdate();
        /** Whether the phone allows drawing over other apps, or installing updates. */
        boolean allowed(boolean installs);
        void openPermission(boolean installs);
    }

    final View root;
    final ClockView preview;
    final ScrollView scroll;
    private final Context c;
    private final LinearLayout list;
    private final Actions actions;
    private LinearLayout floating, overlayRow, installRow, outlineRow, keepRow;
    private ImageView picture;
    private LinearLayout dimColor, dimLevel, roomLevel, darkLux, nightFrom, nightTo;
    private TextView lux;
    private final SharedPreferences prefs;
    private final Ui.Row scenes, themes;
    private final TextView themeName;
    private LinearLayout column, card;
    private static final String[] TABS = {"Look", "Widgets", "Power", "More"};
    private final LinearLayout[] pages = new LinearLayout[TABS.length];
    private final TextView[] tabs = new TextView[TABS.length];
    static final int PHOTOS_TAB = 3;
    static int tab; // stays put when the screen is rebuilt

    SettingsScreen(Context context, SharedPreferences preferences, Face face, Actions actions) {
        c = context;
        prefs = preferences;
        this.actions = actions;
        Ui.accentFrom(prefs.getInt("theme", Face.PAPER));

        column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(20), dp(20), dp(24));
        list = column;

        TextView title = Ui.text(c, "OpenStandby", 42, Ui.TEXT);
        title.setTypeface(Ui.brand);
        column.addView(title);
        column.addView(Ui.text(c, "Standby, but open source.", 14, Ui.ACCENT));

        // Live preview; tapping it starts the clock.
        preview = new ClockView(c, prefs, face, false);
        FrameLayout frame = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(width * 9 / 18, MeasureSpec.EXACTLY));
            }
        };
        frame.addView(preview);
        frame.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22));
            }
        });
        frame.setClipToOutline(true);
        // Black on black needs an edge to look like something to tap.
        GradientDrawable edge = Ui.box(0, dp(22));
        edge.setStroke(dp(1), 0x33FFFFFF);
        frame.setForeground(edge);
        frame.setContentDescription("Preview. Tap to start the clock.");
        frame.setOnClickListener(v -> actions.open());
        add(column, frame, 16);

        LinearLayout bar0 = new LinearLayout(c);
        bar0.setBackground(Ui.box(Ui.CARD, dp(26)));
        bar0.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            tabs[i] = Ui.text(c, TABS[i], 15, Ui.DIM);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tabs[i].setFocusable(true);
            tabs[i].setOnClickListener(v -> show(index));
            bar0.addView(tabs[i], new LinearLayout.LayoutParams(0, dp(44), 1));
        }
        add(list, bar0, 18);
        for (int i = 0; i < TABS.length; i++) {
            pages[i] = new LinearLayout(c);
            pages[i].setOrientation(LinearLayout.VERTICAL);
            add(list, pages[i], 0);
        }

        column = pages[0];
        section("Screensaver");
        scenes = Ui.scenes(c, face, prefs.getInt("theme", Face.PAPER), i -> {
            set("saver", i);
            // Photos with nothing to show: go straight to picking some.
            if (i == Scenes.PHOTOS && Prefs.photos(c).length == 0) actions.choosePhoto();
        });
        add(column, scenes, 8);

        themeName = section("Colors");
        themes = Ui.themes(c, i -> {
            set("theme", i);
            actions.restyle();
        });
        add(column, themes, 4);

        section("Display");
        card();
        toggle("24-hour time", null, "h24", Prefs.h24(c, prefs), this::showHours);
        toggle("Seconds", null, "seconds", false);
        toggle("Shine on digits", "Lit from above; needs Motion", "shine", true);
        toggle("Drift", "Move everything a little each minute, to spare the screen", "wander", true);

        section("Font");
        card();
        fontRow = value("Font for everything", this::fontName, this::chooseFont);
        row("Add a font", "Any .ttf or .otf file on this phone", v -> actions.addFont());
        row("Remove a font", "Only ones you added", v -> removeFont());

        section("Animation");
        card();
        option("Animations", "anim", 2, new String[] {"None", "Soft fades", "Smooth springs", "Full, different for every style"},
                preview::replay);
        toggle("When the clock appears", null, "animArrive", true, preview::replay);
        toggle("When the minute changes", null, "animMinute", true);
        toggle("Also while saving power", "Uses a little more battery", "animSaving", false);
        slider("Speed", "animSpeed", 100, new int[] {50, 75, 100, 125, 150, 200}, n -> n + "%",
                preview::replay);

        section("Background");
        card();
        toggle("Motion", "Moving screensavers and shading; uses more battery", "motion", true);
        slider("Background speed", "sceneSpeed", 100, new int[] {25, 50, 75, 100, 150, 200}, n -> n + "%",
                null);
        slider("Background brightness", "backdrop", 100, new int[] {20, 30, 40, 50, 60, 70, 80, 90, 100},
                n -> n + "%", null);

        column = pages[1];
        section("Arrange");
        card();
        row("Arrange widgets", "Move, resize and restyle everything, the clock too",
                v -> actions.editWidgets());
        row("Start from a layout", "Classic, Desk, Bedside, Float, World, Dashboard and more",
                v -> chooseLayout());

        section("Add a widget");
        add(column, Ui.gallery(c, face, prefs.getInt("theme", Face.PAPER), actions::addWidget), 6);

        column = pages[2];
        section("Open by itself");
        card();
        option("Open when charging", "onCharge", 0, Prefs.ON_CHARGE, actions::chargeChanged);
        toggle("Close when unplugged", "Only if it opened by itself", "offCharge", true);

        section("Power and charging");
        card();
        toggle("Bare clock while charging", "Dim time only at minimum brightness, black after a minute",
                "extreme", false);
        toggle("Power saver while charging", "Black background, no motion", "eco", true);
        outlineRow = row("Outlined digits", "", null);
        slider("Black screen after", "blankMin", 5, new int[] {0, 1, 2, 5, 10, 15, 30, 60},
                n -> n == 0 ? "Never" : n + " min while saving power");

        section("Brightness and dimming");
        card();
        toggle("Match the light in the room", "Brighter by day, faint in the dark",
                "autoBright", true, this::showDimRows);
        roomLevel = slider("Brightness", "roomPercent", 100,
                new int[] {10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 125, 150, 200},
                n -> n + "%" + (n == 100 ? ", what suits the room" : " of what suits the room"));
        keepRow = toggle("Keep phone brightness", "Never change it; dimming only changes colors",
                "keepBrightness", true, this::showDimRows);
        option("Dim the clock", "dimMode", Prefs.dimMode(prefs),
                new String[] {"Never", "On a schedule", "When the room is dark"}, this::showDimRows);
        dimColor = option("Dim colors", "dimColor", prefs.getInt("dimColor", 0),
                new String[] {"Red", "Keep theme colors"}, null);
        dimLevel = slider("Brightness when dim", "dimPercent", 5, Ui.range(1, 50), n -> n + "%");
        darkLux = slider("Counts as dark below", "darkLux", 10,
                new int[] {2, 5, 10, 20, 30, 50, 80}, this::darkWords);
        lux = (TextView) darkLux.getChildAt(1);
        nightFrom = slider("Night starts", "nightFrom", 22, Ui.range(0, 23), this::hour);
        nightTo = slider("Night ends", "nightTo", 7, Ui.range(0, 23), this::hour);
        showDimRows();

        column = pages[3];
        section("Screensaver photos");
        card();
        LinearLayout photos = row("Photos", "Pick one or several; they change each minute",
                v -> actions.choosePhoto());
        picture = new ImageView(c);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12));
            }
        });
        picture.setClipToOutline(true);
        photos.addView(picture, new LinearLayout.LayoutParams(dp(72), dp(48)));

        section("On top");
        card();
        toggle("Show over lock screen", "Wake the phone to see the running clock; touch it to unlock", "overLock", true);
        floating = value("Floating clock", () -> actions.floating()
                ? "On \u00B7 drag to move, tap to open, hold to close"
                : "A small clock over other apps", done -> actions.toggleFloating());

        section("Permissions");
        card();
        overlayRow = row("Show on top of other apps", "", v -> actions.openPermission(false));
        if (actions.updatable()) {
            installRow = row("Install updates", "", v -> actions.openPermission(true));
        }

        section("About");
        card();
        if (actions.updatable()) {
            row("Check for updates", "Version " + actions.version(), v -> actions.checkUpdate());
        } else {
            row("Version", actions.version(), null);
        }

        // Main actions stay pinned to the bottom, whatever the scroll position.
        LinearLayout bar = new LinearLayout(c);
        bar.setPadding(dp(20), dp(10), dp(20), dp(14));
        bar.addView(Ui.button(c, "Start clock", false, v -> actions.open()),
                new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(52), 1.3f);
        second.leftMargin = dp(10);
        bar.addView(Ui.button(c, "Set as screensaver", true, v -> actions.setScreensaver()), second);

        scroll = new ScrollView(c);
        scroll.addView(list);
        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        // Keep a comfortable column width on tablets and in landscape.
        FrameLayout outer = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                int max = dp(600), width = MeasureSpec.getSize(w);
                getChildAt(0).getLayoutParams().width = Math.min(width, max);
                super.onMeasure(w, h);
            }
        };
        outer.addView(page, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        outer.setBackgroundColor(Ui.BG);
        outer.setFitsSystemWindows(true);
        root = outer;
        sync();
        show(tab);
    }

    /** Switches tab. */
    void show(int index) {
        tab = index;
        for (int i = 0; i < TABS.length; i++) {
            boolean on = i == index;
            pages[i].setVisibility(on ? View.VISIBLE : View.GONE);
            tabs[i].setTextColor(on ? 0xFF121214 : Ui.DIM);
            tabs[i].setBackground(on ? Ui.box(Ui.ACCENT, dp(22)) : null);
            tabs[i].setSelected(on);
        }
    }

    /** Sections float in one after another when the screen opens. */
    void enter() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            v.setAlpha(0);
            v.setTranslationY(dp(28));
            v.animate().alpha(1).translationY(0).setStartDelay(Math.min(i, 8) * 45L).setDuration(320)
                    .setInterpolator(new DecelerateInterpolator());
        }
    }

    /** Re-reads preferences, which may have been changed by swiping on the clock. */
    private LinearLayout fontRow;

    private void showFont() {
        ((TextView) ((LinearLayout) fontRow.getChildAt(0)).getChildAt(1)).setText(fontName());
    }

    private String fontName() {
        String font = prefs.getString("font", "");
        if (font.startsWith("#")) return Widget.FONTS[font.charAt(1) - '0'];
        return Fonts.get(font) == null ? "Auto, each style its own" : font;
    }

    /** Widgets with a font of their own keep it. */
    private void chooseFont(Runnable done) {
        String[] own = Fonts.names(), names = Arrays.copyOf(Widget.FONTS, Widget.FONTS.length + own.length);
        String font = prefs.getString("font", "");
        int checked = font.startsWith("#") ? font.charAt(1) - '0' : 0;
        for (int i = 0; i < own.length; i++) {
            names[Widget.FONTS.length + i] = own[i];
            if (own[i].equals(font)) checked = Widget.FONTS.length + i;
        }
        Sheet.list(c, "Font for everything", names, checked, i -> {
            prefs.edit().putString("font", i == 0 ? "" : i < Widget.FONTS.length ? "#" + i
                    : names[i]).apply();
            done.run();
        });
    }

    private void removeFont() {
        String[] own = Fonts.names();
        if (own.length == 0) {
            Sheet.tell(c, "Fonts", "You have not added any fonts yet.");
            return;
        }
        Sheet.list(c, "Remove a font", own, -1, i -> { // whatever used it goes back to Auto
            Fonts.remove(own[i]);
            showFont();
            preview.refresh();
        });
    }

    void sync() {
        showFont();
        scenes.select(ClockView.scene(prefs));
        showFloating();
        showPermissions();
        showOutline();
        syncTheme();
        preview.reloadPhoto();
        Bitmap first = Prefs.thumbnail(c);
        picture.setImageBitmap(first);
        picture.setVisibility(first == null ? View.GONE : View.VISIBLE);
        ((Ui.Thumb) scenes.items.getChildAt(Scenes.PHOTOS)).setPhoto(first);
        preview.reloadWidgets();
    }

    private void syncTheme() {
        int theme = prefs.getInt("theme", Face.PAPER) % Face.THEMES.length;
        themes.select(theme);
        themeName.setText("THEME  \u00B7  " + Face.THEMES[theme].name);
        for (int i = 0; i < scenes.items.getChildCount(); i++) {
            ((Ui.Thumb) scenes.items.getChildAt(i)).setTheme(theme);
        }
    }

    private void set(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        preview.refresh();
    }

    private int dp(float v) {
        return Ui.dp(c, v);
    }

    private void add(LinearLayout parent, View v, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        parent.addView(v, p);
    }

    private TextView section(String name) {
        TextView t = Ui.text(c, name.toUpperCase(), 12, Ui.DIM);
        t.setLetterSpacing(0.1f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        add(column, t, 26);
        return t;
    }

    private void card() {
        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.box(Ui.CARD, dp(20)));
        card.setClipToOutline(true);
        add(column, card, 10);
    }

    private LinearLayout row(String title, String subtitle, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(18), dp(8), dp(14), dp(8));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(c, title, 16, Ui.TEXT));
        if (subtitle != null) words.addView(Ui.text(c, subtitle, 13, Ui.DIM));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.press(row, Ui.CARD, 0);
        row.setOnClickListener(click);
        if (click == null) row.setClickable(false); // only says something: no ripple
        card.addView(row);
        return row;
    }

    /** A row showing its current value; the editor calls the Runnable after saving. */
    private LinearLayout value(String title, Supplier<String> current, Consumer<Runnable> editor) {
        LinearLayout row = row(title, current.get(), null);
        TextView subtitle = (TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(1);
        row.setOnClickListener(v -> editor.accept(() -> {
            subtitle.setText(current.get());
            preview.refresh();
        }));
        return row;
    }

    /** A row choosing between named options, stored as the option's index. */
    private LinearLayout option(String title, String key, int initial, String[] names, Runnable then) {
        return value(title, () -> names[prefs.getInt(key, initial)],
                done -> Sheet.list(c, title, names, prefs.getInt(key, initial), which -> {
                    prefs.edit().putInt(key, which).apply();
                    done.run();
                    if (then != null) then.run();
                }));
    }

    void showFloating() {
        ((TextView) ((LinearLayout) floating.getChildAt(0)).getChildAt(1)).setText(actions.floating()
                ? "On \u00B7 drag to move, tap to open, hold to close" : "A small clock over other apps");
    }

    /** Says what Android reports, since the outline depends on it. */
    private void showOutline() {
        Boolean on = Prefs.systemExtreme(c);
        ((TextView) ((LinearLayout) outlineRow.getChildAt(0)).getChildAt(1)).setText(on == null
                ? "This phone does not tell apps about Extreme Charging"
                : "With Android's Extreme Charging  \u00B7  now " + (on ? "on" : "off"));
    }

    private void showPermissions() {
        permission(overlayRow, false, "For the floating clock and opening when charging");
        if (installRow != null) permission(installRow, true, "Needed to update from inside the app");
    }

    private void permission(LinearLayout row, boolean installs, String why) {
        boolean on = actions.allowed(installs);
        TextView state = (TextView) ((LinearLayout) row.getChildAt(0)).getChildAt(1);
        state.setText(on ? "Allowed" : "Off \u00B7 " + why + ". Tap to allow.");
        state.setTextColor(on ? Ui.DIM : Ui.ACCENT);
    }

    /** Only the settings that matter for the chosen kind of dimming are shown. */
    private void showDimRows() {
        int mode = Prefs.dimMode(prefs);
        // Without a light sensor the older settings are what counts.
        boolean auto = Prefs.autoBright(prefs) && !(roomLux < 0);
        roomLevel.setVisibility(auto ? View.VISIBLE : View.GONE);
        keepRow.setVisibility(auto ? View.GONE : View.VISIBLE);
        dimColor.setVisibility(mode == Prefs.DIM_OFF ? View.GONE : View.VISIBLE);
        dimLevel.setVisibility(auto || mode == Prefs.DIM_OFF || prefs.getBoolean("keepBrightness", true)
                ? View.GONE : View.VISIBLE);
        darkLux.setVisibility(mode == Prefs.DIM_SENSOR ? View.VISIBLE : View.GONE);
        nightFrom.setVisibility(mode == Prefs.DIM_SCHEDULE ? View.VISIBLE : View.GONE);
        nightTo.setVisibility(mode == Prefs.DIM_SCHEDULE ? View.VISIBLE : View.GONE);
    }

    /** An hour of the day, written the way the clock writes it. */
    private String hour(int n) {
        return Prefs.h24(c, prefs) ? n + ":00" : (n % 12 == 0 ? 12 : n % 12) + (n < 12 ? " AM" : " PM");
    }

    private void showHours() {
        ((TextView) nightFrom.getChildAt(1)).setText(hour(prefs.getInt("nightFrom", 22)));
        ((TextView) nightTo.getChildAt(1)).setText(hour(prefs.getInt("nightTo", 7)));
    }

    private float roomLux = Float.NaN;

    /** The setting with a live reading beside it, to help choose. */
    private String darkWords(int limit) {
        String room = Float.isNaN(roomLux) ? "" : "  \u00B7  " + (roomLux < 0
                ? "no light sensor, using the schedule hours"
                : "room is " + Math.round(roomLux) + " lux now");
        return limit + " lux" + room;
    }

    /** A live light reading. Negative: no sensor. */
    void showLight(float reading) {
        boolean news = Float.isNaN(roomLux);
        roomLux = reading;
        if (news) showDimRows();
        lux.setText(darkWords(prefs.getInt("darkLux", 10)));
    }

    private LinearLayout slider(String title, String key, int fallback, int[] stops,
            IntFunction<String> words) {
        return slider(title, key, fallback, stops, words, null);
    }

    private LinearLayout slider(String title, String key, int fallback, int[] stops,
            IntFunction<String> words, Runnable then) {
        LinearLayout row = Ui.slider(c, title, stops, prefs.getInt(key, fallback), words, n -> {
            prefs.edit().putInt(key, n).apply();
            preview.refresh();
            if (then != null) then.run();
        });
        card.addView(row);
        return row;
    }

    private void chooseLayout() {
        Sheet.list(c, "Replace widgets with a layout", Widget.LAYOUTS, -1, which -> {
            Widget.save(prefs, Widget.layout(which));
            preview.reloadWidgets();
            preview.replay();
        });
    }

    private void toggle(String title, String subtitle, String key, boolean fallback) {
        toggle(title, subtitle, key, fallback, null);
    }

    private LinearLayout toggle(String title, String subtitle, String key, boolean fallback,
            Runnable then) {
        Toggle s = new Toggle(c, key.equals("h24") ? fallback : prefs.getBoolean(key, fallback));
        s.setContentDescription(title);
        s.onChange = on -> {
            prefs.edit().putBoolean(key, on).apply();
            preview.refresh();
            // Rows that depend on this may not exist yet while the screen is being built.
            if (then != null) then.run();
        };
        s.setOnClickListener(v -> s.toggle());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(12);
        LinearLayout row = row(title, subtitle, v -> s.toggle());
        row.addView(s, p);
        return row;
    }
}
