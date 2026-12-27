package com.duskdial.app;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Turns nits into the 0 to 1 that Android takes for the screen's brightness. How the two go together is
 * different on every phone, and written in a file of its maker's.
 */
final class Nits {
    private static final float[] values, nits;

    static {
        float[][] map = null;
        File[] files = new File("/vendor/etc/displayconfig").listFiles((dir, name) -> name.endsWith(".xml"));
        if (files != null) {
            Arrays.sort(files);
            for (File file : files) {
                try (InputStream in = new FileInputStream(file)) {
                    map = read(in);
                } catch (Exception e) {
                    // Not for apps to read, or not as expected.
                }
                if (map != null) break;
            }
        }
        // A common screen, for a phone that does not tell.
        values = map != null ? map[0] : new float[] {0, 1};
        nits = map != null ? map[1] : new float[] {2, 600};
    }

    /** The points of the file's screenBrightnessMap, or null if it has no usable one. */
    static float[][] read(InputStream in) throws Exception {
        XmlPullParser xml = Xml.newPullParser();
        xml.setInput(in, null);
        List<Float> values = new ArrayList<>(), nits = new ArrayList<>();
        boolean inside = false;
        for (int at = xml.next(); at != XmlPullParser.END_DOCUMENT; at = xml.next()) {
            String tag = xml.getName();
            if (at == XmlPullParser.END_TAG && "screenBrightnessMap".equals(tag)) break;
            if (at != XmlPullParser.START_TAG) continue;
            if ("screenBrightnessMap".equals(tag)) inside = true;
            else if (inside && "value".equals(tag)) values.add(Float.parseFloat(xml.nextText().trim()));
            else if (inside && "nits".equals(tag)) nits.add(Float.parseFloat(xml.nextText().trim()));
        }
        int count = values.size();
        if (count < 2 || nits.size() != count) return null;
        float[][] map = new float[2][count];
        for (int i = 0; i < count; i++) {
            map[0][i] = values.get(i);
            map[1][i] = nits.get(i);
            if (i > 0 && (map[0][i] <= map[0][i - 1] || map[1][i] <= map[1][i - 1])) return null;
        }
        return map;
    }

    /** Never quite 0, which stands for a black screen. */
    static float toBrightness(float wanted) {
        int last = nits.length - 1;
        float found = values[last];
        for (int i = last; i > 0; i--) {
            if (wanted <= nits[i]) {
                found = values[i - 1] + (values[i] - values[i - 1]) * (wanted - nits[i - 1]) / (nits[i] - nits[i - 1]);
            }
        }
        return Math.max(0.0001f, Math.min(1, found));
    }
}
