package com.duskdial.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.CalendarContract.Attendees;
import android.provider.CalendarContract.Instances;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What is next in the phone's calendars. The query, and the care all-day events need, follow
 * Nightstand by Ian Dela Cruz (MIT licence, see THIRD_PARTY.md).
 */
final class Agenda {
    static final class Event {
        final String title;
        final long begin, end;
        final boolean allDay;
        final int color;

        Event(String title, long begin, long end, boolean allDay, int color) {
            this.title = title;
            this.begin = begin;
            this.end = end;
            this.allDay = allDay;
            this.color = color;
        }
    }

    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final int DAYS = 7;
    private static List<Event> found = Collections.emptyList();
    private static long readAt = -1;

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Events not over yet, soonest first. Reads them again once a minute, and says when that is done. */
    static List<Event> next(Context c, Runnable changed) {
        long now = SystemClock.elapsedRealtime();
        if (readAt < 0 || now - readAt > 60_000) {
            readAt = now;
            Context app = c.getApplicationContext();
            worker.execute(() -> {
                List<Event> fresh = read(app);
                new Handler(Looper.getMainLooper()).post(() -> {
                    found = fresh;
                    changed.run();
                });
            });
        }
        List<Event> left = new ArrayList<>();
        for (Event e : found) if (e.end > System.currentTimeMillis()) left.add(e);
        return left;
    }

    static void forget() {
        readAt = -1;
    }

    private static List<Event> read(Context c) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        long from = start(today, zone), to = start(today.plusDays(DAYS), zone);
        Uri.Builder uri = Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, from);
        ContentUris.appendId(uri, to);
        String[] columns = {Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
                Instances.DISPLAY_COLOR};
        String wanted = Instances.VISIBLE + " = 1 AND " + Instances.SELF_ATTENDEE_STATUS + " != "
                + Attendees.ATTENDEE_STATUS_DECLINED;
        List<Event> events = new ArrayList<>();
        try (Cursor row = c.getContentResolver().query(uri.build(), columns, wanted, null, null)) {
            while (row != null && row.moveToNext()) {
                boolean allDay = row.getInt(3) == 1;
                long begin = row.getLong(1), end = row.getLong(2);
                if (allDay) { // kept as midnights in UTC, but meant as days wherever one is
                    begin = start(Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate(), zone);
                    end = start(Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate(), zone);
                }
                if (end <= from || begin >= to) continue;
                String title = row.getString(0);
                events.add(new Event(title == null || title.trim().isEmpty() ? "Untitled" : title.trim(),
                        begin, end, allDay, row.getInt(4)));
            }
        } catch (RuntimeException e) {
            // No calendar on this phone, or the permission was just taken away.
        }
        events.sort((a, b) -> Long.compare(a.begin, b.begin));
        return events;
    }

    private static long start(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).toInstant().toEpochMilli();
    }
}
