package io.github.vxhxnx.volana;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

/**
 * Small moon at the top of the lock screen. It follows the position chosen for the status bar;
 * with "right of the clock" (no clock up there), it comes right after the carrier name.
 */
final class LockMoon implements ViewTreeObserver.OnPreDrawListener {
    private static final String SYSTEMUI = "com.android.systemui";

    private static LockMoon current;

    private final ViewGroup header;
    private final float density;
    private final MoonView moon;
    private final int size, position;
    private final float offset;
    private View carrier;
    /** True once the moon sits among the icons on the right. */
    private boolean inIcons;
    private int tries;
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
    static void install(FrameLayout window, MoonView moon, int size, int position,
                        float offset) {
        if (current != null) current.remove();
        current = null;
        if (moon == null) return;
        int id = window.getResources().getIdentifier("keyguard_header", "id", SYSTEMUI);
        View header = id == 0 ? null : window.findViewById(id);
        if (header instanceof RelativeLayout) {
            current = new LockMoon((ViewGroup) header, moon, size, position, offset);
        } else {
            Hook.log("Volana: haut de l'écran verrouillé introuvable: " + header);
        }
    }

    private LockMoon(ViewGroup header, MoonView moon, int size, int position, float offset) {
        this.size = size;
        this.position = position;
        this.offset = offset;
        this.header = header;
        this.moon = moon;
        density = header.getResources().getDisplayMetrics().density;
        inIcons = position >= 2 && amongIcons();
        if (!inIcons) {
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(size, size);
            lp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
            lp.addRule(RelativeLayout.CENTER_VERTICAL);
            header.addView(moon, lp);
        } else {
            moon.setTranslationX(offset);
        }
        header.getViewTreeObserver().addOnPreDrawListener(this);
    }

    private void remove() {
        header.getViewTreeObserver().removeOnPreDrawListener(this);
        detach();
    }

    private void detach() {
        if (moon.getParent() instanceof ViewGroup) ((ViewGroup) moon.getParent()).removeView(moon);
    }

    /** Same places as in the status bar: before the system icons, or around the battery. */
    private boolean amongIcons() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        lp.setMarginStart(Math.round(3 * density));
        lp.setMarginEnd(Math.round(3 * density));
        View icons = byName("system_icons");
        View battery = byName("battery");
        if (position == 2) {
            if (icons != null && icons.getParent() instanceof LinearLayout) {
                LinearLayout parent = (LinearLayout) icons.getParent();
                detach();
                parent.addView(moon, parent.indexOfChild(icons), lp);
                return true;
            }
            if (icons instanceof LinearLayout) {
                detach();
                ((LinearLayout) icons).addView(moon, 0, lp);
                return true;
            }
            return false;
        }
        if (battery == null || !(battery.getParent() instanceof LinearLayout)) return false;
        detach();
        return Hook.nearBattery(header, moon, lp, position == 4);
    }

    private View byName(String name) {
        int id = header.getResources().getIdentifier(name, "id", SYSTEMUI);
        return id == 0 ? null : header.findViewById(id);
    }

    @Override public boolean onPreDraw() {
        // An error here must never crash the system UI.
        try {
            if (inIcons) return true;
            // At boot the battery can appear after the moon: try again for a while.
            if (position >= 2 && tries < 300) {
                tries++;
                View battery = byName(position == 2 ? "system_icons" : "battery");
                if (battery != null) {
                    tries = 300;
                    moon.post(() -> {
                        if (current != this) return;
                        try {
                            if (amongIcons()) {
                                inIcons = true;
                                moon.setTranslationX(offset);
                                moon.setTranslationY(0);
                            }
                        } catch (Throwable t) {
                            Hook.log("Volana: écran verrouillé: " + t);
                        }
                    });
                }
            }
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
            if (position == 1) x = (header.getWidth() - moon.getWidth()) / 2f + offset;
            else if (icons != null) {
                x = Math.min(x + offset, icons.getLeft() - moon.getWidth() - 4 * density);
            }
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
