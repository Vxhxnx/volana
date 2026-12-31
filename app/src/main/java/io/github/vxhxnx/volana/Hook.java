package io.github.vxhxnx.volana;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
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
    private boolean lockTapHooked;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEMUI.equals(lpparam.packageName)) return;
        log("Volana 2.4.5: chargé dans System UI");
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.systemui.statusbar.policy.Clock", lpparam.classLoader,
                    "onAttachedToWindow", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            TextView clock = (TextView) param.thisObject;
                            clock.post(() -> safeAttach(clock));
                            // At boot, the battery and percentage appear after
                            // the clock: the moon is repositioned several times.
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
        try {
            hookTap(lpparam.classLoader);
        } catch (Throwable t) {
            log("Volana: toucher indisponible: " + t);
        }
    }

    /**
     * A tap on the icon opens the forecast. Touches are only watched: swiping down for the
     * notifications works as before.
     */
    private void hookTap(ClassLoader loader) {
        Class<?> bar = XposedHelpers.findClass(
                "com.android.systemui.statusbar.phone.PhoneStatusBarView", loader);
        XposedBridge.hookMethod(XposedHelpers.findMethodBestMatch(bar, "dispatchTouchEvent",
                MotionEvent.class), new XC_MethodHook() {
            private float x, y;
            private boolean onIcon, kept;

            @Override protected void afterHookedMethod(MethodHookParam param) {
                try {
                    // The method may be inherited from a class shared with other views.
                    if (!bar.isInstance(param.thisObject)) return;
                    ViewGroup view = (ViewGroup) param.thisObject;
                    MotionEvent event = (MotionEvent) param.args[0];
                    int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN) {
                        x = event.getRawX();
                        y = event.getRawY();
                        onIcon = onIcon(view, x);
                        // Keep receiving the gesture if nobody else wants it.
                        kept = onIcon && Boolean.FALSE.equals(param.getResult());
                    }
                    if (kept) param.setResult(true);
                    if (!onIcon) return;
                    float slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                    if (Math.abs(event.getRawX() - x) > slop
                            || Math.abs(event.getRawY() - y) > slop
                            || action == MotionEvent.ACTION_CANCEL
                            || action == MotionEvent.ACTION_POINTER_DOWN) {
                        onIcon = false;
                    } else if (action == MotionEvent.ACTION_UP) {
                        onIcon = false;
                        if (event.getEventTime() - event.getDownTime() < 500) {
                            open(view.getContext());
                        }
                    }
                } catch (Throwable t) {
                    log("Volana: toucher: " + t);
                }
            }
        });
    }

    /**
     * The same tap on the lock screen, whose touches go to the shade window. Nothing is
     * changed there: the gesture is only watched.
     */
    private void hookLockTap(Class<?> window) {
        if (lockTapHooked) return;
        lockTapHooked = true;
        try {
            XposedBridge.hookMethod(XposedHelpers.findMethodBestMatch(window, "dispatchTouchEvent",
                    MotionEvent.class), new XC_MethodHook() {
                private float x, y;
                private boolean onMoon;

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject != lockWindow) return;
                        MotionEvent event = (MotionEvent) param.args[0];
                        int action = event.getActionMasked();
                        if (action == MotionEvent.ACTION_DOWN) {
                            x = event.getRawX();
                            y = event.getRawY();
                            onMoon = onLockMoon(lockWindow.getContext(), x, y);
                        }
                        if (!onMoon) return;
                        float slop = ViewConfiguration.get(lockWindow.getContext())
                                .getScaledTouchSlop();
                        if (Math.abs(event.getRawX() - x) > slop
                                || Math.abs(event.getRawY() - y) > slop
                                || action == MotionEvent.ACTION_CANCEL
                                || action == MotionEvent.ACTION_POINTER_DOWN) {
                            onMoon = false;
                        } else if (action == MotionEvent.ACTION_UP) {
                            onMoon = false;
                            if (event.getEventTime() - event.getDownTime() < 500) {
                                open(lockWindow.getContext());
                            }
                        }
                    } catch (Throwable t) {
                        log("Volana: toucher verrouillé: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            log("Volana: toucher verrouillé indisponible: " + t);
        }
    }

    private static boolean onLockMoon(Context context, float x, float y) {
        SharedPreferences p = prefs(context);
        if (!p.getBoolean(Config.TAP, false) || !p.getBoolean(Config.TAP_LOCK, false)) return false;
        View icon = LockMoon.shown();
        if (icon == null
                || !context.getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            return false;
        }
        int[] at = new int[2];
        icon.getLocationOnScreen(at);
        float more = 12 * context.getResources().getDisplayMetrics().density;
        return x >= at[0] - more && x <= at[0] + icon.getWidth() + more
                && y >= at[1] - more && y <= at[1] + icon.getHeight() + more;
    }

    private static boolean onIcon(ViewGroup bar, float x) {
        Context context = bar.getContext();
        if (!prefs(context).getBoolean(Config.TAP, false)) return false;
        View icon = bar.findViewWithTag(TAG);
        if (icon == null || !icon.isShown() || icon.getWidth() == 0) return false;
        if (context.getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        int[] at = new int[2];
        icon.getLocationOnScreen(at);
        // A bit wider than the icon, which is small.
        float more = 8 * context.getResources().getDisplayMetrics().density;
        return x >= at[0] - more && x <= at[0] + icon.getWidth() + more;
    }

    private static void open(Context context) {
        context.startActivity(new Intent()
                .setClassName("io.github.vxhxnx.volana", "io.github.vxhxnx.volana.PopupActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    // An error here must never crash the system UI.
    private void safeAttach(TextView clock) {
        try {
            attach(clock);
        } catch (Throwable t) {
            log("Volana: " + t);
        }
    }

    /** Vector/LSPosed log and Android log (collected by "Share log"). */
    static void log(String message) {
        XposedBridge.log(message);
        android.util.Log.i("Volana", message);
    }

    private static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext()
                .getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
    }

    /** The status bar only, not the clock of the quick settings panel. */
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

    /** Status bar structure (class names and identifiers), for other ROMs. */
    private static String tree(View view, int depth) {
        StringBuilder out = new StringBuilder(view.getClass().getSimpleName());
        if (view.getId() > 0) {
            try {
                out.append('#').append(view.getResources().getResourceEntryName(view.getId()));
            } catch (RuntimeException ignored) {
                // Identifier without a name.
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
        // None visible yet (boot): the left one, then the callbacks correct it.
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
        // LineageOS has three clocks (left, center, right): use the one being shown,
        // whichever one triggered the call.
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
            hookLockTap(lockWindow.getClass());
            LockMoon.install(lockWindow, moon,
                    Math.round(Math.max(16, p.getInt(Config.SIZE, Config.DEFAULT_SIZE)) * density),
                    p.getInt(Config.POSITION, 0), p.getInt(Config.OFFSET, 0) * density);
        } catch (Throwable t) {
            log("Volana: écran verrouillé: " + t);
        }
    }

    private MoonView moon(Context context, TextView clock, SharedPreferences p) {
        Place.load(p);
        try {
            BreezyArt.init(context.createPackageContext("io.github.vxhxnx.volana", 0));
        } catch (Throwable t) {
            log("Volana: icônes Breezy illisibles, style Volana: " + t);
        }
        int style = p.getInt(Config.STYLE, 0);
        MoonView moon = new MoonView(context, clock, Sky.south(),
                style > 0 ? texture(context) : null,
                p.getInt(Config.TINT, Config.DEFAULT_TINT), style,
                p.getLong(Config.RED_UNTIL, 0),
                p.getBoolean(Config.EVENTS, true), p.getLong(Config.COMET_UNTIL, 0));
        moon.options(Look.sky(p), p.getBoolean(Config.HALO, false),
                p.getBoolean(Config.ANIM, true), p.getBoolean(Config.SPARKS, true),
                p.getInt(Config.SPARK_SIZE, 0));
        moon.sky(new SkyState(p));
        return moon;
    }

    /**
     * D: just before the percentage (failing that, before the battery).
     * E: at the very end, after the battery and percentage, whether it is inside or beside it.
     */
    static boolean nearBattery(ViewGroup bar, MoonView moon, LinearLayout.LayoutParams lp,
                                boolean after) {
        int id = bar.getResources().getIdentifier("battery", "id", SYSTEMUI);
        View battery = id == 0 ? null : bar.findViewById(id);
        if (battery == null || !(battery.getParent() instanceof LinearLayout)) return false;
        LinearLayout container = (LinearLayout) battery.getParent();
        View percent = percentIn(battery);
        // Percentage separate from the battery: look beside it, then one level up.
        ViewParent around = container;
        for (int level = 0; percent == null && level < 2 && around instanceof ViewGroup;
             level++, around = around.getParent()) {
            percent = percentIn((View) around);
        }
        if (after) {
            LinearLayout target = container;
            if (percent != null) {
                // Walk up to the horizontal block that holds the battery and percentage.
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

    /** For the log: the block and what it contains. */
    private static String describe(ViewGroup group) {
        StringBuilder out = new StringBuilder(group.getClass().getSimpleName()).append(" [");
        for (int i = 0; i < group.getChildCount(); i++) {
            out.append(' ').append(group.getChildAt(i).getClass().getSimpleName());
        }
        return out.append(" ]").toString();
    }

    /** Receives the app settings and applies them without a restart. */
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
                        .putBoolean(Config.TAP, i.getBooleanExtra(Config.TAP, false))
                        .putBoolean(Config.TAP_LOCK, i.getBooleanExtra(Config.TAP_LOCK, false))
                        .putBoolean(Config.FORECAST_WANTED,
                                i.getBooleanExtra(Config.FORECAST_WANTED, false))
                        .putBoolean(Config.SUN_PREVIEW_SET,
                                i.getBooleanExtra(Config.SUN_PREVIEW_SET, false))
                        .putInt(Config.SKY, i.getIntExtra(Config.SKY, Look.NATURAL))
                        .putBoolean(Config.HALO, i.getBooleanExtra(Config.HALO, false))
                        .putBoolean(Config.ANIM, i.getBooleanExtra(Config.ANIM, true))
                        .putBoolean(Config.SPARKS, i.getBooleanExtra(Config.SPARKS, true))
                        .putInt(Config.SPARK_SIZE, i.getIntExtra(Config.SPARK_SIZE, 0))
                        .putLong(Config.RED_UNTIL, i.getLongExtra(Config.RED_UNTIL, 0))
                        .putBoolean(Config.EVENTS, i.getBooleanExtra(Config.EVENTS, true))
                        .putLong(Config.COMET_UNTIL, i.getLongExtra(Config.COMET_UNTIL, 0))
                        .putInt(Config.ABSENT, i.getIntExtra(Config.ABSENT, 0))
                        .putLong(Config.ABSENT_UNTIL, i.getLongExtra(Config.ABSENT_UNTIL, 0))
                        .putInt(Config.SUN_STYLE, i.getIntExtra(Config.SUN_STYLE, 0))
                        .putInt(Config.MOTION, i.getIntExtra(Config.MOTION, 1))
                        .putInt(Config.ICONS, i.getIntExtra(Config.ICONS, 0))
                        .putBoolean(Config.SUNRISE, i.getBooleanExtra(Config.SUNRISE, false))
                        .putBoolean(Config.SUNSET, i.getBooleanExtra(Config.SUNSET, false))
                        .putLong(Config.SUN_PREVIEW_UNTIL,
                                i.getLongExtra(Config.SUN_PREVIEW_UNTIL, 0))
                        .putBoolean(Config.WEATHER_TEMP, i.getBooleanExtra(Config.WEATHER_TEMP, false))
                        .putInt(Config.WEATHER_SIZE, i.getIntExtra(Config.WEATHER_SIZE, 0))
                        .putInt(Config.TEMP_PLACE, i.getIntExtra(Config.TEMP_PLACE, 0))
                        .putInt(Config.TEMP_SIZE,
                                i.getIntExtra(Config.TEMP_SIZE, Config.DEFAULT_TEMP_SIZE))
                        .putInt(Config.WEATHER_CODE, i.getIntExtra(Config.WEATHER_CODE, 0))
                        .putInt(Config.WEATHER_DEG, i.getIntExtra(Config.WEATHER_DEG, 0))
                        .putLong(Config.WEATHER_TIME, i.getLongExtra(Config.WEATHER_TIME, 0))
                        .putInt(Config.WEATHER_EVERY, i.getIntExtra(Config.WEATHER_EVERY, 0))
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
        // Android delays background jobs: the system UI, always running, asks the app to
        // refresh an old weather when the screen turns on, then every minute it stays on.
        IntentFilter times = new IntentFilter(Intent.ACTION_SCREEN_ON);
        times.addAction(Intent.ACTION_TIME_TICK);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                SharedPreferences p = prefs(c);
                if (p.getInt(Config.ABSENT, 0) != SkyState.MODE_WEATHER
                        && !p.getBoolean(Config.TAP, false)
                        && !p.getBoolean(Config.FORECAST_WANTED, false)) return;
                boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
                if (!on && !c.getSystemService(android.os.PowerManager.class).isInteractive()) {
                    return;
                }
                long limit = on ? 900000L : Config.every(p);
                if (System.currentTimeMillis() - p.getLong(Config.WEATHER_TIME, 0)
                        < limit - 30000L) return;
                c.sendBroadcast(new Intent(Config.STALE)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        .setClassName("io.github.vxhxnx.volana",
                                "io.github.vxhxnx.volana.Stale"));
            }
        }, times, Context.RECEIVER_NOT_EXPORTED);
        // The app asks whether the module is loaded.
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (isOrderedBroadcast()) setResultCode(Activity.RESULT_OK);
            }
        }, new IntentFilter(Config.PING), Config.PERMISSION, null, Context.RECEIVER_EXPORTED);
        receiverReady = true;
    }
}
