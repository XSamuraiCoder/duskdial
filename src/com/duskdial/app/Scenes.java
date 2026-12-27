package com.duskdial.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * The screensavers behind the widgets. All are worked out from the time alone, so they need no
 * stored state and look the same in the thumbnail, the preview and the real thing.
 */
final class Scenes {
    static final String[] NAMES = {"Plain", "City", "Rain", "Waves", "Colors", "Photos", "Aquarium"};
    static final int PLAIN = 0, CITY = 1, RAIN = 2, WAVES = 3, COLORS = 4, PHOTOS = 5, AQUARIUM = 6;

    /** Art worth seeing by itself: thumbnails leave the clock off, and charging does not black it out. */
    static boolean clockless(int kind) {
        return kind == COLORS || kind == PHOTOS || kind == AQUARIUM;
    }

    private final Paint paint = new Paint();
    private Canvas canvas;
    private float cell;

    /** Milliseconds between frames; 0 for scenes that never move. */
    static long frameDelay(int kind) {
        return kind == PLAIN ? 0 : kind == CITY || kind == RAIN || kind == AQUARIUM ? 70 : 40;
    }

    void draw(Canvas c, int kind, int w, int h, long millis, Face.Theme theme, Bitmap photo) {
        canvas = c;
        paint.reset();
        paint.setShader(new LinearGradient(0, 0, w, h, theme.top, theme.bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        cell = Math.max(4, Math.min(w, h) / 64f);
        int cols = (int) (w / cell) + 1, rows = (int) (h / cell) + 1;
        float t = (millis % 3_600_000L) / 1000f;
        switch (kind) {
            case COLORS: colors(w, h, t, theme); break;
            case PHOTOS: photo(w, h, t, photo); break;
            case RAIN: rain(cols, rows, t, theme); break;
            case CITY: city(cols, rows, t, theme); break;
            case WAVES: waves(w, h, t, theme); break;
            case AQUARIUM: aquarium(cols, rows, t, theme); break;
            default: break;
        }
    }

    private void dot(int x, int y, int color) {
        paint.setColor(color);
        canvas.drawRect(x * cell, y * cell, (x + 1) * cell - 1, (y + 1) * cell - 1, paint);
    }

    /** A repeatable "random" number for n. */
    private static int hash(int n) {
        n = (n ^ 61) ^ (n >>> 16);
        n *= 9;
        n ^= n >>> 4;
        n *= 0x27d4eb2d;
        return (n ^ (n >>> 15)) & 0x7fffffff;
    }

    private static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24);
    }

    private void colors(int w, int h, float t, Face.Theme theme) {
        for (int i = 0; i < 4; i++) {
            double a = t / (6.0 + i * 2) + i * 1.6;
            float x = w * (0.5f + 0.42f * (float) Math.sin(a));
            float y = h * (0.5f + 0.42f * (float) Math.cos(a * 0.8 + i));
            float r = Math.max(w, h) * 0.55f;
            paint.setShader(new RadialGradient(x, y, r, alpha(theme.digits[i], 150),
                    alpha(theme.digits[i], 0), Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, paint);
        }
        paint.setShader(null);
    }

    /** The picture drifts and zooms slowly, which also spares the screen. */
    private void photo(int w, int h, float t, Bitmap photo) {
        if (photo == null) return;
        float zoom = 1.08f + 0.06f * (float) Math.sin(t / 9);
        float scale = zoom * Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight());
        float spareX = photo.getWidth() * scale - w, spareY = photo.getHeight() * scale - h;
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(-spareX * (0.5f + 0.4f * (float) Math.sin(t / 13)),
                -spareY * (0.5f + 0.4f * (float) Math.cos(t / 17)));
        paint.setFilterBitmap(true);
        canvas.drawBitmap(photo, m, paint);
        paint.setColor(0x33000000); // keeps widgets readable
        canvas.drawRect(0, 0, w, h, paint);
    }

    private void rain(int cols, int rows, float t, Face.Theme theme) {
        for (int x = 0; x < cols; x += 2) {
            int speed = 8 + hash(x) % 18, length = 8 + hash(x + 500) % 14;
            int head = (int) (t * speed + hash(x + 99) % 997) % (rows + length);
            for (int i = 0; i < length; i++) {
                int y = head - i;
                if (y < 0 || y >= rows) continue;
                dot(x, y, i == 0 ? alpha(theme.digits[0], 210) : alpha(theme.accent, 150 - 145 * i / length));
            }
        }
    }

    private void city(int cols, int rows, float t, Face.Theme theme) {
        for (int i = 0; i < cols * rows / 90; i++) {
            int a = 40 + (int) (80 * Math.abs(Math.sin(t * 0.7 + i)));
            dot(hash(i) % cols, hash(i + 4000) % (rows / 2 + 1), alpha(theme.digits[0], a));
        }
        for (int x = 0, b = 0; x < cols; b++) {
            int wide = 6 + hash(b) % 8, tall = rows / 6 + hash(b + 70) % (rows / 4 + 1);
            for (int i = 0; i < wide - 1; i++) {
                for (int j = 0; j < tall; j++) {
                    boolean window = i % 2 == 1 && j % 3 == 1;
                    boolean lit = window
                            && hash(b * 911 + i * 37 + j + (int) (t / 9 + hash(i * j + b) % 9)) % 5 < 2;
                    dot(x + i, rows - 1 - j, lit ? alpha(theme.digits[1], 190) : alpha(theme.accent, 32));
                }
            }
            x += wide;
        }
    }

    private void waves(int w, int h, float t, Face.Theme theme) {
        paint.setAntiAlias(true);
        for (int i = 0; i < 4; i++) {
            Path path = new Path();
            path.moveTo(0, h);
            float base = h * (0.62f + i * 0.09f);
            for (int step = 0; step <= 40; step++) {
                float x = w * step / 40f;
                path.lineTo(x, base + h * 0.04f * (float) Math.sin(step * 0.22 + t * (0.6 + i * 0.25) + i * 2));
            }
            path.lineTo(w, h);
            path.close();
            paint.setColor(alpha(theme.digits[i], 60));
            canvas.drawPath(path, paint);
        }
    }

    private static final String[] FISH = {"0011100", "1111111", "0111101", "1111111", "0011100"};

    private void aquarium(int cols, int rows, float t, Face.Theme theme) {
        for (int weed = 0; weed < cols / 9; weed++) {
            int x = hash(weed + 5) % cols, tall = rows / 8 + hash(weed) % (rows / 5 + 1);
            for (int j = 0; j < tall; j++) {
                int sway = Math.round((float) Math.sin(t * 1.2 + j * 0.35 + weed) * j / tall * 2);
                dot(x + sway, rows - 1 - j, alpha(theme.accent, 90));
            }
        }
        for (int i = 0; i < 7; i++) {
            float speed = 3 + hash(i + 40) % 7;
            boolean right = i % 2 == 0;
            int span = cols + 20;
            int at = (int) (t * speed + hash(i) % span) % span - 10;
            int x = right ? at : cols - at;
            int y = 4 + hash(i + 80) % Math.max(1, rows * 3 / 4) + Math.round((float) Math.sin(t + i));
            for (int row = 0; row < FISH.length; row++) {
                for (int col = 0; col < 7; col++) {
                    if (FISH[row].charAt(col) == '1') {
                        dot(x + (right ? col : 6 - col), y + row, alpha(theme.digits[i % 4], 190));
                    }
                }
            }
        }
        for (int i = 0; i < 24; i++) {
            int y = rows - 1 - (int) (t * (4 + hash(i + 7) % 6) + hash(i + 3) % rows) % rows;
            dot(hash(i + 900) % cols, y, alpha(theme.digits[0], 60));
        }
    }
}
