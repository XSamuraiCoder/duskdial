package com.duskdial.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.TimeZone;

/**
 * The screensavers behind the widgets. All are worked out from the time alone, so they need no
 * stored state and look the same in the thumbnail, the preview and the real thing.
 */
final class Scenes {
    static final String[] NAMES = {"Plain", "City", "Rain", "Waves", "Colors", "Photos", "Aquarium",
            "World", "Gooey", "Dots", "Stars", "Beans", "Bounce", "Snow"};
    static final int PLAIN = 0, CITY = 1, RAIN = 2, WAVES = 3, COLORS = 4, PHOTOS = 5, AQUARIUM = 6,
            WORLD = 7, GOOEY = 8, DOTS = 9, STARS = 10, BEANS = 11, BOUNCE = 12, SNOW = 13;

    /** Art worth seeing by itself: thumbnails leave the clock off, and charging does not black it out. */
    static boolean clockless(int kind) {
        return kind == COLORS || kind == PHOTOS || kind == AQUARIUM || kind == WORLD
                || kind == GOOEY || kind == BEANS;
    }

    private final Paint paint = new Paint();
    private Canvas canvas;
    private float cell;

    /** Milliseconds between frames; 0 for scenes that never move. */
    static long frameDelay(int kind) {
        return kind == PLAIN || kind == WORLD ? 0 : kind == CITY || kind == RAIN || kind == AQUARIUM ? 70 : 40;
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
            case WORLD: world(w, h, theme); break;
            case GOOEY: gooey(w, h, t, theme); break;
            case DOTS: dots(w, h, t, theme); break;
            case STARS: stars(w, h, t, theme); break;
            case BEANS: beans(w, h, t, theme); break;
            case BOUNCE: bounce(w, h, t, theme); break;
            case SNOW: snow(w, h, t, theme); break;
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

    // Land from 80 north to 56 south, 120 dots across, four to a digit. From Natural Earth (public domain).
    private static final String[] LAND = {
            "00000277effff800c0000006000000",
            "000006a780fff8000001803fc03000",
            "000037bb803ff800000611fffe1000",
            "03f8f7d93c3ff0003e00b7ffffffa6",
            "e3ffffff0e3f8000ffcff7ffffffff",
            "03fffffd8c1c0401ffffffffffffff",
            "07bffff838040003dfffffffffff78",
            "0101fff83e000020cfffffffffe0c0",
            "0400ffffbf8000701fffffffff80c0",
            "00007fffbf800037fffffffffff080",
            "00003ffff8c0001ffffffffffff000",
            "00001ffffe00000ffd7fffffffc000",
            "00001ffff0000079b83fffffff9000",
            "00001fffe000007057fffffff60000",
            "00001fffe000006017fffffffa2000",
            "00000fffc000003e00fffffff04000",
            "000007ff8000007f9bfffffff90000",
            "000001f0800000fffef7fffff80000",
            "000000f0000001fffffafffff00000",
            "00000060400001ffff7f1fdfc00000",
            "00000072080001ffff3e0f1e800000",
            "0000001e000003ffffbc0e1f080000",
            "00000003000003fffff00607000000",
            "000000011d0001fffff80601000000",
            "000000003f0000fffff80000040000",
            "000000003fe00043fff00008300000",
            "000000003fe00001ffe00006e00000",
            "000000007ff80001ffc00006688000",
            "000000007ffe0000ff800002007000",
            "000000007fff0000ff800001c03800",
            "000000003fff0000ff800000000400",
            "000000003ffe0000ffc80000019000",
            "000000001ffe0000ff98000007d000",
            "0000000007fe0000ff1000000ff800",
            "0000000007fc00007f3000003ffc10",
            "000000000ff000007e1000003ffe00",
            "000000000ff000007e0000003ffe00",
            "000000000fe000003c0000003ffe00",
            "000000000fc0000038000000387c00",
            "000000000f80000000000000001c02",
            "000000001e00000000000000000002",
            "000000000e00000000000000000804",
            "000000001c00000000000000000008",
            "000000001c00000000000000000000",
            "000000001880000000000000000000",
            "000000000c00000000000000000000",
    };

    /** The world in dots, bright where it is day. This phone's own time zone has its own colour. */
    private void world(int w, int h, Face.Theme theme) {
        long now = System.currentTimeMillis();
        double days = (now / 86_400_000.0) % 365.2422;
        // Good to a degree or so: how far north the sun stands, and where on Earth it is noon.
        double north = Math.toRadians(-23.44 * Math.cos(2 * Math.PI * (days + 10) / 365.2422));
        double noon = 180 - (now % 86_400_000L) / 86_400_000.0 * 360;
        double home = TimeZone.getDefault().getRawOffset() / 3_600_000.0 * 15;
        int across = 120, down = LAND.length;
        float step = Math.min(w * 0.96f / across, h * 0.94f / down);
        // On a tall screen all of it would be tiny: larger, then, with this phone's part in the middle.
        boolean tall = h > w;
        if (tall) step = h * 0.5f / down;
        float left = (w - step * (across - 1)) / 2, top = (h - step * (down - 1)) / 2;
        paint.setAntiAlias(true);
        for (int row = 0; row < down; row++) {
            double lat = Math.toRadians(80 - 136 * (row + 0.5) / down);
            for (int col = 0; col < across; col++) {
                if ((Character.digit(LAND[row].charAt(col / 4), 16) >> 3 - col % 4 & 1) == 0) continue;
                double lon = -180 + 3 * (col + 0.5);
                float x = left + col * step;
                if (tall) x = w / 2f + (float) ((lon - home + 540) % 360 - 180) / 3 * step;
                if (x < -step || x > w + step) continue;
                double sun = Math.sin(lat) * Math.sin(north)
                        + Math.cos(lat) * Math.cos(north) * Math.cos(Math.toRadians(lon - noon));
                double day = Math.max(0, Math.min(1, sun * 5 + 0.5)); // dusk is a soft edge
                boolean here = Math.abs(lon - home) < 7.5;
                paint.setColor(alpha(here ? theme.digits[2] : theme.accent, (int) (45 + 135 * day)));
                canvas.drawCircle(x, top + row * step, step * 0.36f, paint);
            }
        }
    }

    private Bitmap soft; // the blobs before their edges are drawn sharp
    private final Paint edge = new Paint(Paint.FILTER_BITMAP_FLAG);
    {
        // Only where the blurs add up to enough is there anything, which joins blobs that come close.
        edge.setColorFilter(new ColorMatrixColorFilter(new float[] {
                0, 0, 0, 0, 255, 0, 0, 0, 0, 255, 0, 0, 0, 0, 255, 0, 0, 0, 16, -16 * 118}));
    }

    /** Drops that melt into each other and pull apart. */
    private void gooey(int w, int h, float t, Face.Theme theme) {
        int sw = w >= h ? 192 : Math.max(1, 192 * w / h), sh = w >= h ? Math.max(1, 192 * h / w) : 192;
        if (soft == null || soft.getWidth() != sw || soft.getHeight() != sh) {
            soft = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        }
        soft.eraseColor(0);
        Canvas small = new Canvas(soft);
        for (int i = 0; i < 9; i++) {
            double a = t / (7 + hash(i) % 9) + i * 2.4;
            float x = sw * (0.5f + 0.46f * (float) Math.sin(a)), y = sh * (0.5f + 0.44f * (float) Math.cos(a * 0.83 + i));
            float r = Math.min(sw, sh) * (0.26f + hash(i + 30) % 20 / 100f);
            paint.setShader(new RadialGradient(x, y, r, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            small.drawCircle(x, y, r, paint);
        }
        RectF all = new RectF(0, 0, w, h);
        canvas.saveLayerAlpha(all, 95);
        canvas.drawBitmap(soft, null, all, edge);
        paint.setShader(new LinearGradient(0, 0, w, h, new int[] {theme.digits[0], theme.digits[1],
                theme.digits[2], theme.digits[3]}, null, Shader.TileMode.CLAMP));
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawRect(all, paint);
        paint.setXfermode(null);
        paint.setShader(null);
        canvas.restore();
    }

    /** A board of small lights that rings run across, as from drops in water. */
    private void dots(int w, int h, float t, Face.Theme theme) {
        float step = Math.max(8, Math.min(w, h) / 26f);
        int cols = (int) Math.ceil(w / step), rows = (int) Math.ceil(h / step);
        paint.setAntiAlias(true);
        float[] fromX = new float[3], fromY = new float[3], age = new float[3];
        for (int i = 0; i < 3; i++) { // each falls somewhere new when its last ring has gone
            float turn = t / 7 + i / 3f;
            int n = (int) turn * 3 + i;
            fromX[i] = hash(n) % 1000 / 1000f * w;
            fromY[i] = hash(n + 7000) % 1000 / 1000f * h;
            age[i] = turn - (int) turn;
        }
        float reach = (float) Math.hypot(w, h) * 0.8f, wide = step * 3.5f;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                float x = (col + 0.5f) * step, y = (row + 0.5f) * step, lit = 0;
                for (int i = 0; i < 3; i++) {
                    float off = ((float) Math.hypot(x - fromX[i], y - fromY[i]) - age[i] * reach) / wide;
                    if (Math.abs(off) < 1) lit = Math.max(lit, (1 - off * off) * (1 - age[i]));
                }
                paint.setColor(alpha(theme.accent, (int) (28 + 170 * lit)));
                canvas.drawCircle(x, y, step * (0.1f + 0.16f * lit), paint);
            }
        }
    }

    /** Flying through the stars. */
    private void stars(int w, int h, float t, Face.Theme theme) {
        paint.setAntiAlias(true);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float size = Math.min(w, h);
        for (int i = 0; i < 170; i++) {
            float trip = t * 0.05f + hash(i) % 1000 / 1000f;
            int n = i + (int) trip * 170;
            float far = 1 - (trip - (int) trip); // 1 is the distance, 0 is here
            float x = (hash(n + 1) % 2000 / 1000f - 1) * w * 0.35f, y = (hash(n + 9000) % 2000 / 1000f - 1) * h * 0.35f;
            float near = 1 / (far + 0.06f), before = 1 / (far + 0.075f); // the tail is where it just was
            paint.setColor(alpha(theme.digits[i % 4], (int) (210 * Math.min(1, (1 - far) * 2.5f))));
            paint.setStrokeWidth(size * 0.0016f * (1 + near * 0.35f));
            canvas.drawLine(w / 2f + x * before, h / 2f + y * before, w / 2f + x * near, h / 2f + y * near, paint);
        }
    }

    /** Jelly beans adrift, after the one hidden in Android. */
    private void beans(int w, int h, float t, Face.Theme theme) {
        paint.setAntiAlias(true);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        float size = Math.min(w, h);
        for (int i = 0; i < 16; i++) {
            float r = size * (0.045f + hash(i + 60) % 50 / 1000f), room = r * 4;
            float speed = size * (0.02f + hash(i + 20) % 40 / 1000f);
            float x = (hash(i) % 1000 / 1000f * (w + room) + t * speed) % (w + room) - room / 2;
            if (i % 2 == 1) x = w - x;
            float y = h * (hash(i + 300) % 1000 / 1000f) + size * 0.04f * (float) Math.sin(t / 3 + i);
            canvas.save();
            canvas.rotate(hash(i + 90) % 360 + t * (hash(i + 5) % 24 - 12), x, y);
            RectF bend = new RectF(x - r * 1.5f, y - r * 0.4f, x + r * 1.5f, y + r * 2.6f);
            paint.setStrokeWidth(r * 1.5f);
            paint.setColor(alpha(theme.digits[i % 4], 105));
            canvas.drawArc(bend, 235, 70, false, paint);
            paint.setStrokeWidth(r * 0.22f); // the shine along its back
            paint.setColor(0x40FFFFFF);
            bend.inset(-r * 0.32f, -r * 0.32f);
            canvas.drawArc(bend, 242, 26, false, paint);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.FILL);
    }

    /** Snow, the near flakes larger and faster. */
    private void snow(int w, int h, float t, Face.Theme theme) {
        paint.setAntiAlias(true);
        float size = Math.min(w, h);
        for (int i = 0; i < 130; i++) {
            float near = 0.3f + hash(i + 11) % 700 / 1000f, r = size * 0.013f * near;
            float fall = (hash(i) % 1000 / 1000f * (h + 4 * r) + t * size * 0.07f * near) % (h + 4 * r) - 2 * r;
            float x = hash(i + 400) % 1000 / 1000f * w + size * 0.035f * (float) Math.sin(t * (0.3f + near * 0.4f) + i);
            paint.setColor(alpha(theme.digits[0], (int) (190 * near)));
            canvas.drawCircle(x, fall, r, paint);
        }
    }

    /** The app's moon, going from edge to edge and changing colour each time it meets one. */
    private void bounce(int w, int h, float t, Face.Theme theme) {
        float r = Math.min(w, h) * 0.11f, speed = Math.min(w, h) * 0.11f;
        float roomX = Math.max(1, w - 2 * r), roomY = Math.max(1, h - 2 * r);
        float goneX = t * speed + roomX * 0.3f, goneY = t * speed * 0.83f + roomY * 0.6f;
        int hitsX = (int) (goneX / roomX), hitsY = (int) (goneY / roomY);
        float x = goneX % roomX, y = goneY % roomY;
        x = r + (hitsX % 2 == 0 ? x : roomX - x);
        y = r + (hitsY % 2 == 0 ? y : roomY - y);
        Path moon = new Path(), bite = new Path();
        moon.addCircle(x, y, r, Path.Direction.CW);
        bite.addCircle(x + r * 0.45f, y - r * 0.35f, r * 0.8f, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE);
        paint.setAntiAlias(true);
        paint.setColor(alpha(theme.digits[(hitsX + hitsY) % 4], 200));
        canvas.drawPath(moon, paint);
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
