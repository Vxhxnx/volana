package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Grande lune du jour et son ciel : fixe le jour, animé la nuit. */
final class HeroView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap texture;
    private boolean south;
    private int tint, style;
    private boolean red;
    private Bitmap image;
    private boolean halo, anim, sparks;
    private int sky, event, sparkSize;
    private long checked, cometUntil;
    private boolean night;
    private float illumination;

    HeroView(Context context, Bitmap texture, boolean south, int tint, int style) {
        super(context);
        this.texture = texture;
        this.south = south;
        this.tint = tint;
        this.style = style;
    }

    void options(SharedPreferences p) {
        sky = Look.sky(p);
        halo = p.getBoolean(Config.HALO, false);
        anim = p.getBoolean(Config.ANIM, true);
        sparks = p.getBoolean(Config.SPARKS, true);
        sparkSize = p.getInt(Config.SPARK_SIZE, 0);
        cometUntil = p.getBoolean(Config.COMETS_ON, false) ? p.getLong(Config.COMET_UNTIL, 0) : 0;
        checked = 0;
        invalidate();
    }

    void update(boolean south, int tint, int style, boolean red) {
        this.south = south;
        this.tint = tint;
        this.style = style;
        this.red = red;
        image = null;
        checked = 0;
        invalidate();
    }

    /** Le ciel change lentement : on le recalcule toutes les 30 secondes au plus. */
    private void check() {
        long now = System.currentTimeMillis();
        if (checked != 0 && now - checked < 30000) return;
        checked = now;
        night = Look.night(now);
        event = Events.at(now);
        if (event == Events.NONE && cometUntil > now) event = Events.COMET;
        illumination = (float) Moon.illumination(Moon.phase(now));
        picture.setColorFilter(red ? null : Look.lowTint(sky, Sky.moonHeight(now)));
    }

    @Override protected void onDraw(Canvas canvas) {
        check();
        boolean live = anim && night;
        float t = SystemClock.uptimeMillis() / 1000f;
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, r = h * 0.36f;

        paint.setStyle(Paint.Style.FILL);
        for (int i = 1; i <= 40; i++) {
            float x = (i * 0.618034f % 1) * w;
            float y = (i * 0.414214f % 1) * h;
            float light = live ? 0.65f + 0.35f * (float) Math.sin(t * 1.6f + i * 2.4f) : 0.8f;
            paint.setColor((int) (190 * light) << 24 | 0xFFFFFF);
            if (Math.hypot(x - cx, y - cy) > r * 1.3f) canvas.drawCircle(x, y, 1 + i % 3, paint);
        }
        if (event == Events.COMET && night) comet(canvas, w * 0.14f, h * 0.16f, h);
        if (live && event == Events.METEORS) shootingStar(canvas, t % 6.4f, w, h);

        if (event == Events.SUPERMOON) {
            float breath = live ? 0.2f * (float) Math.sin(t * 1.3f) : 0;
            Look.glow(canvas, paint, cx, cy, r, r * 1.38f, Look.GOLD, 0.55f + breath);
        } else if (event == Events.MICROMOON) {
            Look.glow(canvas, paint, cx, cy, r * 0.88f, r * 1.2f, Look.BLUE, 0.5f);
        } else if (halo) {
            Look.glow(canvas, paint, cx, cy, r, r * 1.38f, Look.SILVER, 0.6f * illumination);
        }

        int size = Math.round(2 * r * (event == Events.MICROMOON ? 0.88f : 1f));
        if (image == null || image.getWidth() != size) {
            image = MoonRender.render(texture, size, red ? 0.5 : Moon.phase(System.currentTimeMillis()),
                    south, tint, style, red);
        }
        canvas.drawBitmap(image, cx - size / 2f, cy - size / 2f, picture);

        if (live) {
            cloud(canvas, (t / 46) % 1, w, h * 0.55f, h * 0.075f);
            cloud(canvas, (t / 61 + 0.5f) % 1, w, h * 0.80f, h * 0.055f);
            if (sparks) sparks(canvas, t, cx, cy, r);
            postInvalidateDelayed(50);
        }
    }

    private void comet(Canvas canvas, float x, float y, float h) {
        for (int k = 30; k >= 0; k--) {
            float f = 1 - k / 31f;
            paint.setColor((int) (255 * f * f) << 24 | 0xAAD7E6);
            canvas.drawCircle(x - k * h * 0.006f, y + k * h * 0.0026f,
                    h * 0.006f + k * h * 0.00035f, paint);
        }
    }

    private void shootingStar(Canvas canvas, float t, float w, float h) {
        if (t > 1.1f) return;
        float q = t / 1.1f;
        float x = w * (0.9f - 0.3f * q), y = h * (0.05f + 0.16f * q);
        paint.setStrokeWidth(h * 0.006f);
        for (int k = 0; k < 12; k++) {
            float f = (1 - k / 12f) * (float) Math.sin(Math.PI * q);
            paint.setColor((int) (255 * f) << 24 | 0xFFF8E1);
            canvas.drawLine(x + k * h * 0.012f, y - k * h * 0.0064f,
                    x + (k + 1) * h * 0.012f, y - (k + 1) * h * 0.0064f, paint);
        }
    }

    /** Nuage décoratif : il ne montre pas la météo. */
    private void cloud(Canvas canvas, float p, float w, float y, float height) {
        float x = p * (w + 8 * height) - 4 * height;
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(3.2f, 1f);
        Look.glow(canvas, paint, 0, 0, 0, height, 0x8288A5, 0.34f);
        Look.glow(canvas, paint, height * 0.7f, -height * 0.3f, 0, height * 0.8f, 0x8288A5, 0.28f);
        canvas.restore();
    }

    private void sparks(Canvas canvas, float t, float cx, float cy, float r) {
        float[][] dots = {{-1.25f, -0.55f, 0f}, {1.2f, -0.75f, 1.7f}, {1.35f, 0.25f, 3.1f},
                {-1.4f, 0.35f, 4.4f}, {0.95f, 0.95f, 5.6f}};
        for (float[] d : dots) {
            float age = ((t - d[2]) % 7f + 7f) % 7f / 2.2f;
            if (age >= 1) continue;
            paint.setColor((int) (180 * Math.sin(Math.PI * age)) << 24 | 0xEBEEF8);
            canvas.drawCircle(cx + d[0] * r, cy + d[1] * r, Math.max(1f, r * 0.012f) * Look.sparkScale(sparkSize), paint);
        }
    }
}
