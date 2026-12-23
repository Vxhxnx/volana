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
    private static final float BELOW_HORIZON = 0.5f;

    private final TextView clock; // null hors de la barre d'état
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap texture;
    private final boolean south, pale;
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
             boolean pale, long redUntil, boolean events, long cometUntil) {
        super(context);
        this.clock = clock;
        this.south = south;
        this.texture = texture;
        this.tint = tint;
        this.style = style;
        this.pale = pale;
        this.redUntil = redUntil;
        this.events = events;
        this.cometUntil = cometUntil;
        ring.setStyle(Paint.Style.STROKE);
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
            setAlpha(pale && Sky.moonHeight(now) < 0 ? BELOW_HORIZON : 1f);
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
            if (getVisibility() != wanted) setVisibility(wanted);
        }
        return true;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(watch);
        refresh.run();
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

    /** Plus large les nuits d'événement (sauf super lune : un cercle), pour le dessin à droite. */
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // L'écran verrouillé propose toute la hauteur de la barre : seule la taille voulue compte.
        ViewGroup.LayoutParams lp = getLayoutParams();
        int height = lp != null && lp.height > 0 ? lp.height : MeasureSpec.getSize(heightSpec);
        boolean beside = event != Events.NONE && event != Events.SUPERMOON;
        setMeasuredDimension(beside ? Math.round(height * 1.9f) : height, height);
    }

    @Override protected void onDraw(Canvas canvas) {
        color = clock == null ? 0xFFFFFFFF : clock.getCurrentTextColor();
        long now = System.currentTimeMillis();
        int full = getHeight(), diameter = full;
        if (event == Events.SUPERMOON) {
            float stroke = Math.max(1f, full * 0.045f);
            ring.setColor(0xFFFFD68C);
            ring.setStrokeWidth(stroke);
            canvas.drawCircle(full / 2f, full / 2f, (full - stroke) / 2f, ring);
            diameter = full - 2 * Math.round(stroke + full * 0.055f);
            canvas.translate((full - diameter) / 2, (full - diameter) / 2);
        } else if (event != Events.NONE) {
            float side = full * 0.8f;
            EventIcons.draw(canvas, icon, event, getWidth() - side, (full - side) / 2f, side);
        }
        drawMoon(canvas, now, diameter);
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
            canvas.drawBitmap(image, (size - wanted) / 2, (size - wanted) / 2, null);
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
