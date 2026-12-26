package com.duskdial.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** The panel for arranging widgets: every choice is on show, so nothing has to be cycled through. */
final class EditBar {
    interface Actions {
        void style(int style);
        void color(int color);
        /** While the size slider moves; `done` once it is let go. */
        void size(float scale, boolean done);
        /** Change a note's text or a city, or reset the focus timer. */
        void special();
        void front();
        void remove();
        void undo();
        void add();
        void layouts();
        void done();
    }

    private static final int STEPS = 200;

    /** Fills `bar` for the selected widget, or for none. */
    static void fill(LinearLayout bar, Widget widget, Face.Theme theme, boolean canAdd,
            boolean canUndo, Actions actions) {
        Context c = bar.getContext();
        bar.removeAllViews();
        int gap = Ui.dp(c, 3);
        if (widget == null) {
            TextView help = Ui.text(c, "Tap a widget to change it. Drag to move, pinch to resize.",
                    13, Ui.DIM);
            help.setGravity(Gravity.CENTER);
            help.setPadding(gap * 3, gap, gap * 3, gap * 2);
            bar.addView(help, new LinearLayout.LayoutParams(-1, -2));
        } else {
            selected(bar, widget, theme, actions);
        }
        LinearLayout main = new LinearLayout(c);
        TextView undo = chip(c, "Undo", false, v -> actions.undo());
        enable(undo, canUndo);
        main.addView(undo, cell(c, 1));
        TextView add = chip(c, "+ Add", false, v -> actions.add());
        enable(add, canAdd);
        main.addView(add, cell(c, 1));
        main.addView(chip(c, "Layouts", false, v -> actions.layouts()), cell(c, 1.1f));
        main.addView(chip(c, "Done", true, v -> actions.done()), cell(c, 1));
        bar.addView(main, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void selected(LinearLayout bar, Widget widget, Face.Theme theme, Actions actions) {
        Context c = bar.getContext();
        int gap = Ui.dp(c, 3);

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(c, Widget.TYPES[widget.type], 16, Ui.TEXT);
        name.setPadding(gap * 3, 0, 0, 0);
        name.setMaxLines(1);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        String special = widget.type == Widget.NOTE ? "Edit text"
                : widget.type == Widget.CITY ? "Change city"
                : widget.type == Widget.FOCUS ? "Reset" : null;
        if (special != null) head.addView(chip(c, special, false, v -> actions.special()), wrap(c));
        head.addView(chip(c, "To front", false, v -> actions.front()), wrap(c));
        TextView remove = chip(c, "Remove", false, v -> actions.remove());
        remove.setTextColor(0xFFFF9B93);
        head.addView(remove, wrap(c));
        bar.addView(head, new LinearLayout.LayoutParams(-1, -2));

        String[] styles = widget.styles();
        int across = styles.length > 4 ? 3 : styles.length;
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

        LinearLayout size = new LinearLayout(c);
        size.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(c, "Size", 13, Ui.DIM);
        label.setPadding(gap * 3, 0, 0, 0);
        size.addView(label);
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
        size.addView(slider, new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1));
        bar.addView(size, new LinearLayout.LayoutParams(-1, -2));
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
        b.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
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
