package io.github.vxhxnx.volana;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * Small drawings: sun, stars, horizon and weather. Each one fills a square of the given side,
 * drawn on a 66 × 66 grid. t = seconds of animation, negative when still.
 * color = the clock's color, so that the drawings stay visible on a light bar.
 */
final class SkyArt {
    private static final int YELLOW = 0xFFFFC13D, ORANGE = 0xFFFF9F43, BLUE = 0xFF5FB4FF;

    private SkyArt() {}

    private static Paint paint() {
        return new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    private static void begin(Canvas canvas, float side) {
        canvas.save();
        canvas.scale(side / 66f, side / 66f);
    }

    private static void line(Canvas canvas, float x1, float y1, float x2, float y2, float width,
                             int color) {
        Paint p = paint();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        canvas.drawLine(x1, y1, x2, y2, p);
    }

    private static int alpha(int color, float a) {
        return (color & 0xFFFFFF) | Math.round(255 * Math.max(0f, Math.min(1f, a))) << 24;
    }

    private static void rays(Canvas canvas, float x, float y, int count, double turn, float from,
                             float to, float width, int color) {
        for (int i = 0; i < count; i++) {
            double a = turn + i * 2 * Math.PI / count;
            line(canvas, x + (float) Math.cos(a) * from, y + (float) Math.sin(a) * from,
                    x + (float) Math.cos(a) * to, y + (float) Math.sin(a) * to, width, color);
        }
    }

    private static void disc(Canvas canvas, float x, float y, float r) {
        Paint p = paint();
        p.setShader(new RadialGradient(x - r * 0.3f, y - r * 0.4f, r * 1.6f,
                0xFFFFF0A8, 0xFFFFAB2E, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, r, p);
    }

    private static void glow(Canvas canvas, float x, float y, float r, int color, float strength) {
        Paint p = paint();
        p.setShader(new RadialGradient(x, y, r, new int[]{alpha(color, strength),
                alpha(color, strength), alpha(color, 0)}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, r, p);
    }

    /** 0 to 1 and back, once per period. */
    private static float wave(float t, float period) {
        return t < 0 ? 0.5f : (float) (1 - Math.cos(2 * Math.PI * t / period)) / 2;
    }

    /** style: 0 = turning rays, 1 = breathing halo, 2 = twinkling rays. */
    static void sun(Canvas canvas, float side, int style, float t) {
        begin(canvas, side);
        float k = wave(t, 2.5f);
        if (style == 1) {
            glow(canvas, 33, 33, 24 + 9 * k, YELLOW, 0.45f + 0.4f * k);
            disc(canvas, 33, 33, 18);
        } else if (style == 2) {
            rays(canvas, 33, 33, 8, 0, 21, 25 + 6 * k, 4.5f, YELLOW);
            rays(canvas, 33, 33, 8, Math.PI / 8, 21, 31 - 6 * k, 4.5f, ORANGE);
            disc(canvas, 33, 33, 15);
        } else {
            rays(canvas, 33, 33, 8, t < 0 ? 0 : t * Math.PI / 10, 21, 30, 5.5f, YELLOW);
            disc(canvas, 33, 33, 15);
        }
        canvas.restore();
    }

    static void horizon(Canvas canvas, float side, int color) {
        begin(canvas, side);
        line(canvas, 8, 46, 58, 46, 5, alpha(color, 0.65f));
        Paint p = paint();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(4);
        p.setColor(alpha(color, 0.5f));
        canvas.drawArc(22, 33, 44, 55, 205, 130, false, p);
        canvas.restore();
    }

    /** Morning and evening: the sun sits on the horizon. */
    static void lowSun(Canvas canvas, float side, int color) {
        begin(canvas, side);
        canvas.save();
        canvas.clipRect(0, 0, 66, 44);
        rays(canvas, 33, 44, 12, Math.PI, 23, 30, 4, YELLOW);
        disc(canvas, 33, 44, 18);
        canvas.restore();
        line(canvas, 5, 47, 61, 47, 4.5f, alpha(color, 0.8f));
        canvas.restore();
    }

    /** progress goes from 0 to 1: the sun comes up, or goes down. */
    static void sunEvent(Canvas canvas, float side, boolean rising, float progress) {
        float eased = (float) (1 - Math.cos(Math.PI * progress)) / 2;
        float up = rising ? eased : 1 - eased;
        float y = 66 - 36 * up;
        begin(canvas, side);
        canvas.save();
        canvas.clipRect(0, 0, 66, 46);
        glow(canvas, 33, y, 30, ORANGE, 0.7f);
        rays(canvas, 33, y, 12, Math.PI + up * 0.5, 19, 19 + 9 * up, 3.5f, alpha(YELLOW, up));
        disc(canvas, 33, y, 15);
        canvas.restore();
        line(canvas, 5, 49, 61, 49, 4.5f, 0xFFFFC98A);
        canvas.restore();
    }

    /** A four-pointed star. */
    private static void star(Canvas canvas, float x, float y, float r, float phase, float t,
                             int color) {
        float k = t < 0 ? 0.7f : (float) (1 + Math.sin(2 * Math.PI * (t / 2.5f + phase))) / 2;
        float q = r * 1.7f * (0.65f + 0.45f * k);
        Path path = new Path();
        path.moveTo(x, y - q);
        path.quadTo(x, y, x + q, y);
        path.quadTo(x, y, x, y + q);
        path.quadTo(x, y, x - q, y);
        path.quadTo(x, y, x, y - q);
        path.close();
        Paint p = paint();
        p.setColor(alpha(color, 0.45f + 0.55f * k));
        canvas.drawPath(path, p);
    }

    static void stars(Canvas canvas, float side, int color, float t) {
        begin(canvas, side);
        star(canvas, 33, 32, 11, 0, t, color);
        star(canvas, 13, 17, 6, 0.35f, t, color);
        star(canvas, 52, 49, 6.5f, 0.65f, t, color);
        star(canvas, 52, 13, 4.5f, 0.2f, t, color);
        star(canvas, 15, 51, 4.5f, 0.8f, t, color);
        canvas.restore();
    }

    private static void cloud(Canvas canvas, float dx, float dy, float k, boolean grey,
                              boolean lightBar) {
        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(k, k);
        Path path = new Path();
        path.addCircle(17, 37, 11, Path.Direction.CW);
        path.addCircle(29, 29, 15, Path.Direction.CW);
        path.addCircle(46, 37.5f, 11.5f, Path.Direction.CW);
        path.addRect(17, 36, 46, 49, Path.Direction.CW);
        int top = lightBar ? (grey ? 0xFF7D879F : 0xFF9AA6C4) : (grey ? 0xFFC3CBDC : 0xFFFFFFFF);
        int bottom = lightBar ? (grey ? 0xFF4F586E : 0xFF6B7590) : (grey ? 0xFF7D879F : 0xFFB8C4E0);
        Paint p = paint();
        p.setShader(new LinearGradient(0, 14, 0, 49, top, bottom, Shader.TileMode.CLAMP));
        canvas.drawPath(path, p);
        canvas.restore();
    }

    private static void drops(Canvas canvas, float t, int color, float... xs) {
        for (int i = 0; i < xs.length; i++) {
            float x = xs[i], y = 50, a = 1;
            if (t >= 0) {
                float k = (t * 1.2f + i / (float) xs.length) % 1;
                x -= k * 4;
                y = 46 + k * 9;
                a = (float) Math.sin(Math.PI * k);
            }
            line(canvas, x, y, x - 4, y + 9, 5, alpha(color, a));
        }
    }

    /** code: WMO weather code (Open-Meteo). */
    static void weather(Canvas canvas, float side, int code, boolean night, int color, float t,
                        int sunStyle, int icons) {
        boolean lightBar = ((color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255)) < 1280;
        if (icons == 1 && BreezyArt.draw(canvas, side, code, night, lightBar, t)) return;
        float drift = t < 0 ? 0 : (float) Math.sin(2 * Math.PI * t / 2.5f);
        if (code == 0) {
            if (night) stars(canvas, side, color, t);
            else sun(canvas, side, sunStyle, t);
            return;
        }
        begin(canvas, side);
        if (code <= 2) { // Partly cloudy.
            if (night) {
                star(canvas, 16, 15, 5, 0, t, color);
                star(canvas, 36, 9, 4, 0.4f, t, color);
                star(canvas, 54, 18, 5.5f, 0.7f, t, color);
                cloud(canvas, -2 + 4 * drift, 10, 1, false, lightBar);
            } else {
                rays(canvas, 42, 22, 8, t < 0 ? 0 : t * Math.PI / 10, 15, 21, 3.5f, YELLOW);
                disc(canvas, 42, 22, 11);
                cloud(canvas, -2 + 3 * drift, 8, 1, false, lightBar);
            }
        } else if (code == 3) {
            cloud(canvas, 16 - 4 * drift, -4, 0.75f, true, lightBar);
            cloud(canvas, -2 + 3 * drift, 8, 1, false, lightBar);
        } else if (code == 45 || code == 48) { // Fog.
            cloud(canvas, 1 + 2 * drift, -10, 1, false, lightBar);
            int mist = lightBar ? 0xFF6B7590 : 0xFFC9D1E6;
            line(canvas, 12 + 4 * drift, 46, 48 + 4 * drift, 46, 5, mist);
            line(canvas, 18 - 4 * drift, 54, 55 - 4 * drift, 54, 5, mist);
            line(canvas, 12 + 4 * drift, 62, 42 + 4 * drift, 62, 5, mist);
        } else if (code >= 95) { // Thunderstorm.
            cloud(canvas, 1, -7, 1, true, lightBar);
            drops(canvas, t, BLUE, 22, 52);
            Path bolt = new Path();
            bolt.moveTo(34, 36);
            bolt.lineTo(25, 51);
            bolt.lineTo(32, 51);
            bolt.lineTo(29, 63);
            bolt.lineTo(42, 45);
            bolt.lineTo(34, 45);
            bolt.lineTo(39, 36);
            bolt.close();
            Paint p = paint();
            boolean dim = t >= 0 && !(t > 0.4f && t < 0.7f) && !(t > 0.9f && t < 1.1f) && t < 2;
            p.setColor(alpha(0xFFFFD234, dim ? 0.35f : 1f));
            canvas.drawPath(bolt, p);
        } else if ((code >= 71 && code <= 77) || code == 85 || code == 86) { // Snow.
            cloud(canvas, 1, -6, 1, true, lightBar);
            float[] xs = {22, 34, 46};
            Paint p = paint();
            p.setColor(lightBar ? 0xFF6B86B8 : 0xFFFFFFFF);
            for (int i = 0; i < xs.length; i++) {
                float k = t < 0 ? 0.5f : (t * 0.6f + i / 3f) % 1;
                canvas.drawCircle(xs[i], 47 + 14 * k, 3.5f, p);
            }
        } else { // Drizzle, rain and showers.
            cloud(canvas, 1, -6, 1, true, lightBar);
            drops(canvas, t, BLUE, 25, 36, 47);
        }
        canvas.restore();
    }
}
