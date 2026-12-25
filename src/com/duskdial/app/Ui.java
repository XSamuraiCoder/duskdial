package com.duskdial.app;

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
    static final int BG = 0xFF0C0C10, CARD = 0xFF17171E, TEXT = 0xFFF4F2F7, DIM = 0xFF9A97A6,
            ACCENT = 0xFFB9A4FF;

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
        TextView b = text(c, s, 16, primary ? 0xFF17112B : TEXT);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        press(b, primary ? ACCENT : 0xFF2A2934, dp(c, 26));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(click);
        springy(b);
        return b;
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
            state.millis = 5000;
            // A small time on the ones that show a clock.
            if (!Scenes.clockless(scene)) state.widgets = Widget.layout(1);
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

    static Row themes(Context c, Pick pick) {
        Row row = new Row(c);
        for (int i = 0; i < Face.THEMES.length; i++) row.add(new Swatch(c, Face.THEMES[i]), i, pick);
        return row;
    }
}
