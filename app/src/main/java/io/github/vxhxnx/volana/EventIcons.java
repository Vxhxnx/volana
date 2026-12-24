package io.github.vxhxnx.volana;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Les petits dessins des événements, dans un carré de côté s. */
final class EventIcons {
    private static final int GOLD = 0xFFFFD68C;

    private EventIcons() {}

    private static void circle(Canvas c, Paint p, int color, float x, float y, float r) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    private static void line(Canvas c, Paint p, int color, float width,
                             float x1, float y1, float x2, float y2) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setStrokeWidth(width);
        c.drawLine(x1, y1, x2, y2, p);
    }

    static void draw(Canvas canvas, Paint p, int type, float x, float y, float s) {
        p.setStrokeCap(Paint.Cap.ROUND);
        float cx = x + s / 2, cy = y + s / 2;
        if (type == Events.METEORS) {
            line(canvas, p, 0xFFFFE9A8, s * 0.1f, x + s * 0.12f, y + s * 0.14f,
                    x + s * 0.68f, y + s * 0.68f);
            circle(canvas, p, 0xFFFFE9A8, x + s * 0.72f, y + s * 0.72f, s * 0.17f);
        } else if (type == Events.COMET) {
            int blue = 0xFF9FD8FF;
            line(canvas, p, blue, s * 0.07f, x + s * 0.08f, y + s * 0.34f, x + s * 0.58f, y + s * 0.58f);
            line(canvas, p, blue, s * 0.07f, x + s * 0.34f, y + s * 0.08f, x + s * 0.66f, y + s * 0.52f);
            line(canvas, p, blue, s * 0.07f, x + s * 0.12f, y + s * 0.12f, x + s * 0.62f, y + s * 0.62f);
            circle(canvas, p, blue, x + s * 0.70f, y + s * 0.70f, s * 0.22f);
        } else if (type == Events.ECLIPSE) {
            circle(canvas, p, 0xFFD0553A, cx, cy, s * 0.36f);
        } else if (type == Events.SUPERMOON) {
            Look.glow(canvas, p, cx, cy, s * 0.28f, s * 0.5f, Look.GOLD, 0.85f);
            circle(canvas, p, 0xFFFFF0D2, cx, cy, s * 0.30f);
        } else if (type == Events.MICROMOON) {
            Look.glow(canvas, p, cx, cy, s * 0.18f, s * 0.4f, Look.BLUE, 0.85f);
            circle(canvas, p, 0xFFE4ECFF, cx, cy, s * 0.20f);
        } else if (type == Events.SEASON) {
            circle(canvas, p, GOLD, cx, cy, s * 0.2f);
            for (int k = 0; k < 8; k++) {
                float dx = (float) Math.cos(k * Math.PI / 4), dy = (float) Math.sin(k * Math.PI / 4);
                line(canvas, p, GOLD, s * 0.07f, cx + dx * s * 0.31f, cy + dy * s * 0.31f,
                        cx + dx * s * 0.44f, cy + dy * s * 0.44f);
            }
        } else if (type == Events.VENUS || type == Events.MERCURY) {
            int tone = type == Events.VENUS ? 0xFFFFF5D7 : 0xFFD2C8BE;
            line(canvas, p, tone, s * 0.05f, cx, y + s * 0.08f, cx, y + s * 0.92f);
            line(canvas, p, tone, s * 0.05f, x + s * 0.08f, cy, x + s * 0.92f, cy);
            circle(canvas, p, tone, cx, cy, s * 0.19f);
        } else if (type == Events.SOLAR) {
            circle(canvas, p, GOLD, cx, cy, s * 0.42f);
            circle(canvas, p, 0xFF46464F, cx, cy, s * 0.31f);
        } else if (type == Events.NEARMOON) {
            int white = 0xFFFFFAE6;
            line(canvas, p, white, s * 0.05f, cx, y + s * 0.08f, cx, y + s * 0.92f);
            line(canvas, p, white, s * 0.05f, x + s * 0.08f, cy, x + s * 0.92f, cy);
            circle(canvas, p, white, cx, cy, s * 0.19f);
        } else if (type == Events.PLANETS) {
            circle(canvas, p, 0xFFFFFAE6, x + s * 0.30f, y + s * 0.66f, s * 0.18f);
            circle(canvas, p, 0xFFFFBE82, x + s * 0.72f, y + s * 0.34f, s * 0.15f);
        }
        p.setStyle(Paint.Style.FILL);
    }
}
