package com.duskdial.app;

import android.graphics.*;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** All drawing. Takes plain values (no Context) so tools/Preview.java can render it to PNG. */
final class Face {
    static final class Theme {
        final String name;
        final int top, bottom, accent;
        final int[] digits;
        Theme(String name, int top, int bottom, int accent, int... digits) {
            this.name = name;
            this.top = top;
            this.bottom = bottom;
            this.accent = accent;
            this.digits = digits;
        }
    }

    static final Theme[] THEMES = {
            new Theme("Meadow", 0xFF000000, 0xFF000000, 0xFFB9CCA8, 0xFFF1F2E3, 0xFFD3E0C8, 0xFFB4C4A0, 0xFF8FA584),
            new Theme("Candy", 0xFF000000, 0xFF000000, 0xFFD8B4F8, 0xFFFBC7E8, 0xFFD9B8FF, 0xFFA9B4FF, 0xFF9BE7F5),
            new Theme("Retro", 0xFF0B0B0B, 0xFF0B0B0B, 0xFFF2C14E, 0xFFE0A93B, 0xFFEDE7B1, 0xFF2E9E9B, 0xFF7FD1AE),
            new Theme("Paper", 0xFF000000, 0xFF000000, 0xFFBFC5CC, 0xFFD5D9DE, 0xFFFFFFFF, 0xFFF3F5F8, 0xFFFFFFFF),
            new Theme("Rainbow", 0xFFB0475A, 0xFF2E7D5B, 0xFFFFF3D6, 0xFFFF9A8B, 0xFFFFD29A, 0xFFF4F59A, 0xFF8CF5D2),
            new Theme("Lilac", 0xFF524668, 0xFF524668, 0xFFC9BCEB, 0xFF9B89C9, 0xFF9B89C9, 0xFF9B89C9, 0xFF9B89C9),
            new Theme("Haze", 0xFF8E79B0, 0xFFC9A878, 0xFFFFFFFF, 0xFFF6C9E8, 0xFFE3C8FF, 0xFFCDB4FF, 0xFFB7A6F5),
            new Theme("Sun", 0xFFF7C82B, 0xFFF2B705, 0xFF141414, 0xFF141414, 0xFF141414, 0xFF141414, 0xFF141414),
            new Theme("Ocean", 0xFF0A4F7A, 0xFF04111F, 0xFF8ADFF0, 0xFFE8FBFF, 0xFF9DEBF5, 0xFF52C8E8, 0xFF3FA2DD),
            new Theme("Sunset", 0xFF5B1E5E, 0xFFD9603B, 0xFFFFE2B8, 0xFFFFF1C9, 0xFFFFD08A, 0xFFFFA877, 0xFFFF8A8A),
            new Theme("Mint", 0xFF06231B, 0xFF010806, 0xFF8FF0C4, 0xFFEFFFF7, 0xFFB7F7D8, 0xFF7EE8BC, 0xFF46CE9C),
            new Theme("Rose", 0xFF3A0F22, 0xFF12040A, 0xFFFFB3C7, 0xFFFFE3EA, 0xFFFFB8CC, 0xFFFF8CAB, 0xFFF0628C),
            new Theme("Terminal", 0xFF000000, 0xFF000000, 0xFF39D353, 0xFF7CFF8E, 0xFF5CEB70, 0xFF39D353, 0xFF26A641),
            new Theme("Ice", 0xFFE8F1F8, 0xFFC5D6E8, 0xFF1D3557, 0xFF14213D, 0xFF1D3557, 0xFF2F4B75, 0xFF456392),
            new Theme("Ember", 0xFF1A0703, 0xFF000000, 0xFFFFA15C, 0xFFFFD9A0, 0xFFFFB061, 0xFFFF8238, 0xFFF2551F),
            new Theme("Forest", 0xFF0C2415, 0xFF040B06, 0xFFA9D18E, 0xFFE9F5DC, 0xFFBFDCA4, 0xFF8FBF72, 0xFF5E9950),
            new Theme("Grape", 0xFF2A0F45, 0xFF0C0416, 0xFFD0A6FF, 0xFFF3E6FF, 0xFFD9B5FF, 0xFFB980FF, 0xFF9A55F0),
            new Theme("Slate", 0xFF27303A, 0xFF12171C, 0xFFB8C7D6, 0xFFF0F4F8, 0xFFCDD8E3, 0xFFA7B8C9, 0xFF8599AD),
            new Theme("Peach", 0xFFFFD9C2, 0xFFF7B8A0, 0xFF6B2E1F, 0xFF5A2417, 0xFF6B2E1F, 0xFF803B2A, 0xFF964A37),
            new Theme("Cyber", 0xFF0A0014, 0xFF000000, 0xFF00F0FF, 0xFFFF2BD6, 0xFFB14CFF, 0xFF4C7DFF, 0xFF00F0FF),
            new Theme("Gold", 0xFF000000, 0xFF000000, 0xFFD9B45B, 0xFFFBEBB8, 0xFFEBCF85, 0xFFD9B45B, 0xFFB98E34),
            new Theme("Sky", 0xFF3E8EDB, 0xFFA5D4F5, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF4FAFF, 0xFFE6F3FF, 0xFFD6EBFF),
    };

    /** Widgets of other apps. */
    interface Apps {
        /** In dp. */
        float[] size(Widget w);
        /** Null if there is none, or no longer. */
        String name(Widget w);
        /** False if there is nothing to draw yet. */
        boolean draw(Canvas c, Widget w, RectF box, boolean night);
    }

    /** How long the change of a minute takes. */
    private static final int ROLL_MS = 900;

    static float rollMs(State s) {
        return ROLL_MS / s.speed;
    }

    /** Milliseconds into the current minute. */
    static int intoMinute(Calendar now) {
        return now.get(Calendar.SECOND) * 1000 + now.get(Calendar.MILLISECOND);
    }

    static final int PAPER = 3; // white on black: the theme until one is chosen

    private static final Theme NIGHT = new Theme("Night", 0xFF000000, 0xFF000000, 0xFF7A2218,
            0xFFA82E20, 0xFFA82E20, 0xFFA82E20, 0xFFA82E20);

    static final class State {
        Calendar now = Calendar.getInstance();
        int scene, theme, battery = -1;
        boolean h24 = true, seconds, charging;
        boolean night;              // red palette
        boolean art;                // keep the screensaver's picture even when saving power
        boolean eco;                // black background, to save power
        boolean extreme;            // Android's Extreme Charging: outline digits
        boolean motion;             // moving scenes, shading and a breathing colon
        boolean animate;            // change digits with a movement when the minute does
        int strength = 2;           // of animations left on Auto: 0 none, 1 a soft fade, 2 smooth springs, 3 each its own
        boolean arrive = true, change = true; // whether those on Auto play at all
        float speed = 1;            // of animations
        Apps apps;                  // draws other apps' widgets, where that is possible
        java.util.List<Agenda.Event> events = java.util.Collections.emptyList();
        boolean agendaAllowed = true, musicAllowed = true, locked;
        Music.Now music;            // null when nothing is
        long watch;                 // on the stopwatch, in milliseconds
        boolean watchRunning;
        String font = "";           // for widgets with none of their own; see Face.named
        float sceneSpeed = 1, backdrop = 1; // the screensaver's pace, and how bright it is
        boolean shine = true;       // digits lit from above
        boolean wander = true;      // move a little each minute, against burn-in
        float intro = 1;            // 0..1 while things make their entrance
        Widget introOnly;           // the one making it, or null for all of them
        long millis;                // clock for moving things
        String alarm;               // next alarm, already formatted, or null
        long alarmIn = -1;          // milliseconds until it, or -1
        long fullIn = -1;           // milliseconds until the battery is full, or -1
        float watts = -1;           // power going into or out of the battery, or -1
        int celsius = Integer.MIN_VALUE; // battery temperature
        long freeBytes = -1, totalBytes; // phone storage
        Bitmap photo;
        long focusLeft, focusLength;
        boolean focusRunning;
        int focusStep, focusDone;
        String eventName;           // countdown target, or null
        long eventDays;             // days from today to the event
        List<Widget> widgets = new ArrayList<>();
        boolean editing;            // arranging widgets: outline them and hold still
        Widget selected;
        float guideX = -1, guideY = -1; // snap lines while dragging, in pixels
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Typeface round, medium, thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    private final Rect bounds = new Rect();
    private final Scenes scenes = new Scenes();

    private float roll = 1, intro = 1;
    private boolean outline, shade;
    private int entering; // order in which widgets arrive
    private int piece;    // order in which the parts of one clock do
    private int change;   // how this clock changes its minute: one of Widget's movements
    private Typeface font; // chosen for this widget, or null for the style's own
    private boolean tilted, moving;
    private float grown = 1; // size of the widget being drawn, for the way the phone is held
    private float colon = 1; // how visible colons are
    private static final Typeface[] FONTS = new Typeface[Widget.FONTS.length];
    // The clock being drawn has these from its settings; everything else has them at rest.
    private int variant, effect, weight, breadth;
    private float space = 1;

    /** Makes the app's own font in any weight from 300 to 700 and width from 75 to 125. */
    interface Shapes {
        Typeface make(int weight, int width);
    }

    static Shapes shapes;
    private final java.util.Map<String, Typeface> shaped = new java.util.HashMap<>();
    private static final int[] WEIGHTS = {0, 300, 400, 500, 700};

    /** A font in the weight and width asked for, as far as it comes in them. */
    private Typeface shape(Typeface base) {
        boolean own = base == round && shapes != null;
        if (weight == 0 && (breadth == 0 || !own)) return base;
        String key = System.identityHashCode(base) + "/" + weight + "/" + breadth;
        Typeface made = shaped.get(key);
        if (made == null) {
            int heavy = WEIGHTS[weight % WEIGHTS.length];
            made = own ? shapes.make(heavy == 0 ? 700 : heavy, breadth == 1 ? 75 : breadth == 2 ? 125 : 100)
                    : Typeface.create(base, heavy, false);
            shaped.put(key, made);
        }
        return made;
    }

    private float pace;   // quicker with seconds, so that every part is in place by the end
    private long millis;
    private Theme theme;
    private int[] ink;    // digit colours of the clock being drawn
    private float w, h, u;

    Face(Typeface round, Typeface medium) {
        this.round = round;
        this.medium = medium;
        FONTS[1] = round;
        FONTS[2] = medium;
        FONTS[3] = Typeface.create("sans-serif-light", Typeface.NORMAL);
        FONTS[4] = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        FONTS[5] = Typeface.create("serif", Typeface.BOLD);
        FONTS[6] = Typeface.create("monospace", Typeface.BOLD);
    }

    void draw(Canvas c, int width, int height, State s) {
        background(c, width, height, s, s.scene);
        widgets(c, width, height, s);
    }

    private Theme themeFor(State s) {
        if (s.night) return NIGHT;
        Theme t = THEMES[s.theme % THEMES.length];
        return s.eco ? onBlack(t) : t;
    }

    /** The screensaver behind the widgets. */
    void background(Canvas c, int width, int height, State s, int scene) {
        theme = themeFor(s);
        if (s.eco && !s.art) {
            c.drawColor(Color.BLACK);
            return;
        }
        boolean moving = s.motion && !s.night;
        // Night keeps only the flat red-on-black look; a still scene is frozen at a fixed moment.
        scenes.draw(c, s.night ? Scenes.PLAIN : scene, width, height, moving ? (long) (s.millis * (double) s.sceneSpeed) : 90_000,
                theme, s.photo);
        if (s.backdrop < 1) c.drawColor((int) (255 * (1 - s.backdrop)) << 24);
    }

    void widgets(Canvas c, int width, int height, State s) {
        w = width;
        h = height;
        u = Math.min(w, h);
        theme = themeFor(s);
        outline = s.extreme;
        shade = s.motion && s.shine && !s.eco && !s.night;
        intro = s.intro;
        millis = s.millis;
        moving = s.motion && !s.eco;
        entering = 0;
        float minuteRoll = s.animate ? Math.min(1, intoMinute(s.now) / rollMs(s)) : 1;
        paint.reset();
        paint.setAntiAlias(true);
        // Burn-in protection: move everything a little each minute.
        float shift = s.editing || !s.wander ? 0 : u * 0.012f;
        int minute = s.now.get(Calendar.MINUTE);
        c.save();
        c.translate((float) Math.sin(minute * 1.7) * shift, (float) Math.cos(minute * 1.1) * shift);
        for (Widget widget : s.widgets) {
            boolean h24 = s.h24, seconds = s.seconds;
            boolean wide = w > h;
            if (!widget.shown(wide)) {
                widget.bounds.setEmpty();
                continue;
            }
            grown = widget.size(wide);
            float x = w * (wide ? widget.x : widget.px), y = h * (wide ? widget.y : widget.py);
            int before = c.save();
            if (widget.turn(wide) != 0) c.rotate(widget.turn(wide), x, y);
            int straight = c.save();
            if (widget.opacity < 1) c.saveLayerAlpha(null, (int) (255 * widget.opacity));
            font = Fonts.get(widget.face);
            if (font == null) font = FONTS[widget.look(Widget.FONT) % FONTS.length];
            if (font == null) font = named(s.font);
            // Asked for on this widget, or else whatever the whole app does.
            int enter = widget.look(Widget.ENTER), change = widget.look(Widget.CHANGE);
            int usual = s.strength == 0 ? Widget.NONE : s.strength == 1 ? Widget.FADE
                    : s.strength == 2 ? Widget.SPRING : Widget.OWN;
            if (enter == Widget.AUTO) enter = s.arrive ? usual : Widget.NONE;
            if (change == Widget.AUTO) change = s.change ? usual : Widget.NONE;
            this.change = change;
            roll = change == Widget.NONE ? 1 : minuteRoll;
            intro = enter == Widget.NONE || s.introOnly != null && s.introOnly != widget ? 1 : s.intro;
            boolean own = enter == Widget.OWN;
            if (intro < 1 && !own) {
                arrive(c, enter, x, y, u * grown);
                intro = 1; // the canvas does it all
            }
            if (widget.type == Widget.CLOCK || widget.type == Widget.CITY || widget.type == Widget.WORLD) {
                if (widget.option(0) > 0) s.h24 = widget.option(0) == 2;
            }
            if (widget.type == Widget.CLOCK) {
                if (widget.option(1) > 0) s.seconds = widget.option(1) == 1 && !s.eco;
                piece = 0;
                pace = s.seconds ? 0.6f : 1;
                tilted = widget.option(4) == 0;
                colon = widget.option(3) == 3 ? 0
                        : widget.option(3) == 2 && !s.eco && s.now.get(Calendar.SECOND) % 2 == 1 ? 0.15f
                        : widget.option(3) == 1 && s.motion && !s.eco
                        ? 0.67f + 0.33f * (float) Math.cos(millis % 2000 * Math.PI / 1000) : 1;
                variant = widget.option(Widget.VARIANT);
                effect = widget.applies(Widget.EFFECT) ? widget.option(Widget.EFFECT) : 0;
                weight = widget.option(Widget.WEIGHT);
                breadth = widget.option(Widget.WIDTH);
                space = new float[] {1, 0.88f, 1.14f, 1.3f}[widget.option(Widget.SPACING) & 3];
                clock(c, s, widget);
                variant = effect = weight = breadth = 0;
                space = 1;
                paint.setLetterSpacing(0);
            } else {
                if (intro < 1) enter(c, widget, x, y);
                info(c, s, widget);
            }
            s.h24 = h24;
            s.seconds = seconds;
            c.restoreToCount(straight);
            if (s.editing) frame(c, s, widget);
            c.restoreToCount(before);
        }
        if (s.editing) {
            paint.setColor(theme.accent);
            paint.setStrokeWidth(Math.max(1, u * 0.003f));
            if (s.guideX >= 0) c.drawLine(s.guideX, 0, s.guideX, h, paint);
            if (s.guideY >= 0) c.drawLine(0, s.guideY, w, s.guideY, paint);
        }
        c.restore();
    }

    /** One of the built-in fonts, written "#2" by its place in Widget.FONTS, or one the user added. */
    private static Typeface named(String name) {
        if (!name.startsWith("#")) return Fonts.get(name);
        return FONTS[Character.digit(name.charAt(1), 10) % FONTS.length];
    }

    /** The typeface of a name in the sense of `named`, for showing it in lists; null for Auto. */
    static Typeface sample(String name) {
        return named(name);
    }

    /** The room each digit gets, as they all must get the same. In a chosen font 0 may not be the widest. */
    private float digitWidth() {
        float widest = paint.measureText("0");
        if (font != null || breadth != 0) {
            for (char d = '1'; d <= '9'; d++) widest = Math.max(widest, paint.measureText(String.valueOf(d)));
        }
        return widest;
    }

    private Typeface font(Typeface own) {
        return shape(font == null ? own : font);
    }

    /** The widget's colour. The night has only its red, whatever was chosen. */
    private int color(Widget widget) {
        if (widget.tint != 0 && theme != NIGHT) return widget.tint;
        return widget.color == 0 ? theme.accent : theme.digits[(widget.color - 1) % 4];
    }

    /** The quiet ways in, the same for every widget. Changes the canvas; the caller restores. */
    private void arrive(Canvas c, int how, float x, float y, float size) {
        float t = clamp(intro * 1.8f), e = 1 - (1 - t) * (1 - t) * (1 - t);
        if (how == Widget.SLIDE) c.translate(0, (1 - e) * size * 0.12f);
        if (how == Widget.ZOOM) c.scale(0.8f + 0.2f * e, 0.8f + 0.2f * e, x, y);
        if (how == Widget.SPRING) {
            float size0 = 0.7f + 0.3f * settle(clamp(intro));
            c.scale(size0, size0, x, y);
        }
        if (how == Widget.GLIDE) c.scale(1.3f - 0.3f * e, 1.3f - 0.3f * e, x, y); // from nearer
        c.saveLayerAlpha(null, (int) (255 * smooth(t)));
    }

    /** A soft spring: quick at first, a hair too far, then still. */
    private static float settle(float t) {
        return t >= 1 ? 1 : 1 - (float) (Math.exp(-7 * t) * Math.cos(6 * t));
    }

    /** The quiet ways to change a character: a cross-fade, which can also slide or zoom. */
    private void soften(Canvas c, String old, String now, float x, float base, float tall, float middle) {
        float e = smooth(roll);
        int alpha = paint.getAlpha();
        for (int k = 0; k < 2; k++) {
            float seen = k == 0 ? 1 - e : e;
            float size = change == Widget.ZOOM ? 0.75f + 0.25f * seen : 1;
            if (change == Widget.SPRING) size = k == 0 ? 1 - 0.3f * e : 0.6f + 0.4f * settle(roll);
            if (change == Widget.GLIDE) size = k == 0 ? 1 + 0.35f * e : 0.7f + 0.3f * e;
            float away = change == Widget.SLIDE ? tall * 0.25f * (k == 0 ? -e : 1 - e) : 0;
            c.save();
            c.scale(size, size, middle, base - tall / 2);
            paint.setAlpha((int) (alpha * seen));
            put(c, k == 0 ? old : now, x, base + away);
            c.restore();
        }
        paint.setAlpha(alpha);
    }

    private void frame(Canvas c, State s, Widget widget) {
        RectF frame = new RectF(widget.bounds);
        frame.inset(-u * 0.012f, -u * 0.012f);
        boolean chosen = widget == s.selected;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * (chosen ? 0.007f : 0.003f));
        paint.setColor(chosen ? 0xFFFFFFFF : 0x99FFFFFF);
        paint.setPathEffect(chosen ? null : new DashPathEffect(new float[] {u * 0.02f, u * 0.015f}, 0));
        c.drawRoundRect(frame, u * 0.03f, u * 0.03f, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static String hours(Calendar t, boolean h24) {
        int hour = t.get(h24 ? Calendar.HOUR_OF_DAY : Calendar.HOUR);
        return two(!h24 && hour == 0 ? 12 : hour);
    }

    private static String two(int n) {
        return (n < 10 ? "0" : "") + n;
    }

    // ---- The clock widget ----

    private void clock(Canvas c, State s, Widget widget) {
        boolean sideways = w > h;
        float cx = w * (sideways ? widget.x : widget.px), cy = h * (sideways ? widget.y : widget.py);
        float boxW = w * 0.84f * grown, boxH = h * (sideways ? 0.6f : 0.52f) * grown;
        int style = widget.style % Widget.CLOCK_STYLES.length;
        // In one line or stacked: as the phone is held, unless chosen.
        int layout = widget.applies(Widget.LAYOUT) ? widget.option(Widget.LAYOUT) : 0;
        boolean wide = layout == 0 ? sideways : layout == 1;
        if (sideways && !wide) boxW = boxH = h * 0.62f * grown;
        if (!sideways && wide) boxH = Math.min(boxH, boxW * 0.62f);
        ink = theme.digits;
        if (widget.color > 0 || widget.tint != 0 && theme != NIGHT) {
            int one = color(widget);
            ink = new int[] {one, one, one, one};
        }
        ink = inks(ink, widget.option(Widget.INKS));
        Calendar before = (Calendar) s.now.clone();
        before.add(Calendar.MINUTE, -1);
        String hh = hours(s.now, s.h24), mm = two(s.now.get(Calendar.MINUTE));
        String oldH = hours(before, s.h24), oldM = two(before.get(Calendar.MINUTE));
        if (widget.option(2) == 1) { // 9:41 rather than 09:41
            if (hh.startsWith("0")) hh = hh.substring(1);
            if (oldH.startsWith("0")) oldH = oldH.substring(1);
            // Both the same length, so that each digit is matched with the one it replaces.
            while (oldH.length() < hh.length()) oldH = " " + oldH;
            if (oldH.length() > hh.length()) oldH = oldH.substring(1);
        }
        boolean small = widget.applies(Widget.SMALL_SECONDS) && widget.option(Widget.SMALL_SECONDS) == 1;
        String tail = s.seconds && wide && !small ? ":" + two(s.now.get(Calendar.SECOND)) : "";
        String time = hh + ":" + mm + tail, old = oldH + ":" + oldM + tail;

        // Round ones leave room for what goes above or below.
        boolean lined = widget.option(Widget.DAY_LINE) != 0
                || widget.applies(Widget.AM_PM) && widget.option(Widget.AM_PM) == 1 && !s.h24;
        boolean slanted = variant == 1 && (style == Widget.TALL || style == Widget.THIN);
        if (style == Widget.TALL && variant == 2) boxH *= 0.62f;
        c.save();
        if (slanted) {
            c.translate(cx, cy);
            c.skew(-0.16f, 0);
            c.translate(-cx, -cy);
        }
        switch (style) {
            case Widget.TALL:
                if (wide) {
                    column(c, time, old, cx - boxW * 0.45f, cy - boxH / 2, boxW * 0.9f, boxH, 0);
                    boxW *= 0.9f;
                } else {
                    column(c, hh, oldH, cx - boxW * 0.42f, cy - boxH * 0.56f, boxW * 0.84f, boxH * 0.52f, 0);
                    column(c, mm, oldM, cx - boxW * 0.42f, cy + boxH * 0.04f, boxW * 0.84f, boxH * 0.52f, 2);
                    boxW *= 0.84f;
                    boxH *= 1.12f;
                }
                break;
            case Widget.FLIP: {
                float gap = boxW * 0.035f;
                if (wide) {
                    boxH = Math.min(boxH, boxW * 0.42f);
                    float cw = (boxW - gap) / 2;
                    if (variant == 1) {
                        cards(c, hh, oldH, cx - boxW / 2, cy - boxH / 2, cw, boxH, 0);
                        cards(c, mm, oldM, cx + gap / 2, cy - boxH / 2, cw, boxH, 2);
                        break;
                    }
                    card(c, hh, oldH, cx - boxW / 2, cy - boxH / 2, cw, boxH, 0);
                    card(c, mm, oldM, cx + gap / 2, cy - boxH / 2, cw, boxH, 1);
                } else if (variant == 1) {
                    cards(c, hh, oldH, cx - boxW / 2, cy - boxH / 2, boxW, (boxH - gap) / 2, 0);
                    cards(c, mm, oldM, cx - boxW / 2, cy + gap / 2, boxW, (boxH - gap) / 2, 2);
                } else {
                    card(c, hh, oldH, cx - boxW / 2, cy - boxH / 2, boxW, (boxH - gap) / 2, 0);
                    card(c, mm, oldM, cx - boxW / 2, cy + gap / 2, boxW, (boxH - gap) / 2, 1);
                }
                break;
            }
            case Widget.PIXEL:
                if (wide) {
                    float size = Math.min(boxW / units(time), boxH / 5);
                    boxW = size * units(time);
                    boxH = size * 5;
                    blocks(c, time, old, cx, cy, size, 0);
                } else {
                    float size = Math.min(boxW / 7, boxH / 11);
                    boxW = size * 7;
                    boxH = size * 11;
                    blocks(c, hh, oldH, cx, cy - size * 3, size, 0);
                    blocks(c, mm, oldM, cx, cy + size * 3, size, 2);
                }
                break;
            case Widget.THIN:
                if (wide) {
                    boxH = Math.min(boxH, boxW * 0.4f);
                    written(c, time, old, cx, cy, boxH, ink[0], boxW);
                    boxW = paint.measureText(time);
                    boxH = paint.getTextSize() * 0.8f;
                } else {
                    boxH = Math.min(boxH, boxW * 1.1f);
                    written(c, hh, oldH, cx, cy - boxH * 0.24f, boxH * 0.52f, ink[0], boxW);
                    written(c, mm, oldM, cx, cy + boxH * 0.24f, boxH * 0.52f, ink[2], boxW);
                    boxW = paint.measureText(mm);
                    boxH = boxH * 0.48f + paint.getTextSize() * 0.8f;
                }
                break;
            case Widget.ROMAN:
            case Widget.ANALOG: {
                float r = u * (sideways && lined ? 0.32f : 0.38f) * grown;
                boxW = boxH = r * 2;
                analog(c, s, cx, cy, r, style == Widget.ROMAN);
                break;
            }
            case Widget.FLOAT: {
                if (wide) {
                    boxH = Math.min(boxH, boxW * 0.42f);
                    floating(c, hh + mm, oldH + oldM, cx, cy, boxW, boxH, 0);
                } else {
                    boxH = Math.min(boxH, boxW * 1.3f);
                    floating(c, hh, oldH, cx, cy - boxH * 0.24f, boxW, boxH * 0.52f, 0);
                    floating(c, mm, oldM, cx, cy + boxH * 0.24f, boxW, boxH * 0.52f, 2);
                }
                break;
            }
            case Widget.SOLAR: {
                float r = u * (sideways && lined ? 0.32f : 0.38f) * grown;
                boxW = boxH = r * 2;
                solar(c, s, hh + ":" + mm, oldH + ":" + oldM, cx, cy, r);
                break;
            }
            case Widget.RINGS: {
                float r = u * (sideways && lined ? 0.32f : 0.38f) * grown;
                boxW = boxH = r * 2;
                rings(c, s, hh + ":" + mm, oldH + ":" + oldM, cx, cy, r);
                break;
            }
            case Widget.WORDS: {
                float size = Math.min(boxH * 0.36f, boxW * 0.2f);
                boxW = words(c, spoken(s.now), spoken(before), cx, cy, size);
                boxH = size * 3;
                break;
            }
            case Widget.LCD:
            case Widget.NEON: {
                boolean neon = style == Widget.NEON;
                if (wide) {
                    boxH = tubes(c, time, old, cx, cy, boxW, boxH, 0, neon);
                    boxW = rowWidth;
                } else {
                    float tall = tubes(c, hh, oldH, cx, cy - boxH * 0.26f, boxW, boxH * 0.44f, 0, neon);
                    tubes(c, mm, oldM, cx, cy + boxH * 0.26f, boxW, boxH * 0.44f, 2, neon);
                    boxH = boxH * 0.52f + tall;
                    boxW = rowWidth;
                }
                break;
            }
            case Widget.MATRIX:
                if (wide) {
                    int across = 6 * hh.length() + 14 + (tail.isEmpty() ? 0 : 14) - 1;
                    float size = Math.min(boxW / across, boxH / 7);
                    boxW = size * across;
                    boxH = size * 7;
                    matrix(c, time, old, cx, cy, size, 0);
                } else {
                    float size = Math.min(boxW / 11, boxH / 16);
                    boxW = size * 11;
                    boxH = size * 16;
                    matrix(c, hh, oldH, cx, cy - size * 4.5f, size, 0);
                    matrix(c, mm, oldM, cx, cy + size * 4.5f, size, 2);
                }
                break;
            default: // Bubble
                if (wide) {
                    boxH = row(c, time, old, cx, cy, boxW, boxH, 0);
                    boxW = rowWidth;
                } else {
                    row(c, hh, oldH, cx - boxW * 0.04f, cy - boxH * 0.27f, boxW * 0.92f, boxH * 0.48f, 0);
                    float rowHeight = row(c, mm, oldM, cx + boxW * 0.04f, cy + boxH * 0.27f, boxW * 0.92f,
                            boxH * (variant == 2 ? 0.3f : 0.48f), 2);
                    boxH = boxH * 0.54f + rowHeight;
                    boxW = rowWidth + boxW * 0.08f;
                }
        }
        c.restore();
        if (slanted) boxW += boxH * 0.16f;
        // What was really drawn, so that touches and the editing frame match what is seen.
        widget.bounds.set(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2);
        // Underneath, in one line: seconds that found no room above, morning or afternoon, and the date.
        effect = 0;
        boolean below = s.seconds && (style == Widget.FLIP || style == Widget.FLOAT || widget.applies(Widget.LAYOUT)
                && (!wide || small));
        String date = String.format(Locale.getDefault(), "%tA %te %tB", s.now, s.now, s.now), line = "";
        if (below) line = two(s.now.get(Calendar.SECOND));
        if (widget.applies(Widget.AM_PM) && widget.option(Widget.AM_PM) == 1 && !s.h24) {
            line += (line.isEmpty() ? "" : " ") + (s.now.get(Calendar.AM_PM) == Calendar.AM ? "AM" : "PM");
        }
        int day = widget.option(Widget.DAY_LINE);
        boolean words = day == 1;
        if (words) line += (line.isEmpty() ? "" : "  \u00B7  ") + date;
        float size = u * (words ? 0.055f : 0.08f) * grown;
        float room = Math.max(boxW, u * 0.6f * grown);
        if (!line.isEmpty()) {
            label(c, line, cx, widget.bounds.bottom + size * 1.05f, size, fade(ink[3], intro), words ? medium : round, room);
            widget.bounds.bottom += size * 1.65f;
        }
        if (day == 2) {
            size = u * 0.055f * grown;
            label(c, date, cx, widget.bounds.top - size * 1.05f, size, fade(ink[0], intro), medium, room);
            widget.bounds.top -= size * 1.65f;
        }
    }

    private static int fade(int color, float seen) {
        return color & 0x00FFFFFF | (int) (255 * smooth(clamp(seen))) << 24;
    }

    /** The clock's four colours, arranged as chosen. */
    private int[] inks(int[] from, int how) {
        int a = from[0], b = from[1], c = from[2], d = from[3];
        switch (how) {
            case 1: return new int[] {a, a, d, d};
            case 2: return new int[] {b, b, b, b};
            case 3: return new int[] {d, c, b, a};
            case 4: return theme == NIGHT ? from : new int[] {0xFFFF6B6B, 0xFFFFC145, 0xFF3DDC97, 0xFF4D9DFF};
            case 5: return new int[] {mix(b, 0xFFFFFFFF, theme == NIGHT ? 0 : 0.55f), mix(b, 0xFFFFFFFF, theme == NIGHT ? 0 : 0.2f),
                    mix(b, 0xFF000000, 0.12f), mix(b, 0xFF000000, 0.38f)};
            default: return from;
        }
    }

    /** A card for each digit. */
    private void cards(Canvas c, String text, String old, float left, float top, float width, float height, int color) {
        float gap = width * 0.03f, each = (width - gap * (text.length() - 1)) / text.length();
        for (int i = 0; i < text.length(); i++) {
            card(c, text.substring(i, i + 1), old.substring(i, i + 1), left + i * (each + gap), top, each, height, color + i);
        }
    }

    /** A row of LCD digits, or of neon ones. Returns how tall it is; its width is in rowWidth. */
    private float tubes(Canvas c, String text, String old, float cx, float cy, float maxW, float maxH, int color,
            boolean neon) {
        float digit = 0.74f, dots = 0.3f; // widths, for a height of 1
        if (neon) {
            paint.setTypeface(font(round));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(100);
            paint.getTextBounds("0", 0, 1, bounds);
            digit = digitWidth() * 1.04f / bounds.height();
            dots = paint.measureText(":") * 1.04f / bounds.height();
        }
        digit *= space;
        dots *= space;
        float total = 0;
        for (char ch : text.toCharArray()) total += ch == ':' ? dots : digit;
        float tall = Math.min(maxH, maxW / total), x = cx - total * tall / 2;
        rowWidth = total * tall;
        if (neon) paint.setTextSize(100 * tall / bounds.height());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i), was = old.charAt(i);
            float wide = (ch == ':' ? dots : digit) * tall, on = ch == ':' ? colon : 1;
            if (intro < 1) { // neon stutters into life; an LCD just comes on
                float t = arrival(0.13f);
                on *= !neon ? smooth(t) : t <= 0 ? 0 : t < 0.7f && (int) (t * 17 + i) % 3 == 0 ? 0.15f : clamp(t * 1.6f);
            }
            float e = roll >= 1 || ch == was ? 1 : smooth(roll);
            int one = ink[Math.min(color, 3)];
            if (neon) {
                if (e < 1) glow(c, was, x + wide / 2, cy + tall / 2, tall, one, on * (1 - e));
                glow(c, ch, x + wide / 2, cy + tall / 2, tall, one, on * e);
            } else {
                segments(c, ch, was, x + (wide - wide / space) / 2, cy - tall / 2, tall, one, on, e);
            }
            x += wide;
            if (ch != ':') color++;
        }
        paint.setAlpha(255);
        return tall;
    }

    /** One neon character: a bent tube with light around it. */
    private void glow(Canvas c, char ch, float x, float base, float tall, int color, float on) {
        if (ch == ' ' || on <= 0.01f) return;
        Path glyph = new Path(), tube = new Path();
        paint.getTextPath(String.valueOf(ch), 0, 1, x, base, glyph);
        if (!tube.op(glyph, new Path(), Path.Op.UNION)) tube = glyph;
        if (variant == 1 && !outline) { // lit from within
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha((int) (95 * on));
            c.drawPath(tube, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(variant == 2 && theme != NIGHT ? 0xFFFFFFFF : color);
        paint.setAlpha((int) (255 * on));
        paint.setStrokeWidth(tall * 0.035f);
        if (!outline) paint.setShadowLayer(tall * 0.11f, 0, 0, color & 0x00FFFFFF | (int) (230 * on) << 24);
        c.drawPath(tube, paint);
        paint.clearShadowLayer();
        paint.setStrokeWidth(tall * 0.012f); // the hot middle
        paint.setColor(mix(color | 0xFF000000, 0xFFFFFFFF, theme == NIGHT ? 0.1f : 0.75f));
        paint.setAlpha((int) (255 * on));
        c.drawPath(tube, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // Which bars make each number, from the top clockwise, then the middle one: bit 0 is the top.
    private static final int[] SEGMENTS = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};
    private static final float[][] BARS = {{0, 0, 1, 0}, {1, 0, 1, 1}, {1, 1, 1, 2}, {0, 2, 1, 2}, {0, 1, 0, 2},
            {0, 0, 0, 1}, {0, 1, 1, 1}};

    private void segments(Canvas c, char ch, char was, float left, float top, float tall, int color, float on, float e) {
        float half = tall * (variant == 3 ? 0.082f : 0.055f), lean = variant == 2 ? 0 : -0.07f;
        paint.setColor(color);
        c.save();
        c.translate(left + tall * 0.14f, top + half); // clear of its neighbours, and leaning like a real one
        c.skew(lean, 0);
        c.translate(tall * 0.035f, 0);
        if (ch == ':') {
            paint.setAlpha((int) (255 * on));
            for (int i = 1; i < 3; i++) {
                float y = (tall - 2 * half) * i / 3;
                c.drawRect(-half, y - half, half, y + half, paint);
            }
        } else {
            float w = tall * 0.46f, h = (tall - 2 * half) / 2;
            int bits = ch == ' ' ? 0 : SEGMENTS[ch - '0'], before = was == ' ' ? 0 : SEGMENTS[was - '0'];
            for (int i = 0; i < 7; i++) {
                float lit = ((bits >> i & 1) * e + (before >> i & 1) * (1 - e)) * on;
                if ((outline || variant == 1) && lit < 0.01f) continue;
                paint.setAlpha((int) (outline ? 255 * lit : 14 + 241 * lit)); // unlit bars can just be seen
                float[] b = BARS[i];
                bar(c, b[0] * w, b[1] * h, b[2] * w, b[3] * h, half);
            }
        }
        c.restore();
    }

    /** A bar with pointed ends, a hair short of the points it runs between. */
    private void bar(Canvas c, float x1, float y1, float x2, float y2, float half) {
        boolean flat = y1 == y2;
        float gap = half * 0.18f, a = (flat ? x1 : y1) + gap, z = (flat ? x2 : y2) - gap, m = flat ? y1 : x1;
        float[] along = {a, a + half, z - half, z, z - half, a + half}, off = {0, -half, -half, 0, half, half};
        Path p = new Path();
        for (int i = 0; i < 6; i++) {
            float x = flat ? along[i] : m + off[i], y = flat ? m + off[i] : along[i];
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        c.drawPath(p, paint);
    }

    private static final String[] TWELVE = {"12", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"};
    private static final String[] ROMAN = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    // Five dots across and seven down: each number is a row, its highest bit on the left.
    private static final int[][] MATRIX = {{14, 17, 19, 21, 25, 17, 14}, {4, 12, 4, 4, 4, 4, 14},
            {14, 17, 1, 2, 4, 8, 31}, {31, 2, 4, 2, 1, 17, 14}, {2, 6, 10, 18, 31, 2, 2},
            {31, 16, 30, 1, 1, 17, 14}, {6, 8, 16, 30, 17, 17, 14}, {31, 1, 2, 4, 8, 8, 8},
            {14, 17, 17, 14, 17, 17, 14}, {14, 17, 17, 15, 1, 2, 12}};

    /** Digits of round lights on a board where the unlit ones can just be seen. */
    private void matrix(Canvas c, String text, String old, float cx, float cy, float size, int digit) {
        int across = -1;
        for (char ch : text.toCharArray()) across += ch == ':' ? 2 : 6;
        float x = cx - (across - 1) * size / 2, y = cy - 3 * size;
        for (int n = 0; n < text.length(); n++) {
            char ch = text.charAt(n), was = old.charAt(n);
            paint.setColor(ink[digit % 4]);
            int wide = ch == ':' ? 1 : 5;
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < wide; col++) {
                    float lit;
                    if (ch == ':') {
                        lit = row == 2 || row == 4 ? colon : 0;
                    } else {
                        lit = MATRIX[ch - '0'][row] >> 4 - col & 1;
                        float before = roll >= 1 ? lit : was == ' ' ? 0 : MATRIX[was - '0'][row] >> 4 - col & 1;
                        // In full, the change runs down the digit; otherwise all of it fades at once.
                        float part = change == Widget.OWN ? smooth(clamp(roll * 2.4f - row / 5f)) : smooth(roll);
                        lit = before + (lit - before) * part;
                    }
                    if (intro < 1) { // lights come on from left to right
                        lit *= smooth(clamp(intro * 2.5f - (x + col * size - cx + across * size / 2) / (across * size) * 1.4f));
                    }
                    paint.setAlpha((int) (255 * lit + (outline || variant == 2 ? 0 : 26) * (1 - lit)));
                    float half = size * (0.34f + 0.08f * lit), dx = x + col * size, dy = y + row * size;
                    if (variant == 1 && (lit > 0 || !outline)) {
                        c.drawRect(dx - half, dy - half, dx + half, dy + half, paint);
                    } else if (lit > 0 || !outline) {
                        c.drawCircle(dx, dy, half, paint);
                    }
                }
            }
            paint.setAlpha(255);
            x += (wide + 1) * size;
            if (ch != ':') digit++;
        }
    }

    /** Large see-through digits that overlap, swaying a little like things on water. */
    private void floating(Canvas c, String text, String old, float cx, float cy, float maxW, float maxH,
            int first) {
        paint.setTypeface(font(round));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(100);
        paint.getTextBounds("0", 0, 1, bounds);
        float step = digitWidth() * 0.8f * space, all = step * (text.length() + 0.25f);
        float scale = Math.min(maxW / all, maxH / bounds.height());
        paint.setTextSize(100 * scale);
        float tall = bounds.height() * scale, left = cx - step * scale * (text.length() - 1) / 2;
        for (int i = 0; i < text.length(); i++) {
            float x = left + i * step * scale, base = cy + tall / 2;
            if (moving) {
                base += (float) Math.sin(millis / 1900.0 + i * 1.7) * tall * 0.025f;
                x += (float) Math.cos(millis / 2600.0 + i * 2.3) * tall * 0.015f;
            }
            float seen = variant == 1 ? 1 : variant == 2 ? 0.4f : 0.72f;
            if (intro < 1) { // they drift in from either side and settle
                float t = arrival(0.12f);
                x += (1 - settle(t)) * tall * (i % 2 == 0 ? -0.9f : 0.9f);
                seen *= smooth(t);
            }
            paint.setColor(ink[Math.min(3, first + i)]);
            String now = text.substring(i, i + 1), was = old.substring(i, i + 1);
            paint.setAlpha((int) (255 * seen));
            if (roll >= 1 || now.equals(was)) {
                put(c, now, x, base);
            } else if (change != Widget.OWN) {
                soften(c, was, now, x, base, tall, x);
            } else { // the old one rises away as the new one surfaces
                float e = smooth(roll);
                paint.setAlpha((int) (255 * seen * (1 - e)));
                put(c, was, x, base - e * tall * 0.6f);
                paint.setAlpha((int) (255 * seen * e));
                put(c, now, x, base + (1 - settle(roll)) * tall * 0.6f);
            }
        }
        paint.setAlpha(255);
    }

    /** The time inside a dial, changing quietly whatever the dial around it does. */
    private void inner(Canvas c, String time, String old, float cx, float cy, float size, float room) {
        Typeface chosen = font;
        int how = change;
        float arriving = intro;
        if (font == null) font = medium;
        if (change == Widget.OWN) change = Widget.FADE;
        intro = 1;
        written(c, time, old, cx, cy, size, ink[1], room);
        intro = arriving;
        change = how;
        font = chosen;
    }

    /** The sun on its way round: overhead at noon, under the horizon at night. */
    private void solar(Canvas c, State s, String time, String old, float cx, float cy, float r) {
        float day = intoDay(s.now);
        if (intro < 1) day *= settle(intro); // it travels there from midnight
        double angle = (day - 0.5) * 2 * Math.PI;
        float orbit = r * 0.8f, x = cx + (float) Math.sin(angle) * orbit, y = cy - (float) Math.cos(angle) * orbit;
        float up = clamp(0.5f + (float) Math.cos(angle) * 2); // 0 at night, 1 by day
        int sun = ink[0], faint = sun & 0x00FFFFFF;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.012f);
        paint.setColor(faint | 0x40000000);
        if (variant != 1) c.drawCircle(cx, cy, orbit, paint);
        if (variant == 0) c.drawLine(cx - r, cy + r * 0.32f, cx + r, cy + r * 0.32f, paint);
        if (variant == 2) { // from midnight, at the bottom
            paint.setColor(sun);
            paint.setStrokeWidth(r * 0.03f);
            c.drawArc(cx - orbit, cy - orbit, cx + orbit, cy + orbit, 90, 360 * day, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        float pulse = roll < 1 && change == Widget.OWN ? (float) Math.sin(roll * Math.PI) * 0.35f : 0;
        float glow = r * (0.3f + 0.35f * up) * (1 + pulse);
        if (!outline) {
            paint.setColor(0xFF000000);
            paint.setShader(new RadialGradient(x, y, glow, faint | (int) (90 + 90 * up) << 24, faint,
                    Shader.TileMode.CLAMP));
            c.drawCircle(x, y, glow, paint);
            paint.setShader(null);
        }
        paint.setColor(sun);
        c.drawCircle(x, y, r * (0.07f + 0.05f * up), paint);
        inner(c, time, old, cx, cy, r * 0.5f, r * 1.15f);
    }

    private static float intoDay(Calendar now) {
        return (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) / 1440f;
    }

    /** Rings for the hour, the minute and, if shown, the second, closing as each goes by. */
    private void rings(Canvas c, State s, String time, String old, float cx, float cy, float r) {
        float second = s.now.get(Calendar.SECOND), minute = s.now.get(Calendar.MINUTE);
        // On the minute the ring moves on with a spring.
        if (roll < 1 && change == Widget.OWN && minute > 0) minute += settle(roll) - 1;
        float[] part = {(s.now.get(Calendar.HOUR) + minute / 60) / 12, minute / 60, second / 60};
        float thick = r * (variant == 1 ? 0.045f : 0.12f);
        for (int i = 0; i < (s.seconds ? 3 : 2); i++) {
            float at = r - thick * (0.5f + i * (variant == 1 ? 2.2f : 1.25f)), t = intro < 1 ? settle(arrival(0.25f)) : 1;
            RectF ring = new RectF(cx - at, cy - at, cx + at, cy + at);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(thick);
            int color = ink[i == 0 ? 0 : i + 1];
            if (variant == 2) { // sixty of them all the way round, whatever the size
                float dash = (float) (2 * Math.PI * at / 60);
                paint.setStrokeCap(Paint.Cap.BUTT);
                paint.setPathEffect(new DashPathEffect(new float[] {dash * 0.55f, dash * 0.45f}, 0));
            }
            paint.setColor(color & 0x00FFFFFF | 0x30000000);
            c.drawArc(ring, -90, 359.99f, false, paint);
            paint.setColor(color);
            c.drawArc(ring, -90, Math.max(0.5f, 360 * part[i] * t), false, paint);
            paint.setPathEffect(null);
        }
        paint.setStyle(Paint.Style.FILL);
        inner(c, time, old, cx, cy, r * 0.42f, r * 0.95f);
    }

    private static final String[] NUMBERS = {"twelve", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty"};

    /** The time as it is said, one word to a line: nine, forty, one. */
    private static String[] spoken(Calendar t) {
        String hour = NUMBERS[t.get(Calendar.HOUR)];
        int m = t.get(Calendar.MINUTE);
        if (m == 0) return new String[] {hour, "o\u2019clock", ""};
        if (m < 10) return new String[] {hour, "oh", NUMBERS[m]};
        if (m < 20) return new String[] {hour, NUMBERS[m], ""};
        return new String[] {hour, TENS[m / 10], m % 10 == 0 ? "" : NUMBERS[m % 10]};
    }

    private String cased(String word, int line) {
        if (word.isEmpty() || variant == 0 || variant == 3) return word;
        return variant == 2 ? word.toUpperCase(Locale.ROOT) : line > 0 ? word
                : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }

    /** Returns the width of the widest line. */
    private float words(Canvas c, String[] now, String[] old, float cx, float cy, float size) {
        paint.setTypeface(font(round));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float widest = size;
        for (int i = 0; i < 3; i++) {
            now[i] = cased(now[i], i);
            old[i] = cased(old[i], i);
            widest = Math.max(widest, paint.measureText(now[i]));
        }
        if (variant == 3) {
            paint.setTextAlign(Paint.Align.LEFT);
            cx -= widest / 2;
        }
        for (int i = 0; i < 3; i++) {
            // Two words sit in the middle of the space for three.
            float y = cy + (i - (now[2].isEmpty() ? 0.5f : 1)) * size * 0.95f + size * 0.34f;
            paint.setColor(ink[i]);
            if (intro < 1) { // each line comes in from the side, by turns
                float t = arrival(0.2f);
                paint.setAlpha((int) (255 * smooth(t)));
                put(c, now[i], cx + (1 - settle(t)) * size * (i % 2 == 0 ? -1.5f : 1.5f), y);
            } else if (roll >= 1 || now[i].equals(old[i])) {
                put(c, now[i], cx, y);
            } else if (change != Widget.OWN) {
                soften(c, old[i], now[i], cx, y, size * 0.7f, cx);
            } else { // said and gone: out to one side, in from the other
                float e = smooth(roll);
                paint.setAlpha((int) (255 * (1 - e)));
                put(c, old[i], cx - e * size, y);
                paint.setAlpha((int) (255 * e));
                put(c, now[i], cx + (1 - settle(roll)) * size, y);
            }
            paint.setAlpha(255);
        }
        return widest;
    }

    private static final String[] BLOCKS = {"111101101101111", "010110010010111", "111001111100111",
            "111001111001111", "101101111001001", "111100111001111", "111100111101111",
            "111001001001001", "111101111101111", "111101111001111"};

    private static float units(String text) {
        float units = -1;
        for (char ch : text.toCharArray()) units += ch == ':' ? 2 : 4;
        return units;
    }

    /**
     * Blocky digits, each block `size` across, centred on (cx, cy). The blocks fall into place one by
     * one, and on the minute only those that differ shrink away or grow, corner to corner.
     */
    private void blocks(Canvas c, String text, String old, float cx, float cy, float size, int digit) {
        float x = cx - units(text) * size / 2, y = cy - size * 2.5f, gap = variant == 2 ? -0.7f : size * (variant == 3 ? 0.2f : 0.08f);
        paint.setStyle(outline || variant == 3 ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(size * 0.08f);
        for (int n = 0; n < text.length(); n++) {
            char ch = text.charAt(n);
            paint.setColor(ink[digit % 4]);
            if (ch == ':') {
                int solid = paint.getAlpha();
                paint.setAlpha((int) (solid * colon));
                block(c, x, y + size, size, gap, n * 15 + 3, 1);
                block(c, x, y + 3 * size, size, gap, n * 15 + 9, 1);
                paint.setAlpha(solid);
                x += 2 * size;
                continue;
            }
            String bits = BLOCKS[ch - '0'], was = old.charAt(n) == ' ' ? "000000000000000" : BLOCKS[old.charAt(n) - '0'];
            for (int i = 0; i < 15; i++) {
                boolean on = bits.charAt(i) == '1', before = roll < 1 ? was.charAt(i) == '1' : on;
                if (!on && !before) continue;
                float turn = smooth(clamp(roll * 2 - (i % 3 + i / 3) / 6f));
                block(c, x + i % 3 * size, y + i / 3 * size, size, gap, n * 15 + i,
                        on && before ? 1 : on ? turn : 1 - turn);
            }
            x += 4 * size;
            digit++;
        }
        paint.setStyle(Paint.Style.FILL);
    }

    /** One block, `part` of its full size; `seed` decides when it lands. */
    private void block(Canvas c, float left, float top, float size, float gap, int seed, float part) {
        int alpha = paint.getAlpha();
        if (intro < 1) {
            float t = clamp(intro * 1.9f - seed * 37 % 101 / 101f * 0.9f);
            top -= (1 - t * t) * size * 5;
            paint.setAlpha((int) (alpha * clamp(t * 3)));
        }
        if (change != Widget.OWN) { // the quiet changes only fade
            paint.setAlpha((int) (paint.getAlpha() * part));
            part = 1;
        }
        float in = (size - gap) * (1 - part) / 2;
        if (part > 0.01f) {
            if (variant == 1) c.drawCircle(left + (size - gap) / 2, top + (size - gap) / 2, (size - gap) / 2 - in, paint);
            else c.drawRect(left + in, top + in, left + size - gap - in, top + size - gap - in, paint);
        }
        paint.setAlpha(alpha);
    }

    private float rowWidth; // of the last row drawn

    /** One line of tilted digits, as large as fits. Returns how tall it came out. */
    private float row(Canvas c, String text, String old, float cx, float cy, float maxW, float maxH, int colorStart) {
        paint.setTypeface(font(round));
        paint.setTextSize(100);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.getTextBounds("0", 0, 1, bounds);
        float digit = digitWidth(), dots = paint.measureText(":"), total = 0;
        dots *= 1.05f * space;
        digit *= 0.98f * space;
        int hours = variant == 2 && text.indexOf(':') > 0 ? text.indexOf(':') : text.length();
        for (int i = 0; i < text.length(); i++) total += (text.charAt(i) == ':' ? dots : digit) * (i < hours ? 1 : 0.6f);
        float scale = Math.min(maxW / total, maxH / bounds.height());
        float x = cx - total * scale / 2;
        float base = cy + bounds.height() * scale / 2;
        int color = colorStart;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            float part = i < hours ? 1 : 0.6f, advance = (ch == ':' ? dots : digit) * scale * part;
            float lift = variant != 1 || ch == ':' ? 0 : bounds.height() * scale * (color % 2 == 0 ? -0.07f : 0.07f);
            float tilt = ch == ':' || !tilted ? 0 : (i % 2 == 0 ? -4 : 4);
            paint.setTextSize(100 * scale * part);
            paint.setColor(ink[Math.min(color, 3)]);
            if (ch == ':') paint.setAlpha((int) (255 * colon));
            c.save();
            c.rotate(tilt, x + advance / 2, cy);
            bubble(c, ch, old.charAt(i), x + advance / 2, base + lift, bounds.height() * scale * part);
            c.restore();
            x += advance;
            if (ch != ':') color++;
        }
        rowWidth = total * scale;
        return bounds.height() * scale * (variant == 1 ? 1.2f : 1.06f); // the tilt adds a little
    }

    private void column(Canvas c, String text, String old, float left, float top, float width, float height,
                        int color) {
        paint.setTypeface(font(FONTS[4]));
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(100);
        paint.getTextBounds("0", 0, 1, bounds);
        float sy = height / bounds.height(), between = 6 + 60 * (space - 1);
        float sx = width / (paint.measureText(text) + between * (text.length() - 1));
        float x = left;
        for (int i = 0; i < text.length(); i++) {
            String ch = text.substring(i, i + 1);
            paint.setColor(ink[Math.min(color, 3)]);
            if (ch.equals(":")) paint.setAlpha((int) (255 * colon));
            c.save();
            c.translate(x, top + height);
            c.scale(sx, sy);
            odometer(c, text.charAt(i), old.charAt(i), paint.measureText(ch), bounds.height());
            c.restore();
            x += (paint.measureText(ch) + between) * sx;
            if (!ch.equals(":")) color++;
        }
    }

    private void card(Canvas c, String text, String old, float left, float top, float width,
                      float height, int color) {
        paint.setTypeface(font(round));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(100);
        paint.getTextBounds("00", 0, variant == 1 ? 1 : 2, bounds);
        float scale = Math.min(width * 0.78f / bounds.width(), height * 0.66f / bounds.height());
        paint.setTextSize(100 * scale);
        paint.setColor(light() ? mix(ink[color], 0xFF000000, 0.8f) : ink[color]);
        float base = top + height / 2 + bounds.height() * scale / 2;
        float mid = top + height / 2, x = left + width / 2;
        if (intro < 1) { // the card unfolds from its hinge, the top half first
            float t = arrival(0.35f);
            half(c, text, x, base, left, top, width, height, 0, smooth(clamp(t * 2)));
            half(c, text, x, base, left, top, width, height, 1, smooth(clamp(t * 2 - 1)));
            if (t <= 0) return;
        } else if (roll >= 1 || text.equals(old)) {
            half(c, text, x, base, left, top, width, height, 0, 1);
            half(c, text, x, base, left, top, width, height, 1, 1);
        } else if (change != Widget.OWN) {
            half(c, "", x, base, left, top, width, height, 0, 1);
            half(c, "", x, base, left, top, width, height, 1, 1);
            soften(c, old, text, x, base, bounds.height() * scale, x);
        } else {
            // The old top flap falls to the middle, then the new bottom flap swings down.
            half(c, text, x, base, left, top, width, height, 0, 1);
            half(c, old, x, base, left, top, width, height, 1, 1);
            if (roll < 0.5f) half(c, old, x, base, left, top, width, height, 0, 1 - roll * roll * 4);
            else half(c, text, x, base, left, top, width, height, 1, 1 - 4 * (1 - roll) * (1 - roll));
        }
        if (variant == 2) return;
        paint.setColor(light() ? 0xFFB9B9B5 : theme.bottom);
        c.drawRect(left, top + height / 2 - height * 0.006f, left + width,
                top + height / 2 + height * 0.006f, paint);
    }

    /** Top (0) or bottom (1) half of a card, squashed towards the hinge by scale. */
    /** White flip cards; the night has none. */
    private boolean light() {
        return variant == 3 && theme != NIGHT && !outline;
    }

    private void half(Canvas c, String text, float x, float base, float left, float top, float width,
                      float height, int which, float scale) {
        if (scale <= 0.01f) return;
        float mid = top + height / 2, radius = Math.min(width, height) * 0.09f;
        c.save();
        c.scale(1, scale, x, mid);
        c.clipRect(left, which == 0 ? top : mid, left + width, which == 0 ? mid : top + height);
        int ink = paint.getColor();
        paint.setColor(light() ? which == 0 ? 0xFFF6F6F3 : 0xFFE9E9E5 : mix(theme.bottom, 0xFFFFFFFF, which == 0 ? 0.17f : 0.13f));
        if (variant != 2) c.drawRoundRect(left, top, left + width, top + height, radius, radius, paint);
        paint.setColor(ink);
        put(c, text, x, base);
        if (scale < 1 && variant != 2) { // a flap turned away from the light
            paint.setColor((int) (110 * (1 - scale)) << 24);
            c.drawRoundRect(left, top, left + width, top + height, radius, radius, paint);
            paint.setColor(ink);
        }
        c.restore();
    }

    private void analog(Canvas c, State s, float cx, float cy, float r, boolean roman) {
        String[] numerals = roman ? ROMAN : variant == 1 ? TWELVE : null;
        boolean station = !roman && variant == 4;
        for (int i = 0; i < 60 && (roman || variant != 3); i++) {
            boolean big = i % 5 == 0;
            // The marks appear one after another; each minute a ripple runs once around them.
            float shown = clamp(intro * 90 - i);
            if (intro >= 1) shown = 1;
            else if (shown <= 0) break;
            float ripple = roll >= 1 || change != Widget.OWN ? 0 : clamp(1 - Math.abs(i - (roll * 72 - 6)) / 6);
            float length = ((big ? 0.11f : 0.04f) + 0.09f * ripple) * shown;
            if (!roman && variant == 2) {
                double a = Math.toRadians(i * 6);
                paint.setColor(i % 15 == 0 ? ink[0] : ink[1]);
                if (big) c.drawCircle(cx + r * 0.94f * (float) Math.sin(a), cy - r * 0.94f * (float) Math.cos(a),
                        r * ((i % 15 == 0 ? 0.045f : 0.028f) + 0.02f * ripple) * shown, paint);
                continue;
            }
            if (station) length = (big ? 0.24f : 0.07f) * shown;
            if (numerals != null && big && !(roman && variant == 1 && i % 15 != 0)) {
                double a = Math.toRadians(i * 6);
                Typeface chosen = font;
                if (font == null) font = roman ? FONTS[5] : medium;
                int solid = ink[1] & 0x00FFFFFF | (int) (255 * shown) << 24;
                float nx = cx + r * 0.84f * (float) Math.sin(a), ny = cy - r * 0.84f * (float) Math.cos(a);
                c.save();
                if (roman && variant == 2) c.rotate(i * 6, nx, ny);
                label(c, numerals[i / 5], nx, ny,
                        r * (0.17f + 0.05f * ripple), solid, round, r * 0.4f);
                c.restore();
                font = chosen;
                continue;
            }
            hand(c, cx, cy, i * 6, r * (1 - length), r, r * ((big ? station ? 0.06f : 0.03f : station ? 0.022f : 0.008f) + 0.014f * ripple),
                    big ? ink[1] : ink[3]);
        }
        float min = s.now.get(Calendar.MINUTE) + s.now.get(Calendar.SECOND) / 60f;
        // The hands swing round from twelve and settle.
        float swing = intro >= 1 ? 1 : spring(clamp(intro * 1.3f - 0.3f));
        hand(c, cx, cy, (s.now.get(Calendar.HOUR) + min / 60f) * 30 * swing, 0, r * 0.52f, r * 0.085f, ink[0]);
        hand(c, cx, cy, min * 6 * swing, 0, r * (numerals != null ? 0.66f : 0.78f), r * 0.055f, ink[2]);
        float second = s.now.get(Calendar.SECOND) + (s.motion ? s.now.get(Calendar.MILLISECOND) / 1000f : 0);
        if (s.seconds) hand(c, cx, cy, second * 6 * swing, -r * 0.12f, r * 0.84f, r * 0.015f, theme.accent);
        paint.setColor(theme.accent);
        if (s.seconds && station) { // the disc on a railway clock's second hand
            double a = Math.toRadians(second * 6 * swing);
            c.drawCircle(cx + r * 0.62f * (float) Math.sin(a), cy - r * 0.62f * (float) Math.cos(a), r * 0.075f, paint);
        }
        c.drawCircle(cx, cy, r * 0.06f, paint);
    }

    private void hand(Canvas c, float cx, float cy, float degrees, float from, float to,
                      float width, int color) {
        double a = Math.toRadians(degrees);
        float x = (float) Math.sin(a), y = (float) -Math.cos(a);
        paint.setColor(color);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx + x * from, cy + y * from, cx + x * to, cy + y * to, paint);
    }

    // ---- Everything else ----

    private void info(Canvas c, State s, Widget widget) {
        boolean waxing = false; // the moon only
        String value, caption;
        float done = 1;
        int icon = NONE;
        Calendar now = s.now;
        if (widget.type == Widget.CALENDAR) {
            calendar(c, s, widget);
            return;
        }
        if (widget.special()) {
            special(c, s, widget);
            return;
        }
        if (widget.type == Widget.PHOTO) {
            picture(c, s, widget);
            return;
        }
        switch (widget.type) {
            case Widget.SLEEP:
                if (s.alarmIn < 0) {
                    value = "\u2013";
                    caption = "no alarm set";
                    done = 0;
                } else {
                    value = s.alarmIn / 3_600_000 + "h " + two((int) (s.alarmIn / 60_000 % 60)) + "m";
                    caption = "sleep left";
                    done = Math.min(1, s.alarmIn / (8 * 3_600_000f));
                }
                break;
            case Widget.FULL:
                if (s.fullIn < 0) {
                    value = s.charging && s.battery >= 100 ? "Full" : "\u2013";
                    caption = !s.charging ? "not charging" : s.battery >= 100 ? "battery" : "full in";
                } else {
                    long minutes = (s.fullIn + 59_999) / 60_000;
                    value = minutes >= 60 ? minutes / 60 + "h " + two((int) (minutes % 60)) + "m" : minutes + "m";
                    caption = "full in";
                }
                done = Math.max(0, s.battery) / 100f;
                break;
            case Widget.WATTS:
                value = s.watts < 0 ? "\u2013" : String.format(Locale.getDefault(), "%.1f W", s.watts);
                caption = s.charging ? "charging at" : "using";
                done = Math.min(1, Math.max(0, s.watts) / 30);
                break;
            case Widget.HEAT:
                boolean known = s.celsius != Integer.MIN_VALUE;
                value = known ? s.celsius + "\u00B0" : "\u2013";
                caption = "battery";
                done = known ? Math.max(0, Math.min(1, s.celsius / 50f)) : 0;
                break;
            case Widget.YEAR:
                done = now.get(Calendar.DAY_OF_YEAR) / (float) now.getActualMaximum(Calendar.DAY_OF_YEAR);
                value = (int) (done * 100) + "%";
                caption = "year";
                break;
            case Widget.MONTH:
                done = now.get(Calendar.DAY_OF_MONTH) / (float) now.getActualMaximum(Calendar.DAY_OF_MONTH);
                value = (int) (done * 100) + "%";
                caption = String.format(Locale.getDefault(), "%tB", now);
                break;
            case Widget.GREETING: {
                int hour = now.get(Calendar.HOUR_OF_DAY);
                value = hour < 5 || hour >= 22 ? "Good night" : hour < 12 ? "Good morning"
                        : hour < 18 ? "Good afternoon" : "Good evening";
                caption = String.format(Locale.getDefault(), "%tA", now);
                done = intoDay(now);
                break;
            }
            case Widget.NEW_YEAR: {
                int left = now.getActualMaximum(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) + 1;
                value = left + (left == 1 ? " day" : " days");
                caption = "to " + (now.get(Calendar.YEAR) + 1);
                done = 1 - left / 366f;
                break;
            }
            case Widget.WEATHER: {
                Weather.Report report = Weather.known(widget.text);
                String city = Weather.city(widget.text);
                if (report == null) {
                    value = "\u2013";
                    caption = city.isEmpty() ? "choose a city" : city;
                    done = 0;
                    break;
                }
                boolean fahrenheit = widget.option(0) == 1;
                value = degrees(report.now, fahrenheit);
                caption = widget.option(1) == 1 ? city : widget.option(1) == 2
                        ? degrees(report.high, fahrenheit) + " / " + degrees(report.low, fahrenheit)
                        : report.kind == Weather.CLEAR && report.day ? "Sunny" : Weather.NAMES[report.kind];
                // The ring: where it is between the day's lowest and highest.
                done = clamp((report.now - report.low) / Math.max(1, report.high - report.low));
                break;
            }
            case Widget.STOPWATCH: {
                long run = s.watch / 1000;
                value = run >= 3600 ? run / 3600 + ":" + two((int) (run / 60 % 60)) + ":" + two((int) (run % 60))
                        : run / 60 + ":" + two((int) (run % 60));
                caption = s.watchRunning ? "running" : run == 0 ? "start" : "paused";
                done = run % 60 / 60f;
                break;
            }
            case Widget.DAY:
                done = (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) / 1440f;
                value = (int) (done * 100) + "%";
                caption = "day";
                break;
            case Widget.WEEK: {
                int week = LocalDate.of(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH)).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                value = String.valueOf(week);
                caption = "week";
                done = Math.min(1, week / 52f);
                break;
            }
            case Widget.WEEKEND: {
                int day = now.get(Calendar.DAY_OF_WEEK);
                boolean here = day == Calendar.SATURDAY || day == Calendar.SUNDAY;
                int away = here ? 0 : Calendar.SATURDAY - day;
                value = here ? "now" : away + (away == 1 ? " day" : " days");
                caption = "weekend";
                done = here ? 1 : 1 - away / 5f;
                break;
            }
            case Widget.STORAGE:
                value = s.freeBytes < 0 ? "\u2013" : s.freeBytes / 1_000_000_000L + " GB";
                caption = "free";
                done = s.freeBytes < 0 ? 0 : s.freeBytes / (float) Math.max(1, s.totalBytes);
                break;
            case Widget.DATE:
                value = String.valueOf(now.get(Calendar.DAY_OF_MONTH));
                caption = String.format(Locale.getDefault(), "%ta", now);
                done = now.get(Calendar.DAY_OF_MONTH) / (float) now.getActualMaximum(Calendar.DAY_OF_MONTH);
                break;
            case Widget.BATTERY:
                int level = Math.max(0, s.battery);
                value = s.battery < 0 ? "\u2013" : level + "%";
                caption = s.charging ? "charging" : "battery";
                done = level / 100f;
                if (s.charging) icon = BOLT;
                break;
            case Widget.ALARM:
                value = s.alarm == null ? "Off" : s.alarm;
                caption = "alarm";
                icon = ALARM;
                break;
            case Widget.COUNTDOWN:
                value = s.eventName == null ? "\u2013" : String.valueOf(Math.abs(s.eventDays));
                caption = s.eventName == null ? "countdown"
                        : s.eventDays < 0 ? "since " + s.eventName : s.eventName;
                done = s.eventName == null ? 0 : 1 - Math.min(1, Math.abs(s.eventDays) / 30f);
                break;
            case Widget.CITY:
                Calendar there = new GregorianCalendar(TimeZone.getTimeZone(widget.text));
                there.setTimeInMillis(now.getTimeInMillis());
                value = hours(there, s.h24) + ":" + two(there.get(Calendar.MINUTE));
                caption = widget.text.substring(widget.text.lastIndexOf('/') + 1).replace('_', ' ');
                done = (there.get(Calendar.HOUR_OF_DAY) * 60 + there.get(Calendar.MINUTE)) / 1440f;
                break;
            case Widget.MOON:
                // Days since the new moon of 6 January 2000, over the mean length of a lunar month.
                double months = (now.getTimeInMillis() - 947182440000L) / 86_400_000.0 / 29.530588853;
                float lit = (float) (1 - Math.cos((months - Math.floor(months)) * 2 * Math.PI)) / 2;
                value = Math.round(lit * 100) + "%";
                waxing = months - Math.floor(months) < 0.5;
                caption = "moon";
                done = lit;
                break;
            case Widget.FOCUS:
                long left = (s.focusLeft + 999) / 1000;
                value = left / 60 + ":" + two((int) (left % 60));
                caption = (s.focusRunning ? "" : "start ") + (s.focusStep % 2 == 0 ? "focus" : "break");
                done = Math.min(1, s.focusLeft / (float) Math.max(1, s.focusLength));
                break;
            default:
                value = widget.text;
                caption = "";
        }

        Weather.Report sky = widget.type == Widget.WEATHER ? Weather.known(widget.text) : null;
        float picture = sky != null ? sky.kind / 10f : widget.type == Widget.WEATHER ? Weather.OVERCAST / 10f : done; // the sun stays where it is, whichever way the widget counts
        // This widget's own settings, the label last.
        String[][] options = Widget.options(widget.type);
        boolean other = options.length > 0 && widget.option(0) == 1;
        if (other) {
            switch (widget.type) {
                case Widget.DATE:
                    caption = String.format(Locale.getDefault(), "%tb", now);
                    break;
                case Widget.HEAT:
                    if (s.celsius != Integer.MIN_VALUE) value = Math.round(s.celsius * 1.8f + 32) + "\u00B0";
                    break;
                case Widget.YEAR:
                case Widget.DAY:
                    done = 1 - done;
                    value = (int) Math.ceil(done * 100) + "%";
                    caption += " left";
                    break;
                case Widget.STORAGE:
                    if (s.freeBytes >= 0) {
                        value = (s.totalBytes - s.freeBytes) / 1_000_000_000L + " GB";
                        done = 1 - done;
                        caption = "used";
                    }
                    break;
                case Widget.MOON:
                    value = done < 0.03f ? "New" : done > 0.97f ? "Full"
                            : Math.abs(done - 0.5f) < 0.08f ? "Half" : done < 0.5f ? "Crescent" : "Gibbous";
                    break;
                default:
                    break;
            }
        }
        int last = options.length - 1;
        if (last >= 0 && options[last][0].equals("Label")
                && widget.option(last) == options[last].length - 2) {
            caption = "";
        }

        boolean wide = w > h;
        float k = u * grown;
        int color = color(widget);
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        RectF box = widget.bounds;
        int fill = theme == NIGHT && widget.look(Widget.FILL) == 2 ? 0 : widget.look(Widget.FILL);
        // On a solid background the words take whatever stands out from it.
        int words = fill != 2 || !widget.hasFill() ? color
                : Color.luminance(color) > 0.25f ? 0xFF101014 : 0xFFFFFFFF;
        switch (widget.style % Widget.STYLES.length) {
            case Widget.RING: {
                float r = k * 0.085f;
                box.set(cx - r, cy - r, cx + r, cy + r);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(r * 0.12f);
                RectF ring = new RectF(box);
                ring.inset(r * 0.07f, r * 0.07f);
                paint.setColor((color & 0x00FFFFFF) | 0x38000000);
                c.drawArc(ring, 0, 360, false, paint);
                paint.setColor(color);
                c.drawArc(ring, -90, 360 * done * clamp(intro * 1.3f), false, paint);
                paint.setStyle(Paint.Style.FILL);
                boolean one = caption.isEmpty();
                label(c, value, cx, cy - (one ? 0 : r * 0.14f), r * 0.54f, color, round, r * 1.5f);
                if (!one) label(c, caption, cx, cy + r * 0.38f, r * 0.23f, color, medium, r * 1.3f);
                break;
            }
            case Widget.BLOCK: {
                float half = k * 0.16f, corner = half * 0.28f;
                box.set(cx - half, cy - half, cx + half, cy + half);
                if (fill == 2) {
                    paint.setColor(color);
                    c.drawRoundRect(box, corner, corner, paint);
                } else if (!outline && fill == 0) { // lit from the top; extreme charging keeps to the outline
                    paint.setShader(new LinearGradient(cx, box.top, cx, box.bottom,
                            (color & 0x00FFFFFF) | 0x3A000000, (color & 0x00FFFFFF) | 0x14000000,
                            Shader.TileMode.CLAMP));
                    paint.setColor(0xFF000000);
                    c.drawRoundRect(box, corner, corner, paint);
                    paint.setShader(null);
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1, u * 0.002f));
                paint.setColor((color & 0x00FFFFFF) | 0x55000000);
                if (fill == 0) c.drawRoundRect(box, corner, corner, paint);
                paint.setStyle(Paint.Style.FILL);
                boolean flag = widget.type == Widget.ALARM ? s.alarm != null
                        : widget.type == Widget.MOON ? waxing : sky != null ? sky.day : s.charging;
                BlockArt.draw(c, paint, widget.type, cx, cy - half * 0.38f, half * 0.42f, words,
                        widget.type == Widget.DAY || widget.type == Widget.CITY
                                || widget.type == Widget.GREETING || widget.type == Widget.WEATHER ? picture
                                : done * clamp(intro * 1.3f), flag, now);
                boolean one = caption.isEmpty();
                // Notes run long, so their words are smaller.
                label(c, value, cx, cy + half * (one ? 0.5f : 0.35f),
                        half * (widget.type == Widget.NOTE ? 0.3f : 0.42f),
                        words, round, half * 1.75f);
                if (!one) label(c, caption, cx, cy + half * 0.73f, half * 0.17f, words, medium,
                        half * 1.7f);
                break;
            }
            case Widget.TEXT: {
                float size = k * 0.1f;
                paint.setTypeface(font(round));
                paint.setTextSize(size);
                float half = Math.max(size, Math.min(paint.measureText(value), w * 0.9f) / 2);
                if (!caption.isEmpty()) {
                    paint.setTypeface(font(medium));
                    paint.setTextSize(size * 0.32f);
                    half = Math.max(half, Math.min(paint.measureText(caption), w * 0.5f) / 2);
                }
                box.set(cx - half, cy - size * 0.7f, cx + half,
                        cy + size * (caption.isEmpty() ? 0.5f : 0.95f));
                label(c, value, cx, cy - size * 0.1f, size, color, round, w * 0.9f);
                label(c, caption, cx, cy + size * 0.65f, size * 0.32f, color, medium, w * 0.5f);
                break;
            }
            default: {
                // "No alarm set" says it all; a dash after it would not add anything.
                boolean nothing = widget.type == Widget.SLEEP && s.alarmIn < 0
                        || widget.type == Widget.FULL && !s.charging;
                String text = caption.isEmpty() ? value : nothing ? caption
                        : widget.type == Widget.GREETING ? value
                        : widget.type == Widget.WEATHER ? value + " " + caption
                        : widget.type == Widget.NEW_YEAR ? value + " " + caption
                        : widget.type == Widget.COUNTDOWN ? value + " \u00B7 " + caption
                        : widget.type == Widget.CITY || widget.type == Widget.DATE
                        || widget.type == Widget.MOON || widget.type == Widget.FOCUS
                        || widget.type >= Widget.SLEEP
                        ? caption + " " + value : value;
                pill(c, box, icon, text, cx, cy, k * 0.036f, color, words, fill);
            }
        }
    }

    /** The widgets with a shape of their own. While arriving, `intro` lets each fill in its own way. */
    private void special(Canvas c, State s, Widget widget) {
        boolean wide = w > h;
        float k = u * grown;
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        int color = color(widget), faint = color & 0x00FFFFFF;
        RectF box = widget.bounds;
        float halfW, halfH;
        switch (widget.type) {
            case Widget.BIG_DATE: halfW = halfH = k * 0.16f; break;
            case Widget.STRIP: halfW = k * 0.32f; halfH = k * 0.075f; break;
            case Widget.DIAL: halfW = halfH = k * 0.15f; break;
            case Widget.DOTS: halfW = k * 0.31f; halfH = k * 0.14f; break;
            case Widget.BAR: halfW = k * 0.2f; halfH = k * 0.065f; break;
            case Widget.APP: {
                float[] size = s.apps == null ? new float[] {170, 110} : s.apps.size(widget);
                halfW = size[0] * k / 800; // as large as on the home screen of a phone 400 dp across
                halfH = size[1] * k / 800;
                break;
            }
            case Widget.AGENDA: halfW = k * 0.3f; halfH = k * 0.155f; break;
            case Widget.MUSIC: halfW = k * 0.3f; halfH = k * 0.105f; break;
            case Widget.QUOTE: halfW = k * 0.3f; halfH = k * 0.12f; break;
            default: halfW = k * 0.24f; halfH = k * 0.16f;
        }
        box.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        if (widget.style == 0 && widget.type != Widget.DIAL && widget.type != Widget.BAR) {
            float corner = Math.min(halfH * 0.5f, k * 0.045f);
            paint.setColor(faint | 0x26000000);
            c.drawRoundRect(box, corner, corner, paint);
        }
        switch (widget.type) {
            case Widget.BIG_DATE:
                label(c, String.format(Locale.getDefault(), "%tA", s.now), cx, cy - halfH * 0.62f, k * 0.042f,
                        color, medium, halfW * 1.7f);
                label(c, String.valueOf(s.now.get(Calendar.DAY_OF_MONTH)), cx, cy + halfH * 0.18f, k * 0.2f,
                        color, round, halfW * 1.7f);
                break;
            case Widget.STRIP: {
                Calendar day = (Calendar) s.now.clone();
                boolean sunday = widget.option(0) == 1;
                int into = (day.get(Calendar.DAY_OF_WEEK) + (sunday ? 6 : 5)) % 7;
                day.add(Calendar.DAY_OF_MONTH, -into);
                float cell = halfW * 1.9f / 7;
                for (int i = 0; i < 7; i++, day.add(Calendar.DAY_OF_MONTH, 1)) {
                    float x = cx + (i - 3) * cell, r = cell * 0.4f;
                    boolean today = i == into;
                    if (today) { // slides along the week to its day
                        paint.setColor(color);
                        float from = cx - 3 * cell;
                        c.drawCircle(from + (x - from) * (intro < 1 ? settle(intro) : 1), cy + halfH * 0.3f, r,
                                paint);
                    }
                    label(c, String.format(Locale.getDefault(), "%ta", day).substring(0, 1), x,
                            cy - halfH * 0.6f, cell * 0.26f, color, medium, cell);
                    label(c, String.valueOf(day.get(Calendar.DAY_OF_MONTH)), x, cy + halfH * 0.3f, cell * 0.42f,
                            today && intro >= 1 ? onTop(color) : color, medium, cell * 0.8f);
                }
                break;
            }
            case Widget.DIAL: {
                Calendar there = new GregorianCalendar(TimeZone.getTimeZone(widget.text));
                there.setTimeInMillis(s.now.getTimeInMillis());
                float r = halfW, swing = intro < 1 ? settle(intro) : 1;
                int hour = there.get(Calendar.HOUR_OF_DAY);
                boolean light = hour >= 6 && hour < 18 && theme != NIGHT;
                boolean filled = widget.style == 0 && light && !outline; // a white face by day, dark by night
                int hands = filled ? onTop(color) : color;
                paint.setColor(filled ? color : faint | 0x26000000);
                if (widget.style == 0) c.drawCircle(cx, cy, r, paint);
                for (int i = 0; i < 12; i++) {
                    hand(c, cx, cy, i * 30, r * (i % 3 == 0 ? 0.8f : 0.86f), r * 0.92f, r * 0.025f, hands);
                }
                float minute = there.get(Calendar.MINUTE);
                label(c, cityName(widget.text), cx, cy + r * 0.42f, r * 0.17f, hands, medium, r * 1.1f);
                hand(c, cx, cy, (there.get(Calendar.HOUR) + minute / 60) * 30 * swing, 0, r * 0.45f, r * 0.08f,
                        hands);
                hand(c, cx, cy, minute * 6 * swing, 0, r * 0.7f, r * 0.05f, hands);
                c.drawCircle(cx, cy, r * 0.06f, paint);
                break;
            }
            case Widget.DOTS: {
                int days = s.now.getActualMaximum(Calendar.DAY_OF_YEAR), today = s.now.get(Calendar.DAY_OF_YEAR);
                int across = 31, down = (days + across - 1) / across;
                float cell = halfW * 1.88f / across, rows = halfH * 1.76f / down;
                for (int i = 0; i < days * (intro < 1 ? smooth(intro) : 1); i++) { // the year goes by
                    float x = cx + (i % across - (across - 1) / 2f) * cell, y = cy + (i / across - (down - 1) / 2f) * rows;
                    boolean now = i + 1 == today;
                    paint.setColor(i < today ? color : faint | 0x40000000);
                    c.drawCircle(x, y, Math.min(cell, rows) * (now ? 0.48f : 0.28f), paint);
                }
                break;
            }
            case Widget.BAR: {
                float level = Math.max(0, s.battery) / 100f * (intro < 1 ? settle(intro) : 1);
                float knob = halfH * 0.18f, corner = halfH * 0.55f;
                RectF body = new RectF(box.left, box.top, box.right - knob * 1.6f, box.bottom);
                paint.setColor(faint | 0x33000000);
                c.drawRoundRect(body, corner, corner, paint);
                c.drawRoundRect(box.right - knob, cy - halfH * 0.35f, box.right, cy + halfH * 0.35f, knob / 2,
                        knob / 2, paint);
                String words = s.battery < 0 ? "\u2013" : s.battery + "%";
                float edge = body.left + body.width() * clamp(level), size = halfH * 0.95f;
                // The words change colour exactly where the charge ends.
                for (int side = 0; side < 2; side++) {
                    c.save();
                    if (side == 0) c.clipRect(body.left, body.top, edge, body.bottom);
                    else c.clipRect(edge, body.top, body.right, body.bottom);
                    if (side == 0) {
                        paint.setColor(color);
                        c.drawRoundRect(body, corner, corner, paint);
                    }
                    int ink = side == 0 ? onTop(color) : color;
                    label(c, words, body.centerX(), cy, size, ink, round, body.width() * 0.7f);
                    if (s.charging) {
                        polygon(c, body.left + body.width() * 0.16f, cy, size * 0.42f, 0.2f, -1, -0.6f, 0.15f, 0, 0.15f,
                                -0.2f, 1, 0.6f, -0.15f, 0, -0.15f);
                    }
                    c.restore();
                }
                break;
            }
            case Widget.APP: {
                String name = s.apps == null ? null : s.apps.name(widget);
                boolean secret = s.locked && widget.option(1) == 0;
                if (!secret && name != null && s.apps.draw(c, widget, box, theme == NIGHT)) break;
                paint.setColor(faint | 0x26000000);
                c.drawRoundRect(box, k * 0.045f, k * 0.045f, paint);
                paragraph(c, name != null ? name : s.apps == null ? "Another app\u2019s widget"
                        : "Edit this and tap Choose widget", cx, cy, halfW * 1.7f, halfH * 1.1f, color);
                break;
            }
            case Widget.AGENDA: agenda(c, s, widget, box, color); break;
            case Widget.MUSIC: music(c, s, box, color); break;
            case Widget.QUOTE: {
                long hours = (s.now.getTimeInMillis() + s.now.get(Calendar.ZONE_OFFSET)
                        + s.now.get(Calendar.DST_OFFSET)) / 3_600_000;
                long turn = widget.option(0) == 1 ? hours : hours / 24;
                paragraph(c, QUOTES[(int) (turn * 7 % QUOTES.length)], cx, cy, halfW * 1.8f, halfH * 1.6f, color);
                break;
            }
            default: { // world clocks
                String[] zones = widget.text.split("\\|");
                float row = halfH * 1.84f / Math.max(1, zones.length);
                for (int i = 0; i < zones.length; i++) {
                    Calendar there = new GregorianCalendar(TimeZone.getTimeZone(zones[i]));
                    there.setTimeInMillis(s.now.getTimeInMillis());
                    float t = intro < 1 ? settle(clamp(intro * 1.5f - i * 0.2f)) : 1;
                    float y = cy + (i - (zones.length - 1) / 2f) * row + (1 - t) * row * 0.6f;
                    int hour = there.get(Calendar.HOUR_OF_DAY);
                    paint.setColor(hour >= 6 && hour < 18 ? color : faint | 0x50000000); // lit while it is day
                    c.drawCircle(box.left + halfW * 0.14f, y, row * 0.12f, paint);
                    side(c, cityName(zones[i]), box.left + halfW * 0.28f, y, row * 0.34f, color, false,
                            halfW * 0.85f);
                    side(c, hours(there, s.h24) + ":" + two(there.get(Calendar.MINUTE)), box.right - halfW * 0.1f,
                            y, row * 0.52f, color, true, halfW * 0.7f);
                }
            }
        }
    }

    private void agenda(Canvas c, State s, Widget widget, RectF box, int color) {
        float cx = box.centerX(), cy = box.centerY(), halfW = box.width() / 2, row = box.height() * 0.3f;
        if (!s.agendaAllowed || s.events.isEmpty()) {
            paragraph(c, s.agendaAllowed ? "Nothing coming up this week" : "To see your calendar, edit this widget "
                    + "and tap Allow calendar", cx, cy, halfW * 1.7f, box.height() * 0.6f, color);
            return;
        }
        boolean h24 = widget.option(1) == 0 ? s.h24 : widget.option(1) == 2;
        int count = Math.min(3, s.events.size());
        for (int i = 0; i < count; i++) {
            Agenda.Event event = s.events.get(i);
            float t = intro < 1 ? settle(clamp(intro * 1.5f - i * 0.2f)) : 1;
            float y = cy + (i - (count - 1) / 2f) * row + (1 - t) * row * 0.5f;
            paint.setColor(theme == NIGHT || event.color == 0 ? color : event.color | 0xFF000000);
            float bar = halfW * 0.018f;
            c.drawRoundRect(box.left + halfW * 0.1f, y - row * 0.32f, box.left + halfW * 0.1f + bar * 2,
                    y + row * 0.32f, bar, bar, paint);
            // On the lock screen anyone can read it.
            String title = s.locked && widget.option(0) == 0 ? "Busy" : event.title;
            side(c, cut(title, row * 0.34f, halfW * 1.05f), box.left + halfW * 0.22f, y, row * 0.34f, color, false,
                    halfW * 1.1f);
            side(c, when(event, s.now, h24), box.right - halfW * 0.1f, y, row * 0.36f, color, true, halfW * 0.6f);
        }
    }

    private static String degrees(float celsius, boolean fahrenheit) {
        return Math.round(fahrenheit ? celsius * 1.8f + 32 : celsius) + "\u00B0";
    }

    private static String when(Agenda.Event event, Calendar now, boolean h24) {
        Calendar at = (Calendar) now.clone();
        at.setTimeInMillis(event.begin);
        boolean today = event.begin <= now.getTimeInMillis()
                || at.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
        if (today && !event.allDay && event.begin <= now.getTimeInMillis()) return "Now";
        String day = today ? "" : String.format(Locale.getDefault(), "%ta", at);
        if (event.allDay) return today ? "Today" : day;
        String time = hours(at, h24) + ":" + two(at.get(Calendar.MINUTE));
        return today ? time : day + " " + time;
    }

    /** The start of a text, as much as fits, in the smaller typeface. */
    private String cut(String text, float size, float room) {
        paint.setTypeface(font(medium));
        paint.setTextSize(size);
        if (paint.measureText(text) <= room) return text;
        int fits = paint.breakText(text, true, room - paint.measureText("\u2026"), null);
        return text.substring(0, Math.max(0, fits)).trim() + "\u2026";
    }

    /** Where the buttons of the music widget begin, as parts of its width and height. */
    static final float KEYS_LEFT = 0.36f, KEYS_TOP = 0.56f;

    private void music(Canvas c, State s, RectF box, int color) {
        if (s.music == null) {
            paragraph(c, s.musicAllowed ? "Nothing playing" : "To see your music, edit this widget and tap "
                    + "Allow music", box.centerX(), box.centerY(), box.width() * 0.85f, box.height() * 0.6f, color);
            return;
        }
        float in = box.height() * 0.1f, side = box.height() - 2 * in;
        RectF art = new RectF(box.left + in, box.top + in, box.left + in + side, box.bottom - in);
        float corner = side * 0.14f;
        if (s.music.art != null && theme != NIGHT && !outline) {
            Bitmap b = s.music.art;
            float scale = Math.max(side / b.getWidth(), side / b.getHeight());
            Matrix fit = new Matrix();
            fit.setScale(scale, scale);
            fit.postTranslate(art.centerX() - b.getWidth() * scale / 2, art.centerY() - b.getHeight() * scale / 2);
            BitmapShader picture = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            picture.setLocalMatrix(fit);
            paint.setColor(0xFFFFFFFF);
            paint.setFilterBitmap(true);
            paint.setShader(picture);
            c.drawRoundRect(art, corner, corner, paint);
            paint.setShader(null);
        } else { // a note stands in for the cover
            paint.setColor(color & 0x00FFFFFF | 0x33000000);
            c.drawRoundRect(art, corner, corner, paint);
            paint.setColor(color);
            float x = art.centerX(), y = art.centerY(), r = side * 0.1f;
            c.drawCircle(x - r * 1.5f, y + r * 1.8f, r, paint);
            c.drawCircle(x + r * 1.7f, y + r * 1.3f, r, paint);
            polygon(c, x, y, r, -0.9f, 1.8f, -0.9f, -2.2f, 2.7f, -2.9f, 2.7f, 1.3f, 2.1f, 1.3f, 2.1f, -1.5f, -0.3f, -1,
                    -0.3f, 1.8f);
        }
        float left = box.left + box.width() * KEYS_LEFT, room = box.right - in - left;
        float big = box.height() * 0.17f, small = box.height() * 0.13f;
        side(c, cut(s.music.title, big, room), left, box.top + box.height() * 0.2f, big, color, false, room);
        side(c, cut(s.music.artist, small, room), left, box.top + box.height() * 0.38f, small,
                color & 0x00FFFFFF | 0xB0000000, false, room);
        float y = box.top + box.height() * 0.66f, r = box.height() * 0.1f, step = room / 3;
        paint.setColor(color);
        for (int i = 0; i < 3; i++) {
            float x = left + step * (i + 0.5f);
            if (i == 1 && s.music.playing) {
                c.drawRoundRect(x - r * 0.8f, y - r, x - r * 0.2f, y + r, r * 0.15f, r * 0.15f, paint);
                c.drawRoundRect(x + r * 0.2f, y - r, x + r * 0.8f, y + r, r * 0.15f, r * 0.15f, paint);
            } else if (i == 1) {
                polygon(c, x, y, r, -0.7f, -1, 1, 0, -0.7f, 1);
            } else {
                int way = i == 0 ? -1 : 1;
                polygon(c, x, y, r * 0.75f, -0.9f * way, -0.9f, 0.6f * way, 0, -0.9f * way, 0.9f);
                polygon(c, x, y, r * 0.75f, 0.6f * way, -0.9f, 0.95f * way, -0.9f, 0.95f * way, 0.9f, 0.6f * way, 0.9f);
            }
        }
        float line = box.bottom - in * 1.2f, thick = box.height() * 0.025f;
        paint.setColor(color & 0x00FFFFFF | 0x40000000);
        c.drawRoundRect(left, line - thick, left + room, line, thick, thick, paint);
        paint.setColor(color);
        c.drawRoundRect(left, line - thick, left + room * s.music.done(), line, thick, thick, paint);
    }

    // Sayings with no known author, so none is named.
    private static final String[] QUOTES = {"Slow is smooth, and smooth is fast.", "Little by little, a little becomes a lot.",
            "Well begun is half done.", "Many hands make light work.", "Still waters run deep.",
            "Fall seven times, stand up eight.", "Measure twice, cut once.", "A smooth sea never made a skilled sailor.",
            "This too shall pass.", "Where there is a will, there is a way.", "Better late than never.",
            "Every cloud has a silver lining.", "Practice makes perfect.", "Tomorrow is another day.",
            "Great oaks from little acorns grow.", "Look before you leap.", "Rest is part of the work.",
            "The early bird catches the worm.", "Many a little makes a mickle.", "Actions speak louder than words.",
            "One step at a time.", "Good things come to those who wait.", "Make hay while the sun shines."};

    /** Text over as many lines as it takes to be largest within this space. */
    private void paragraph(Canvas c, String text, float cx, float cy, float wide, float tall, int color) {
        paint.setTypeface(font(medium));
        java.util.List<String> lines = new java.util.ArrayList<>();
        float size = tall * 0.42f;
        for (; size > tall * 0.1f; size *= 0.92f) {
            paint.setTextSize(size);
            lines.clear();
            String line = "";
            for (String word : text.split(" ")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && paint.measureText(longer) > wide) {
                    lines.add(line);
                    line = word;
                } else {
                    line = longer;
                }
            }
            lines.add(line);
            if (lines.size() * size * 1.25f <= tall) break;
        }
        for (int i = 0; i < lines.size(); i++) {
            label(c, lines.get(i), cx, cy + (i - (lines.size() - 1) / 2f) * size * 1.25f, size, color, medium, wide);
        }
    }

    static String cityName(String zone) {
        return zone.substring(zone.lastIndexOf('/') + 1).replace('_', ' ');
    }

    /** Dark or white, whichever is readable on this colour. */
    private static int onTop(int color) {
        return Color.luminance(color) > 0.25f ? 0xFF101014 : 0xFFFFFFFF;
    }

    /** Text starting at x, or ending there, shrunk to fit. */
    private void side(Canvas c, String text, float x, float y, float size, int color, boolean ends, float room) {
        paint.setTypeface(font(ends ? round : medium));
        paint.setTextSize(size);
        float width = Math.min(room, paint.measureText(text));
        label(c, text, ends ? x - width / 2 : x + width / 2, y, size, color, ends ? round : medium, room);
    }

    /** This month as a grid, weeks starting on Monday, with today marked. */
    private void calendar(Canvas c, State s, Widget widget) {
        boolean wide = w > h;
        float k = u * grown;
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        int color = color(widget);
        float cell = k * 0.043f;
        Calendar first = (Calendar) s.now.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        // Days to skip before the 1st: from Monday, or from Sunday.
        int blanks = (first.get(Calendar.DAY_OF_WEEK) + (widget.option(0) == 1 ? 6 : 5)) % 7;
        int days = s.now.getActualMaximum(Calendar.DAY_OF_MONTH);
        int weeks = (blanks + days + 6) / 7;
        float halfW = cell * 3.9f, halfH = cell * (weeks + 2) / 2;
        widget.bounds.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        if (widget.style == 0) {
            paint.setColor((color & 0x00FFFFFF) | 0x26000000);
            c.drawRoundRect(widget.bounds, cell, cell, paint);
        }
        float top = cy - halfH + cell, left = cx - cell * 3;
        label(c, String.format(Locale.getDefault(), "%tB", s.now), cx, top, cell * 0.7f, color, round,
                halfW * 1.8f);
        for (int day = 1; day <= days; day++) {
            int slot = blanks + day - 1;
            float x = left + slot % 7 * cell, y = top + cell * (slot / 7 + 1);
            boolean today = day == s.now.get(Calendar.DAY_OF_MONTH);
            if (today) {
                paint.setColor(color);
                c.drawCircle(x, y, cell * 0.48f, paint);
            }
            label(c, String.valueOf(day), x, y, cell * 0.52f, today ? theme.bottom | 0xFF000000 : color,
                    medium, cell);
        }
    }

    /** The chosen photo, cropped into a rounded square or a circle. */
    private void picture(Canvas c, State s, Widget widget) {
        boolean wide = w > h;
        float half = u * grown * 0.14f;
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        widget.bounds.set(cx - half, cy - half, cx + half, cy + half);
        float radius = widget.style == 1 ? half : half * 0.22f;
        if (s.photo == null || s.night) { // a bright picture has no place in a red night
            paint.setColor((theme.accent & 0x00FFFFFF) | 0x26000000);
            c.drawRoundRect(widget.bounds, radius, radius, paint);
            label(c, "photo", cx, cy, half * 0.3f, theme.accent, medium, half * 1.6f);
            return;
        }
        BitmapShader shader = new BitmapShader(s.photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = 2 * half / Math.min(s.photo.getWidth(), s.photo.getHeight());
        Matrix fit = new Matrix();
        fit.setScale(scale, scale);
        fit.postTranslate(cx - s.photo.getWidth() * scale / 2, cy - s.photo.getHeight() * scale / 2);
        shader.setLocalMatrix(fit);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(shader);
        c.drawRoundRect(widget.bounds, radius, radius, paint);
        paint.setShader(null);
    }

    private static final int NONE = 0, ALARM = 1, BOLT = 2;

    private void pill(Canvas c, RectF r, int icon, String text, float cx, float cy, float size,
                      int color, int words, int fill) {
        float iconSpace = icon == NONE ? 0 : size * 1.3f;
        paint.setTypeface(font(medium));
        paint.setTextSize(size);
        float half = (Math.min(paint.measureText(text), w * 0.8f) + iconSpace) / 2 + size;
        r.set(cx - half, cy - size, cx + half, cy + size);
        paint.setColor(fill == 2 ? color : (color & 0x00FFFFFF) | 0x1C000000);
        if (fill != 1) c.drawRoundRect(r, size, size, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, u * 0.002f));
        paint.setColor(fade(color));
        if (fill == 0) c.drawRoundRect(r, size, size, paint);
        paint.setStyle(Paint.Style.FILL);
        label(c, text, cx + iconSpace / 2, cy, size, words, medium, w * 0.8f);
        paint.setColor(words);
        float x = r.left + size + size * 0.4f;
        if (icon == ALARM) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(size * 0.11f);
            c.drawCircle(x, cy, size * 0.42f, paint);
            c.drawLine(x, cy - size * 0.24f, x, cy, paint);
            c.drawLine(x, cy, x + size * 0.2f, cy, paint);
            paint.setStyle(Paint.Style.FILL);
        } else if (icon == BOLT) {
            polygon(c, x, cy, size * 0.55f, 0.2f, -1, -0.6f, 0.15f, 0, 0.15f, -0.2f, 1, 0.6f, -0.15f, 0, -0.15f);
        }
    }

    /** Filled shape from x,y pairs in units of r around (cx, cy), in the current paint colour. */
    private void polygon(Canvas c, float cx, float cy, float r, float... points) {
        Path path = new Path();
        path.moveTo(cx + points[0] * r, cy + points[1] * r);
        for (int i = 2; i < points.length; i += 2) path.lineTo(cx + points[i] * r, cy + points[i + 1] * r);
        path.close();
        c.drawPath(path, paint);
    }

    /** The same colours on pure black, which costs next to nothing on an OLED screen. */
    private static Theme onBlack(Theme t) {
        // Themes with dark digits on a bright background (Sun) swap the two.
        boolean dark = Color.luminance(t.digits[0]) < 0.1f;
        int[] digits = dark ? new int[] {t.top, t.top, t.top, t.top} : t.digits;
        return new Theme(t.name, 0xFF000000, 0xFF000000, dark ? t.top : t.accent, digits);
    }

    private static float clamp(float t) {
        return t < 0 ? 0 : t > 1 ? 1 : t;
    }

    /** Ease that overshoots a little, so arrivals feel springy. */
    private static float spring(float t) {
        float u = t - 1;
        return 1 + u * u * (2.7f * u + 1.7f);
    }

    // ---- How each clock style arrives, and changes its minute ----

    /** Progress of the next piece to arrive, each a beat after the one before. */
    private float arrival(float beat) {
        return clamp(intro * 1.7f - piece++ * beat * pace);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    /** Falls, then bounces twice, lower each time. */
    private static float bounce(float t) {
        if (t < 0.36f) return 7.7f * t * t;
        if (t < 0.73f) return 1 - 7.56f * (t - 0.36f) * (0.73f - t);
        return 1 - 7.56f * Math.max(0, (t - 0.73f) * (1 - t));
    }

    /** Bubble: drops in and squashes as it lands; on the minute the old one pops, a new one inflates. */
    private void bubble(Canvas c, char now, char old, float x, float base, float tall) {
        String text = String.valueOf(now);
        if (intro < 1) {
            float t = arrival(0.14f);
            if (t <= 0) return;
            float hit = Math.max(0, 1 - Math.abs(t - 0.36f) / 0.1f)
                    + 0.5f * Math.max(0, 1 - Math.abs(t - 0.73f) / 0.1f);
            c.save();
            c.translate(0, (bounce(t) - 1) * tall * 1.2f);
            c.scale(1 + 0.16f * hit, 1 - 0.2f * hit, x, base);
            int alpha = paint.getAlpha();
            paint.setAlpha((int) (alpha * clamp(t * 5)));
            put(c, text, x, base);
            paint.setAlpha(alpha);
            c.restore();
            return;
        }
        if (roll >= 1 || now == old) {
            put(c, text, x, base);
            return;
        }
        if (change != Widget.OWN) {
            soften(c, String.valueOf(old), text, x, base, tall, x);
            return;
        }
        boolean out = roll < 0.3f;
        float p = out ? roll / 0.3f : (roll - 0.3f) / 0.7f;
        float size = out ? (1 - p * p) * (1 + 0.5f * p) : 1 - (float) (Math.exp(-6 * p) * Math.cos(10 * p));
        c.save();
        c.scale(size, size, x, base - tall / 2);
        put(c, out ? String.valueOf(old) : text, x, base);
        c.restore();
    }

    /** Tall: grows up from the ground; on the minute it rolls like an odometer. */
    private void odometer(Canvas c, char now, char old, float wide, float tall) {
        String text = String.valueOf(now);
        c.save();
        if (intro < 1) {
            float t = arrival(0.14f);
            if (t > 0) {
                c.scale(1, spring(t));
                put(c, text, 0, 0);
            }
        } else if (roll >= 1 || now == old) {
            put(c, text, 0, 0);
        } else if (change != Widget.OWN) {
            soften(c, String.valueOf(old), text, 0, 0, tall, wide / 2);
        } else {
            float e = smooth(roll) * tall * 1.15f;
            c.clipRect(-wide * 0.1f, -tall * 1.03f, wide * 1.1f, tall * 0.03f);
            put(c, String.valueOf(old), 0, -e);
            put(c, text, 0, tall * 1.15f - e);
        }
        c.restore();
    }

    /** Thin: a pen draws each outline, then it fills; on the minute only the new digits are drawn. */
    private void written(Canvas c, String text, String old, float cx, float cy, float size, int color,
            float maxWidth) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(font(thin));
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(size);
        paint.setLetterSpacing(space - 1);
        float width = paint.measureText(text);
        if (width > maxWidth) paint.setTextSize(size * maxWidth / width);
        Paint.FontMetrics f = paint.getFontMetrics();
        float base = cy - (f.ascent + f.descent) / 2, left = cx - paint.measureText(text) / 2;
        for (int i = 0; i < text.length(); i++) {
            String ch = text.substring(i, i + 1);
            float x = left + paint.measureText(text, 0, i), pen = 1;
            if (ch.equals(":") && intro >= 1) {
                paint.setAlpha((int) (255 * colon));
                put(c, ch, x, base);
                paint.setAlpha(255);
                continue;
            }
            if (intro < 1) {
                pen = arrival(0.12f);
            } else if (roll < 1 && change != Widget.OWN && old.charAt(i) != text.charAt(i)) {
                soften(c, old.substring(i, i + 1), ch, x, base, paint.getTextSize() * 0.72f,
                        x + paint.measureText(ch) / 2);
                continue;
            } else if (roll < 1 && old.charAt(i) != text.charAt(i)) {
                pen = clamp(roll * 1.4f - 0.4f);
                paint.setAlpha((int) (255 * (1 - clamp(roll * 2.5f))));
                put(c, old.substring(i, i + 1), x, base);
                paint.setAlpha(255);
            }
            if (pen >= 1) {
                put(c, ch, x, base);
                continue;
            }
            if (pen <= 0) continue;
            Path glyph = new Path(), whole = new Path(), drawn = new Path();
            paint.getTextPath(ch, 0, 1, x, base, glyph);
            if (!whole.op(glyph, new Path(), Path.Op.UNION)) whole = glyph;
            PathMeasure line = new PathMeasure(whole, false);
            do {
                line.getSegment(0, line.getLength() * smooth(clamp(pen * 1.4f)), drawn, true);
            } while (line.nextContour());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(paint.getTextSize() * 0.012f);
            c.drawPath(drawn, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha((int) (255 * clamp(pen * 2.5f - 1.5f)));
            put(c, ch, x, base);
            paint.setAlpha(255);
        }
    }

    /** Everything but the clock: each look has its own way in. Changes the canvas; the caller restores. */
    private void enter(Canvas c, Widget widget, float cx, float cy) {
        float t = clamp(intro * 1.6f - Math.min(0.5f, entering++ * 0.09f));
        float e = 1 - (1 - t) * (1 - t) * (1 - t);
        if (widget.special() && widget.type != Widget.CALENDAR) {
            // Fades in only: the widget draws the rest of its entrance itself.
            if (widget.type == Widget.BIG_DATE) c.scale(settle(t), settle(t), cx, cy);
        } else if (widget.type == Widget.CALENDAR) { // rolls down like a blind
            float top = cy - u * grown * 0.15f;
            c.scale(1, e, cx, top);
        } else if (widget.type == Widget.PHOTO) { // turns as it settles, like a dropped print
            c.rotate((1 - e) * -14, cx, cy);
            c.scale(e, e, cx, cy);
        } else if (widget.style % Widget.STYLES.length == Widget.PILL) { // opens from the middle
            c.scale(Math.max(0, spring(t)), 0.6f + 0.4f * e, cx, cy);
        } else if (widget.style % Widget.STYLES.length == Widget.BLOCK) { // pops up
            float size = Math.max(0, spring(t));
            c.scale(size, size, cx, cy);
        } else if (widget.style % Widget.STYLES.length == Widget.RING) { // spins, as its arc sweeps round
            c.rotate((1 - e) * -90, cx, cy);
            c.scale(0.5f + 0.5f * e, 0.5f + 0.5f * e, cx, cy);
        } else { // text rises
            c.translate(0, (1 - e) * u * grown * 0.08f);
        }
        c.saveLayerAlpha(null, (int) (255 * clamp(t * 2)));
    }

    /** Draws text filled, or as a thin outline in extreme charging. */
    private void put(Canvas c, String text, float x, float base) {
        if (!outline && effect != 3) {
            float size = paint.getTextSize();
            int color0 = paint.getColor();
            if (effect == 1) { // a hard one, down to the right, which shows on black too
                paint.setColor(mix(color0 | 0xFF000000, theme.bottom | 0xFF000000, 0.62f));
                paint.setAlpha(color0 >>> 24);
                c.drawText(text, x + size * 0.035f, base + size * 0.035f, paint);
                paint.setColor(color0);
            } else if (effect == 2) {
                paint.setShadowLayer(size * 0.13f, 0, 0, color0);
                c.drawText(text, x, base, paint);
                paint.clearShadowLayer();
            }
            if (effect == 4) { // the lower half darker, with a sharp edge
                int solid = color0 | 0xFF000000, dark = mix(solid, 0xFF000000, 0.35f);
                paint.setShader(new LinearGradient(0, base - size * 0.72f, 0, base, new int[] {solid, solid, dark, dark},
                        new float[] {0, 0.5f, 0.5f, 1}, Shader.TileMode.CLAMP));
            } else if (shade) { // lit from above
                int color = paint.getColor();
                paint.setShader(new LinearGradient(0, base - paint.getTextSize() * 0.75f, 0, base,
                        mix(color | 0xFF000000, 0xFFFFFFFF, 0.45f), color | 0xFF000000,
                        Shader.TileMode.CLAMP));
            }
            c.drawText(text, x, base, paint);
            paint.setShader(null);
            return;
        }
        Path glyphs = new Path(), merged = new Path();
        paint.getTextPath(text, 0, text.length(), x, base, glyphs);
        // These fonts build letters from overlapping pieces; merge them or the joins show.
        if (!merged.op(glyphs, new Path(), Path.Op.UNION)) merged = glyphs;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(paint.getTextSize() * (outline ? 0.018f : 0.028f));
        c.drawPath(merged, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static int fade(int color) {
        return (color & 0x00FFFFFF) | 0x50000000;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Text centred on (x, y), shrunk to fit maxWidth. */
    private void label(Canvas c, String s, float x, float y, float size, int color, Typeface own,
                       float maxWidth) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(font(own));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float width = paint.measureText(s);
        if (width > maxWidth) paint.setTextSize(size * maxWidth / width);
        Paint.FontMetrics f = paint.getFontMetrics();
        float base = y - (f.ascent + f.descent) / 2;
        if (size <= u * 0.12f) {
            c.drawText(s, x, base, paint);
        } else {
            put(c, s, x, base);
        }
    }
}
