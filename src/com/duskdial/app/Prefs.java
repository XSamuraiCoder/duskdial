package com.duskdial.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.format.DateFormat;

import java.io.File;
import java.util.Arrays;
import java.util.Calendar;

final class Prefs {
    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("duskdial", Context.MODE_PRIVATE);
    }

    /** The 12/24-hour choice, following the phone until the user picks one here. */
    static boolean h24(Context c, SharedPreferences p) {
        return p.contains("h24") ? p.getBoolean("h24", true) : DateFormat.is24HourFormat(c);
    }

    /** The chosen pictures, in order. */
    static File[] photos(Context c) {
        File[] files = c.getFilesDir().listFiles((dir, name) -> name.startsWith("photo"));
        if (files == null) return new File[0];
        Arrays.sort(files);
        return files;
    }

    /** A small copy of the first chosen picture for thumbnails, or null. */
    static Bitmap thumbnail(Context c) {
        File[] files = photos(c);
        if (files.length == 0) return null;
        BitmapFactory.Options small = new BitmapFactory.Options();
        small.inSampleSize = 4;
        return BitmapFactory.decodeFile(files[0].getPath(), small);
    }

    static final int DIM_OFF = 0, DIM_SCHEDULE = 1, DIM_SENSOR = 2;

    /** How the clock decides to dim. Older versions only had an on/off schedule. */
    static int dimMode(SharedPreferences p) {
        if (p.contains("dimMode")) return p.getInt("dimMode", DIM_SCHEDULE);
        return p.getBoolean("night", true) ? DIM_SCHEDULE : DIM_OFF;
    }

    static boolean isNight(SharedPreferences p) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int from = p.getInt("nightFrom", 22), to = p.getInt("nightTo", 7);
        return from <= to ? hour >= from && hour < to : hour >= from || hour < to;
    }
}
