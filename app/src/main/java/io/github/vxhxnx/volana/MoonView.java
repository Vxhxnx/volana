package io.github.vxhxnx.volana;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

/** Petite lune de la barre d'état et de l'écran verrouillé. */
final class MoonView extends View {
    private static final float BURST = 5f; // secondes d'animation

    private final TextView clock; // null hors de la barre d'état
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap texture;
    private final boolean south;
    private int sky;
    private boolean halo, anim, sparks;
    private int sparkSize;
    private long burstStart;
    private final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int tint, style;
    private final long redUntil, cometUntil;
    private final boolean events;
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int event;
    private boolean hideOnKeyguard;
    private int color;
    private Bitmap image;
    private double imagePhase;
    private boolean imageRed;

    /** Lit l'image de la lune dans l'APK ; contexte = celui de l'application. */
    static Bitmap loadTexture(Context own) throws java.io.IOException {
        try (java.io.InputStream in = own.getAssets().open("moon.png")) {
            return BitmapFactory.decodeStream(in);
        }
    }

    MoonView(Context context, TextView clock, boolean south, Bitmap texture, int tint, int style,
             long redUntil, boolean events, long cometUntil) {
        super(context);
        this.clock = clock;
        this.south = south;
        this.texture = texture;
        this.tint = tint;
        this.style = style;
        this.redUntil = redUntil;
        this.events = events;
        this.cometUntil = cometUntil;
        ring.setStyle(Paint.Style.STROKE);
    }

    void options(int sky, boolean halo, boolean anim, boolean sparks, int sparkSize) {
        this.sparkSize = sparkSize;
        this.sky = sky;
        this.halo = halo;
        this.anim = anim;
        this.sparks = sparks;
    }

    /** Quelques secondes d'animation, la nuit seulement, puis plus rien ne bouge. */
    private void burst() {
        if (!anim || !Look.night(System.currentTimeMillis())) return;
        burstStart = android.os.SystemClock.uptimeMillis();
        invalidate();
    }

    @Override public void onScreenStateChanged(int state) {
        super.onScreenStateChanged(state);
        if (state == SCREEN_STATE_ON) {
            post(refresh);
            burst();
        }
    }

    /** Position « au centre » : jamais sur l'écran verrouillé. */
    void hideOnKeyguard() {
        hideOnKeyguard = true;
    }

    // Chaque minute : lever, coucher et éclipse.
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            long now = System.currentTimeMillis();
            double height = Sky.moonHeight(now);
            setAlpha(Look.alpha(sky, height));
            picture.setColorFilter(Look.lowTint(sky, height));
            int found = events ? Events.at(now) : Events.NONE;
            if (found == Events.NONE && events && cometUntil > now) found = Events.COMET;
            if (found != event) {
                event = found;
                requestLayout();
            }
            invalidate();
            long wait = 60000L;
            if (redUntil > now) wait = Math.min(wait, redUntil - now + 100);
            postDelayed(this, wait);
        }
    };

    // Suit la couleur de l'heure (barre claire ou foncée) et le verrouillage.
    private final ViewTreeObserver.OnPreDrawListener watch = this::watchBar;

    private boolean watchBar() {
        if (clock != null && clock.getCurrentTextColor() != color) invalidate();
        // Lune de la barre d'état : masquée sur l'écran verrouillé quand celui-ci a déjà la sienne.
        if (clock != null) {
            boolean hide = (hideOnKeyguard || LockMoon.active())
                    && getContext().getSystemService(KeyguardManager.class).isKeyguardLocked();
            int wanted = hide ? INVISIBLE : VISIBLE;
            if (getVisibility() != wanted) {
                setVisibility(wanted);
                if (wanted == VISIBLE) burst();
            }
        }
        return true;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(watch);
        refresh.run();
        burst();
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(watch);
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && isAttachedToWindow()) post(refresh);
    }

    /** Marge de chaque côté pour les petites étoiles (barre d'état seulement). */
    private int margin(int height) {
        return clock != null && anim && sparks ? Math.round(height * 0.22f) : 0;
    }

    /** Plus large les nuits d'événement (sauf super lune : une lueur), pour le dessin à droite. */
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // L'écran verrouillé propose toute la hauteur de la barre : seule la taille voulue compte.
        ViewGroup.LayoutParams lp = getLayoutParams();
        int height = lp != null && lp.height > 0 ? lp.height : MeasureSpec.getSize(heightSpec);
        boolean beside = event != Events.NONE && event != Events.SUPERMOON
                && event != Events.MICROMOON;
        int content = beside ? Math.round(height * 1.9f) : height;
        setMeasuredDimension(content + 2 * margin(height), height);
    }

    @Override protected void onDraw(Canvas canvas) {
        color = clock == null ? 0xFFFFFFFF : clock.getCurrentTextColor();
        long now = System.currentTimeMillis();
        float t = burstStart == 0 ? -1 : (android.os.SystemClock.uptimeMillis() - burstStart) / 1000f;
        if (t >= BURST) {
            burstStart = 0;
            t = -1;
        }
        int full = getHeight(), pad = margin(full), diameter = full;
        canvas.save();
        canvas.translate(pad, 0);
        boolean supermoon = event == Events.SUPERMOON;
        // La lueur a besoin d'un peu de place : la lune rétrécit. Le halo : écran verrouillé seulement.
        boolean micro = event == Events.MICROMOON;
        if (supermoon || micro || (halo && clock == null)) {
            int inset = Math.round(full * (micro ? 0.15f : 0.09f));
            diameter = full - 2 * inset;
            float strength = supermoon ? 0.65f : micro ? 0.5f : 0.6f * (float) Moon.illumination(Moon.phase(now));
            if (supermoon && t >= 0 && t < 3) {
                double k = Math.sin(Math.PI * t / 3);
                strength += (float) (0.35 * k * k);
            }
            Look.glow(canvas, ring, full / 2f, full / 2f, diameter / 2f, full / 2f,
                    supermoon ? Look.GOLD : micro ? Look.BLUE : Look.SILVER, strength);
            ring.setStyle(Paint.Style.STROKE);
            canvas.translate(inset, inset);
            drawMoon(canvas, now, diameter);
            canvas.translate(-inset, -inset);
        } else {
            drawMoon(canvas, now, diameter);
        }
        if (event != Events.NONE && !supermoon && !micro) {
            float side = full * 0.8f;
            EventIcons.draw(canvas, icon, event, getWidth() - 2 * pad - side, (full - side) / 2f, side);
        }
        canvas.restore();
        if (t >= 0) {
            drawBurst(canvas, t);
            postInvalidateDelayed(50);
        }
    }

    /** Petites étoiles qui viennent et s'effacent ; étoile filante les nuits de pluie d'étoiles. */
    private void drawBurst(Canvas canvas, float t) {
        float w = getWidth(), h = getHeight(), edge = Math.max(margin(getHeight()), h * 0.12f);
        if (sparks) {
            float[][] dots = {{edge * 0.45f, h * 0.18f, 0.2f}, {w - edge * 0.4f, h * 0.12f, 1.2f},
                    {w - edge * 0.6f, h * 0.84f, 2.2f}, {edge * 0.35f, h * 0.78f, 3.2f}};
            fill.setColor(color);
            for (float[] d : dots) {
                float age = (t - d[2]) / 1.6f;
                if (age <= 0 || age >= 1) continue;
                fill.setAlpha((int) (200 * Math.sin(Math.PI * age)));
                canvas.drawCircle(d[0], d[1], Math.max(0.8f, h * 0.028f) * Look.sparkScale(sparkSize), fill);
            }
        }
        if (event == Events.METEORS && t > 0.5f && t < 1.7f) {
            float q = (t - 0.5f) / 1.2f;
            float x = w - h * 0.5f * q, y = h * 0.05f + h * 0.35f * q;
            fill.setColor(0xFFFFE9A8);
            fill.setStrokeWidth(Math.max(1f, h * 0.05f));
            fill.setAlpha((int) (255 * Math.sin(Math.PI * q)));
            canvas.drawLine(x, y, x + h * 0.35f, y - h * 0.22f, fill);
        }
    }

    private void drawMoon(Canvas canvas, long now, int size) {
        float cx = size / 2f, cy = size / 2f;
        boolean red = now < redUntil || Sky.eclipsed(now);
        double p = red ? 0.5 : Moon.phase(now);
        if (texture != null && style > 0) {
            int wanted = Math.max(1, size - 2);
            if (image == null || image.getHeight() != wanted || red != imageRed
                    || Math.abs(p - imagePhase) > 0.002) {
                image = MoonRender.render(texture, wanted, p, south, tint, style, red);
                imagePhase = p;
                imageRed = red;
            }
            canvas.drawBitmap(image, (size - wanted) / 2, (size - wanted) / 2, picture);
            return;
        }
        float stroke = Math.max(1f, size / 14f);
        float r = size / 2f - stroke;
        int paint = red ? 0xFFD0553A : color;
        fill.setColor(paint);
        ring.setColor(paint);
        ring.setAlpha(110);
        ring.setStrokeWidth(stroke);
        canvas.drawCircle(cx, cy, r, ring);

        int n = 48;
        float[] left = new float[n + 1], right = new float[n + 1], ys = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double angle = -Math.PI / 2 + Math.PI * i / n;
            double h = r * Math.cos(angle);
            double t = Math.cos(2 * Math.PI * p) * h;
            // Vue de l'hémisphère sud : la lune croissante est éclairée à gauche.
            double a = p <= 0.5 ? -h : t;
            double b = p <= 0.5 ? -t : h;
            if (!south) { double old = a; a = -b; b = -old; }
            left[i] = (float) (cx + a);
            right[i] = (float) (cx + b);
            ys[i] = (float) (cy + r * Math.sin(angle));
        }
        Path path = new Path();
        path.moveTo(left[0], ys[0]);
        for (int i = 1; i <= n; i++) path.lineTo(left[i], ys[i]);
        for (int i = n; i >= 0; i--) path.lineTo(right[i], ys[i]);
        path.close();
        canvas.drawPath(path, fill);
    }
}
