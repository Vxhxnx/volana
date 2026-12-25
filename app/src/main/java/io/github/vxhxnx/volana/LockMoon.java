package io.github.vxhxnx.volana;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

/** Small moon at the top of the lock screen, right after the carrier name. */
final class LockMoon implements ViewTreeObserver.OnPreDrawListener {
    private static final String SYSTEMUI = "com.android.systemui";

    private static LockMoon current;

    private final ViewGroup header;
    private final float density;
    private final MoonView moon;
    private View carrier;
    private boolean failed;

    /** True if the lock screen moon is in place. */
    static boolean active() {
        return current != null;
    }

    /** The lock screen moon, if it is visible. */
    static View shown() {
        return current != null && current.moon.isShown() && current.header.getAlpha() > 0.1f
                && current.moon.getWidth() > 0 ? current.moon : null;
    }

    /** Replaces the previous installation; also called when the settings change. */
    static void install(FrameLayout window, MoonView moon, int size) {
        if (current != null) current.remove();
        current = null;
        if (moon == null) return;
        int id = window.getResources().getIdentifier("keyguard_header", "id", SYSTEMUI);
        View header = id == 0 ? null : window.findViewById(id);
        if (header instanceof RelativeLayout) {
            current = new LockMoon((ViewGroup) header, moon, size);
        } else {
            Hook.log("Volana: haut de l'écran verrouillé introuvable: " + header);
        }
    }

    private LockMoon(ViewGroup header, MoonView moon, int size) {
        this.header = header;
        this.moon = moon;
        density = header.getResources().getDisplayMetrics().density;
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(size, size);
        lp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        lp.addRule(RelativeLayout.CENTER_VERTICAL);
        header.addView(moon, lp);
        header.getViewTreeObserver().addOnPreDrawListener(this);
    }

    private void remove() {
        header.getViewTreeObserver().removeOnPreDrawListener(this);
        header.removeView(moon);
    }

    private View byName(String name) {
        int id = header.getResources().getIdentifier(name, "id", SYSTEMUI);
        return id == 0 ? null : header.findViewById(id);
    }

    @Override public boolean onPreDraw() {
        // An error here must never crash the system UI.
        try {
            if (carrier == null || !carrier.isAttachedToWindow()) {
                carrier = byName("keyguard_carrier_text");
            }
            float x = 16 * density;
            if (carrier instanceof TextView && carrier.getVisibility() == View.VISIBLE) {
                TextView text = (TextView) carrier;
                float written = text.getPaint().measureText(String.valueOf(text.getText()));
                x = carrier.getLeft() + text.getPaddingStart() + written + 8 * density;
            }
            View icons = byName("status_icon_area");
            if (icons != null) x = Math.min(x, icons.getLeft() - moon.getWidth() - 4 * density);
            moon.setTranslationX(Math.round(Math.max(0, x)));
            moon.setTranslationY(carrier == null ? 0 : carrier.getPaddingTop() / 2);
        } catch (Throwable t) {
            if (!failed) Hook.log("Volana: écran verrouillé: " + t);
            failed = true;
        }
        return true;
    }

    /** Walks up to the shade window, which contains the lock screen. */
    static FrameLayout windowOf(View view) {
        for (ViewParent p = view.getParent(); p instanceof View; p = p.getParent()) {
            if (p instanceof FrameLayout
                    && p.getClass().getName().endsWith(".NotificationShadeWindowView")) {
                return (FrameLayout) p;
            }
        }
        return null;
    }
}
