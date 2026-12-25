package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.HashMap;

/**
 * Weather icons of Breezy Weather (LGPL-3.0, see assets/breezy/LICENSE): layered pictures.
 * The movements follow Breezy's animator files, modified to loop: rain, sleet and snow keep
 * falling and the bolt flashes. t = seconds, negative when still.
 */
final class BreezyArt {
    private static final float PERIOD = 2.5f;

    private static AssetManager assets;
    private static final HashMap<String, Bitmap> pictures = new HashMap<>();

    private BreezyArt() {}

    /** context = Volana's own, also from inside the system UI. */
    static synchronized void init(Context context) {
        if (assets == null) assets = context.getAssets();
    }

    private static synchronized Bitmap picture(String name) {
        Bitmap b = pictures.get(name);
        if (b == null && assets != null) {
            try (java.io.InputStream in = assets.open("breezy/" + name + ".png")) {
                b = BitmapFactory.decodeStream(in);
                pictures.put(name, b);
            } catch (java.io.IOException e) {
                android.util.Log.w("Volana", "breezy " + name, e);
            }
        }
        return b;
    }

    private static String name(int code, boolean night) {
        if (code == 0) return night ? "clear_night" : "clear_day";
        if (code <= 2) return night ? "partly_cloudy_night" : "partly_cloudy_day";
        if (code == 3) return "cloudy";
        if (code == 45 || code == 48) return "fog";
        if (code >= 95) return "thunderstorm";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "snow";
        if (code == 56 || code == 57 || code == 66 || code == 67) return "sleet";
        return "rain";
    }

    private static int layers(String name) {
        switch (name) {
            case "clear_night":
            case "fog": return 1;
            case "clear_day":
            case "cloudy":
            case "partly_cloudy_night": return 2;
            default: return 3;
        }
    }

    /** False when the pictures cannot be read: the caller then draws Volana's own. */
    static boolean draw(Canvas canvas, float side, int code, boolean night, boolean lightBar,
                        float t) {
        String name = name(code, night);
        int count = layers(name);
        Bitmap[] parts = new Bitmap[count];
        for (int i = 0; i < count; i++) {
            parts[i] = picture(count == 1 ? name : name + "_" + (i + 1));
            if (parts[i] == null) return false;
        }
        for (int layer = count; layer >= 1; layer--) {
            float[] s = {0, 0, 0, 1, 1}; // x, y (on 300), rotation, scale, alpha
            if (t >= 0) move(s, name, layer, t);
            if (s[3] < 0.02f || s[4] <= 0) continue;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setAlpha(Math.round(255 * Math.min(1f, s[4])));
            // White clouds would vanish on a light bar.
            boolean pale = name.equals("fog") || name.equals("cloudy")
                    || layer == 1 && !name.startsWith("clear");
            if (lightBar && pale) paint.setColorFilter(new LightingColorFilter(0xFF8A93AA, 0));
            canvas.save();
            canvas.translate(s[0] * side / 300f, s[1] * side / 300f);
            canvas.rotate(s[2], side / 2, side / 2);
            canvas.scale(s[3], s[3], side / 2, side / 2);
            canvas.drawBitmap(parts[layer - 1], null, new RectF(0, 0, side, side), paint);
            canvas.restore();
        }
        return true;
    }

    private static void move(float[] s, String name, int layer, float time) {
        float ms = (time % PERIOD) * 1000;
        boolean falls = name.equals("rain") || name.equals("sleet") || name.equals("snow");
        if (falls && layer > 1 || name.equals("thunderstorm") && layer == 3) {
            float length = name.equals("snow") ? PERIOD : PERIOD / 2;
            float q = (time / length + (layer == 2 ? 0 : 0.5f)) % 1;
            s[1] = -45 * (1 - q);
            s[4] = Math.min(1f, Math.min(q * 4, (1 - q) * 5));
        } else if (name.equals("thunderstorm") && layer == 2) {
            boolean dim = time % PERIOD > 0.4f && time % PERIOD < 0.55f
                    || time % PERIOD > 0.75f && time % PERIOD < 0.9f;
            s[4] = dim ? 0.3f : 1f;
        } else if (name.equals("clear_day")) {
            s[3] = pulse(ms, layer == 1 ? 0.9f : 0.85f);
            if (layer == 2) s[2] = 360 * overshoot(Math.min(1f, ms / 1800));
        } else if (name.equals("partly_cloudy_day")) {
            if (layer == 1) s[0] = sway(ms, -20);
            else s[3] = pulse(ms, layer == 2 ? 0.9f : 0.85f);
            if (layer == 3) s[2] = 360 * overshoot(Math.min(1f, ms / 1800));
        } else if (name.equals("clear_night") || name.equals("partly_cloudy_night") && layer == 2) {
            s[2] = path(ms, 0, new float[]{480, -84, 420, 72, 360, -60, 300, 48, 240, -36,
                    180, 24, 120, -12, 60, 0});
        } else if (name.equals("partly_cloudy_night")) {
            s[0] = sway(ms, 20);
        } else if (name.equals("cloudy")) {
            s[0] = sway(ms, layer == 1 ? 20 : 10);
        } else if (name.equals("fog")) {
            s[0] = path(ms, 0, new float[]{450, 20, 900, 20, 450, 0});
            s[4] = path(ms, 1, new float[]{450, 0.7f, 900, 0.7f, 450, 1});
        } else if (name.equals("thunderstorm")) {
            s[0] = path(ms, 0, new float[]{225, 5, 225, -5, 110, 10, 115, -5, 110, 10, 115, -10,
                    110, 10, 115, -10, 110, 10, 115, 0});
        } else { // The cloud of rain, sleet and snow.
            s[3] = path(ms, 1, new float[]{900, 1.05f, 900, 0.95f, 450, 1});
        }
    }

    private static float smooth(float u) {
        return (float) (Math.cos((u + 1) * Math.PI) / 2 + 0.5);
    }

    private static float overshoot(float u) {
        u -= 1;
        return u * u * (3 * u + 2) + 1;
    }

    private static float pulse(float ms, float low) {
        return path(ms, 1, new float[]{900, low, 900, 1});
    }

    /** There in 0.9 s, back with an overshoot. */
    private static float sway(float ms, float far) {
        if (ms < 900) return far * smooth(ms / 900);
        return ms < 1800 ? far * (1 - overshoot((ms - 900) / 900)) : 0;
    }

    /** steps: duration in ms, value reached, and so on. */
    private static float path(float ms, float from, float[] steps) {
        for (int i = 0; i < steps.length; i += 2) {
            if (ms < steps[i]) return from + (steps[i + 1] - from) * smooth(ms / steps[i]);
            ms -= steps[i];
            from = steps[i + 1];
        }
        return from;
    }
}
