package com.duskdial.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Renders every face to a PNG sheet on the phone itself: tools/preview.sh */
public class Preview {
    public static void main(String[] args) {
        try {
            run(args);
        } catch (Throwable t) {
            t.printStackTrace(); // otherwise app_process is killed with no message
            System.exit(1);
        }
        System.exit(0);
    }

    static void run(String[] args) throws Exception {
        // A bare app_process has no system fonts loaded, so build the two we need by hand.
        Typeface medium = load("/system/fonts/Roboto-Regular.ttf", "'wght' 500");
        Map<String, Typeface> map = new HashMap<>();
        map.put("sans-serif", medium);
        Typeface.class.getMethod("setSystemFontMap", Map.class, List.class)
                .invoke(null, map, new ArrayList<String>());
        Typeface round = load("assets/round.ttf", "'wght' 700, 'wdth' 100");
        Face face = new Face(round, medium);
        scenes(face, args[0]);
        layouts(face, args[0]);
        widgets(face, args[0]);
        dreamPreview(face, args[0]);
        Settings.render(face, args[0]);
    }

    // Reflection: these font classes are newer than Termux's android.jar.
    static Typeface load(String path, String variation) throws Exception {
        Class<?> fontBuilder = Class.forName("android.graphics.fonts.Font$Builder");
        Object font = fontBuilder.getConstructor(File.class).newInstance(new File(path));
        fontBuilder.getMethod("setFontVariationSettings", String.class).invoke(font, variation);
        Class<?> fontClass = Class.forName("android.graphics.fonts.Font");
        Class<?> familyBuilder = Class.forName("android.graphics.fonts.FontFamily$Builder");
        Object family = familyBuilder.getConstructor(fontClass)
                .newInstance(fontBuilder.getMethod("build").invoke(font));
        family = familyBuilder.getMethod("build").invoke(family);
        Object families = Array.newInstance(family.getClass(), 1);
        Array.set(families, 0, family);
        java.lang.reflect.Method create = Typeface.class.getDeclaredMethod(
                "createFromFamilies", String.class, families.getClass());
        create.setAccessible(true);
        return (Typeface) create.invoke(null, "preview", families);
    }

    private static Face.State sample() {
        Face.State s = new Face.State();
        s.now = new GregorianCalendar(2026, 11, 24, 9, 41, 27);
        s.battery = 82;
        s.charging = true;
        s.alarm = "07:30";
        s.eventName = "Holiday";
        s.eventDays = 12;
        s.focusLength = 25 * 60_000L;
        s.focusLeft = 18 * 60_000L;
        s.freeBytes = 84_000_000_000L;
        s.totalBytes = 128_000_000_000L;
        s.motion = true;
        s.millis = 4200;
        return s;
    }

    private static void save(Bitmap b, String path) throws Exception {
        try (FileOutputStream stream = new FileOutputStream(path)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
    }

    /**
     * The picture Android shows for the screensaver; copy it to res/drawable-nodpi. The Screen saver
     * page crops it to a rounded square and lays a button over the bottom, so keep the middle.
     */
    static void dreamPreview(Face face, String dir) throws Exception {
        Face.State s = sample();
        s.scene = Scenes.PLAIN;
        s.theme = 3; // Paper: white on black
        s.motion = false; // flat digits, no shading
        s.widgets = Widget.layout(1); // just the clock
        Widget clock = s.widgets.get(0);
        clock.style = Widget.BUBBLE;
        clock.scale = 0.95f;
        clock.y = 0.42f; // a little high, clear of the button
        // A pixel wider than tall, so the time is drawn on one line.
        Bitmap b = Bitmap.createBitmap(801, 800, Bitmap.Config.ARGB_8888);
        face.draw(new Canvas(b), 801, 800, s);
        save(b, dir + "/dream_preview.png");
    }

    /** Every screensaver behind the default widgets. */
    static void scenes(Face face, String dir) throws Exception {
        int w = 640, h = 288, gap = 8, rows = (Scenes.NAMES.length + 1) / 2;
        Bitmap out = Bitmap.createBitmap(2 * (w + gap), rows * (h + gap), Bitmap.Config.ARGB_8888);
        Canvas all = new Canvas(out);
        all.drawColor(0xFF777777);
        for (int i = 0; i < Scenes.NAMES.length; i++) {
            Face.State s = sample();
            s.scene = i;
            s.theme = new int[] {0, 1, 2, 6, 8, 9}[i % 6];
            s.art = Scenes.clockless(i);
            if (!s.art) s.widgets = Widget.layout(0);
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            face.draw(new Canvas(b), w, h, s);
            all.drawBitmap(b, i % 2 * (w + gap), i / 2 * (h + gap), null);
        }
        save(out, dir + "/scenes.png");
    }

    /** Each layout landscape and portrait, then each clock style, then power saver and night. */
    static void layouts(Face face, String dir) throws Exception {
        int rows = Widget.LAYOUTS.length + Widget.CLOCK_STYLES.length + 2;
        Bitmap out = Bitmap.createBitmap(960 + 8 + 243, rows * 440, Bitmap.Config.ARGB_8888);
        Canvas all = new Canvas(out);
        all.drawColor(0xFF777777);
        for (int i = 0; i < rows; i++) {
            Face.State s = sample();
            s.theme = 1 + i % 4;
            int style = i - Widget.LAYOUTS.length;
            if (style < 0) {
                s.widgets = Widget.layout(i);
            } else if (style < Widget.CLOCK_STYLES.length) {
                s.widgets = Widget.layout(1);
                s.widgets.get(0).style = style;
                s.seconds = style == Widget.ANALOG || style == Widget.FLIP || style == Widget.RINGS;
            } else {
                s.widgets = Widget.layout(0);
                s.eco = style == Widget.CLOCK_STYLES.length;
                s.night = !s.eco;
            }
            Bitmap wide = Bitmap.createBitmap(960, 432, Bitmap.Config.ARGB_8888);
            face.draw(new Canvas(wide), 960, 432, s);
            all.drawBitmap(wide, 0, i * 440, null);
            Bitmap tall = Bitmap.createBitmap(243, 432, Bitmap.Config.ARGB_8888);
            face.draw(new Canvas(tall), 243, 432, s);
            all.drawBitmap(tall, 968, i * 440, null);
        }
        save(out, dir + "/layouts.png");
    }

    /** Every widget type and style; then the same in edit mode. */
    static void widgets(Face face, String dir) throws Exception {
        Bitmap out = Bitmap.createBitmap(960, 1080, Bitmap.Config.ARGB_8888);
        Canvas all = new Canvas(out);
        for (int shot = 0; shot < 2; shot++) {
            Face.State s = sample();
            s.theme = 1;
            for (int type = 1; type < Widget.TYPES.length; type++) {
                Widget w = new Widget(type);
                w.style = (type + shot) % Widget.STYLES.length;
                w.color = type % 5;
                w.scale = w.pscale = 0.75f;
                w.style %= w.styles().length;
                w.x = 0.08f + 0.14f * ((type - 1) % 7);
                w.y = 0.13f + 0.25f * ((type - 1) / 7);
                s.widgets.add(w);
            }
            if (shot == 1) {
                s.editing = true;
                s.selected = s.widgets.get(1);
                s.guideX = 480;
            }
            Bitmap b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
            face.draw(new Canvas(b), 960, 540, s);
            all.drawBitmap(b, 0, shot * 540, null);
        }
        save(out, dir + "/widgets.png");
    }
}
