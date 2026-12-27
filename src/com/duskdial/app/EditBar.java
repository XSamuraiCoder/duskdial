package com.duskdial.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** The sidebar for arranging widgets: the widgets on screen, or everything about the chosen one. */
final class EditBar {
    interface Actions {
        void select(Widget widget);
        void style(int style);
        void color(int color);
        /** While the size slider moves; `done` once it is let go. */
        void size(float scale, boolean done);
        void option(int index, int choice);
        /** One of this widget's own buttons, by its name. */
        void action(String name);
        void front();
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
            case Widget.CITY: return new String[] {"Change city"};
            case Widget.COUNTDOWN: return new String[] {"Change event"};
            case Widget.ALARM:
            case Widget.SLEEP: return new String[] {"Open alarms"};
            case Widget.PHOTO: return new String[] {"Choose photos"};
            case Widget.FOCUS:
                return new String[] {"Focus length", "Short break", "Long break", "Skip", "Reset"};
            default: return new String[0];
        }
    }

    private static final int STEPS = 200;

    /** Fills `bar`; `tall` puts the bottom buttons in two rows, for a narrow sidebar. */
    static void fill(LinearLayout bar, java.util.List<Widget> widgets, Widget widget, Face.Theme theme,
            boolean canAdd, boolean canUndo, boolean tall, Actions actions) {
        Context c = bar.getContext();
        // Keep the place in the list when the same thing is rebuilt.
        View old = bar.findViewWithTag("scroll");
        Integer showing = widget == null ? -1 : widget.type;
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

        LinearLayout content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        if (widget == null) {
            content.addView(caption(c, "Tap one here or on the screen. Drag to move, pinch to resize."));
            for (Widget each : widgets) {
                TextView row = chip(c, Widget.TYPES[each.type], false, v -> actions.select(each));
                content.addView(row, full(c));
            }
        } else {
            selected(content, widget, theme, actions);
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

    private static void selected(LinearLayout bar, Widget widget, Face.Theme theme, Actions actions) {
        Context c = bar.getContext();
        int gap = Ui.dp(c, 3);

        // First, what only this widget has.
        String[][] options = Widget.options(widget.type);
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            bar.addView(caption(c, options[i][0]));
            LinearLayout row = new LinearLayout(c);
            for (int j = 1; j < options[i].length; j++) {
                final int choice = j - 1;
                boolean on = widget.option(i) == choice;
                TextView b = chip(c, options[i][j], on, v -> actions.option(index, choice));
                b.setSelected(on);
                row.addView(b, cell(c, 1));
            }
            bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        for (String button : buttons(widget.type)) {
            bar.addView(chip(c, button, false, v -> actions.action(button)), full(c));
        }

        bar.addView(caption(c, "Style"));
        String[] styles = widget.styles();
        int across = styles.length > 4 ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < styles.length; i++) {
            if (i % across == 0) {
                row = new LinearLayout(c);
                bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final int style = i;
            boolean on = i == widget.style % styles.length;
            TextView b = chip(c, styles[i], on, v -> actions.style(style));
            b.setSelected(on);
            row.addView(b, cell(c, 1));
        }

        bar.addView(caption(c, "Color"));
        LinearLayout colors = new LinearLayout(c);
        for (int i = 0; i < Widget.COLORS.length; i++) {
            final int color = i;
            boolean on = i == widget.color % Widget.COLORS.length;
            int fill = i == 0 ? theme.accent : theme.digits[(i - 1) % 4];
            TextView dot = Ui.text(c, i == 0 ? "Auto" : "", 11,
                    Color.luminance(fill) > 0.3f ? 0xFF17112B : Color.WHITE);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(fill);
            if (on) circle.setStroke(Ui.dp(c, 3), Ui.ACCENT == fill ? Color.WHITE : Ui.ACCENT);
            dot.setBackground(circle);
            dot.setContentDescription(Widget.COLORS[i]);
            dot.setSelected(on);
            dot.setOnClickListener(v -> actions.color(color));
            LinearLayout holder = new LinearLayout(c);
            holder.setGravity(Gravity.CENTER);
            holder.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
            colors.addView(holder, new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1));
        }
        bar.addView(colors, new LinearLayout.LayoutParams(-1, -2));

        bar.addView(caption(c, "Size"));
        SeekBar slider = new SeekBar(c);
        slider.setMax(STEPS);
        slider.setProgress(progress(widget.scale));
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        slider.setContentDescription("Size");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean held;

            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                // Keys and accessibility move it without ever holding it.
                if (fromUser) actions.size(scale(progress), !held);
            }

            @Override public void onStartTrackingTouch(SeekBar s) {
                held = true;
            }

            @Override public void onStopTrackingTouch(SeekBar s) {
                held = false;
                actions.size(scale(s.getProgress()), true);
            }
        });
        bar.addView(slider, new LinearLayout.LayoutParams(-1, Ui.dp(c, 44)));

        LinearLayout end = new LinearLayout(c);
        end.setPadding(0, gap * 3, 0, gap * 3);
        end.addView(chip(c, "To front", false, v -> actions.front()), cell(c, 1));
        TextView remove = chip(c, "Remove", false, v -> actions.remove());
        remove.setTextColor(0xFFFF9B93);
        end.addView(remove, cell(c, 1));
        bar.addView(end, new LinearLayout.LayoutParams(-1, -2));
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
