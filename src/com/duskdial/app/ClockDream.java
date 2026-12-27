package com.duskdial.app;

import android.service.dreams.DreamService;
import android.widget.FrameLayout;

public class ClockDream extends DreamService {
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        ClockView clock = new ClockView(this, Prefs.get(this), ClockView.newFace(this), false);
        clock.asScreensaver();
        clock.setPower((level, brightness) -> {
            // Android dims a screensaver that is not "bright" below what is asked: only right for saving power.
            setScreenBright(brightness < 0 || brightness > 0 && brightness != ClockView.FAINT);
            ClockView.apply(getWindow(), getWindowManager().getDefaultDisplay(), level, brightness);
        });
        clock.setAlpha(0);
        clock.animate().alpha(1).setDuration(900);
        FrameLayout root = new FrameLayout(this);
        root.addView(clock.appWidgets());
        root.addView(clock);
        setContentView(root);
    }
}
