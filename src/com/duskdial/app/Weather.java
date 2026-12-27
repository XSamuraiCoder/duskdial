package com.duskdial.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The weather in cities the user picked, from open-meteo.com (data under CC BY 4.0). It is sent the
 * place of the city and nothing else. A place is kept as "London|51.51|-0.13".
 */
final class Weather {
    static final int CLEAR = 0, CLOUDY = 1, OVERCAST = 2, FOG = 3, RAIN = 4, SNOW = 5, STORM = 6;
    static final String[] NAMES = {"Clear", "Partly cloudy", "Cloudy", "Fog", "Rain", "Snow", "Storm"};
    /** Stands for a made-up report, to show in the list of widgets. */
    static final String SAMPLE = "Weather|0|0";

    static final class Report {
        float now, high, low; // degrees Celsius
        int kind;
        boolean day;
        private long at;
    }

    private static final long OFTEN = 30 * 60_000L, RETRY = 5 * 60_000L, STALE = 3 * 3_600_000L;
    private static final Map<String, Report> known = new HashMap<>();
    private static final Map<String, Long> asked = new HashMap<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();

    static {
        Report sample = new Report();
        sample.now = 18;
        sample.high = 21;
        sample.low = 12;
        sample.kind = CLOUDY;
        sample.day = true;
        sample.at = Long.MAX_VALUE;
        known.put(SAMPLE, sample);
    }

    /** False in a store build, which has no internet permission. */
    static boolean possible(Context c) {
        return c.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED;
    }

    static String city(String place) {
        int bar = place.indexOf('|');
        return bar < 0 ? "" : place.substring(0, bar);
    }

    /** The last report on a place, or null if there is none recent enough to be true. */
    static Report known(String place) {
        Report r = known.get(place);
        return r == null || r.at != Long.MAX_VALUE && SystemClock.elapsedRealtime() - r.at > STALE ? null : r;
    }

    /** Asks for a new report if it is time to. Call as often as you like, on the main thread. */
    static void follow(Context c, String place, Runnable changed) {
        String[] parts = place.split("\\|");
        if (parts.length < 3 || !possible(c)) return;
        long now = SystemClock.elapsedRealtime();
        Report last = known.get(place);
        Long tried = asked.get(place);
        if (last != null && now - last.at < OFTEN || tried != null && now - tried < RETRY) return;
        asked.put(place, now);
        worker.execute(() -> {
            try {
                Report fresh = parse(read("https://api.open-meteo.com/v1/forecast?latitude=" + parts[1]
                        + "&longitude=" + parts[2] + "&current=temperature_2m,weather_code,is_day"
                        + "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"));
                main(() -> {
                    known.put(place, fresh);
                    changed.run();
                });
            } catch (Exception e) {
                // Offline: the last report stays until it is stale, and it is tried again soon.
            }
        });
    }

    static Report parse(String json) throws Exception {
        JSONObject all = new JSONObject(json), current = all.getJSONObject("current"), daily = all.getJSONObject("daily");
        Report r = new Report();
        r.now = (float) current.getDouble("temperature_2m");
        r.kind = kind(current.getInt("weather_code"));
        r.day = current.getInt("is_day") == 1;
        r.high = (float) daily.getJSONArray("temperature_2m_max").getDouble(0);
        r.low = (float) daily.getJSONArray("temperature_2m_min").getDouble(0);
        r.at = SystemClock.elapsedRealtime();
        return r;
    }

    /** From the codes of the World Meteorological Organization. */
    static int kind(int code) {
        if (code <= 1) return CLEAR;
        if (code == 2) return CLOUDY;
        if (code == 3) return OVERCAST;
        if (code < 50) return FOG;
        if (code >= 95) return STORM;
        return code >= 71 && code <= 77 || code == 85 || code == 86 ? SNOW : RAIN;
    }

    /** Looks a city up by name. Gives titles to choose from and their places, or null if offline. */
    static void find(String name, Consumer<String[][]> then) {
        worker.execute(() -> {
            String[][] found = null;
            try {
                found = places(read("https://geocoding-api.open-meteo.com/v1/search?count=8&language=en&name="
                        + URLEncoder.encode(name, "UTF-8")));
            } catch (Exception ignored) { }
            String[][] answer = found;
            main(() -> then.accept(answer));
        });
    }

    static String[][] places(String json) throws Exception {
        JSONArray list = new JSONObject(json).optJSONArray("results");
        int count = list == null ? 0 : list.length();
        String[][] found = new String[2][count];
        for (int i = 0; i < count; i++) {
            JSONObject one = list.getJSONObject(i);
            String city = one.getString("name").replace('|', ' ');
            String region = one.optString("admin1", ""), country = one.optString("country", "");
            found[0][i] = city + (region.isEmpty() || region.equals(city) ? "" : ", " + region)
                    + (country.isEmpty() ? "" : ", " + country);
            found[1][i] = String.format(Locale.ROOT, "%s|%.2f|%.2f", city, one.getDouble("latitude"),
                    one.getDouble("longitude"));
        }
        return found;
    }

    private static void main(Runnable then) {
        new Handler(Looper.getMainLooper()).post(then);
    }

    private static String read(String address) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(address).openConnection();
        http.setRequestProperty("User-Agent", "OpenStandby");
        http.setConnectTimeout(10_000);
        http.setReadTimeout(15_000);
        try (InputStream in = http.getInputStream()) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] part = new byte[4096];
            for (int n; (n = in.read(part)) > 0 && all.size() < 200_000; ) all.write(part, 0, n);
            return all.toString("UTF-8");
        } finally {
            http.disconnect();
        }
    }
}
