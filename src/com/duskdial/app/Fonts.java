package com.duskdial.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** The font files the user has added, kept in the app's own storage and known by name. */
final class Fonts {
    private static final long MOST_BYTES = 40_000_000;
    private static final Map<String, Typeface> loaded = new HashMap<>();
    private static File folder;

    /** Must run before anything is drawn in one of these fonts. */
    static void open(Context c) {
        folder = new File(c.getFilesDir(), "fonts");
    }

    static String[] names() {
        String[] names = folder == null ? null : folder.list();
        if (names == null) return new String[0];
        Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** The font of that name, or null if there is none (any more). */
    static Typeface get(String name) {
        if (name.isEmpty() || folder == null) return null;
        if (!loaded.containsKey(name)) loaded.put(name, load(new File(folder, name)));
        return loaded.get(name);
    }

    private static Typeface load(File file) {
        try {
            return file.isFile() ? new Typeface.Builder(file).build() : null;
        } catch (RuntimeException e) {
            return null; // not a font after all
        }
    }

    /** Copies a chosen file in and returns its name. Throws if it is not a font. */
    static String add(Context c, Uri uri) throws IOException {
        open(c);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("no folder");
        String name = tidy(title(c, uri));
        File temp = new File(c.getCacheDir(), "newfont");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri);
                    OutputStream out = new FileOutputStream(temp)) {
                if (in == null) throw new IOException("cannot be read");
                byte[] part = new byte[16384];
                long all = 0;
                for (int n; (n = in.read(part)) > 0; out.write(part, 0, n)) {
                    if ((all += n) > MOST_BYTES) throw new IOException("too large");
                }
            } catch (RuntimeException e) { // the other app withdrew it, or failed
                throw new IOException(e);
            }
            if (load(temp) == null) throw new IOException("not a font");
            if (!temp.renameTo(new File(folder, name))) throw new IOException("cannot be saved");
        } finally {
            temp.delete();
        }
        loaded.remove(name);
        return name;
    }

    static void remove(String name) {
        if (folder != null) new File(folder, name).delete();
        loaded.remove(name);
    }

    private static String title(Context c, Uri uri) {
        try (Cursor found = c.getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (found != null && found.moveToFirst() && found.getString(0) != null) return found.getString(0);
        } catch (RuntimeException ignored) { }
        String last = uri.getLastPathSegment();
        return last == null ? "" : last;
    }

    /** "My_Font-Bold.ttf" as "My Font Bold": safe as a file name, and fit to be read. */
    static String tidy(String file) {
        String name = file.replaceFirst("(?i)\\.(ttf|otf|ttc)$", "").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (name.length() > 40) name = name.substring(0, 40).trim();
        return name.isEmpty() ? "My font" : name;
    }
}
