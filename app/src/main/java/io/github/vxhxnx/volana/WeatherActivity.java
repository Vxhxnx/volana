package io.github.vxhxnx.volana;

import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/** Forecasts hour by hour and over the week, opened from the home screen or the app icon. */
public final class WeatherActivity extends ScreenActivity {
    private static final int HOURS = 24;

    private LinearLayout content;
    private TextView status;
    private int hourlyTab, dailyTab;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        Place.load(prefs);
        theme();
        if (saved != null) {
            hourlyTab = saved.getInt("hourly");
            dailyTab = saved.getInt("daily");
        }
        frame = new android.widget.FrameLayout(this);
        newScreen(HOME, "‹  " + L.t("Météo", "Weather"));
        page.getChildAt(0).setOnClickListener(v -> finish());
        status = text("", 13);
        status.setTextColor(MUTED);
        status.setPadding(dp(6), 0, dp(6), 0);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content);

        frame.setFitsSystemWindows(true);
        frame.setBackgroundColor(BACK);
        getWindow().getDecorView().setBackgroundColor(BACK);
        setContentView(frame);

        // Choosing the weather for the status bar already gave the permission.
        if (Forecast.prefs(this).getBoolean(Forecast.ALLOWED, false)
                || prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER) {
            load(false);
        } else {
            ask();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("hourly", hourlyTab);
        state.putInt("daily", dailyTab);
    }

    private void ask() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(L.t("Afficher les prévisions ?", "Show the forecast?"))
                .setMessage(L.t("Il faut une connexion Internet. Votre position, arrondie à environ "
                        + "10 km, est envoyée au service Open-Meteo.",
                        "An Internet connection is needed. Your location, rounded to about 10 km, "
                        + "is sent to the Open-Meteo service."))
                .setNegativeButton(L.t("Non merci", "No thanks"), (d, w) -> finish())
                .setPositiveButton(L.t("Activer", "Turn on"), (d, w) -> {
                    Forecast.prefs(this).edit().putBoolean(Forecast.ALLOWED, true).apply();
                    load(true);
                })
                .setOnCancelListener(d -> finish())
                .show();
    }

    /** Shows what is stored, then asks for newer figures if they are over 30 minutes old. */
    private void load(boolean force) {
        render();
        boolean old = System.currentTimeMillis()
                - Forecast.prefs(this).getLong(Forecast.TIME, 0) > 1800000L
                || !Forecast.place().equals(Forecast.prefs(this).getString(Forecast.PLACE, null));
        if (!old && !force) return;
        status.setText(L.t("Recherche de la météo…", "Getting the weather…"));
        new Thread(() -> {
            String error = null;
            try {
                Forecast.fetch(getApplicationContext());
                Widgets.update(getApplicationContext());
                Notice.update(getApplicationContext());
            } catch (Exception e) {
                error = String.valueOf(e.getMessage());
            }
            String failed = error;
            runOnUiThread(() -> {
                render();
                if (failed != null) {
                    status.setText(L.t("Mise à jour impossible : ", "Update failed: ") + failed);
                }
            });
        }).start();
    }

    private void render() {
        content.removeAllViews();
        page = content;
        String stored = Forecast.prefs(this).getString(Forecast.DATA, null);
        // Figures of another place are not shown.
        if (stored == null || !Forecast.place().equals(
                Forecast.prefs(this).getString(Forecast.PLACE, null))) {
            status.setText(L.t("Pas encore de prévisions.", "No forecast yet."));
        } else {
            status.setText(L.t("Mise à jour : ", "Updated: ")
                    + format("d MMM HH:mm", Forecast.prefs(this).getLong(Forecast.TIME, 0)));
            try {
                JSONObject data = new JSONObject(stored);
                String raw = Forecast.prefs(this).getString(Forecast.AIR, "");
                JSONObject air = raw.isEmpty() ? null : new JSONObject(raw);
                header(data);
                hourly(data.getJSONObject("hourly"), air);
                page = content;
                daily(data.getJSONObject("daily"), air);
                page = content;
                tiles(data, air);
            } catch (JSONException e) {
                status.setText(L.t("Prévisions illisibles.", "Unreadable forecast."));
            }
        }
        page = content;
        button(page, L.t("Actualiser", "Refresh"), () -> load(true));
        note(L.t("Prévisions sans alertes officielles : en cas de cyclone, suivez le service "
                + "météo de votre pays.", "Forecasts without official warnings: in a cyclone, "
                + "follow your national weather service."));
        note("Weather data by Open-Meteo.com (CC BY 4.0)");
    }

    private void header(JSONObject data) throws JSONException {
        JSONObject now = data.getJSONObject("current"), daily = data.getJSONObject("daily");
        group(null, HERO, 30);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        final int code = now.getInt("weather_code");
        final boolean night = now.optInt("is_day", 1) == 0;
        View icon = new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                BreezyArt.init(getContext());
                SkyArt.weather(canvas, getWidth(), code, night, 0xFFFFFFFF, -1,
                        prefs.getInt(Config.SUN_STYLE, 0),
                        prefs.getInt(Config.ICONS, 0));
            }
        };
        row.addView(icon, new LinearLayout.LayoutParams(dp(76), dp(76)));
        LinearLayout values = new LinearLayout(this);
        values.setOrientation(LinearLayout.VERTICAL);
        values.setPadding(dp(16), 0, 0, 0);
        line(values, Math.round(now.getDouble("temperature_2m")) + "°", 40).setPadding(0, 0, 0, 0);
        line(values, describe(code) + "\n" + L.t("Jour ", "Day ")
                + round(Forecast.value(daily, "temperature_2m_max", 0)) + "° · "
                + L.t("Nuit ", "Night ")
                + round(Forecast.value(daily, "temperature_2m_min", 0)) + "°", 13)
                .setPadding(0, 0, 0, 0);
        row.addView(values);
        page.addView(row);
        page = content;
    }

    private void hourly(JSONObject hours, JSONObject air) throws JSONException {
        JSONArray times = hours.getJSONArray("time");
        int first = 0;
        long now = System.currentTimeMillis();
        while (first < times.length() - 1 && times.getLong(first + 1) * 1000 <= now) first++;
        int count = Math.min(HOURS, times.length() - first);
        String[] labels = new String[count], rain = new String[count];
        int[] codes = new int[count];
        boolean[] nights = new boolean[count];
        double[] temperature = new double[count], wind = new double[count],
                uv = new double[count], quality = new double[count];
        JSONObject airHours = air == null ? null : air.optJSONObject("hourly");
        for (int i = 0; i < count; i++) {
            int at = first + i;
            long time = times.getLong(at);
            labels[i] = format(L.t("H 'h'", "HH:00"), time * 1000);
            codes[i] = code(Forecast.value(hours, "weather_code", at));
            nights[i] = Forecast.value(hours, "is_day", at) == 0;
            rain[i] = percent(Forecast.value(hours, "precipitation_probability", at));
            temperature[i] = Forecast.value(hours, "temperature_2m", at);
            wind[i] = Forecast.value(hours, "wind_speed_10m", at);
            uv[i] = Forecast.value(hours, "uv_index", at);
            quality[i] = Double.NaN;
            JSONArray airTimes = airHours == null ? null : airHours.optJSONArray("time");
            for (int k = 0; airTimes != null && k < airTimes.length(); k++) {
                if (airTimes.getLong(k) == time) {
                    quality[i] = Forecast.value(airHours, "european_aqi", k);
                }
            }
        }
        // The "Now" column shows the measured weather, like the status bar.
        Forecast.Now current = Forecast.now(this);
        if (current != null && count > 0) {
            codes[0] = current.code;
            nights[0] = current.night;
            temperature[0] = current.temperature;
        }
        chart(L.t("Heure par heure", "Hour by hour"), hourlyTab, tab -> {
            hourlyTab = tab;
        }, (chart, tab) -> {
            chart.mark(0, L.t("Maint.", "Now"));
            if (tab == 0) chart.set(labels, codes, nights, temperature, null, "°", rain);
            else chart.set(labels, null, null, tab == 1 ? wind : tab == 2 ? uv : quality, null,
                    "", null);
        });
    }

    private void daily(JSONObject days, JSONObject air) throws JSONException {
        JSONArray times = days.getJSONArray("time");
        int count = times.length();
        String[] labels = new String[count], rain = new String[count];
        int[] codes = new int[count];
        double[] high = new double[count], low = new double[count], wind = new double[count],
                uv = new double[count], quality = new double[count];
        JSONObject airHours = air == null ? null : air.optJSONObject("hourly");
        String today = format("yyyyMMdd", System.currentTimeMillis());
        for (int i = 0; i < count; i++) {
            long start = times.getLong(i) * 1000;
            // Noon, so that another time zone does not change the day's name.
            String date = format("yyyyMMdd", start + 12 * 3600000L);
            labels[i] = date.equals(today) ? L.t("Auj.", "Today")
                    : format("EEE", start + 12 * 3600000L);
            codes[i] = code(Forecast.value(days, "weather_code", i));
            rain[i] = percent(Forecast.value(days, "precipitation_probability_max", i));
            high[i] = Forecast.value(days, "temperature_2m_max", i);
            low[i] = Forecast.value(days, "temperature_2m_min", i);
            wind[i] = Forecast.value(days, "wind_speed_10m_max", i);
            uv[i] = Forecast.value(days, "uv_index_max", i);
            quality[i] = Double.NaN;
            JSONArray airTimes = airHours == null ? null : airHours.optJSONArray("time");
            for (int k = 0; airTimes != null && k < airTimes.length(); k++) {
                long time = airTimes.getLong(k) * 1000;
                double v = Forecast.value(airHours, "european_aqi", k);
                if (time >= start && time < start + 86400000L && !Double.isNaN(v)) {
                    quality[i] = Double.isNaN(quality[i]) ? v : Math.max(quality[i], v);
                }
            }
        }
        chart(L.t("Sur la semaine", "Over the week"), dailyTab, tab -> {
            dailyTab = tab;
        }, (chart, tab) -> {
            chart.mark(java.util.Arrays.asList(labels).indexOf(L.t("Auj.", "Today")),
                    L.t("Auj.", "Today"));
            if (tab == 0) chart.set(labels, codes, null, high, low, "°", rain);
            else chart.set(labels, null, null, tab == 1 ? wind : tab == 2 ? uv : quality, null,
                    "", null);
        });
    }

    private interface Fill {
        void fill(ForecastChart chart, int tab);
    }

    /** A card with its tabs and a chart that scrolls sideways. */
    private void chart(String title, int selected, java.util.function.IntConsumer keep, Fill fill) {
        group(null, BLOCK, 22);
        text(title, 16).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        String[] names = {L.t("Temps", "Sky"), L.t("Vent", "Wind"), "UV", "Air"};
        String[] units = {L.t("Température et risque de pluie", "Temperature and rain chance"),
                L.t("Vent en km/h", "Wind in km/h"), L.t("Indice UV", "UV index"),
                L.t("Indice de l'air (bas = mieux)", "Air index (lower is better)")};
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(0, dp(8), 0, dp(4));
        page.addView(bar);
        TextView caption = text("", 12);
        caption.setTextColor(MUTED);
        caption.setPadding(0, 0, 0, dp(8));
        ForecastChart chart = new ForecastChart(this);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.addView(chart);
        page.addView(scroll);
        TextView[] chips = new TextView[names.length];
        java.util.function.IntConsumer choose = tab -> {
            keep.accept(tab);
            for (int i = 0; i < chips.length; i++) {
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(i == tab ? ACCENT : PILL);
                shape.setCornerRadius(dp(16));
                chips[i].setBackground(ripple(shape));
                chips[i].setTextColor(i == tab ? 0xFF1C2440 : 0xFFE4E6EF);
            }
            caption.setText(units[tab]);
            fill.fill(chart, tab);
        };
        for (int i = 0; i < names.length; i++) {
            final int tab = i;
            chips[i] = new TextView(this);
            chips[i].setText(names[i]);
            chips[i].setTextSize(13);
            chips[i].setGravity(Gravity.CENTER);
            chips[i].setPadding(0, dp(8), 0, dp(8));
            chips[i].setOnClickListener(v -> choose.accept(tab));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(6);
            bar.addView(chips[i], lp);
        }
        choose.accept(selected);
    }

    private void tiles(JSONObject data, JSONObject air) throws JSONException {
        JSONObject now = data.getJSONObject("current"), daily = data.getJSONObject("daily");
        long time = System.currentTimeMillis();
        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        long[] moon = Sky.riseSet(midnight.getTimeInMillis(), true);
        double uv = Forecast.value(daily, "uv_index_max", 0);
        double rain = Forecast.value(daily, "precipitation_sum", 0);
        double quality = air == null || air.optJSONObject("current") == null ? Double.NaN
                : air.getJSONObject("current").optDouble("european_aqi");

        LinearLayout row = tileRow();
        tile(row, L.t("Lune", "Moon"), Moon.name(Moon.phase(time)),
                clock(moon[0]) + " – " + clock(moon[1]), 17, moonPicture(time));
        tile(row, L.t("Vent", "Wind"), round(now.optDouble("wind_speed_10m")) + " km/h",
                L.t("Rafales ", "Gusts ") + round(now.optDouble("wind_gusts_10m")) + " km/h", 22,
                drawing(WIND, 0, 0xFF8EA6E8));
        row = tileRow();
        tile(row, L.t("Pluie", "Rain"), Double.isNaN(rain) ? "—"
                : String.format(L.locale(), "%.1f mm", rain), L.t("Aujourd'hui", "Today"), 22,
                drawing(DROP, 0, 0xFF5FB4FF));
        tile(row, L.t("Indice UV", "UV index"), round(uv), Double.isNaN(uv) ? ""
                : uv < 3 ? L.t("Faible", "Low") : uv < 6 ? L.t("Modéré", "Moderate")
                : uv < 8 ? L.t("Fort", "High") : uv < 11 ? L.t("Très fort", "Very high")
                : L.t("Extrême", "Extreme"), 22, drawing(RING, uv / 11, 0xFFFF9F43));
        row = tileRow();
        double humidity = now.optDouble("relative_humidity_2m");
        tile(row, L.t("Humidité", "Humidity"), round(humidity) + " %",
                L.t("Maintenant", "Now"), 22, drawing(RING, humidity / 100, 0xFF5FB4FF));
        tile(row, L.t("Qualité de l'air", "Air quality"), round(quality), Double.isNaN(quality)
                ? "" : quality <= 20 ? L.t("Bonne", "Good") : quality <= 40
                ? L.t("Correcte", "Fair") : quality <= 60 ? L.t("Moyenne", "Moderate")
                : quality <= 80 ? L.t("Mauvaise", "Poor") : L.t("Très mauvaise", "Very poor"), 22,
                drawing(RING, quality / 100, 0xFFFFC13D));
    }

    private static final int WIND = 0, DROP = 1, RING = 2;

    private View moonPicture(long time) {
        android.widget.ImageView view = new android.widget.ImageView(this);
        try {
            view.setImageBitmap(MoonRender.render(MoonView.loadTexture(this), dp(42),
                    Moon.phase(time), Sky.south(),
                    prefs.getInt(Config.TINT, Config.DEFAULT_TINT), MoonPixels.BRIGHT, false));
        } catch (java.io.IOException e) {
            // The tile stays readable without its picture.
        }
        return view;
    }

    /** Wind lines, a drop, or a ring filled up to part (0 to 1). */
    private View drawing(int kind, double part, int color) {
        return new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                android.graphics.Paint paint = new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
                paint.setColor(color);
                paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                canvas.scale(getWidth() / 54f, getWidth() / 54f);
                android.graphics.Path path = new android.graphics.Path();
                if (kind == DROP) {
                    path.moveTo(27, 6);
                    path.cubicTo(35, 19, 42, 27, 42, 35);
                    path.cubicTo(42, 55, 12, 55, 12, 35);
                    path.cubicTo(12, 27, 19, 19, 27, 6);
                    canvas.drawPath(path, paint);
                    return;
                }
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                if (kind == WIND) {
                    paint.setStrokeWidth(4);
                    path.moveTo(6, 20);
                    path.lineTo(32, 20);
                    path.arcTo(25, 6, 39, 20, 90, -270, false);
                    path.moveTo(6, 29);
                    path.lineTo(42, 29);
                    path.arcTo(35, 29, 49, 43, 270, 270, false);
                    path.moveTo(6, 38);
                    path.lineTo(22, 38);
                    canvas.drawPath(path, paint);
                    return;
                }
                paint.setStrokeWidth(7);
                paint.setColor(PILL);
                canvas.drawCircle(27, 27, 21, paint);
                if (Double.isNaN(part)) return;
                paint.setColor(color);
                canvas.drawArc(6, 6, 48, 48, -90,
                        (float) (360 * Math.max(0, Math.min(1, part))), false, paint);
            }
        };
    }

    private LinearLayout tileRow() {
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        content.addView(row, lp);
        return row;
    }

    private void tile(LinearLayout row, String title, String value, String detail, int size,
                      View picture) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(14), dp(10), dp(12), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(BLOCK);
        shape.setCornerRadius(dp(22));
        tile.setBackground(shape);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        line(words, title, 12).setTextColor(ACCENT);
        line(words, value, size).setPadding(0, 0, 0, 0);
        line(words, detail, 11).setTextColor(MUTED);
        tile.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        tile.addView(picture, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.leftMargin = dp(8);
        row.addView(tile, lp);
    }

    private static String clock(long time) {
        return time < 0 ? "—" : format("HH:mm", time);
    }

    private static String round(double value) {
        return Double.isNaN(value) ? "—" : String.format(Locale.ROOT, "%d", Math.round(value));
    }

    private static String percent(double value) {
        return Double.isNaN(value) ? "" : Math.round(value) + " %";
    }

    private static int code(double value) {
        return Double.isNaN(value) ? -1 : (int) value;
    }

    /** WMO weather code in words. */
    private static String describe(int code) {
        if (code == 0) return L.t("Ciel dégagé", "Clear sky");
        if (code <= 2) return L.t("Partiellement nuageux", "Partly cloudy");
        if (code == 3) return L.t("Couvert", "Overcast");
        if (code == 45 || code == 48) return L.t("Brouillard", "Fog");
        if (code >= 95) return L.t("Orage", "Thunderstorm");
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return L.t("Neige", "Snow");
        if (code >= 80) return L.t("Averses", "Showers");
        return code >= 61 ? L.t("Pluie", "Rain") : L.t("Bruine", "Drizzle");
    }
}
