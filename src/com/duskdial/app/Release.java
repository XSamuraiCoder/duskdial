package com.duskdial.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** A published version, as GitHub describes it. No Android classes, so it is easy to test. */
final class Release {
    static final String DOWNLOADS = "https://github.com/XSamuraiCoder/duskdial/releases/download/";

    String version, notes, url, sha256;
    long size;

    /** The release in the API's answer, or null if it has no APK we would accept. */
    static Release parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null;
        Release r = new Release();
        r.version = o.getString("tag_name").replaceFirst("^v", "");
        r.notes = o.isNull("body") ? "" : o.optString("body").trim();
        JSONArray files = o.getJSONArray("assets");
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            String url = file.getString("browser_download_url");
            // Only ever this repository's own downloads.
            if (!file.getString("name").equals("duskdial.apk") || !url.startsWith(DOWNLOADS)) continue;
            r.url = url;
            r.size = file.getLong("size");
            String digest = file.isNull("digest") ? "" : file.optString("digest");
            r.sha256 = digest.startsWith("sha256:") ? digest.substring(7) : null;
            return r;
        }
        return null;
    }

    /** Compares dotted numbers, so that 0.10.0 comes after 0.9.1. */
    static boolean newer(String version, String installed) {
        String[] a = version.split("\\."), b = installed.split("\\.");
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

    /** Whether a downloaded file is the one the release describes. */
    boolean matches(File file) throws IOException {
        if (file.length() != size) return false;
        if (sha256 == null) return true; // the signature check still applies
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) hash.update(buffer, 0, n);
            StringBuilder hex = new StringBuilder();
            for (byte b : hash.digest()) hex.append(String.format("%02x", b & 0xFF));
            return hex.toString().equalsIgnoreCase(sha256);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
