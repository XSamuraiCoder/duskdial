package com.duskdial.app;

import android.service.dreams.DreamService;

public class ClockDream extends DreamService {
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        ClockView clock = new ClockView(this, Prefs.get(this), ClockView.newFace(this), false);
        clock.asScreensaver();
        clock.setPower((level, brightness) -> {
            // Android caps a screensaver that is not "bright" at a dim level.
            setScreenBright(brightness < 0 || brightness > 0.05f);
            ClockView.apply(getWindow(), getWindowManager().getDefaultDisplay(), level, brightness);
        });
        clock.setAlpha(0);
        clock.animate().alpha(1).setDuration(900);
        setContentView(clock);
    }
}
