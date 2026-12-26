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
            "Year gone", "Day gone", "Week number", "Weekend", "Free space"};
    static final int CLOCK = 0, DATE = 1, BATTERY = 2, ALARM = 3, COUNTDOWN = 4, CITY = 5, MOON = 6,
            FOCUS = 7, NOTE = 8, CALENDAR = 9, SLEEP = 10, FULL = 11, WATTS = 12, HEAT = 13, PHOTO = 14,
            YEAR = 15, DAY = 16, WEEK = 17, WEEKEND = 18, STORAGE = 19;
    static final String[] CALENDAR_STYLES = {"Card", "Open"};
    static final String[] PHOTO_STYLES = {"Rounded", "Circle"};
    static final String[] CLOCK_STYLES = {"Bubble", "Tall", "Flip", "Pixel", "Thin", "Analog"};
    static final int BUBBLE = 0, TALL = 1, FLIP = 2, PIXEL = 3, THIN = 4, ANALOG = 5;
    static final String[] STYLES = {"Pill", "Ring", "Block", "Text"};
    static final int PILL = 0, RING = 1, BLOCK = 2, TEXT = 3;
    static final String[] COLORS = {"Auto color", "Color 1", "Color 2", "Color 3", "Color 4"};
    static final String[] LAYOUTS = {"Classic", "Minimal", "Desk", "Bedside", "Travel"};
    static final float MIN_SCALE = 0.3f, MAX_SCALE = 3f;
    static final int MAX = 12;

    static final String[] ZONES = {
            "Pacific/Honolulu", "America/Anchorage", "America/Los_Angeles", "America/Denver",
            "America/Chicago", "America/New_York", "America/Sao_Paulo", "Europe/London", "Europe/Paris",
            "Europe/Berlin", "Africa/Cairo", "Africa/Johannesburg", "Europe/Moscow", "Asia/Dubai",
            "Asia/Karachi", "Asia/Kolkata", "Asia/Dhaka", "Asia/Bangkok", "Asia/Singapore",
            "Asia/Hong_Kong", "Asia/Tokyo", "Australia/Sydney", "Pacific/Auckland"};

    int type, style, color;
    float scale = 1;
    float x = 0.5f, y = 0.5f;   // landscape
    float px = 0.5f, py = 0.5f; // portrait
    String text = "";           // note text, or a city's time zone
    int opt;                    // this widget's own settings, three bits each; 0 is the default
    final RectF bounds = new RectF(); // where it was last drawn

    Widget(int type) {
        this.type = type;
        if (type == NOTE) text = "Hello";
        if (type == CITY) text = "Europe/London";
        if (type == FOCUS) style = RING;
    }

    /** The settings this kind of widget has: a title, then its choices, the default first. */
    static String[][] options(int type) {
        String[] label = {"Label", "Shown", "Hidden"};
        String[] time = {"Time", "Auto", "12-hour", "24-hour"};
        switch (type) {
            case CLOCK: return new String[][] {time, {"Seconds", "Auto", "Show", "Hide"}};
            case DATE: return new String[][] {{"Label", "Weekday", "Month", "Hidden"}};
            case CITY: return new String[][] {time, label};
            case CALENDAR: return new String[][] {{"Week starts", "Monday", "Sunday"}};
            case HEAT: return new String[][] {{"Unit", "\u00B0C", "\u00B0F"}, label};
            case YEAR:
            case DAY: return new String[][] {{"Count", "Passed", "Left"}, label};
            case STORAGE: return new String[][] {{"Count", "Free", "Used"}, label};
            case MOON: return new String[][] {{"Value", "Percent", "Phase"}, label};
            case NOTE:
            case PHOTO: return new String[0][];
            default: return new String[][] {label};
        }
    }

    int option(int i) {
        return opt >> i * 3 & 7;
    }

    void setOption(int i, int choice) {
        opt = opt & ~(7 << i * 3) | choice << i * 3;
    }

    String[] styles() {
        return type == CLOCK ? CLOCK_STYLES : type == CALENDAR ? CALENDAR_STYLES
                : type == PHOTO ? PHOTO_STYLES : STYLES;
    }

    /** A new widget of this type, looking its best. */
    static Widget fresh(int type) {
        Widget w = new Widget(type);
        if (type == DATE || type == CITY || type == COUNTDOWN || type == SLEEP || type == FULL
                || type == WEEK || type == WEEKEND) w.style = BLOCK;
        if (type == BATTERY || type == MOON || type == WATTS || type == HEAT
                || type == YEAR || type == DAY || type == STORAGE) w.style = RING;
        if (type == CALENDAR || type == PHOTO) w.scale = 1.4f;
        return w;
    }

    void resize(float factor) {
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale * factor));
    }

    private static Widget at(int type, int style, float scale, float x, float y, float px, float py) {
        Widget w = new Widget(type);
        w.style = style;
        w.scale = scale;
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
                l.add(at(ALARM, BLOCK, .9f, .35f, .83f, .3f, .82f));
                l.add(at(MOON, RING, 1.1f, .65f, .83f, .7f, .82f));
                break;
            case 4: // Travel
                l.add(at(CLOCK, FLIP, .7f, .5f, .38f, .5f, .35f));
                l.add(at(CITY, BLOCK, 1.15f, .32f, .8f, .28f, .78f));
                Widget tokyo = at(CITY, BLOCK, 1.15f, .68f, .8f, .72f, .78f);
                tokyo.text = "Asia/Tokyo";
                l.add(tokyo);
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
                        .put("px", w.px).put("py", w.py));
            }
        } catch (JSONException e) {
            return; // only possible for NaN, which dragging cannot produce
        }
        p.edit().putString("layout", a.toString()).apply();
    }
}
