package com.duskdial.app;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Home screen widgets of other apps, on the clock. Their views live in this layer, which is never seen
 * itself; the clock draws them where its own widgets go, so they move, turn and fade the same way.
 */
final class AppWidgets extends FrameLayout implements Face.Apps {
    private static final int HOST = 0x4F53;
    private static AppWidgetHost host;
    private static int listeners;

    private final Map<Integer, AppWidgetHostView> views = new HashMap<>();
    private final Map<Integer, AppWidgetProviderInfo> infos = new HashMap<>();
    private final Paint red = new Paint();
    private View clock;
    private boolean listening;

    AppWidgets(Context c, View clock) {
        super(c);
        this.clock = clock;
        setAlpha(0);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // At night only its brightness is left, as red.
        red.setColorFilter(new ColorMatrixColorFilter(new float[] {
                0.2f, 0.4f, 0.08f, 0, 0, 0.05f, 0.1f, 0.02f, 0, 0, 0.04f, 0.08f, 0.02f, 0, 0, 0, 0, 0, 1, 0}));
    }

    static AppWidgetHost host(Context c) {
        if (host == null) host = new AppWidgetHost(c.getApplicationContext(), HOST);
        return host;
    }

    static int id(Widget w) {
        try {
            return Integer.parseInt(w.text);
        } catch (NumberFormatException e) {
            return -1; // none chosen yet
        }
    }

    static AppWidgetProviderInfo info(Context c, Widget w) {
        int id = id(w);
        return id < 0 ? null : AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
    }

    /** Gives back the ones no longer in the layout. Not while editing: undo may bring them back. */
    static void tidy(Context c, List<Widget> kept) {
        Set<Integer> used = new HashSet<>();
        for (Widget w : kept) if (w.type == Widget.APP) used.add(id(w));
        try {
            for (int id : host(c).getAppWidgetIds()) if (!used.contains(id)) host(c).deleteAppWidgetId(id);
        } catch (RuntimeException e) {
            // Next time, then.
        }
    }

    /** Only while someone can see them: a widget id has one view, and another window may have taken it. */
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        listen(visibility == VISIBLE);
    }

    @Override protected void onDetachedFromWindow() {
        listen(false);
        super.onDetachedFromWindow();
    }

    private void listen(boolean on) {
        if (on == listening) return;
        listening = on;
        removeAllViews();
        views.clear();
        infos.clear();
        try {
            if (on && listeners++ == 0) host(getContext()).startListening();
            if (!on && --listeners == 0) host(getContext()).stopListening();
        } catch (RuntimeException e) {
            // Too much for one widget to send at once; what comes later still arrives.
        }
        clock.invalidate();
    }

    /** Something inside a widget changed. */
    @Override public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        clock.invalidate();
    }

    /** Asked of Android once, not on every frame. */
    private AppWidgetProviderInfo known(Widget w) {
        int id = id(w);
        if (!infos.containsKey(id)) infos.put(id, info(getContext(), w));
        return infos.get(id);
    }

    private AppWidgetHostView view(Widget w) {
        int id = id(w);
        if (id < 0 || !listening) return null;
        AppWidgetHostView view = views.get(id);
        if (view != null || views.containsKey(id)) return view;
        AppWidgetProviderInfo info = known(w);
        if (info != null) {
            try {
                view = host(getContext()).createView(getContext(), id, info);
                view.setPadding(0, 0, 0, 0);
            } catch (RuntimeException e) {
                view = null;
            }
        }
        views.put(id, view); // null too, so as not to try on every frame
        if (view != null) {
            AppWidgetHostView added = view;
            clock.post(() -> { // not in the middle of drawing
                if (views.get(id) == added && added.getParent() == null) addView(added, new LayoutParams(1, 1));
                clock.invalidate();
            });
        }
        return view;
    }

    /** Its size in dp: as the app made it, or in the shape chosen here. */
    @Override public float[] size(Widget w) {
        switch (w.option(0)) {
            case 1: return new float[] {330, 150};
            case 2: return new float[] {170, 170};
            case 3: return new float[] {170, 330};
            default:
        }
        AppWidgetProviderInfo info = known(w);
        if (info == null) return new float[] {170, 110};
        float density = getResources().getDisplayMetrics().density;
        return new float[] {Math.max(80, Math.min(400, info.minWidth / density)),
                Math.max(60, Math.min(400, info.minHeight / density))};
    }

    @Override public String name(Widget w) {
        AppWidgetProviderInfo info = known(w);
        return info == null ? null : info.loadLabel(getContext().getPackageManager());
    }

    @Override public boolean draw(Canvas c, Widget w, RectF box, boolean night) {
        AppWidgetHostView view = view(w);
        if (view == null || view.getParent() == null) return false;
        float[] dp = size(w);
        int wide = Ui.dp(getContext(), dp[0]), tall = Ui.dp(getContext(), dp[1]);
        LayoutParams place = (LayoutParams) view.getLayoutParams();
        if (place.width != wide || place.height != tall) {
            place.width = wide;
            place.height = tall;
            clock.post(() -> {
                view.setLayoutParams(place);
                view.updateAppWidgetSize(new Bundle(), (int) dp[0], (int) dp[1], (int) dp[0], (int) dp[1]);
            });
        }
        if (view.getWidth() <= 1) return false; // not laid out yet
        int before = c.save();
        c.translate(box.left, box.top);
        c.scale(box.width() / view.getWidth(), box.height() / view.getHeight());
        if (night) c.saveLayer(0, 0, view.getWidth(), view.getHeight(), red);
        view.draw(c);
        c.restoreToCount(before);
        return true;
    }

    /** Passes on a tap, given as parts of the width and height. */
    void tap(Widget w, float across, float down) {
        AppWidgetHostView view = views.get(id(w));
        if (view == null || view.getWidth() <= 1) return;
        long now = SystemClock.uptimeMillis();
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(now, now + (action == MotionEvent.ACTION_UP ? 40 : 0), action,
                    across * view.getWidth(), down * view.getHeight(), 0);
            view.dispatchTouchEvent(e);
            e.recycle();
        }
    }
}
