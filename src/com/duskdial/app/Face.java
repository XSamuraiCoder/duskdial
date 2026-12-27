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
    };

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
        boolean animate;            // roll digits when the minute changes
        float intro = 1;            // 0..1 while things make their entrance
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
    private int entering; // order in which big glyphs arrive
    private long millis;
    private Theme theme;
    private int[] ink;    // digit colours of the clock being drawn
    private float w, h, u;

    Face(Typeface round, Typeface medium) {
        this.round = round;
        this.medium = medium;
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
        scenes.draw(c, s.night ? Scenes.PLAIN : scene, width, height, moving ? s.millis : 90_000,
                theme, s.photo);
    }

    void widgets(Canvas c, int width, int height, State s) {
        w = width;
        h = height;
        u = Math.min(w, h);
        theme = themeFor(s);
        outline = s.extreme;
        shade = s.motion && !s.eco && !s.night;
        intro = s.intro;
        millis = s.millis;
        entering = 0;
        roll = s.animate && s.now.get(Calendar.SECOND) == 0
                ? Math.min(1, s.now.get(Calendar.MILLISECOND) / 500f) : 1;
        paint.reset();
        paint.setAntiAlias(true);
        // Burn-in protection: move everything a little each minute.
        float shift = s.editing ? 0 : u * 0.012f;
        int minute = s.now.get(Calendar.MINUTE);
        c.save();
        c.translate((float) Math.sin(minute * 1.7) * shift, (float) Math.cos(minute * 1.1) * shift);
        for (Widget widget : s.widgets) {
            boolean h24 = s.h24, seconds = s.seconds;
            if (widget.type == Widget.CLOCK || widget.type == Widget.CITY) {
                if (widget.option(0) > 0) s.h24 = widget.option(0) == 2;
            }
            if (widget.type == Widget.CLOCK) {
                if (widget.option(1) > 0) s.seconds = widget.option(1) == 1 && !s.eco;
                clock(c, s, widget);
            } else {
                info(c, s, widget);
            }
            s.h24 = h24;
            s.seconds = seconds;
            if (s.editing) frame(c, s, widget);
        }
        if (s.editing) {
            paint.setColor(theme.accent);
            paint.setStrokeWidth(Math.max(1, u * 0.003f));
            if (s.guideX >= 0) c.drawLine(s.guideX, 0, s.guideX, h, paint);
            if (s.guideY >= 0) c.drawLine(0, s.guideY, w, s.guideY, paint);
        }
        c.restore();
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
        boolean wide = w > h;
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        float boxW = w * 0.84f * widget.scale, boxH = h * (wide ? 0.6f : 0.52f) * widget.scale;
        ink = theme.digits;
        if (widget.color > 0) {
            int one = theme.digits[(widget.color - 1) % 4];
            ink = new int[] {one, one, one, one};
        }
        Calendar before = (Calendar) s.now.clone();
        before.add(Calendar.MINUTE, -1);
        String hh = hours(s.now, s.h24), mm = two(s.now.get(Calendar.MINUTE));
        String oldH = hours(before, s.h24), oldM = two(before.get(Calendar.MINUTE));
        String tail = s.seconds && wide ? ":" + two(s.now.get(Calendar.SECOND)) : "";
        String time = hh + ":" + mm + tail, old = oldH + ":" + oldM + tail;

        switch (widget.style % Widget.CLOCK_STYLES.length) {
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
                    card(c, hh, oldH, cx - boxW / 2, cy - boxH / 2, cw, boxH, 0);
                    card(c, mm, oldM, cx + gap / 2, cy - boxH / 2, cw, boxH, 1);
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
                    blocks(c, time, cx, cy, size, 0);
                } else {
                    float size = Math.min(boxW / 7, boxH / 11);
                    boxW = size * 7;
                    boxH = size * 11;
                    blocks(c, hh, cx, cy - size * 3, size, 0);
                    blocks(c, mm, cx, cy + size * 3, size, 2);
                }
                break;
            case Widget.THIN:
                if (wide) {
                    boxH = Math.min(boxH, boxW * 0.4f);
                    label(c, time, cx, cy, boxH, ink[0], thin, boxW);
                    boxW = paint.measureText(time);
                    boxH = paint.getTextSize() * 0.8f;
                } else {
                    boxH = Math.min(boxH, boxW * 1.1f);
                    label(c, hh, cx, cy - boxH * 0.24f, boxH * 0.52f, ink[0], thin, boxW);
                    label(c, mm, cx, cy + boxH * 0.24f, boxH * 0.52f, ink[2], thin, boxW);
                    boxW = paint.measureText(mm);
                    boxH = boxH * 0.48f + paint.getTextSize() * 0.8f;
                }
                break;
            case Widget.ANALOG: {
                float r = u * 0.38f * widget.scale;
                boxW = boxH = r * 2;
                analog(c, s, cx, cy, r);
                break;
            }
            default: // Bubble
                if (wide) {
                    boxH = row(c, time, old, cx, cy, boxW, boxH, 0);
                    boxW = rowWidth;
                } else {
                    row(c, hh, oldH, cx - boxW * 0.04f, cy - boxH * 0.27f, boxW * 0.92f, boxH * 0.48f, 0);
                    float rowHeight = row(c, mm, oldM, cx + boxW * 0.04f, cy + boxH * 0.27f, boxW * 0.92f, boxH * 0.48f, 2);
                    boxH = boxH * 0.54f + rowHeight;
                    boxW = rowWidth + boxW * 0.08f;
                }
        }
        // What was really drawn, so that touches and the editing frame match what is seen.
        widget.bounds.set(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2);
        // Stacked digits and flip cards have no room for seconds in line: small, underneath.
        int style = widget.style % Widget.CLOCK_STYLES.length;
        if (s.seconds && style != Widget.ANALOG && (!wide || style == Widget.FLIP)) {
            float size = u * 0.08f * widget.scale;
            label(c, two(s.now.get(Calendar.SECOND)), cx, widget.bounds.bottom + size * 0.75f, size,
                    ink[3], round, boxW);
            widget.bounds.bottom += size * 1.3f;
        }
    }

    private static final String[] BLOCKS = {"111101101101111", "010110010010111", "111001111100111",
            "111001111001111", "101101111001001", "111100111001111", "111100111101111",
            "111001001001001", "111101111101111", "111101111001111"};

    private static float units(String text) {
        float units = -1;
        for (char ch : text.toCharArray()) units += ch == ':' ? 2 : 4;
        return units;
    }

    /** Blocky digits, each block `size` across, centred on (cx, cy). */
    private void blocks(Canvas c, String text, float cx, float cy, float size, int digit) {
        float x = cx - units(text) * size / 2, y = cy - size * 2.5f, gap = size * 0.08f;
        paint.setStyle(outline ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(size * 0.08f);
        for (char ch : text.toCharArray()) {
            paint.setColor(ink[digit % 4]);
            if (ch == ':') {
                c.drawRect(x, y + size, x + size - gap, y + 2 * size - gap, paint);
                c.drawRect(x, y + 3 * size, x + size - gap, y + 4 * size - gap, paint);
                x += 2 * size;
                continue;
            }
            String bits = BLOCKS[ch - '0'];
            for (int i = 0; i < 15; i++) {
                if (bits.charAt(i) != '1') continue;
                float left = x + i % 3 * size, top = y + i / 3 * size;
                c.drawRect(left, top, left + size - gap, top + size - gap, paint);
            }
            x += 4 * size;
            digit++;
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private float rowWidth; // of the last row drawn

    /** One line of tilted digits, as large as fits. Returns how tall it came out. */
    private float row(Canvas c, String text, String old, float cx, float cy, float maxW, float maxH, int colorStart) {
        paint.setTypeface(round);
        paint.setTextSize(100);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.getTextBounds("0", 0, 1, bounds);
        float digit = paint.measureText("0"), colon = paint.measureText(":"), total = 0;
        for (char ch : text.toCharArray()) total += ch == ':' ? colon * 1.05f : digit * 0.98f;
        float scale = Math.min(maxW / total, maxH / bounds.height());
        float x = cx - total * scale / 2;
        float base = cy + bounds.height() * scale / 2;
        int color = colorStart;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            float advance = (ch == ':' ? colon * 1.05f : digit * 0.98f) * scale;
            float tilt = ch == ':' ? 0 : (i % 2 == 0 ? -4 : 4);
            paint.setTextSize(100 * scale);
            paint.setColor(ink[Math.min(color, 3)]);
            if (ch == ':' && shade) {
                paint.setAlpha(170 + (int) (85 * Math.cos(millis % 2000 * Math.PI / 1000)));
            }
            c.save();
            c.rotate(tilt, x + advance / 2, cy);
            glyph(c, ch, old.charAt(i), x + advance / 2, base, maxH * 0.22f);
            c.restore();
            x += advance;
            if (ch != ':') color++;
        }
        rowWidth = total * scale;
        return bounds.height() * scale * 1.06f; // the tilt adds a little
    }

    private void column(Canvas c, String text, String old, float left, float top, float width, float height,
                        int color) {
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(100);
        paint.getTextBounds("0", 0, 1, bounds);
        float sy = height / bounds.height();
        float sx = width / (paint.measureText(text) + 6 * (text.length() - 1));
        float x = left;
        for (int i = 0; i < text.length(); i++) {
            String ch = text.substring(i, i + 1);
            paint.setColor(ink[Math.min(color, 3)]);
            c.save();
            c.translate(x, top + height);
            c.scale(sx, sy);
            glyph(c, text.charAt(i), old.charAt(i), 0, 0, bounds.height() * 0.22f);
            c.restore();
            x += (paint.measureText(ch) + 6) * sx;
            if (!ch.equals(":")) color++;
        }
    }

    private void card(Canvas c, String text, String old, float left, float top, float width,
                      float height, int color) {
        paint.setTypeface(round);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(100);
        paint.getTextBounds("00", 0, 2, bounds);
        float scale = Math.min(width * 0.78f / bounds.width(), height * 0.66f / bounds.height());
        paint.setTextSize(100 * scale);
        paint.setColor(ink[color]);
        float base = top + height / 2 + bounds.height() * scale / 2;
        float mid = top + height / 2, x = left + width / 2;
        if (roll >= 1 || text.equals(old)) {
            half(c, text, x, base, left, top, width, height, 0, 1);
            half(c, text, x, base, left, top, width, height, 1, 1);
        } else {
            // The old top flap falls to the middle, then the new bottom flap swings down.
            half(c, text, x, base, left, top, width, height, 0, 1);
            half(c, old, x, base, left, top, width, height, 1, 1);
            if (roll < 0.5f) half(c, old, x, base, left, top, width, height, 0, 1 - roll * 2);
            else half(c, text, x, base, left, top, width, height, 1, roll * 2 - 1);
        }
        paint.setColor(ink[color]);
        paint.setColor(theme.bottom);
        c.drawRect(left, top + height / 2 - height * 0.006f, left + width,
                top + height / 2 + height * 0.006f, paint);
    }

    /** Top (0) or bottom (1) half of a card, squashed towards the hinge by scale. */
    private void half(Canvas c, String text, float x, float base, float left, float top, float width,
                      float height, int which, float scale) {
        float mid = top + height / 2, radius = Math.min(width, height) * 0.09f;
        c.save();
        c.scale(1, scale, x, mid);
        c.clipRect(left, which == 0 ? top : mid, left + width, which == 0 ? mid : top + height);
        int ink = paint.getColor();
        paint.setColor(mix(theme.bottom, 0xFFFFFFFF, which == 0 ? 0.17f : 0.13f));
        c.drawRoundRect(left, top, left + width, top + height, radius, radius, paint);
        paint.setColor(ink);
        put(c, text, x, base);
        c.restore();
    }

    private void analog(Canvas c, State s, float cx, float cy, float r) {
        for (int i = 0; i < 60; i++) {
            boolean big = i % 5 == 0;
            hand(c, cx, cy, i * 6, r * (big ? 0.89f : 0.96f), r, r * (big ? 0.03f : 0.008f),
                    big ? ink[1] : ink[3]);
        }
        float min = s.now.get(Calendar.MINUTE) + s.now.get(Calendar.SECOND) / 60f;
        hand(c, cx, cy, (s.now.get(Calendar.HOUR) + min / 60f) * 30, 0, r * 0.52f, r * 0.085f, ink[0]);
        hand(c, cx, cy, min * 6, 0, r * 0.78f, r * 0.055f, ink[2]);
        float second = s.now.get(Calendar.SECOND) + (s.motion ? s.now.get(Calendar.MILLISECOND) / 1000f : 0);
        if (s.seconds) hand(c, cx, cy, second * 6, -r * 0.12f, r * 0.84f, r * 0.015f, theme.accent);
        paint.setColor(theme.accent);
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

        float picture = done; // the sun stays where it is, whichever way the widget counts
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
        float k = u * widget.scale;
        int color = widget.color == 0 ? theme.accent : theme.digits[(widget.color - 1) % 4];
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        RectF box = widget.bounds;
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
                if (!outline) { // lit from the top; extreme charging keeps to the outline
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
                c.drawRoundRect(box, corner, corner, paint);
                paint.setStyle(Paint.Style.FILL);
                boolean flag = widget.type == Widget.ALARM ? s.alarm != null
                        : widget.type == Widget.MOON ? waxing : s.charging;
                BlockArt.draw(c, paint, widget.type, cx, cy - half * 0.38f, half * 0.42f, color,
                        widget.type == Widget.DAY || widget.type == Widget.CITY ? picture
                                : done * clamp(intro * 1.3f), flag, now);
                boolean one = caption.isEmpty();
                // Notes run long, so their words are smaller.
                label(c, value, cx, cy + half * (one ? 0.5f : 0.35f),
                        half * (widget.type == Widget.NOTE ? 0.3f : 0.42f),
                        color, round, half * 1.75f);
                if (!one) label(c, caption, cx, cy + half * 0.73f, half * 0.17f, color, medium,
                        half * 1.7f);
                break;
            }
            case Widget.TEXT: {
                float size = k * 0.1f;
                paint.setTypeface(round);
                paint.setTextSize(size);
                float half = Math.max(size, Math.min(paint.measureText(value), w * 0.9f) / 2);
                if (!caption.isEmpty()) {
                    paint.setTypeface(medium);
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
                        : widget.type == Widget.COUNTDOWN ? value + " \u00B7 " + caption
                        : widget.type == Widget.CITY || widget.type == Widget.DATE
                        || widget.type == Widget.MOON || widget.type == Widget.FOCUS
                        || widget.type >= Widget.SLEEP
                        ? caption + " " + value : value;
                pill(c, box, icon, text, cx, cy, k * 0.036f, color);
            }
        }
    }

    /** This month as a grid, weeks starting on Monday, with today marked. */
    private void calendar(Canvas c, State s, Widget widget) {
        boolean wide = w > h;
        float k = u * widget.scale;
        float cx = w * (wide ? widget.x : widget.px), cy = h * (wide ? widget.y : widget.py);
        int color = widget.color == 0 ? theme.accent : theme.digits[(widget.color - 1) % 4];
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
        float half = u * widget.scale * 0.14f;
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
                      int color) {
        float iconSpace = icon == NONE ? 0 : size * 1.3f;
        paint.setTypeface(medium);
        paint.setTextSize(size);
        float half = (Math.min(paint.measureText(text), w * 0.8f) + iconSpace) / 2 + size;
        r.set(cx - half, cy - size, cx + half, cy + size);
        paint.setColor((color & 0x00FFFFFF) | 0x1C000000);
        c.drawRoundRect(r, size, size, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, u * 0.002f));
        paint.setColor(fade(color));
        c.drawRoundRect(r, size, size, paint);
        paint.setStyle(Paint.Style.FILL);
        label(c, text, cx + iconSpace / 2, cy, size, color, medium, w * 0.8f);
        paint.setColor(color);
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

    private void glyph(Canvas c, char now, char old, float x, float base, float rise) {
        if (intro < 1) { // each glyph springs up a beat after the one before
            float t = clamp(intro * 1.7f - entering++ * 0.14f);
            int alpha = paint.getAlpha();
            paint.setAlpha((int) (alpha * clamp(t * 2)));
            put(c, String.valueOf(now), x, base + (1 - spring(t)) * rise * 2);
            paint.setAlpha(alpha);
            return;
        }
        if (roll >= 1 || now == old) {
            put(c, String.valueOf(now), x, base);
            return;
        }
        float e = 1 - (1 - roll) * (1 - roll) * (1 - roll);
        int alpha = paint.getAlpha();
        paint.setAlpha((int) (alpha * (1 - e)));
        put(c, String.valueOf(old), x, base - rise * e);
        paint.setAlpha((int) (alpha * e));
        put(c, String.valueOf(now), x, base + rise * (1 - e));
        paint.setAlpha(alpha);
    }

    /** Draws text filled, or as a thin outline in extreme charging. */
    private void put(Canvas c, String text, float x, float base) {
        if (!outline) {
            if (shade) { // lit from above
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
        paint.setStrokeWidth(paint.getTextSize() * 0.018f);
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
    private void label(Canvas c, String s, float x, float y, float size, int color, Typeface font,
                       float maxWidth) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTypeface(font);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float width = paint.measureText(s);
        if (width > maxWidth) paint.setTextSize(size * maxWidth / width);
        Paint.FontMetrics f = paint.getFontMetrics();
        float base = y - (f.ascent + f.descent) / 2;
        if (size <= u * 0.12f) {
            c.drawText(s, x, base, paint);
        } else if (intro < 1) {
            float t = clamp(intro * 1.7f - entering++ * 0.14f);
            paint.setAlpha((int) (255 * clamp(t * 2)));
            put(c, s, x, base + (1 - spring(t)) * size * 0.4f);
            paint.setAlpha(255);
        } else {
            put(c, s, x, base);
        }
    }
}
