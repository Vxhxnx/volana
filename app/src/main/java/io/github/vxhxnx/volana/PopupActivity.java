package io.github.vxhxnx.volana;

import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Small window over the current screen: the weather by hour or by day. */
public final class PopupActivity extends ScreenActivity {
    private static final String BY_DAY = "popup_by_day";

    private boolean locked, unlocking, refreshing;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        Place.load(prefs);
        locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
        if (locked) {
            if (!prefs.getBoolean(Config.TAP_LOCK, false)) {
                finish();
                return;
            }
            setShowWhenLocked(true);
        }
        render();
        boolean allowed = allowed();
        boolean old = System.currentTimeMillis()
                - Forecast.prefs(this).getLong(Forecast.TIME, 0) > 1800000L
                || !Forecast.place().equals(Forecast.prefs(this).getString(Forecast.PLACE, null));
        if (allowed && old) {
            new Thread(() -> {
                Forecast.refresh(getApplicationContext());
                runOnUiThread(this::render);
            }).start();
        }
    }

    private boolean allowed() {
        return Forecast.prefs(this).getBoolean(Forecast.ALLOWED, false)
                || prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER;
    }

    private void render() {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(14), dp(14), dp(14));
        page.setBackgroundColor(BLOCK);
        boolean byDay = prefs.getBoolean(BY_DAY, false);
        Forecast.Now now = allowed() ? Forecast.now(this) : null;
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(now == null ? L.t("Météo", "Weather") : now.temperature + "° · "
                + L.t("Jour ", "Day ") + now.high + "° · " + L.t("Nuit ", "Night ") + now.low
                + "°");
        title.setTextSize(18);
        title.setTextColor(WHITE);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        long at = Forecast.prefs(this).getLong(Forecast.TIME, 0);
        TextView time = new TextView(this);
        time.setText(now == null || at == 0 ? "" : format("HH:mm", at));
        time.setTextSize(12);
        time.setTextColor(MUTED);
        head.addView(time);
        ImageView refresh = new ImageView(this);
        refresh.setImageResource(R.drawable.refresh);
        refresh.setContentDescription(L.t("Actualiser", "Refresh"));
        refresh.setOnClickListener(v -> refresh());
        head.addView(refresh, new LinearLayout.LayoutParams(dp(36), dp(36)));
        if (refreshing) {
            android.animation.ObjectAnimator turn = android.animation.ObjectAnimator
                    .ofFloat(refresh, "rotation", 0, 360);
            turn.setDuration(900);
            turn.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            turn.setInterpolator(new android.view.animation.LinearInterpolator());
            turn.start();
        }
        page.addView(head);
        String[] names = {L.t("Par heure", "By hour"), L.t("Par jour", "By day")};
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(0, dp(10), 0, dp(10));
        for (int i = 0; i < names.length; i++) {
            final boolean day = i == 1;
            TextView chip = new TextView(this);
            chip.setText(names[i]);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(0, dp(8), 0, dp(8));
            chip.setTextColor(day == byDay ? 0xFF1C2440 : WHITE);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(day == byDay ? ACCENT : 0xFF353845);
            shape.setCornerRadius(dp(16));
            chip.setBackground(ripple(shape));
            chip.setOnClickListener(v -> {
                prefs.edit().putBoolean(BY_DAY, day).apply();
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(6);
            bar.addView(chip, lp);
        }
        page.addView(bar);

        ForecastChart chart = new ForecastChart(this);
        if (allowed() && fill(chart, byDay)) {
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setFillViewport(true);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.addView(chart);
            page.addView(scroll);
        } else {
            note(L.t("Pas encore de prévisions.", "No forecast yet."));
        }
        button(page, L.t("Tout voir", "See everything"), () -> {
            KeyguardManager keyguard = getSystemService(KeyguardManager.class);
            if (!keyguard.isKeyguardLocked()) {
                openAll();
                return;
            }
            // The whole screen only opens once the phone is unlocked.
            unlocking = true;
            keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() {
                    openAll();
                }

                @Override public void onDismissCancelled() {
                    unlocking = false;
                }
            });
        });
        setContentView(page);
    }

    private void refresh() {
        if (refreshing) return;
        if (!allowed()) {
            openAll();
            return;
        }
        refreshing = true;
        render();
        long since = System.currentTimeMillis();
        new Thread(() -> {
            Forecast.refresh(getApplicationContext());
            // One turn at least, to be seen.
            android.os.SystemClock.sleep(Math.max(0, 1000 - (System.currentTimeMillis() - since)));
            runOnUiThread(() -> {
                refreshing = false;
                if (isDestroyed()) return;
                render();
                Widgets.report(this);
            });
        }).start();
    }

    private void openAll() {
        startActivity(new Intent(this, WeatherActivity.class));
        finish();
    }

    /** Opened over the lock screen, it does not stay once the screen is left. */
    @Override protected void onStop() {
        super.onStop();
        if (locked && !unlocking) finish();
    }

    /** False without a stored forecast for this place. */
    private boolean fill(ForecastChart chart, boolean byDay) {
        String stored = Forecast.prefs(this).getString(Forecast.DATA, null);
        if (stored == null || !Forecast.place().equals(
                Forecast.prefs(this).getString(Forecast.PLACE, null))) {
            return false;
        }
        try {
            JSONObject series = new JSONObject(stored)
                    .getJSONObject(byDay ? "daily" : "hourly");
            JSONArray times = series.getJSONArray("time");
            long now = System.currentTimeMillis(), step = byDay ? 86400000L : 3600000L;
            int first = 0;
            while (first < times.length() - 1 && times.getLong(first + 1) * 1000 <= now) first++;
            if (times.getLong(first) * 1000 < now - step) return false;
            int count = Math.min(byDay ? 7 : 12, times.length() - first);
            String[] labels = new String[count], rain = new String[count];
            int[] codes = new int[count];
            boolean[] nights = new boolean[count];
            double[] high = new double[count], low = byDay ? new double[count] : null;
            for (int i = 0; i < count; i++) {
                int at = first + i;
                long time = times.getLong(at) * 1000;
                labels[i] = byDay ? format("EEE", time + 12 * 3600000L)
                        : format(L.t("H 'h'", "HH:00"), time);
                double code = Forecast.value(series, "weather_code", at);
                codes[i] = Double.isNaN(code) ? -1 : (int) code;
                nights[i] = !byDay && Forecast.value(series, "is_day", at) == 0;
                double chance = Forecast.value(series, byDay ? "precipitation_probability_max"
                        : "precipitation_probability", at);
                rain[i] = Double.isNaN(chance) ? "" : Math.round(chance) + " %";
                high[i] = Forecast.value(series, byDay ? "temperature_2m_max" : "temperature_2m",
                        at);
                if (byDay) low[i] = Forecast.value(series, "temperature_2m_min", at);
            }
            // The "Now" column shows the measured weather, like the status bar.
            Forecast.Now current = byDay ? null : Forecast.now(this);
            if (current != null && count > 0) {
                codes[0] = current.code;
                nights[0] = current.night;
                high[0] = current.temperature;
            }
            chart.set(labels, codes, nights, high, low, "°", rain);
            chart.mark(0, byDay ? L.t("Auj.", "Today") : L.t("Maint.", "Now"));
            return true;
        } catch (JSONException e) {
            return false;
        }
    }
}
