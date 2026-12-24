package io.github.vxhxnx.volana;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class Hook implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static final String TAG = "lune_view";
    private final Set<TextView> clocks = Collections.newSetFromMap(new WeakHashMap<>());
    private boolean receiverReady;
    private boolean described;
    private Bitmap texture;
    private FrameLayout lockWindow;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEMUI.equals(lpparam.packageName)) return;
        log("Volana 2.3: chargé dans System UI");
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.systemui.statusbar.policy.Clock", lpparam.classLoader,
                    "onAttachedToWindow", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            TextView clock = (TextView) param.thisObject;
                            clock.post(() -> safeAttach(clock));
                            // Au démarrage, la batterie et le pourcentage arrivent après
                            // l'horloge : on replace la lune plusieurs fois.
                            for (long delay : new long[]{3000, 10000, 30000}) {
                                clock.postDelayed(() -> {
                                    if (clock.isAttachedToWindow() && statusBar(clock) != null) {
                                        safeAttach(clock);
                                    }
                                }, delay);
                            }
                        }
                    });
            log("Volana: horloge accrochée");
        } catch (Throwable t) {
            log("Volana: horloge introuvable: " + t);
        }
    }

    // Une erreur ici ne doit jamais faire planter l'interface système.
    private void safeAttach(TextView clock) {
        try {
            attach(clock);
        } catch (Throwable t) {
            log("Volana: " + t);
        }
    }

    /** Journal de Vector/LSPosed et journal Android (repris par « Partager le journal »). */
    static void log(String message) {
        XposedBridge.log(message);
        android.util.Log.i("Volana", message);
    }

    private static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext()
                .getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
    }

    /** La barre d'état seulement, pas l'horloge du volet des réglages rapides. */
    private static ViewGroup statusBar(View view) {
        for (ViewParent p = view.getParent(); p instanceof View; p = p.getParent()) {
            for (Class<?> c = p.getClass(); c != null; c = c.getSuperclass()) {
                if (c.getName().endsWith(".PhoneStatusBarView")) return (ViewGroup) p;
            }
        }
        return null;
    }

    private static String ancestors(View view) {
        StringBuilder out = new StringBuilder();
        for (ViewParent p = view.getParent(); p instanceof View; p = p.getParent()) {
            out.append(p.getClass().getName()).append(" > ");
        }
        return out.toString();
    }

    /** Structure de la barre d'état (noms de classes et d'identifiants), pour les autres ROM. */
    private static String tree(View view, int depth) {
        StringBuilder out = new StringBuilder(view.getClass().getSimpleName());
        if (view.getId() > 0) {
            try {
                out.append('#').append(view.getResources().getResourceEntryName(view.getId()));
            } catch (RuntimeException ignored) {
                // Identifiant sans nom.
            }
        }
        if (view instanceof ViewGroup && depth < 6) {
            ViewGroup group = (ViewGroup) view;
            out.append('[');
            for (int i = 0; i < group.getChildCount(); i++) {
                out.append(i > 0 ? " " : "").append(tree(group.getChildAt(i), depth + 1));
            }
            out.append(']');
        }
        return out.toString();
    }

    private Bitmap texture(Context context) {
        if (texture == null) {
            try {
                texture = MoonView.loadTexture(
                        context.createPackageContext("io.github.vxhxnx.volana", 0));
            } catch (Throwable t) {
                log("Volana: image réaliste illisible, style simple: " + t);
            }
        }
        return texture;
    }

    private static TextView shownClock(ViewGroup bar, TextView fallback) {
        TextView left = null;
        for (String name : new String[]{"clock", "clock_center", "clock_right"}) {
            int id = bar.getResources().getIdentifier(name, "id", SYSTEMUI);
            View view = id == 0 ? null : bar.findViewById(id);
            if (!(view instanceof TextView)) continue;
            if (view.getVisibility() == View.VISIBLE) return (TextView) view;
            if (left == null) left = (TextView) view;
        }
        // Aucune visible pour l'instant (démarrage) : celle de gauche, puis les rappels corrigent.
        return left != null ? left : fallback;
    }

    private void attach(TextView clock) {
        ViewGroup bar = statusBar(clock);
        if (bar == null) {
            FrameLayout window = LockMoon.windowOf(clock);
            if (window != null) {
                register(clock.getContext().getApplicationContext());
                if (window != lockWindow) {
                    lockWindow = window;
                    attachLock();
                }
            }
            log("Volana: horloge hors barre d'état: " + ancestors(clock));
            return;
        }
        clocks.add(clock);
        // LineageOS a trois horloges (gauche, centre, droite) : se repérer sur celle affichée,
        // quelle que soit celle qui a déclenché l'appel.
        clock = shownClock(bar, clock);
        Context context = clock.getContext();
        register(context.getApplicationContext());

        if (!described) {
            described = true;
            log("Volana: barre " + tree(bar, 0));
        }

        View old;
        while ((old = bar.findViewWithTag(TAG)) != null) ((ViewGroup) old.getParent()).removeView(old);

        SharedPreferences p = prefs(context);
        float density = context.getResources().getDisplayMetrics().density;
        int size = Math.round(p.getInt(Config.SIZE, Config.DEFAULT_SIZE) * density);
        int gap = Math.round(3 * density);
        int position = p.getInt(Config.POSITION, 0);

        MoonView moon = moon(context, clock, p);
        if (position == 1) moon.hideOnKeyguard();
        log("Volana: affichage position " + position + ", style "
                + p.getInt(Config.STYLE, 0));
        moon.setTag(TAG);
        moon.setTranslationX(p.getInt(Config.OFFSET, 0) * density);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.gravity = Gravity.CENTER_VERTICAL;
        lp.setMarginStart(gap);
        lp.setMarginEnd(gap);

        if (position == 2) {
            int id = context.getResources().getIdentifier("system_icons", "id", SYSTEMUI);
            View icons = id == 0 ? null : bar.findViewById(id);
            if (icons != null && icons.getParent() instanceof LinearLayout) {
                LinearLayout parent = (LinearLayout) icons.getParent();
                parent.addView(moon, parent.indexOfChild(icons), lp);
                return;
            }
            log("Volana: icônes système introuvables, position A utilisée");
        }
        if (position == 3 || position == 4) {
            if (nearBattery(bar, moon, lp, position == 4)) return;
            log("Volana: batterie introuvable, position A utilisée");
        }
        if (position == 1 && bar instanceof FrameLayout) {
            bar.addView(moon, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            return;
        }
        ViewGroup parent = (ViewGroup) clock.getParent();
        if (parent instanceof LinearLayout) {
            parent.addView(moon, parent.indexOfChild(clock) + 1, lp);
        } else {
            log("Volana: conteneur inattendu " + parent.getClass().getName());
        }
    }

    private void attachLock() {
        if (lockWindow == null) return;
        try {
            Context context = lockWindow.getContext();
            SharedPreferences p = prefs(context);
            MoonView moon = p.getBoolean(Config.LOCK_TOP, true) ? moon(context, null, p) : null;
            float density = context.getResources().getDisplayMetrics().density;
            LockMoon.install(lockWindow, moon,
                    Math.round(Math.max(16, p.getInt(Config.SIZE, Config.DEFAULT_SIZE)) * density));
        } catch (Throwable t) {
            log("Volana: écran verrouillé: " + t);
        }
    }

    private MoonView moon(Context context, TextView clock, SharedPreferences p) {
        Place.load(p);
        int style = p.getInt(Config.STYLE, 0);
        MoonView moon = new MoonView(context, clock, Sky.south(),
                style > 0 ? texture(context) : null,
                p.getInt(Config.TINT, Config.DEFAULT_TINT), style,
                p.getLong(Config.RED_UNTIL, 0),
                p.getBoolean(Config.EVENTS, true), p.getLong(Config.COMET_UNTIL, 0));
        moon.options(Look.sky(p), p.getBoolean(Config.HALO, false),
                p.getBoolean(Config.ANIM, true), p.getBoolean(Config.SPARKS, true),
                p.getInt(Config.SPARK_SIZE, 0));
        return moon;
    }

    /**
     * D : juste avant le pourcentage (à défaut, avant la batterie).
     * E : tout au bout, après la batterie et le pourcentage, qu'il soit dedans ou à côté.
     */
    private boolean nearBattery(ViewGroup bar, MoonView moon, LinearLayout.LayoutParams lp,
                                boolean after) {
        int id = bar.getResources().getIdentifier("battery", "id", SYSTEMUI);
        View battery = id == 0 ? null : bar.findViewById(id);
        if (battery == null || !(battery.getParent() instanceof LinearLayout)) return false;
        LinearLayout container = (LinearLayout) battery.getParent();
        View percent = percentIn(battery);
        // Pourcentage séparé de la batterie : le chercher à côté, puis un niveau plus haut.
        ViewParent around = container;
        for (int level = 0; percent == null && level < 2 && around instanceof ViewGroup;
             level++, around = around.getParent()) {
            percent = percentIn((View) around);
        }
        if (after) {
            LinearLayout target = container;
            if (percent != null) {
                // Remonter jusqu'au bloc horizontal qui contient la batterie et le pourcentage.
                for (ViewParent p = container; p instanceof View && p != bar; p = p.getParent()) {
                    if (p instanceof LinearLayout && contains((View) p, percent)) {
                        target = (LinearLayout) p;
                        break;
                    }
                }
            }
            log("Volana: lune au bout de " + describe(target));
            target.addView(moon, lp);
            return true;
        }
        if (percent != null && percent.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) percent.getParent();
            log("Volana: lune placée avant le pourcentage");
            parent.addView(moon, parent.indexOfChild(percent), lp);
            return true;
        }
        log("Volana: pourcentage introuvable, lune avant la batterie dans "
                + describe(container));
        container.addView(moon, container.indexOfChild(battery), lp);
        return true;
    }

    private static View percentIn(View view) {
        if (view instanceof TextView) {
            return ((TextView) view).getText().toString().contains("%") ? view : null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = percentIn(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean contains(View parent, View child) {
        for (ViewParent p = child.getParent(); p instanceof View; p = p.getParent()) {
            if (p == parent) return true;
        }
        return false;
    }

    /** Pour le journal : le bloc et ce qu'il contient. */
    private static String describe(ViewGroup group) {
        StringBuilder out = new StringBuilder(group.getClass().getSimpleName()).append(" [");
        for (int i = 0; i < group.getChildCount(); i++) {
            out.append(' ').append(group.getChildAt(i).getClass().getSimpleName());
        }
        return out.append(" ]").toString();
    }

    /** Reçoit les réglages de l'application et les applique sans redémarrer. */
    private void register(Context context) {
        if (receiverReady || context == null) return;
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                prefs(c).edit()
                        .putInt(Config.POSITION, i.getIntExtra(Config.POSITION, 0))
                        .putInt(Config.SIZE, i.getIntExtra(Config.SIZE, Config.DEFAULT_SIZE))
                        .putInt(Config.OFFSET, i.getIntExtra(Config.OFFSET, 0))
                        .putInt(Config.STYLE, i.getIntExtra(Config.STYLE, 0))
                        .putInt(Config.TINT, i.getIntExtra(Config.TINT, Config.DEFAULT_TINT))
                        .putBoolean(Config.LOCK_TOP, i.getBooleanExtra(Config.LOCK_TOP, true))
                        .putInt(Config.SKY, i.getIntExtra(Config.SKY, Look.NATURAL))
                        .putBoolean(Config.HALO, i.getBooleanExtra(Config.HALO, false))
                        .putBoolean(Config.ANIM, i.getBooleanExtra(Config.ANIM, true))
                        .putBoolean(Config.SPARKS, i.getBooleanExtra(Config.SPARKS, true))
                        .putInt(Config.SPARK_SIZE, i.getIntExtra(Config.SPARK_SIZE, 0))
                        .putLong(Config.RED_UNTIL, i.getLongExtra(Config.RED_UNTIL, 0))
                        .putBoolean(Config.EVENTS, i.getBooleanExtra(Config.EVENTS, true))
                        .putLong(Config.COMET_UNTIL, i.getLongExtra(Config.COMET_UNTIL, 0))
                        .commit();
                if (i.hasExtra(Config.LAT)) {
                    prefs(c).edit().putFloat(Config.LAT, i.getFloatExtra(Config.LAT, 0))
                            .putFloat(Config.LON, i.getFloatExtra(Config.LON, 0)).commit();
                }
                if (lockWindow != null) lockWindow.post(Hook.this::attachLock);
                for (TextView clock : clocks.toArray(new TextView[0])) {
                    if (clock.isAttachedToWindow()) clock.post(() -> safeAttach(clock));
                }
            }
        }, new IntentFilter(Config.ACTION), Config.PERMISSION, null, Context.RECEIVER_EXPORTED);
        // L'application demande si le module est chargé.
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (isOrderedBroadcast()) setResultCode(Activity.RESULT_OK);
            }
        }, new IntentFilter(Config.PING), Config.PERMISSION, null, Context.RECEIVER_EXPORTED);
        receiverReady = true;
    }
}
