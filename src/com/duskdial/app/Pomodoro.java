package com.duskdial.app;

import android.content.SharedPreferences;

/**
 * Four focus sessions with short breaks between, then a long break (25/5/15 minutes by default).
 * Stored as wall-clock times so it survives restarts.
 */
final class Pomodoro {
    static int step(SharedPreferences p) {
        return p.getInt("pomoStep", 0);
    }

    static long length(SharedPreferences p) {
        int step = step(p);
        int minutes = step % 2 == 0 ? p.getInt("focusMin", 25)
                : step == 7 ? p.getInt("longMin", 15) : p.getInt("shortMin", 5);
        return minutes * 60_000L;
    }

    static boolean running(SharedPreferences p) {
        return p.getLong("pomoEnd", 0) != 0;
    }

    /** Time left; moves on to the next phase (paused) once the current one ends. */
    static long left(SharedPreferences p) {
        long end = p.getLong("pomoEnd", 0);
        if (end == 0) return p.getLong("pomoLeft", length(p));
        long left = end - System.currentTimeMillis();
        if (left > 0) return left;
        int step = step(p);
        SharedPreferences.Editor e = p.edit().putInt("pomoStep", (step + 1) % 8)
                .remove("pomoEnd").remove("pomoLeft");
        if (step % 2 == 0) e.putInt("pomoDone", p.getInt("pomoDone", 0) + 1);
        e.apply();
        return length(p);
    }

    static void toggle(SharedPreferences p) {
        long left = left(p);
        if (running(p)) p.edit().putLong("pomoLeft", left).remove("pomoEnd").apply();
        else p.edit().putLong("pomoEnd", System.currentTimeMillis() + left).apply();
    }

    static void skip(SharedPreferences p) {
        p.edit().putInt("pomoStep", (step(p) + 1) % 8).remove("pomoEnd").remove("pomoLeft").apply();
    }

    static void reset(SharedPreferences p) {
        p.edit().remove("pomoEnd").remove("pomoLeft").remove("pomoStep").remove("pomoDone").apply();
    }
}
