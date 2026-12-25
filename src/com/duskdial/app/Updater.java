package com.duskdial.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Looks for a newer release on GitHub and, if there is one, offers to open its download. Nothing is
 * installed by the app itself. Left out of effect in store builds, which have no INTERNET permission.
 */
final class Updater {
    static final String LATEST = "https://api.github.com/repos/XSamuraiCoder/duskdial/releases/latest";
    private static final long DAY = 86_400_000L;

    /** Unasked checks happen at most daily and stay silent unless there is something new. */
    static void check(final Activity activity, final boolean asked) {
        final long now = System.currentTimeMillis();
        if (!asked && now - Prefs.get(activity).getLong("updateCheck", 0) < DAY) return;
        Prefs.get(activity).edit().putLong("updateCheck", now).apply();
        final String installed;
        try {
            installed = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return;
        }
        new Thread(() -> {
            String tag = null, link = null;
            try {
                HttpURLConnection http = (HttpURLConnection) new URL(LATEST).openConnection();
                http.setRequestProperty("User-Agent", "Duskdial");
                http.setConnectTimeout(8000);
                http.setReadTimeout(8000);
                try (InputStream in = http.getInputStream()) {
                    ByteArrayOutputStream all = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    for (int n; (n = in.read(buffer)) > 0; ) all.write(buffer, 0, n);
                    JSONObject release = new JSONObject(all.toString("UTF-8"));
                    tag = release.getString("tag_name");
                    link = release.getString("html_url");
                    JSONArray files = release.getJSONArray("assets");
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject file = files.getJSONObject(i);
                        if (file.getString("name").endsWith(".apk")) {
                            link = file.getString("browser_download_url");
                        }
                    }
                }
            } catch (Exception e) {
                tag = null; // offline, rate limited or no release yet
            }
            final String found = tag, download = link;
            activity.runOnUiThread(() -> show(activity, asked, installed, found, download));
        }).start();
    }

    private static void show(Activity activity, boolean asked, String installed, String tag,
                             String link) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (tag == null || !newer(tag, installed)) {
            if (asked) {
                Toast.makeText(activity, tag == null ? "Could not check right now"
                        : "You have the latest version", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        // Only ever open a GitHub page.
        if (!link.startsWith("https://github.com/")) return;
        new AlertDialog.Builder(activity)
                .setTitle("Update available")
                .setMessage("Duskdial " + tag + " is out. Download it, then open the file to install.")
                .setPositiveButton("Download", (dialog, which) -> activity.startActivity(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(link))))
                .setNegativeButton("Later", null)
                .show();
    }

    /** Compares dotted numbers such as "v0.10" and "0.9". */
    static boolean newer(String tag, String installed) {
        String[] a = tag.replaceFirst("^v", "").split("\\."), b = installed.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? number(a[i]) : 0, y = i < b.length ? number(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int number(String s) {
        String digits = s.replaceAll("\\D", "");
        return digits.isEmpty() ? 0 : Integer.parseInt(digits);
    }
}
