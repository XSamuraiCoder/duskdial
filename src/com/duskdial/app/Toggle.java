package com.duskdial.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;

import java.util.function.Consumer;

/** The app's own on/off switch: a pill whose knob slides and swells. */
final class Toggle extends View implements Checkable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    private float at; // 0 off .. 1 on
    Consumer<Boolean> onChange;

    Toggle(Context c, boolean on) {
        super(c);
        checked = on;
        at = on ? 1 : 0;
    }

    @Override public boolean isChecked() {
        return checked;
    }

    @Override public void setChecked(boolean on) {
        if (on == checked) return;
        checked = on;
        ValueAnimator slide = ValueAnimator.ofFloat(at, on ? 1 : 0);
        slide.setDuration(180);
        slide.addUpdateListener(a -> {
            at = (float) a.getAnimatedValue();
            invalidate();
        });
        slide.start();
        if (onChange != null) onChange.accept(on);
    }

    @Override public void toggle() {
        setChecked(!checked);
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(Ui.dp(getContext(), 52), Ui.dp(getContext(), 32));
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
    }

    private static int blend(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setColor(blend(0xFF34333F, Ui.ACCENT, at));
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setColor(blend(0xFFB4B2BF, 0xFF17112B, at));
        c.drawCircle(h / 2 + (w - h) * at, h / 2, h * (0.27f + 0.09f * at), paint);
    }
}
