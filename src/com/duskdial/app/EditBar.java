package com.duskdial.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Arrays;
import java.util.function.IntConsumer;

/** The sidebar for arranging widgets: the widgets on screen, or everything about the chosen one. */
final class EditBar {
    interface Actions {
        void select(Widget widget);
        /** The widget was changed; `done` is false while a slider is still moving. */
        void changed(boolean done);
        /** Show its entrance. */
        void replay();
        /** Another page of settings was opened. */
        void page();
        /** One of this widget's own buttons, by its name. */
        void action(String name);
        void addFont();
        void front();
        void back();
        void copy();
        void match();
        void nudge(int right, int down);
        void center(boolean across);
        void remove();
        void undo();
        void add();
        void layouts();
        void done();
    }

    /** Buttons for things only one kind of widget can do. */
    private static String[] buttons(int type) {
        switch (type) {
            case Widget.NOTE: return new String[] {"Edit text"};
            case Widget.DIAL:
            case Widget.CITY: return new String[] {"Change city"};
            case Widget.WORLD: return new String[] {"First city", "Second city", "Third city"};
            case Widget.COUNTDOWN: return new String[] {"Change event"};
            case Widget.ALARM:
            case Widget.SLEEP: return new String[] {"Open alarms"};
            case Widget.AGENDA: return new String[] {"Allow calendar"};
            case Widget.MUSIC: return new String[] {"Allow music"};
            case Widget.STOPWATCH: return new String[] {"Clear"};
            case Widget.WEATHER: return new String[] {"Choose city"};
            case Widget.APP: return new String[] {"Choose widget"};
            case Widget.PHOTO: return new String[] {"Choose photos"};
            case Widget.FOCUS:
                return new String[] {"Focus length", "Short break", "Long break", "Skip", "Reset"};
            default: return new String[0];
        }
    }

    private static final int STEPS = 200;
    private static final String[] PAGES = {"Style", "Color", "Motion", "Place", "Time"};
    private static final int TIME = 4; // only clocks have it, after Style
    static int page; // stays put from one widget to the next

    /** Fills `bar`; `tall` puts the bottom buttons in two rows, for a narrow sidebar. */
    static void fill(LinearLayout bar, java.util.List<Widget> widgets, Widget widget, Face.Theme theme,
            boolean canAdd, boolean canUndo, boolean tall, Actions actions) {
        Context c = bar.getContext();
        // Keep the place in the list when the same thing is rebuilt.
        View old = bar.findViewWithTag("scroll");
        if (widget != null && widget.type != Widget.CLOCK && page == TIME) page = 0;
        Integer showing = widget == null ? -1 : widget.type * PAGES.length + page;
        int scrolled = old != null && showing.equals(bar.getTag()) ? old.getScrollY() : 0;
        bar.removeAllViews();
        int gap = Ui.dp(c, 3);

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(c, widget == null ? "Widgets" : Widget.TYPES[widget.type], 18, Ui.TEXT);
        name.setPadding(gap * 3, 0, 0, 0);
        name.setMaxLines(1);
        head.addView(name, new LinearLayout.LayoutParams(0, Ui.dp(c, 50), 1));
        name.setGravity(Gravity.CENTER_VERTICAL);
        if (widget != null) {
            TextView all = chip(c, "All", false, v -> actions.select(null));
            all.setPadding(Ui.dp(c, 18), 0, Ui.dp(c, 18), 0);
            head.addView(all, wrap(c));
        }
        bar.addView(head, new LinearLayout.LayoutParams(-1, -2));
        if (widget != null) {
            LinearLayout tabs = new LinearLayout(c);
            for (int i : widget.type == Widget.CLOCK ? new int[] {0, TIME, 1, 2, 3} : new int[] {0, 1, 2, 3}) {
                final int index = i;
                TextView tab = Ui.text(c, PAGES[i], widget.type == Widget.CLOCK ? 13 : 14, i == page ? Ui.ACCENT : Ui.DIM);
                tab.setGravity(Gravity.CENTER);
                tab.setSelected(i == page);
                tab.setFocusable(true);
                Ui.press(tab, i == page ? 0xFF2A2A2E : 0, Ui.dp(c, 12));
                tab.setOnClickListener(v -> {
                    page = index;
                    actions.page();
                });
                tabs.addView(tab, new LinearLayout.LayoutParams(0, Ui.dp(c, 42), 1));
            }
            bar.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        }

        LinearLayout content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        if (widget == null) {
            content.addView(caption(c, "Tap one here or on the screen. Drag to move, pinch to resize."));
            for (Widget each : widgets) {
                TextView row = chip(c, Widget.TYPES[each.type], false, v -> actions.select(each));
                content.addView(row, full(c));
            }
        } else {
            switch (page) {
                case 0: style(content, widget, actions); break;
                case TIME: time(content, widget, actions); break;
                case 1: color(content, widget, theme, actions); break;
                case 2: motion(content, widget, actions); break;
                default: place(content, widget, canAdd, tall, actions);
            }
        }
        ScrollView scroll = new ScrollView(c);
        scroll.setTag("scroll");
        scroll.addView(content);
        bar.setTag(showing);
        bar.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (scrolled > 0) Ui.scrollWhenLaidOut(scroll, scrolled);

        TextView undo = chip(c, "Undo", false, v -> actions.undo());
        enable(undo, canUndo);
        TextView add = chip(c, "+ Add", false, v -> actions.add());
        enable(add, canAdd);
        TextView[] main = {undo, add, chip(c, "Layouts", false, v -> actions.layouts()),
                chip(c, "Done", true, v -> actions.done())};
        int across = tall ? 2 : 4;
        LinearLayout row = null;
        for (int i = 0; i < main.length; i++) {
            if (i % across == 0) {
                row = new LinearLayout(c);
                bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            row.addView(main[i], cell(c, 1));
        }
    }

    /** A caption, then buttons of which one is chosen, wrapped so that every name fits. */
    private static void choices(LinearLayout bar, String title, String[] names, int first, int chosen,
            IntConsumer pick) {
        choices(bar, title, names, first, chosen, null, pick);
    }

    /** `faces`, if given, are the fonts to write the names in; null in it for the usual one. */
    private static void choices(LinearLayout bar, String title, String[] names, int first, int chosen,
            Typeface[] faces, IntConsumer pick) {
        Context c = bar.getContext();
        bar.addView(caption(c, title));
        int count = names.length - first, across = count == 4 ? 2 : Math.min(3, count);
        LinearLayout row = null;
        for (int i = 0; i < (count + across - 1) / across * across; i++) {
            if (i % across == 0) {
                row = new LinearLayout(c);
                bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            if (i >= count) { // keeps the last row's buttons as wide as the others
                row.addView(new View(c), cell(c, 1));
                continue;
            }
            final int choice = i;
            TextView b = chip(c, names[first + i], i == chosen, v -> pick.accept(choice));
            b.setSelected(i == chosen);
            if (faces != null && faces[i] != null) b.setTypeface(faces[i]);
            row.addView(b, cell(c, 1));
        }
    }

    private static void style(LinearLayout bar, Widget widget, Actions actions) {
        Context c = bar.getContext();
        for (String button : buttons(widget.type)) {
            if (widget.type == Widget.AGENDA && Agenda.allowed(c)
                    || widget.type == Widget.MUSIC && Music.allowed(c)) continue;
            bar.addView(chip(c, button, false, v -> actions.action(button)), full(c));
        }
        choices(bar, "Style", widget.styles(), 0, widget.style % widget.styles().length, i -> {
            if (widget.type == Widget.CLOCK) widget.setOption(Widget.VARIANT, 0); // each style has its own
            widget.style = i;
            actions.changed(true);
            actions.replay();
        });
        if (widget.type == Widget.CLOCK) {
            options(bar, widget, actions, Widget.VARIANT, Widget.LAYOUT, Widget.EFFECT, 4);
        } else {
            int[] all = new int[widget.options().length];
            for (int i = 0; i < all.length; i++) all[i] = i;
            options(bar, widget, actions, all);
        }
        if (widget.hasFont()) font(bar, widget, actions);
        if (widget.type == Widget.CLOCK) options(bar, widget, actions, Widget.WEIGHT, Widget.WIDTH, Widget.SPACING);
        if (widget.hasFill()) look(bar, "Background", Widget.FILLS, Widget.FILL, widget, actions);
    }

    private static void time(LinearLayout bar, Widget widget, Actions actions) {
        options(bar, widget, actions, 0, Widget.AM_PM, 2, 3, 1, Widget.SMALL_SECONDS, Widget.DAY_LINE);
    }

    /** Those of the widget's own settings that do something in its style. */
    private static void options(LinearLayout bar, Widget widget, Actions actions, int... which) {
        String[][] options = widget.options();
        for (int index : which) {
            if (!widget.applies(index)) continue;
            choices(bar, options[index][0], options[index], 1, widget.option(index), choice -> {
                widget.setOption(index, choice);
                actions.changed(true);
            });
        }
    }

    /** The built-in fonts, then the user's, each name written in its own font. */
    private static void font(LinearLayout bar, Widget widget, Actions actions) {
        String[] own = Fonts.names(), names = Arrays.copyOf(Widget.FONTS, Widget.FONTS.length + own.length);
        int chosen = widget.look(Widget.FONT);
        Typeface[] faces = new Typeface[names.length];
        for (int i = 0; i < names.length; i++) {
            int mine = i - Widget.FONTS.length;
            if (mine >= 0) names[i] = own[mine];
            if (mine >= 0 && own[mine].equals(widget.face)) chosen = i;
            faces[i] = Face.sample(mine < 0 ? "#" + i : own[mine]);
        }
        choices(bar, "Font", names, 0, chosen, faces, i -> {
            int mine = i - Widget.FONTS.length;
            widget.face = mine < 0 ? "" : own[mine];
            widget.setLook(Widget.FONT, mine < 0 ? i : 0);
            actions.changed(true);
        });
        bar.addView(chip(bar.getContext(), "Add a font file", false, v -> actions.addFont()),
                full(bar.getContext()));
    }

    private static void look(LinearLayout bar, String title, String[] names, int index, Widget widget,
            Actions actions) {
        choices(bar, title, names, 0, widget.look(index), choice -> {
            widget.setLook(index, choice);
            actions.changed(true);
            if (index == Widget.ENTER) actions.replay();
        });
    }

    private static void color(LinearLayout bar, Widget widget, Face.Theme theme, Actions actions) {
        Context c = bar.getContext();
        if (widget.type == Widget.CLOCK) options(bar, widget, actions, Widget.INKS);
        bar.addView(caption(c, "From the theme"));
        LinearLayout colors = new LinearLayout(c);
        for (int i = 0; i < Widget.COLORS.length; i++) {
            final int color = i;
            boolean on = widget.tint == 0 && i == widget.color % Widget.COLORS.length;
            int fill = i == 0 ? theme.accent : theme.digits[(i - 1) % 4];
            TextView dot = Ui.text(c, i == 0 ? "Auto" : "", 11,
                    Color.luminance(fill) > 0.3f ? 0xFF121214 : Color.WHITE);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(fill);
            if (on) circle.setStroke(Ui.dp(c, 3), Ui.ACCENT == fill ? 0xFF8A8F98 : Ui.ACCENT);
            dot.setBackground(circle);
            dot.setContentDescription(Widget.COLORS[i]);
            dot.setSelected(on);
            dot.setOnClickListener(v -> {
                widget.color = color;
                widget.tint = 0;
                actions.changed(true);
            });
            LinearLayout holder = new LinearLayout(c);
            holder.setGravity(Gravity.CENTER);
            holder.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
            colors.addView(holder, new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1));
        }
        bar.addView(colors, new LinearLayout.LayoutParams(-1, -2));

        // Or any colour at all. The hue is kept here, as a grey would forget it.
        float[] hsv = {0, 0.6f, 1};
        if (widget.tint != 0) Color.colorToHSV(widget.tint, hsv);
        slider(bar, "Your own color", 360, Math.round(hsv[0]), (n, done) -> {
            hsv[0] = n % 360;
            if (hsv[1] < 0.05f) hsv[1] = 0.6f; // a grey has no hue to show
            widget.tint = Color.HSVToColor(hsv);
            actions.changed(done);
        }, rainbow(c));
        slider(bar, "Strength", 100, Math.round(hsv[1] * 100), (n, done) -> {
            hsv[1] = n / 100f;
            widget.tint = Color.HSVToColor(hsv);
            actions.changed(done);
        });
        slider(bar, "Lightness", 100, Math.round(hsv[2] * 100), (n, done) -> {
            hsv[2] = Math.max(0.1f, n / 100f);
            widget.tint = Color.HSVToColor(hsv);
            actions.changed(done);
        });
        slider(bar, "Opacity", 100, Math.round(widget.opacity * 100), (n, done) -> {
            widget.opacity = Math.max(0.1f, n / 100f); // never lost altogether
            actions.changed(done);
        });
    }

    private static Drawable rainbow(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {
                0xFFFF5555, 0xFFFFFF55, 0xFF55FF55, 0xFF55FFFF, 0xFF5555FF, 0xFFFF55FF, 0xFFFF5555});
        d.setCornerRadius(Ui.dp(c, 4));
        int above = Ui.dp(c, 19), side = Ui.dp(c, 16);
        return new InsetDrawable(d, side, above, side, above);
    }

    private static void motion(LinearLayout bar, Widget widget, Actions actions) {
        Context c = bar.getContext();
        look(bar, "How it appears", Widget.MOVES, Widget.ENTER, widget, actions);
        if (widget.type == Widget.CLOCK) {
            look(bar, "When the minute changes", Widget.MOVES, Widget.CHANGE, widget, actions);
        }
        bar.addView(chip(c, "Play it", false, v -> actions.replay()), full(c));
        bar.addView(caption(c, "Auto follows Settings, Look, Animation. Full is the one made for this style."));
    }

    private static void place(LinearLayout bar, Widget widget, boolean canAdd, boolean wide,
            Actions actions) {
        Context c = bar.getContext();
        String held = wide ? "landscape" : "portrait", other = wide ? "portrait" : "landscape";
        bar.addView(caption(c, "Place, size and turn here are for " + held + " only."));
        slider(bar, "Size", STEPS, progress(widget.size(wide)), (n, done) -> {
            widget.setSize(wide, scale(n));
            actions.changed(done);
        });
        // Steps of five degrees, so that straight is easy to find again.
        slider(bar, "Turn", 36, Math.round(widget.turn(wide) / 5) + 18, (n, done) -> {
            widget.setTurn(wide, (n - 18) * 5);
            actions.changed(done);
        });
        bar.addView(caption(c, "Move a little"));
        LinearLayout arrows = new LinearLayout(c);
        String[] signs = {"\u2190", "\u2191", "\u2193", "\u2192"}, words = {"Left", "Up", "Down", "Right"};
        int[][] ways = {{-1, 0}, {0, -1}, {0, 1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            final int[] way = ways[i];
            TextView b = chip(c, signs[i], false, v -> actions.nudge(way[0], way[1]));
            b.setContentDescription(words[i]);
            arrows.addView(b, cell(c, 1));
        }
        bar.addView(arrows, new LinearLayout.LayoutParams(-1, -2));
        pair(bar, chip(c, "Center across", false, v -> actions.center(true)),
                chip(c, "Center down", false, v -> actions.center(false)));
        bar.addView(chip(c, "Use in " + other + " too", false, v -> actions.match()), full(c));
        look(bar, "Show", Widget.SHOWS, Widget.SHOW, widget, actions);
        bar.addView(caption(c, "Order"));
        pair(bar, chip(c, "To front", false, v -> actions.front()),
                chip(c, "To back", false, v -> actions.back()));
        TextView copy = chip(c, "Duplicate", false, v -> actions.copy());
        enable(copy, canAdd && widget.type != Widget.APP); // each of those has only one view
        TextView remove = chip(c, "Remove", false, v -> actions.remove());
        remove.setTextColor(0xFFFF9B93);
        pair(bar, copy, remove);
    }

    private static void pair(LinearLayout bar, View a, View b) {
        LinearLayout row = new LinearLayout(bar.getContext());
        row.addView(a, cell(bar.getContext(), 1));
        row.addView(b, cell(bar.getContext(), 1));
        bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private interface Slide {
        void to(int value, boolean done);
    }

    private static void slider(LinearLayout bar, String title, int most, int now, Slide slide) {
        slider(bar, title, most, now, slide, null);
    }

    /** `track`, if given, is drawn in place of the usual line. */
    private static void slider(LinearLayout bar, String title, int most, int now, Slide slide,
            Drawable track) {
        Context c = bar.getContext();
        bar.addView(caption(c, title));
        SeekBar slider = new SeekBar(c);
        slider.setMax(most);
        slider.setProgress(now);
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        if (track != null) {
            slider.setBackground(track);
            slider.setProgressDrawable(new ColorDrawable(0));
        }
        slider.setContentDescription(title);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean held, moved;

            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                // Keys and accessibility move it without ever holding it.
                if (!fromUser) return;
                moved = true;
                slide.to(progress, !held);
            }

            @Override public void onStartTrackingTouch(SeekBar s) {
                held = true;
                moved = false;
            }

            @Override public void onStopTrackingTouch(SeekBar s) {
                held = false;
                if (moved) slide.to(s.getProgress(), true); // only touching it changes nothing
            }
        });
        bar.addView(slider, new LinearLayout.LayoutParams(-1, Ui.dp(c, 44)));
    }

    private static TextView caption(Context c, String text) {
        TextView t = Ui.text(c, text, 13, Ui.DIM);
        t.setPadding(Ui.dp(c, 9), Ui.dp(c, 10), Ui.dp(c, 9), Ui.dp(c, 2));
        return t;
    }

    private static LinearLayout.LayoutParams full(Context c) {
        LinearLayout.LayoutParams p = cell(c, 0);
        p.width = -1;
        return p;
    }

    /** The slider is even in ratios, so small sizes are as easy to set as large ones. */
    private static float scale(int progress) {
        return (float) (Widget.MIN_SCALE
                * Math.pow(Widget.MAX_SCALE / Widget.MIN_SCALE, progress / (double) STEPS));
    }

    private static int progress(float scale) {
        return (int) Math.round(STEPS * Math.log(scale / Widget.MIN_SCALE)
                / Math.log(Widget.MAX_SCALE / Widget.MIN_SCALE));
    }

    private static TextView chip(Context c, String name, boolean primary, View.OnClickListener click) {
        TextView b = Ui.button(c, name, primary, click);
        b.setTextSize(14);
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinHeight(Ui.dp(c, 44));
        b.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), 0);
        return b;
    }

    private static void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1 : 0.4f);
    }

    private static LinearLayout.LayoutParams cell(Context c, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, weight);
        int gap = Ui.dp(c, 3);
        p.setMargins(gap, gap, gap, gap);
        return p;
    }

    private static LinearLayout.LayoutParams wrap(Context c) {
        LinearLayout.LayoutParams p = cell(c, 0);
        p.width = -2;
        return p;
    }
}
