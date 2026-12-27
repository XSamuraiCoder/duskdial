package com.duskdial.app;

import android.content.SharedPreferences;
import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything on screen, the clock included, is one of these: placed freely, resized and restyled.
 * Positions are fractions of the screen, kept separately for landscape and portrait.
 */
final class Widget {
    static final String[] TYPES = {"Clock", "Date", "Battery", "Next alarm", "Countdown", "City time",
            "Moon", "Focus timer", "Note", "Calendar", "Sleep left", "Full in", "Charge power",
            "Battery heat", "Photo",
            "Year gone", "Day gone", "Week number", "Weekend", "Free space", "Big date", "Week strip",
            "City dial", "Year in dots", "Month gone", "Greeting", "Battery bar", "World clocks", "New year",
            "Agenda", "Music", "Quote", "Stopwatch",
            "Weather", "From another app"};
    static final int CLOCK = 0, DATE = 1, BATTERY = 2, ALARM = 3, COUNTDOWN = 4, CITY = 5, MOON = 6,
            FOCUS = 7, NOTE = 8, CALENDAR = 9, SLEEP = 10, FULL = 11, WATTS = 12, HEAT = 13, PHOTO = 14,
            YEAR = 15, DAY = 16, WEEK = 17, WEEKEND = 18, STORAGE = 19,
            BIG_DATE = 20, STRIP = 21, DIAL = 22, DOTS = 23, MONTH = 24, GREETING = 25, BAR = 26,
            WORLD = 27, NEW_YEAR = 28, AGENDA = 29, MUSIC = 30, QUOTE = 31, STOPWATCH = 32,
            WEATHER = 33, APP = 34;
    static final String[] CALENDAR_STYLES = {"Card", "Open"};
    static final String[] PHOTO_STYLES = {"Rounded", "Circle"};
    static final String[] CLOCK_STYLES = {"Bubble", "Tall", "Flip", "Pixel", "Thin", "Analog",
            "Float", "Solar", "Rings", "Words", "Dots", "LCD", "Neon", "Roman"};
    static final int BUBBLE = 0, TALL = 1, FLIP = 2, PIXEL = 3, THIN = 4, ANALOG = 5, FLOAT = 6,
            SOLAR = 7, RINGS = 8, WORDS = 9, MATRIX = 10, LCD = 11, NEON = 12, ROMAN = 13;
    static final String[] STYLES = {"Pill", "Ring", "Block", "Text"};
    static final int PILL = 0, RING = 1, BLOCK = 2, TEXT = 3;
    static final String[] COLORS = {"Auto color", "Color 1", "Color 2", "Color 3", "Color 4"};
    static final String[] LAYOUTS = {"Classic", "Minimal", "Desk", "Bedside", "Travel",
            "Float", "World", "Dashboard"};
    static final float MIN_SCALE = 0.3f, MAX_SCALE = 3f;
    static final int MAX = 20;

    static final String[] ZONES = {
            "Pacific/Honolulu", "America/Anchorage", "America/Los_Angeles", "America/Denver",
            "America/Chicago", "America/New_York", "America/Sao_Paulo", "Europe/London", "Europe/Paris",
            "Europe/Berlin", "Africa/Cairo", "Africa/Johannesburg", "Europe/Moscow", "Asia/Dubai",
            "Asia/Karachi", "Asia/Kolkata", "Asia/Dhaka", "Asia/Bangkok", "Asia/Singapore",
            "Asia/Hong_Kong", "Asia/Tokyo", "Australia/Sydney", "Pacific/Auckland"};

    int type, style, color;
    float scale = 1, pscale = 1; // landscape, portrait
    float x = 0.5f, y = 0.5f;   // landscape
    float px = 0.5f, py = 0.5f; // portrait
    String text = "";           // note text, or a city's time zone
    int opt;                    // this widget's own settings, three bits each; 0 is the default
    int look;                   // settings every widget has; see FONT and the rest
    int tint;                   // a colour of its own, or 0 for the theme's
    float turn, pturn;          // degrees: landscape, portrait
    float opacity = 1;
    String face = "";           // a font the user added, which goes before the FONT chosen in `look`
    final RectF bounds = new RectF(); // where it was last drawn

    Widget(int type) {
        this.type = type;
        if (type == NOTE) text = "Hello";
        if (type == CITY) text = "Europe/London";
        if (type == DIAL) text = "Asia/Tokyo";
        if (type == WORLD) text = "America/New_York|Europe/London|Asia/Tokyo";
        if (type == FOCUS) style = RING;
    }

    // The clock's settings, by their place in the list below.
    static final int VARIANT = 5, LAYOUT = 6, SPACING = 7, INKS = 8, DAY_LINE = 9, WEIGHT = 10, WIDTH = 11,
            EFFECT = 12, AM_PM = 13, SMALL_SECONDS = 14;

    /** Versions of each clock style, in the order of CLOCK_STYLES. */
    private static final String[][] VARIANTS = {
            {"Variant", "Level", "Wavy", "Big hours"},
            {"Variant", "Upright", "Slanted", "Short"},
            {"Variant", "Two cards", "Four cards", "No cards", "Light cards"},
            {"Variant", "Squares", "Dots", "Solid", "Hollow"},
            {"Variant", "Upright", "Slanted"},
            {"Variant", "Marks", "Numbers", "Dots", "Bare", "Station"},
            {"Variant", "Clear", "Solid", "Faint"},
            {"Variant", "Horizon", "Only sun", "Day so far"},
            {"Variant", "Thick", "Thin", "Dashes"},
            {"Variant", "small", "First", "CAPITALS", "At left"},
            {"Variant", "Round", "Square", "Only lit"},
            {"Variant", "All bars", "Only lit", "Upright", "Thick"},
            {"Variant", "Colored", "Filled", "White"},
            {"Variant", "All twelve", "Quarters", "Turned"}};

    /** As below, with the names that go with this widget's style. */
    String[][] options() {
        String[][] all = options(type);
        if (type == CLOCK) all[VARIANT] = VARIANTS[style % VARIANTS.length];
        return all;
    }

    /** The settings this kind of widget has: a title, then its choices, the default first. */
    static String[][] options(int type) {
        String[] label = {"Label", "Shown", "Hidden"};
        String[] time = {"Time", "Auto", "12-hour", "24-hour"};
        switch (type) {
            case CLOCK: return new String[][] {time, {"Seconds", "Auto", "Show", "Hide"},
                    {"Hour", "09:41", "9:41"}, {"Colon", "Still", "Breathing", "Blinking", "Hidden"},
                    {"Digits", "Tilted", "Straight"}, VARIANTS[0],
                    {"Layout", "Auto", "One line", "Stacked"}, {"Spacing", "Normal", "Tight", "Wide", "Widest"},
                    {"Colors", "Each digit", "By pair", "One", "Reversed", "Rainbow", "Shades"},
                    {"Date", "None", "Below", "Above"},
                    {"Weight", "Auto", "Light", "Regular", "Medium", "Bold"}, {"Width", "Auto", "Narrow", "Wide"},
                    {"Effect", "None", "Shadow", "Glow", "Outline", "Two-tone"},
                    {"AM or PM", "Hidden", "Shown"}, {"Seconds size", "Normal", "Small"}};
            case DATE: return new String[][] {{"Label", "Weekday", "Month", "Hidden"}};
            case CITY: return new String[][] {time, label};
            case CALENDAR: return new String[][] {{"Week starts", "Monday", "Sunday"}};
            case HEAT: return new String[][] {{"Unit", "\u00B0C", "\u00B0F"}, label};
            case YEAR:
            case DAY: return new String[][] {{"Count", "Passed", "Left"}, label};
            case STORAGE: return new String[][] {{"Count", "Free", "Used"}, label};
            case MOON: return new String[][] {{"Value", "Percent", "Phase"}, label};
            case WORLD: return new String[][] {time};
            case STRIP: return new String[][] {{"Week starts", "Monday", "Sunday"}};
            case AGENDA: return new String[][] {{"When locked", "Times only", "Titles too"}, time};
            case QUOTE: return new String[][] {{"A new one", "Daily", "Hourly"}};
            case WEATHER: return new String[][] {{"Unit", "\u00B0C", "\u00B0F"},
                    {"Label", "Weather", "City", "High, low", "Hidden"}};
            case APP: return new String[][] {{"Shape", "Its own", "Wide", "Square", "Tall"},
                    {"When locked", "Hidden", "Shown"}};
            case MUSIC:
            case BIG_DATE:
            case DIAL:
            case DOTS:
            case BAR:
            case NOTE:
            case PHOTO: return new String[0][];
            default: return new String[][] {label};
        }
    }

    /** Whether a setting does anything in the style this widget has now. */
    boolean applies(int i) {
        if (type != CLOCK) return true;
        int now = style % CLOCK_STYLES.length;
        switch (i) {
            case 0:
            case 2: return now != ANALOG && now != ROMAN && now != WORDS;
            case 1: return now != SOLAR && now != WORDS;
            case 3: return now == BUBBLE || now == TALL || now == PIXEL || now == THIN
                    || now == MATRIX || now == LCD || now == NEON;
            case 4: return now == BUBBLE;
            case VARIANT:
            case INKS:
            case DAY_LINE: return true;
            case LAYOUT: return now <= THIN || now == FLOAT || now >= MATRIX && now <= NEON;
            case SPACING: return now == BUBBLE || now == TALL || now == THIN || now == FLOAT || now == LCD || now == NEON;
            case WEIGHT: return hasFont();
            case WIDTH: // only the app's own font comes in widths
                return hasFont() && face.isEmpty() && (look(FONT) == 1 || look(FONT) == 0
                        && (now == BUBBLE || now == FLIP || now == FLOAT || now == WORDS || now == NEON));
            case EFFECT: return now <= THIN && now != PIXEL || now == FLOAT || now == WORDS;
            case AM_PM: return option(0) != 2 && now != ANALOG && now != ROMAN;
            case SMALL_SECONDS: return option(1) != 2 && applies(LAYOUT) && now != FLIP && now != FLOAT;
            default: return true;
        }
    }

    // Settings every widget has, kept in `look`, three bits each like `opt`.
    static final int FONT = 0, FILL = 1, ENTER = 2, CHANGE = 3, SHOW = 4;
    static final String[] SHOWS = {"Always", "Landscape", "Portrait"};
    static final String[] FONTS = {"Auto", "Rounded", "Plain", "Light", "Narrow", "Serif", "Mono"};
    static final String[] FILLS = {"Soft", "None", "Solid"};
    /** How a widget arrives, and how a clock changes its minute. Auto follows the app's setting. */
    static final int AUTO = 0, NONE = 1, FADE = 2, SLIDE = 3, ZOOM = 4, OWN = 5, SPRING = 6,
            GLIDE = 7;
    static final String[] MOVES = {"Auto", "None", "Fade", "Slide", "Zoom", "Full", "Spring", "Glide"};

    int look(int i) {
        return look >> i * 3 & 7;
    }

    void setLook(int i, int choice) {
        look = look & ~(7 << i * 3) | choice << i * 3;
    }

    /** Drawn in a way of its own, rather than as a pill, ring, block or text. */
    boolean special() {
        return type == CALENDAR || type == BIG_DATE || type == STRIP || type == DIAL || type == DOTS
                || type == BAR || type == WORLD || type == AGENDA || type == MUSIC || type == QUOTE
                || type == APP;
    }

    /** Left out when the phone is held the other way. */
    boolean shown(boolean wide) {
        return look(SHOW) == 0 || look(SHOW) == (wide ? 1 : 2);
    }

    // Place, size and turn are kept separately for each way of holding the phone.
    float size(boolean wide) {
        return wide ? scale : pscale;
    }

    void setSize(boolean wide, float to) {
        to = Math.max(MIN_SCALE, Math.min(MAX_SCALE, to));
        if (wide) scale = to;
        else pscale = to;
    }

    float turn(boolean wide) {
        return wide ? turn : pturn;
    }

    void setTurn(boolean wide, float to) {
        if (wide) turn = to;
        else pturn = to;
    }

    /** Makes the other way of holding the phone match this one. */
    void matchOther(boolean wide) {
        if (wide) {
            px = x;
            py = y;
            pscale = scale;
            pturn = turn;
        } else {
            x = px;
            y = py;
            scale = pscale;
            turn = pturn;
        }
    }

    boolean hasFont() {
        return type == CLOCK ? style != PIXEL && style != ANALOG && style != MATRIX && style != LCD : type != PHOTO && type != APP;
    }

    boolean hasFill() {
        return type != CLOCK && !special() && type != PHOTO && (style == PILL || style == BLOCK);
    }

    Widget copy() {
        Widget w = at(type, style, scale, x, y, px, py);
        w.color = color;
        w.tint = tint;
        w.text = text;
        w.opt = opt;
        w.look = look;
        w.turn = turn;
        w.pturn = pturn;
        w.pscale = pscale;
        w.opacity = opacity;
        w.face = face;
        return w;
    }

    int option(int i) {
        // `opt` holds ten; the clock has more, which go in the free half of `look`.
        return i < 10 ? opt >> i * 3 & 7 : look >> (i - 5) * 3 & 7;
    }

    void setOption(int i, int choice) {
        if (i < 10) opt = opt & ~(7 << i * 3) | choice << i * 3;
        else look = look & ~(7 << (i - 5) * 3) | choice << (i - 5) * 3;
    }

    String[] styles() {
        return type == CLOCK ? CLOCK_STYLES : special() ? CALENDAR_STYLES
                : type == PHOTO ? PHOTO_STYLES : STYLES;
    }

    /** A new widget of this type, looking its best. */
    static Widget fresh(int type) {
        Widget w = new Widget(type);
        if (type == DATE || type == CITY || type == COUNTDOWN || type == SLEEP || type == FULL
                || type == WEEK || type == WEEKEND) w.style = BLOCK;
        if (type == BATTERY || type == MOON || type == WATTS || type == HEAT
                || type == YEAR || type == DAY || type == STORAGE || type == MONTH
                || type == NEW_YEAR) w.style = RING;
        if (type == GREETING || type == STOPWATCH) w.style = TEXT;
        if (type == WEATHER) w.style = BLOCK;
        if (type == APP) w.style = 1; // it brings its own background
        if (type == CALENDAR || type == PHOTO) w.scale = w.pscale = 1.4f;
        return w;
    }

    void resize(boolean wide, float factor) {
        setSize(wide, size(wide) * factor);
    }

    private static Widget at(int type, int style, float scale, float x, float y, float px, float py) {
        Widget w = new Widget(type);
        w.style = style;
        w.scale = w.pscale = scale;
        w.x = x;
        w.y = y;
        w.px = px;
        w.py = py;
        return w;
    }

    static List<Widget> layout(int index) {
        List<Widget> l = new ArrayList<>();
        switch (index) {
            case 1: // Minimal
                l.add(at(CLOCK, THIN, 1, .5f, .5f, .5f, .5f));
                break;
            case 2: // Desk
                l.add(at(CLOCK, TALL, .55f, .3f, .46f, .5f, .28f));
                l.add(at(FOCUS, RING, 1.9f, .77f, .46f, .5f, .67f));
                l.add(at(DATE, PILL, 1.1f, .3f, .86f, .5f, .92f));
                l.add(at(BATTERY, PILL, 1, .83f, .08f, .76f, .05f));
                break;
            case 3: // Bedside
                l.add(at(CLOCK, BUBBLE, .72f, .5f, .37f, .5f, .4f));
                l.add(at(ALARM, BLOCK, .9f, .35f, .8f, .3f, .82f));
                l.add(at(MOON, RING, 1.1f, .65f, .8f, .7f, .82f));
                break;
            case 4: // Travel
                l.add(at(CLOCK, FLIP, .7f, .5f, .38f, .5f, .35f));
                l.add(at(CITY, BLOCK, 1, .32f, .8f, .28f, .78f));
                Widget tokyo = at(CITY, BLOCK, 1, .68f, .8f, .72f, .78f);
                tokyo.text = "Asia/Tokyo";
                l.add(tokyo);
                break;
            case 5: // Float
                l.add(at(CLOCK, FLOAT, 1, .5f, .44f, .5f, .45f));
                l.add(at(STRIP, 1, 1, .5f, .89f, .5f, .88f));
                break;
            case 6: // World
                l.add(at(CLOCK, SOLAR, 1, .27f, .5f, .5f, .3f));
                l.add(at(WORLD, 0, 1.6f, .72f, .5f, .5f, .74f));
                break;
            case 7: // Dashboard
                l.add(at(CLOCK, TALL, .5f, .29f, .27f, .5f, .2f));
                l.add(at(BIG_DATE, 0, 1.1f, .16f, .74f, .27f, .49f));
                l.add(at(DIAL, 0, 1.2f, .41f, .74f, .73f, .49f));
                l.add(at(CALENDAR, 0, 2, .78f, .5f, .5f, .79f));
                break;
            default: // Classic
                l.add(at(CLOCK, BUBBLE, 1, .5f, .5f, .5f, .48f));
                l.add(at(ALARM, PILL, 1, .17f, .08f, .24f, .05f));
                l.add(at(BATTERY, PILL, 1, .83f, .08f, .76f, .05f));
                l.add(at(DATE, PILL, 1.1f, .5f, .9f, .5f, .91f));
        }
        return l;
    }

    static List<Widget> load(SharedPreferences p) {
        String json = p.getString("layout", null);
        if (json == null) return layout(0);
        List<Widget> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length() && i < MAX; i++) {
                JSONObject o = a.getJSONObject(i);
                Widget w = at(o.getInt("type"), o.getInt("style"), (float) o.getDouble("scale"),
                        (float) o.getDouble("x"), (float) o.getDouble("y"), (float) o.getDouble("px"),
                        (float) o.getDouble("py"));
                w.color = o.getInt("color");
                w.text = o.optString("text", "");
                w.opt = o.optInt("opt", 0);
                w.look = o.optInt("look", 0);
                w.tint = o.optInt("tint", 0);
                w.face = o.optString("face", "");
                w.turn = (float) o.optDouble("turn", 0);
                // Up to 1.5.0 one size served both ways.
                w.pscale = (float) o.optDouble("pscale", w.scale);
                w.pturn = (float) o.optDouble("pturn", w.turn);
                w.opacity = (float) o.optDouble("opacity", 1);
                list.add(w);
            }
        } catch (JSONException e) {
            return layout(0); // unreadable: start over
        }
        return list;
    }

    static void save(SharedPreferences p, List<Widget> list) {
        JSONArray a = new JSONArray();
        try {
            for (Widget w : list) {
                a.put(new JSONObject().put("type", w.type).put("style", w.style).put("scale", w.scale)
                        .put("color", w.color).put("opt", w.opt).put("text", w.text).put("x", w.x).put("y", w.y)
                        .put("px", w.px).put("py", w.py).put("look", w.look).put("tint", w.tint).put("face", w.face)
                        .put("turn", w.turn).put("opacity", w.opacity)
                        .put("pscale", w.pscale).put("pturn", w.pturn));
            }
        } catch (JSONException e) {
            return; // only possible for NaN, which dragging cannot produce
        }
        p.edit().putString("layout", a.toString()).apply();
    }
}
