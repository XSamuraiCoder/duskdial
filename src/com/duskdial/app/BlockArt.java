package com.duskdial.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.Calendar;

/**
 * The little pictures on Block widgets. Each is drawn in one colour, solid and faint, so it suits
 * every theme and the red night, and each shows the widget's value where it can.
 */
final class BlockArt {
    private final Canvas c;
    private final Paint paint;
    private final float x, y, r;
    private final int color;

    private BlockArt(Canvas c, Paint paint, float x, float y, float r, int color) {
        this.c = c;
        this.paint = paint;
        this.x = x;
        this.y = y;
        this.r = r;
        this.color = color;
    }

    /**
     * Draws inside the square of half-width r around (x, y). `done` is how far along the value is,
     * 0 to 1; `flag` is waxing for the moon, charging for the battery, set for the alarm.
     */
    static void draw(Canvas c, Paint paint, int type, float x, float y, float r, int color,
            float done, boolean flag, Calendar now) {
        new BlockArt(c, paint, x, y, r, color).draw(type, Math.max(0, Math.min(1, done)), flag, now);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void draw(int type, float done, boolean flag, Calendar now) {
        switch (type) {
            case Widget.MONTH:
            case Widget.DATE: // a tear-off calendar page
                faint();
                round(-.75f, -.7f, .75f, .85f, .18f);
                solid();
                round(-.75f, -.7f, .75f, -.3f, .18f);
                line(-.4f, -.9f, -.4f, -.55f, .13f);
                line(.4f, -.9f, .4f, -.55f, .13f);
                for (int i = 0; i < 12; i++) {
                    if (i < done * 12) solid();
                    else faint();
                    dot(-.45f + i % 4 * .3f, -.02f + i / 4 * .28f, .08f);
                }
                break;
            case Widget.BATTERY:
            case Widget.FULL:
                faint();
                round(-.55f, -.75f, .55f, .9f, .2f);
                round(-.22f, -.95f, .22f, -.75f, .07f);
                solid();
                round(-.4f, .75f - 1.35f * done, .4f, .75f, .09f);
                if (flag) {
                    // Stands out from the charge behind it, and stays dim in the red night.
                    paint.setColor(done < .5f ? color
                            : android.graphics.Color.luminance(color) < .045f ? 0xFFFFFFFF : 0xFF101014);
                    shape(.1f, -.45f, -.25f, .12f, -.02f, .12f, -.1f, .55f, .27f, -.04f, .02f, -.04f);
                }
                break;
            case Widget.ALARM: // a twin-bell alarm clock, ringing when one is set
                solid();
                arc(-.55f, -.55f, .32f, 135, 180);
                arc(.55f, -.55f, .32f, 225, 180);
                line(-.45f, .7f, -.62f, .92f, .13f);
                line(.45f, .7f, .62f, .92f, .13f);
                faint();
                dot(0, .12f, .7f);
                solid();
                ring(0, .12f, .7f, .12f);
                line(0, .12f, 0, -.3f, .11f);
                line(0, .12f, .3f, .12f, .11f);
                if (flag) {
                    line(-.95f, -.15f, -.9f, .2f, .07f);
                    line(.95f, -.15f, .9f, .2f, .07f);
                }
                break;
            case Widget.SLEEP: // a sleeping crescent under the stars
                solid();
                moon(-.15f, .1f, .72f, .28f, true);
                star(.55f, -.55f, .22f);
                star(.72f, .25f, .13f);
                faint();
                star(-.7f, -.62f, .15f);
                break;
            case Widget.COUNTDOWN: // the flag climbs the hill as the day gets closer
                faint();
                shape(-1, .9f, -.15f, -.1f, .7f, .9f);
                shape(.05f, .9f, .55f, .3f, 1, .9f);
                solid();
                float fx = -.85f + .7f * done, fy = .72f - .82f * done;
                line(fx, fy, fx, fy - .7f, .09f);
                shape(fx, fy - .72f, fx + .55f, fy - .54f, fx, fy - .36f);
                break;
            case Widget.CITY: { // a skyline, under the sun or the moon as it is there
                solid();
                if (done >= .25f && done < .75f) dot(.45f, -.5f, .3f);
                else moon(.45f, -.5f, .32f, .35f, true);
                faint();
                round(-.95f, -.05f, -.55f, .9f, .05f);
                round(-.05f, -.3f, .35f, .9f, .05f);
                solid();
                round(-.5f, -.6f, -.1f, .9f, .05f);
                round(.4f, .2f, .9f, .9f, .05f);
                break;
            }
            case Widget.MOON: // the real phase
                faint();
                dot(0, 0, .85f);
                solid();
                moon(0, 0, .85f, done, flag);
                break;
            case Widget.WEATHER: {
                int kind = Math.round(done * 10); // it only takes 0 to 1
                boolean alone = kind == Weather.CLEAR;
                if (alone || kind == Weather.CLOUDY) { // sun or moon, small behind a cloud
                    float x = alone ? 0 : .4f, y = alone ? 0 : -.4f, s = alone ? .5f : .34f;
                    solid();
                    if (flag) {
                        dot(x, y, s);
                        for (int i = 0; i < 8; i++) {
                            float dx = (float) Math.cos(i * Math.PI / 4), dy = (float) Math.sin(i * Math.PI / 4);
                            line(x + dx * s * 1.4f, y + dy * s * 1.4f, x + dx * s * 1.8f, y + dy * s * 1.8f, .1f);
                        }
                    } else {
                        moon(x, y, s * 1.4f, .3f, true);
                    }
                }
                if (alone) break;
                float up = kind <= Weather.OVERCAST ? .2f : -.2f;
                if (kind == Weather.CLOUDY || kind == Weather.OVERCAST) solid();
                else faint();
                Path cloud = new Path();
                cloud.addRoundRect(x - .85f * r, y + (up - .05f) * r, x + .85f * r, y + (up + .5f) * r, .28f * r,
                        .28f * r, Path.Direction.CW);
                Path puff = new Path();
                puff.addCircle(x - .28f * r, y + (up - .05f) * r, .4f * r, Path.Direction.CW);
                puff.addCircle(x + .3f * r, y + (up + .02f) * r, .32f * r, Path.Direction.CW);
                cloud.op(puff, Path.Op.UNION);
                c.drawPath(cloud, paint);
                solid();
                if (kind == Weather.FOG) {
                    line(-.7f, .55f, .7f, .55f, .1f);
                    line(-.45f, .85f, .45f, .85f, .1f);
                } else if (kind == Weather.RAIN) {
                    for (int i = -1; i < 2; i++) line(i * .45f + .08f, .5f, i * .45f - .08f, .9f, .12f);
                } else if (kind == Weather.SNOW) {
                    for (int i = -1; i < 2; i++) dot(i * .45f, i == 0 ? .85f : .6f, .1f);
                } else if (kind == Weather.STORM) {
                    shape(.1f, .1f, -.3f, .65f, 0, .65f, -.12f, 1.05f, .32f, .48f, .03f, .48f);
                }
                break;
            }
            case Widget.STOPWATCH:
                faint();
                dot(0, .15f, .75f);
                solid();
                round(-.2f, -.98f, .2f, -.8f, .05f);
                line(0, .15f, (float) Math.sin(done * 2 * Math.PI) * .5f,
                        .15f - (float) Math.cos(done * 2 * Math.PI) * .5f, .12f);
                break;
            case Widget.FOCUS: // a tomato timer
                faint();
                dot(0, .15f, .75f);
                solid();
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(r * .13f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                c.drawArc(box(0, .15f, .75f), -90, 360 * done, false, paint);
                paint.setStyle(Paint.Style.FILL);
                shape(0, -.55f, -.45f, -.78f, -.12f, -.74f, 0, -.98f, .12f, -.74f, .45f, -.78f);
                break;
            case Widget.NOTE: // a pencil over ruled lines
                faint();
                line(-.8f, .3f, .2f, .3f, .1f);
                line(-.8f, .6f, .6f, .6f, .1f);
                line(-.8f, .9f, .35f, .9f, .1f);
                solid();
                line(-.15f, -.1f, .6f, -.85f, .3f);
                shape(-.37f, .12f, -.26f, -.21f, -.04f, .01f);
                break;
            case Widget.WATTS:
                faint();
                dot(0, 0, .9f);
                solid();
                shape(.2f, -.8f, -.45f, .12f, -.03f, .12f, -.2f, .8f, .45f, -.12f, .03f, -.12f);
                break;
            case Widget.HEAT: // a thermometer
                faint();
                line(0, -.7f, 0, .45f, .42f);
                dot(0, .55f, .4f);
                solid();
                dot(0, .55f, .26f);
                line(0, .45f, 0, .45f - 1.15f * done, .18f);
                line(.42f, -.55f, .65f, -.55f, .08f);
                line(.42f, -.2f, .57f, -.2f, .08f);
                line(.42f, .15f, .65f, .15f, .08f);
                break;
            case Widget.YEAR: { // a tree through the seasons
                int month = now.get(Calendar.MONTH);
                faint();
                line(-.8f, .9f, .8f, .9f, .08f);
                solid();
                line(0, .9f, 0, .1f, .16f);
                line(0, .45f, -.3f, .15f, .1f);
                line(0, .3f, .3f, 0, .1f);
                if (month == 11 || month < 2) { // bare, with snow falling
                    line(0, .1f, -.35f, -.45f, .09f);
                    line(0, .1f, .35f, -.45f, .09f);
                    line(0, .1f, 0, -.65f, .09f);
                    dot(-.65f, -.55f, .07f);
                    dot(.65f, -.2f, .07f);
                    dot(.3f, -.8f, .07f);
                    dot(-.7f, .25f, .07f);
                } else {
                    faint();
                    dot(-.35f, -.15f, .42f);
                    dot(.35f, -.15f, .42f);
                    dot(0, -.45f, .48f);
                    solid();
                    if (month < 5) { // blossom
                        dot(-.3f, -.35f, .09f);
                        dot(.25f, -.55f, .09f);
                        dot(.4f, -.1f, .09f);
                    } else if (month > 7) { // leaves coming down
                        dot(-.7f, .4f, .09f);
                        dot(.6f, .65f, .09f);
                    }
                }
                break;
            }
            case Widget.NEW_YEAR: // fireworks, the last one bursting as the day comes near
                solid();
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                    line(-.25f + dx * .2f, -.25f + dy * .2f, -.25f + dx * .55f, -.25f + dy * .55f, .09f);
                }
                faint();
                line(-.25f, .15f, -.1f, .9f, .08f);
                star(.6f, .1f, .26f);
                line(.6f, .45f, .4f, .9f, .08f);
                solid();
                star(.55f, -.7f, .16f);
                break;
            case Widget.GREETING:
            case Widget.DAY: { // the sun crossing the sky, then the moon
                boolean up = done >= .25f && done < .75f;
                float along = up ? (done - .25f) * 2 : ((done + .25f) % 1) * 2;
                double angle = Math.PI * (1 - along);
                float sx = (float) Math.cos(angle) * .75f, sy = .65f - (float) Math.sin(angle) * 1.15f;
                faint();
                arcLine(0, .65f, .75f, 1.15f);
                line(-.95f, .72f, .95f, .72f, .09f);
                solid();
                if (up) dot(sx, sy, .27f);
                else moon(sx, sy, .3f, .35f, true);
                break;
            }
            case Widget.WEEK: { // seven days, filled up to today
                int today = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;
                for (int i = 0; i < 7; i++) {
                    float left = -.95f + i * .28f, height = i < 5 ? 1.3f : .85f;
                    if (i <= today) solid();
                    else faint();
                    round(left, .75f - height, left + .2f, .75f, .1f);
                }
                break;
            }
            case Widget.WEEKEND: // a beach umbrella in the sun
                faint();
                dot(.62f, -.62f, .28f);
                line(-.9f, .85f, .9f, .85f, .14f);
                solid();
                line(-.15f, -.15f, .15f, .82f, .1f);
                c.save();
                c.rotate(-17, x - r * .18f, y - r * .15f);
                arc(-.18f, -.1f, .75f, 180, 180);
                c.restore();
                break;
            case Widget.STORAGE: // three drawers, filled as space is free
                for (int i = 0; i < 3; i++) {
                    float top = .4f - i * .55f;
                    faint();
                    round(-.75f, top, .75f, top + .42f, .14f);
                    float part = Math.max(0, Math.min(1, done * 3 - i));
                    solid();
                    if (part > 0) round(-.75f, top, -.75f + 1.5f * part, top + .42f, .14f);
                }
                break;
            default:
                break;
        }
    }

    private void solid() {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void faint() {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((color & 0x00FFFFFF) | 0x48000000);
    }

    private RectF box(float cx, float cy, float radius) {
        return new RectF(x + (cx - radius) * r, y + (cy - radius) * r,
                x + (cx + radius) * r, y + (cy + radius) * r);
    }

    private void dot(float cx, float cy, float radius) {
        c.drawCircle(x + cx * r, y + cy * r, radius * r, paint);
    }

    private void ring(float cx, float cy, float radius, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * r);
        dot(cx, cy, radius);
        paint.setStyle(Paint.Style.FILL);
    }

    private void arc(float cx, float cy, float radius, float from, float sweep) {
        c.drawArc(box(cx, cy, radius), from, sweep, false, paint);
    }

    /** The upper half of an ellipse, as a line. */
    private void arcLine(float cx, float cy, float across, float up) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * .08f);
        c.drawArc(new RectF(x + (cx - across) * r, y + (cy - up) * r,
                x + (cx + across) * r, y + (cy + up) * r), 180, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void round(float left, float top, float right, float bottom, float corner) {
        c.drawRoundRect(x + left * r, y + top * r, x + right * r, y + bottom * r,
                corner * r, corner * r, paint);
    }

    private void line(float x1, float y1, float x2, float y2, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width * r);
        c.drawLine(x + x1 * r, y + y1 * r, x + x2 * r, y + y2 * r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void shape(float... points) {
        Path path = new Path();
        path.moveTo(x + points[0] * r, y + points[1] * r);
        for (int i = 2; i < points.length; i += 2) path.lineTo(x + points[i] * r, y + points[i + 1] * r);
        path.close();
        c.drawPath(path, paint);
    }

    private void star(float cx, float cy, float size) {
        float in = size * .28f;
        shape(cx, cy - size, cx + in, cy - in, cx + size, cy, cx + in, cy + in,
                cx, cy + size, cx - in, cy + in, cx - size, cy, cx - in, cy - in);
    }

    /** The lit part of a moon: a half circle closed by the curve where night begins. */
    private void moon(float cx, float cy, float radius, float lit, boolean waxing) {
        float edge = Math.abs(1 - 2 * lit) * radius;
        Path path = new Path();
        path.arcTo(box(cx, cy, radius), -90, 180, true);
        path.arcTo(new RectF(x + (cx - edge) * r, y + (cy - radius) * r,
                x + (cx + edge) * r, y + (cy + radius) * r), 90, lit > .5f ? 180 : -180);
        path.close();
        c.save();
        if (!waxing) c.scale(-1, 1, x + cx * r, y + cy * r);
        c.drawPath(path, paint);
        c.restore();
    }
}
