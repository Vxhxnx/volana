package io.github.vxhxnx.volana;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Appearance according to the sky, glows and the animation rule. */
final class Look {
    static final int NATURAL = 0, SIMPLE = 1, FIXED = 2;
    static final int GOLD = 0xFFBE5F, SILVER = 0xBECDF0, BLUE = 0x96B9F5;

    /** Radius of the tiny stars: very small, small, medium. */
    static float sparkScale(int size) {
        return size == 2 ? 2.6f : size == 1 ? 1.8f : 1f;
    }

    private Look() {}

    /** Old "Fade below the horizon" setting turned off: the moon stays fixed. */
    static int sky(SharedPreferences p) {
        return p.getInt(Config.SKY, p.getBoolean(Config.PALE, true) ? NATURAL : FIXED);
    }

    /** Opacity for a given moon altitude, in degrees. */
    static float alpha(int sky, double height) {
        if (sky == FIXED) return 1f;
        if (height < 0) return 0.5f;
        return sky == SIMPLE ? 1f : (float) (0.5 + 0.5 * Math.min(1, height / 10));
    }

    /** Orange near the horizon in natural mode, otherwise null. */
    static ColorFilter lowTint(int sky, double height) {
        if (sky != NATURAL || height < 0 || height >= 10) return null;
        float w = (float) (height / 10);
        return scale(1f, 0.72f + 0.28f * w, 0.45f + 0.55f * w);
    }

    static ColorFilter scale(float r, float g, float b) {
        ColorMatrix m = new ColorMatrix();
        m.setScale(r, g, b, 1f);
        return new ColorMatrixColorFilter(m);
    }

    /** Animations only play at night, and never if Android has disabled them. */
    static boolean night(long now) {
        return Sky.sunHeight(now) < 0 && ValueAnimator.areAnimatorsEnabled();
    }

    static void glow(Canvas canvas, Paint paint, float cx, float cy, float inner, float outer,
                     int rgb, float strength) {
        int a = Math.round(255 * Math.max(0f, Math.min(1f, strength)));
        if (a == 0 || outer <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(cx, cy, outer,
                new int[]{a << 24 | rgb, a << 24 | rgb, rgb},
                new float[]{0f, Math.min(0.98f, inner / outer), 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, outer, paint);
        paint.setShader(null);
    }
}
