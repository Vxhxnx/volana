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

/** Small moon of the status bar and lock screen. */
final class MoonView extends View {
    private static final float BURST = 5f; // seconds of animation
    private static final float SUN_EVENT = 4f;

    private final TextView clock; // null outside the status bar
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
    // What replaces the moon when it is not in the sky, and its animations.
    private SkyState state = new SkyState();
    private int shown = SkyState.MOON;
    private long motionStart, sunStart;
    private boolean sunRising;
    private int color;
    private Bitmap image;
    private double imagePhase;
    private boolean imageRed;

    /** Reads the moon image from the APK; context = the app's own. */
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

    void sky(SkyState state) {
        this.state = state;
    }

    private static boolean animations() {
        return android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    /** Sun, stars and weather move for a few seconds. */
    private void move() {
        if (state.motion == 0 || !animations()) return;
        motionStart = android.os.SystemClock.uptimeMillis();
        invalidate();
    }

    /** Around sunrise or sunset: the sun moves again each time the screen turns on. */
    private void sunEvent() {
        if (!animations()) return;
        long now = System.currentTimeMillis();
        Boolean rising = state.sunEvent(now);
        if (rising == null) return;
        sunRising = rising;
        sunStart = android.os.SystemClock.uptimeMillis();
        invalidate();
    }

    /** Seconds since the start of an animation, or -1 once it is over. */
    private static float elapsed(long start, float length) {
        if (start == 0) return -1;
        float t = (android.os.SystemClock.uptimeMillis() - start) / 1000f;
        return t < length ? t : -1;
    }

    /** A few seconds of animation, at night only, then nothing moves anymore. */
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
            move();
            sunEvent();
        }
    }

    /** "Center" position: never on the lock screen. */
    void hideOnKeyguard() {
        hideOnKeyguard = true;
    }

    // Every minute: rise, set and eclipse.
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            long now = System.currentTimeMillis();
            double height = Sky.moonHeight(now);
            int next = now < redUntil || Sky.eclipsed(now) ? SkyState.MOON : state.show(now, height);
            // Around sunrise and sunset only the sun is shown: it never takes turns.
            Boolean rising = state.sunEvent(now);
            if (rising != null) {
                sunRising = rising;
                next = SkyState.SUN_EVENT;
            }
            if (next != shown) {
                shown = next;
                if (next == SkyState.SUN_EVENT && animations()) {
                    sunStart = android.os.SystemClock.uptimeMillis();
                }
                requestLayout();
            }
            setAlpha(shown == SkyState.MOON ? Look.alpha(sky, height) : 1f);
            picture.setColorFilter(Look.lowTint(sky, height));
            if (state.motion == 2 && shown != SkyState.MOON && shown != SkyState.SUN_EVENT && getDisplay() != null
                    && getDisplay().getState() == android.view.Display.STATE_ON) {
                move();
            }
            int found = events ? Events.at(now) : Events.NONE;
            if (found == Events.NONE && events && cometUntil > now) found = Events.COMET;
            if (found != event) {
                event = found;
                requestLayout();
            }
            invalidate();
            long wait = 60000L;
            if (redUntil > now) wait = Math.min(wait, redUntil - now + 100);
            if (state.previewUntil > now) wait = Math.min(wait, state.previewUntil - now + 100);
            if (state.sunPreviewUntil > now) {
                wait = Math.min(wait, state.sunPreviewUntil - now + 100);
            }
            postDelayed(this, wait);
        }
    };

    // Follows the clock color (light or dark bar) and the lock state.
    private final ViewTreeObserver.OnPreDrawListener watch = this::watchBar;

    private boolean watchBar() {
        // Nothing is drawn when the moon is replaced by nothing: no endless redraw.
        if (clock != null && shown != SkyState.NOTHING && clock.getCurrentTextColor() != color) {
            invalidate();
        }
        // Status bar moon: hidden on the lock screen when that one already has its own.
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
        move();
        sunEvent();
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

    /** Margin on each side for the tiny stars (status bar only). */
    private int margin(int height) {
        return clock != null && anim && sparks ? Math.round(height * 0.22f) : 0;
    }

    /** Wider on event nights (except supermoon: a glow), for the drawing on the right. */
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // The lock screen offers the full bar height: only the wanted size counts.
        ViewGroup.LayoutParams lp = getLayoutParams();
        int height = lp != null && lp.height > 0 ? lp.height : MeasureSpec.getSize(heightSpec);
        boolean beside = event != Events.NONE && event != Events.SUPERMOON
                && event != Events.MICROMOON;
        int content = beside ? Math.round(height * 1.9f) : height;
        if (shown == SkyState.MOON) {
            setMeasuredDimension(content + 2 * margin(height), height);
        } else if (shown == SkyState.NOTHING) {
            setMeasuredDimension(0, height);
        } else {
            boolean degrees = degrees(System.currentTimeMillis());
            int side = large() ? Math.round(height * state.scale()) : height;
            float width = side;
            int tall = side;
            if (degrees) {
                Paint text = temperature(height);
                width = side * state.temperatureLeft() + text.measureText(state.degrees + "°");
                tall = Math.max(side, Math.round(text.getTextSize() * 0.8f));
            }
            if (beside) width += height * 0.9f;
            setMeasuredDimension(Math.round(width), tall);
        }
    }

    /** The weather icon and the sun of sunrise and sunset share the chosen size. */
    private boolean large() {
        return shown == SkyState.WEATHER
                || (shown == SkyState.SUN_EVENT && state.mode == SkyState.MODE_WEATHER);
    }

    private boolean degrees(long now) {
        return shown == SkyState.WEATHER ? state.temperature
                : shown == SkyState.SUN_EVENT && state.degreesShown(now);
    }

    /** Its size follows the moon's, not the weather icon's, and stays readable. */
    private Paint temperature(int height) {
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        float smallest = 8 * getResources().getDisplayMetrics().density;
        text.setTextSize(Math.max(smallest, height * state.temperatureScale()));
        text.setColor(color == 0 ? 0xFFFFFFFF : color);
        text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return text;
    }

    /** Sun, stars, horizon or weather, when the moon is not in the sky. */
    private void drawSky(Canvas canvas, long now) {
        boolean loop = state.motion == 3 && animations() && isShown() && getDisplay() != null
                && getDisplay().getState() == android.view.Display.STATE_ON
                && (shown == SkyState.SUN || shown == SkyState.STARS || shown == SkyState.WEATHER);
        // Every drawing repeats exactly after 5 seconds.
        float t = loop ? (android.os.SystemClock.uptimeMillis() % 5000) / 1000f
                : elapsed(motionStart, BURST);
        int height = getHeight();
        ViewGroup.LayoutParams lp = getLayoutParams();
        int wanted = lp != null && lp.height > 0 ? lp.height : height;
        int side = large() ? Math.round(wanted * state.scale()) : height;
        if (shown == SkyState.LINE) SkyArt.horizon(canvas, side, color);
        else if (shown == SkyState.SUN) SkyArt.sun(canvas, side, state.sunStyle, t);
        else if (shown == SkyState.LOW_SUN) SkyArt.lowSun(canvas, side, color);
        else if (shown == SkyState.STARS) SkyArt.stars(canvas, side, color, t);
        else if (shown == SkyState.WEATHER) {
            SkyArt.weather(canvas, side, state.code, Sky.sunHeight(now) < 0, color, t,
                    state.sunStyle, state.icons);
        } else if (shown == SkyState.SUN_EVENT) {
            // The sun goes to the horizon, then stays there until the end of the window.
            float since = elapsed(sunStart, SUN_EVENT);
            float progress = since < 0 ? 0.5f : 0.5f * Math.min(1f, since / (SUN_EVENT - 1f));
            SkyArt.sunEvent(canvas, side, sunRising, progress);
            if (since >= 0) postInvalidateDelayed(50);
        }
        if (degrees(now)) {
            Paint text = temperature(wanted);
            // Top right: the digits touch the top of what the bar really shows (a
            // taller view is cut by its container). Beside: centred on the icon.
            float digits = text.getTextSize() * 0.74f;
            android.graphics.Rect seen = new android.graphics.Rect();
            int top = getLocalVisibleRect(seen) ? Math.max(0, seen.top) : 0;
            float baseline = state.temperatureOnTop() ? top + digits + 1
                    : (side + digits) / 2f;
            canvas.drawText(state.degrees + "°", side * state.temperatureLeft(), baseline, text);
        }
        if (event != Events.NONE && event != Events.SUPERMOON && event != Events.MICROMOON
                && shown != SkyState.NOTHING) {
            float mark = side * 0.75f;
            EventIcons.draw(canvas, icon, event, getWidth() - mark, (side - mark) / 2f, mark);
        }
        if (loop) postInvalidateDelayed(66);
        else if (t >= 0) postInvalidateDelayed(50);
    }

    @Override protected void onDraw(Canvas canvas) {
        color = clock == null ? 0xFFFFFFFF : clock.getCurrentTextColor();
        if (shown != SkyState.MOON) {
            drawSky(canvas, System.currentTimeMillis());
            return;
        }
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
        // The glow needs a bit of room: the moon shrinks. The halo: lock screen only.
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

    /** Tiny stars that come and fade away; a shooting star on meteor shower nights. */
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
            // Southern hemisphere view: the waxing moon is lit on the left.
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
