package com.duskdial.app;

import java.util.function.IntFunction;
import java.util.function.IntConsumer;
import android.widget.SeekBar;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look and widgets for the settings screen and the on-clock control sheet. */
final class Ui {
    static final int BG = 0xFF000000, CARD = 0xFF151517, TEXT = 0xFFF5F5F7, DIM = 0xFF9A9AA0;
    static Typeface brand; // the font of the app's name
    static int ACCENT = 0xFFB9A4FF;

    /** Controls take their highlight from the theme, lightened if it is too dark to see. */
    static void accentFrom(int theme) {
        int color = Face.THEMES[theme % Face.THEMES.length].digits[1];
        for (int i = 0; i < 4 && Color.luminance(color) < 0.3f; i++) {
            color = Color.rgb((Color.red(color) + 255) / 2, (Color.green(color) + 255) / 2,
                    (Color.blue(color) + 255) / 2);
        }
        ACCENT = color;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    static void press(View v, int color, float radius) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), box(color, radius),
                box(Color.WHITE, radius)));
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** Restores a scroll position before the first frame, so a rebuilt list does not jump. */
    static void scrollWhenLaidOut(View scroll, int y) {
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int oldL, int oldT,
                    int oldR, int oldB) {
                v.removeOnLayoutChangeListener(this);
                v.scrollTo(0, y);
            }
        });
    }

    /** Shrink slightly while pressed. */
    static void springy(View v) {
        v.setOnTouchListener((view, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1).scaleY(1).setDuration(220)
                        .setInterpolator(new OvershootInterpolator(3));
            }
            return false; // clicks still work
        });
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener click) {
        TextView b = text(c, s, 16, primary ? 0xFF121214 : TEXT);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        press(b, primary ? ACCENT : 0xFF2A2A2E, dp(c, 26));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(click);
        springy(b);
        return b;
    }

    /** A title, the chosen value in words, and a slider that stops at each choice. */
    static LinearLayout slider(Context c, String title, int[] stops, int current,
            IntFunction<String> words, IntConsumer save) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 18), dp(c, 10), dp(c, 14), dp(c, 4));
        box.addView(text(c, title, 16, TEXT));
        TextView value = text(c, words.apply(current), 13, DIM);
        box.addView(value);
        int nearest = 0;
        for (int i = 1; i < stops.length; i++) {
            if (Math.abs(stops[i] - current) < Math.abs(stops[nearest] - current)) nearest = i;
        }
        SeekBar bar = new SeekBar(c);
        bar.setMax(stops.length - 1);
        bar.setProgress(nearest);
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setContentDescription(title);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int i, boolean fromUser) {
                if (!fromUser) return;
                value.setText(words.apply(stops[i]));
                save.accept(stops[i]);
            }

            @Override public void onStartTrackingTouch(SeekBar s) { }

            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(c, 44)));
        return box;
    }

    /** Every whole number from `from` to `to`, as slider stops. */
    static int[] range(int from, int to) {
        int[] all = new int[to - from + 1];
        for (int i = 0; i < all.length; i++) all[i] = from + i;
        return all;
    }

    /** A miniature of one screensaver, with its name underneath. */
    static final class Thumb extends View {
        private final Face face;
        private final Face.State state = new Face.State();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int scene;

        Thumb(Context c, Face face, int scene) {
            super(c);
            this.face = face;
            this.scene = scene;
            state.motion = true;
            state.millis = 4000; // the colon at its brightest
            // A small time on the ones that show a clock.
            if (!Scenes.clockless(scene)) {
                state.widgets = Widget.layout(1);
                state.widgets.get(0).style = Widget.BUBBLE;
            }
            setContentDescription(Scenes.NAMES[scene] + " screensaver");
            setFocusable(true);
        }

        void setPhoto(android.graphics.Bitmap photo) {
            state.photo = photo;
            invalidate();
        }

        void setTheme(int theme) {
            state.theme = theme;
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(getContext(), 128), dp(getContext(), 92));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), tile = w * 9 / 16, ring = dp(getContext(), 3);
            RectF r = new RectF(ring, ring, w - ring, tile);
            Path clip = new Path();
            clip.addRoundRect(r, ring * 4, ring * 4, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.translate(r.left, r.top);
            c.scale(r.width() / 480, r.height() / 270);
            face.background(c, 480, 270, state, scene);
            face.widgets(c, 480, 270, state);
            c.restore();
            if (scene == Scenes.PHOTOS && state.photo == null) { // say what the empty tile is for
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(DIM);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(getContext(), 24));
                c.drawText("+", r.centerX(), r.centerY() + dp(getContext(), 8), paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(isSelected() ? ring : 1);
            paint.setColor(isSelected() ? ACCENT : 0x33FFFFFF);
            c.drawRoundRect(r, ring * 4, ring * 4, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(getContext(), 13));
            paint.setColor(isSelected() ? TEXT : DIM);
            c.drawText(Scenes.NAMES[scene], w / 2, getHeight() - dp(getContext(), 4), paint);
        }
    }

    /** A theme as a round colour chip: background gradient with its digit colours. */
    static final class Swatch extends View {
        private final Face.Theme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Swatch(Context c, Face.Theme theme) {
            super(c);
            this.theme = theme;
            setContentDescription(theme.name + " theme");
            setFocusable(true);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(getContext(), 56), dp(getContext(), 56));
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = cx - dp(getContext(), 7);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000); // the ring below leaves it faint
            paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, theme.top, theme.bottom,
                    Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
            for (int i = 0; i < 4; i++) {
                paint.setColor(theme.digits[i]);
                c.drawCircle(cx + (i % 2 == 0 ? -r : r) * 0.33f, cy + (i < 2 ? -r : r) * 0.33f,
                        r * 0.26f, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(isSelected() ? dp(getContext(), 3) : 1);
            paint.setColor(isSelected() ? ACCENT : 0x55FFFFFF);
            c.drawCircle(cx, cy, r + dp(getContext(), isSelected() ? 5 : 0), paint);
        }
    }

    interface Pick {
        void pick(int index);
    }

    /** Horizontally scrolling row where exactly one child is selected. */
    static final class Row extends HorizontalScrollView {
        final LinearLayout items;

        Row(Context c) {
            super(c);
            items = new LinearLayout(c);
            setHorizontalScrollBarEnabled(false);
            addView(items);
        }

        void add(View v, final int index, final Pick pick) {
            v.setOnClickListener(x -> {
                select(index);
                pick.pick(index);
            });
            springy(v);
            items.addView(v);
        }

        void select(final int index) {
            for (int i = 0; i < items.getChildCount(); i++) {
                items.getChildAt(i).setSelected(i == index);
                items.getChildAt(i).invalidate();
            }
            post(() -> {
                View v = items.getChildAt(index);
                if (v != null) smoothScrollTo(v.getLeft() - (getWidth() - v.getWidth()) / 2, 0);
            });
        }
    }

    static Row scenes(Context c, Face face, int theme, Pick pick) {
        Row row = new Row(c);
        for (int i = 0; i < Scenes.NAMES.length; i++) {
            Thumb t = new Thumb(c, face, i);
            t.setTheme(theme);
            row.add(t, i, pick);
        }
        return row;
    }

    /** One widget as it will look, with its name; for choosing what to add. */
    static final class Tile extends View {
        private final Face face;
        private final Face.State state = new Face.State();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int type;

        Tile(Context c, Face face, int type, int theme) {
            super(c);
            this.face = face;
            this.type = type;
            state.theme = theme;
            state.now = new java.util.GregorianCalendar(2026, 11, 24, 9, 41, 0);
            state.battery = 82;
            state.charging = true;
            state.alarm = "07:30";
            state.alarmIn = 7 * 3_600_000L + 49 * 60_000L;
            state.fullIn = 38 * 60_000L;
            state.watts = 18.4f;
            state.celsius = 31;
            state.freeBytes = 84_000_000_000L;
            state.totalBytes = 128_000_000_000L;
            state.eventName = "Holiday";
            state.eventDays = 12;
            state.focusLeft = state.focusLength = 25 * 60_000L;
            long hour = System.currentTimeMillis();
            state.events = java.util.Arrays.asList(new Agenda.Event("Lunch", hour + 3_600_000, hour + 7_200_000, false, 0),
                    new Agenda.Event("Call home", hour + 9_000_000, hour + 9_900_000, false, 0));
            state.music = new Music.Now();
            state.music.title = "Song";
            state.music.artist = "Artist";
            Widget w = Widget.fresh(type);
            w.x = w.y = 0.5f;
            if (type == Widget.WEATHER) w.text = Weather.SAMPLE;
            w.scale = type == Widget.CLOCK ? 1 : type == Widget.GREETING ? 2
                    : type == Widget.STRIP || type == Widget.DOTS ? 2.4f : type == Widget.BAR ? 3.4f : type == Widget.AGENDA || type == Widget.MUSIC
                    || type == Widget.QUOTE || type == Widget.APP ? 2.4f : type == Widget.STOPWATCH ? 3 : type == Widget.CALENDAR ? 2.7f
                    : type == Widget.PHOTO ? 2.8f : w.style == Widget.PILL ? 3.2f : w.style == Widget.RING
                    ? 4.6f : 2.6f;
            state.widgets.add(w);
            setContentDescription("Add " + Widget.TYPES[type]);
            setFocusable(true);
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            setMeasuredDimension(width, width * 220 / 360 + dp(getContext(), 24));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), tall = w * 220 / 360, r = dp(getContext(), 18);
            paint.setColor(0xFF000000);
            c.drawRoundRect(0, 0, w, tall, r, r, paint);
            c.save();
            c.scale(w / 360, w / 360);
            face.widgets(c, 360, 220, state);
            c.restore();
            paint.setColor(DIM);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(getContext(), 13));
            c.drawText(Widget.TYPES[type], w / 2, getHeight() - dp(getContext(), 6), paint);
        }
    }

    /** Every widget type as a two-column grid. */
    static LinearLayout gallery(Context c, Face face, int theme, Pick pick) {
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < Widget.TYPES.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(c);
                grid.addView(row);
            }
            final int type = i;
            Tile tile = new Tile(c, face, type, theme);
            tile.setOnClickListener(v -> pick.pick(type));
            springy(tile);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
            row.addView(tile, p);
        }
        if (Widget.TYPES.length % 2 == 1) {
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, 1, 1);
            gap.setMargins(dp(c, 4), 0, dp(c, 4), 0);
            row.addView(new View(c), gap);
        }
        return grid;
    }

    static Row themes(Context c, Pick pick) {
        Row row = new Row(c);
        for (int i = 0; i < Face.THEMES.length; i++) row.add(new Swatch(c, Face.THEMES[i]), i, pick);
        return row;
    }
}
