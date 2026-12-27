package com.duskdial.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** Lays out the real settings screen off-screen, so crashes and layout bugs show up without installing. */
final class Settings {
    static SharedPreferences memory() {
        return memory(new HashMap<String, Object>());
    }

    /** Read-only preferences: every getter returns the stored value or the default. */
    private static SharedPreferences memory(final Map<String, Object> values) {
        return (SharedPreferences) Proxy.newProxyInstance(
                Settings.class.getClassLoader(), new Class<?>[] {SharedPreferences.class},
                (p, m, a) -> {
                    if (m.getName().equals("contains")) return values.containsKey(a[0]);
                    return values.containsKey(a[0]) ? values.get(a[0]) : a[1];
                });
    }

    private static void panel(Sheet sheet, String path) throws Exception {
        View v = sheet.panel;
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, 1080, v.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(1080, v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(path)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    static void render(Face face, String dir) throws Exception {
        Looper.prepareMainLooper();
        // Normally set up by zygote; views need it on recent Android.
        try {
            Class<?> shared = Class.forName("com.android.internal.os.ApplicationSharedMemory");
            shared.getMethod("setInstance", shared).invoke(null, shared.getMethod("create").invoke(null));
        } catch (ClassNotFoundException ignored) { }
        // No window manager for a bare process: stand in one that answers "no" to everything.
        Class<?> iwm = Class.forName("android.view.IWindowManager");
        java.lang.reflect.Field service = Class.forName("android.view.WindowManagerGlobal")
                .getDeclaredField("sWindowManagerService");
        service.setAccessible(true);
        service.set(null, Proxy.newProxyInstance(iwm.getClassLoader(), new Class<?>[] {iwm},
                (p, m, a) -> {
                    Class<?> type = m.getReturnType();
                    if (type == boolean.class) return false;
                    if (type == int.class) return 0;
                    if (type == float.class) return 1f;
                    return null;
                }));
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object main = thread.getMethod("systemMain").invoke(null);
        Context system = (Context) thread.getMethod("getSystemContext").invoke(main);
        Context themed = new ContextThemeWrapper(new ContextWrapper(system) {
            @Override public Object getSystemService(String name) {
                // Autofill talks to system providers this process may not use.
                return name.equals("autofill") ? null : super.getSystemService(name);
            }
            @Override public File getFilesDir() {
                return new File("/nonexistent");
            }
        }, android.R.style.Theme_Material_NoActionBar);

        final Map<String, Object> values = new HashMap<>();
        values.put("h24", true); // the phone's setting is not readable from this process
        SharedPreferences prefs = memory(values);

        Ui.brand = Preview.load("assets/round.ttf", "'wght' 500, 'wdth' 100");
        SettingsScreen screen = new SettingsScreen(themed, prefs, face, new SettingsScreen.Actions() {
            @Override public void open() { }
            @Override public void setScreensaver() { }
            @Override public void choosePhoto() { }
            @Override public void addFont() { }
            @Override public void chargeChanged() { }
            @Override public void editWidgets() { }
            @Override public void addWidget(int type) { }
            @Override public void restyle() { }
            @Override public boolean floating() { return false; }
            @Override public void toggleFloating() { }
            @Override public String version() { return "0.8"; }
            @Override public boolean updatable() { return true; }
            public boolean allowed(boolean installs) { return installs; }
            public void openPermission(boolean installs) { }
            @Override public void checkUpdate() { }
        });
        int w = 1080, h = 2900;
        screen.root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        screen.root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        screen.root.draw(new Canvas(b));
        String[] names = {"Never", "On a schedule", "When the room is dark"};
        panel(Sheet.listSheet(themed, "Dim the clock", names, 1, i -> { }), dir + "/sheet-list.png");
        panel(Sheet.dateSheet(themed, java.time.LocalDate.of(2026, 12, 31), d -> { }),
                dir + "/sheet-date.png");
        // The editing sidebar: beside the clock for one kind of widget, then below it for another.
        int[] kinds = {Widget.CLOCK, Widget.DATE, -1, Widget.CLOCK, Widget.DATE, Widget.CLOCK, Widget.CLOCK};
        int[] pages = {0, 0, 0, 1, 2, 3, 4};
        for (int i = 0; i < kinds.length; i++) {
            boolean side = i != 1;
            java.util.List<Widget> all = Widget.layout(0);
            Widget chosen = kinds[i] < 0 ? null : Widget.fresh(kinds[i]);
            EditBar.page = pages[i];
            android.widget.LinearLayout bar = new android.widget.LinearLayout(themed);
            bar.setOrientation(android.widget.LinearLayout.VERTICAL);
            bar.setBackgroundColor(0xFF141419);
            int pad = Ui.dp(themed, 10);
            bar.setPadding(pad, pad, pad, pad);
            EditBar.fill(bar, all, chosen, Face.THEMES[1], true, false, side, null);
            int across = side ? Ui.dp(themed, 290) : 1080, down = 1080;
            bar.measure(View.MeasureSpec.makeMeasureSpec(across, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(down, View.MeasureSpec.EXACTLY));
            bar.layout(0, 0, across, down);
            Bitmap shot = Bitmap.createBitmap(across, down, Bitmap.Config.ARGB_8888);
            bar.draw(new Canvas(shot));
            try (FileOutputStream out = new FileOutputStream(dir + "/edit" + i + ".png")) {
                shot.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
        for (int tab = 0; tab < 4; tab++) {
            screen.show(tab);
            screen.root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            screen.root.layout(0, 0, w, h);
            b.eraseColor(0);
            screen.root.draw(new Canvas(b));
            try (FileOutputStream out = new FileOutputStream(dir + "/settings" + tab + ".png")) {
                b.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
    }
}
