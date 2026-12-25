package com.duskdial.app;

import android.service.dreams.DreamService;

public class ClockDream extends DreamService {
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        ClockView clock = new ClockView(this, Prefs.get(this), ClockView.newFace(this), false);
        clock.showClockOnly();
        clock.setPower((level, brightness) -> {
            setScreenBright(brightness < 0);
            ClockView.apply(getWindow(), getWindowManager().getDefaultDisplay(), level, brightness);
        });
        clock.setAlpha(0);
        clock.animate().alpha(1).setDuration(900);
        setContentView(clock);
    }
}
