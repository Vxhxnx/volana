package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Forecast and air quality from Open-Meteo, kept for when there is no connection. */
final class Forecast {
    static final String PREFS = "forecast", DATA = "data", AIR = "air", TIME = "time",
            PLACE = "place", ALLOWED = "allowed", WIDGETS = "widgets", PINNED = "pinned";

    private Forecast() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Position rounded to a tenth of a degree (about 10 km). */
    static String place() {
        return String.format(Locale.US, "latitude=%.1f&longitude=%.1f", Sky.LAT, Sky.LON);
    }

    /** Network call: never on the main thread. */
    static synchronized void fetch(Context context) throws Exception {
        String place = place();
        String data = get("https://api.open-meteo.com/v1/forecast?" + place
                + "&current=temperature_2m,weather_code,relative_humidity_2m,wind_speed_10m,"
                + "wind_gusts_10m,is_day"
                + "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m,"
                + "uv_index,is_day"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                + "precipitation_probability_max,precipitation_sum,wind_speed_10m_max,uv_index_max"
                + "&timezone=auto&timeformat=unixtime");
        new JSONObject(data).getJSONObject("daily");
        String air = "";
        try {
            air = get("https://air-quality-api.open-meteo.com/v1/air-quality?" + place
                    + "&current=european_aqi&hourly=european_aqi&forecast_days=5"
                    + "&timeformat=unixtime");
        } catch (IOException ignored) {
            // The weather stays useful without the air quality.
        }
        prefs(context).edit().putString(DATA, data).putString(AIR, air).putString(PLACE, place)
                .putLong(TIME, System.currentTimeMillis()).apply();
        // The status bar shows the same figures.
        JSONObject current = new JSONObject(data).getJSONObject("current");
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        p.edit().putInt(Config.WEATHER_CODE, current.getInt("weather_code"))
                .putInt(Config.WEATHER_DEG, (int) Math.round(current.getDouble("temperature_2m")))
                .putLong(Config.WEATHER_TIME, System.currentTimeMillis())
                .remove(Config.WEATHER_ERROR)
                .apply();
        if (p.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER
                || p.getBoolean(Config.TAP, false) || wanted(context)) {
            Config.send(context, 0);
        }
    }

    private static String get(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            int status = connection.getResponseCode();
            if (status != 200) throw new IOException(L.t("réponse ", "response ") + status);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0 && body.size() < 500000; ) {
                    body.write(buffer, 0, n);
                }
            }
            return body.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    /** The user agreed to send the position for the weather. */
    static boolean allowed(Context context) {
        return prefs(context).getBoolean(ALLOWED, false) || context.getSharedPreferences(
                Config.PREFS, Context.MODE_PRIVATE).getInt(Config.ABSENT, 0)
                == SkyState.MODE_WEATHER;
    }

    /** Whether widgets or the permanent notification need fresh figures. */
    static boolean wanted(Context context) {
        SharedPreferences p = prefs(context);
        return p.getBoolean(WIDGETS, false) || p.getBoolean(PINNED, false)
                || Widgets.forecasts(context);
    }

    /** The stored forecast, seen from the present hour. */
    static final class Now {
        int code, temperature, high, low, rain = -1;
        boolean night;
        static final int HOURS = 6;
        final long[] times = new long[HOURS];
        final int[] codes = new int[HOURS], temperatures = new int[HOURS], rains = new int[HOURS];
        final boolean[] nights = new boolean[HOURS];
    }

    /** Null without a forecast for this place that still covers the next hours. */
    static Now now(Context context) {
        SharedPreferences p = prefs(context);
        String stored = p.getString(DATA, null);
        if (stored == null || !place().equals(p.getString(PLACE, null))) return null;
        try {
            JSONObject data = new JSONObject(stored);
            JSONObject hours = data.getJSONObject("hourly"), days = data.getJSONObject("daily"),
                    current = data.getJSONObject("current");
            long time = System.currentTimeMillis();
            JSONArray times = hours.getJSONArray("time"), dates = days.getJSONArray("time");
            int first = 0, day = 0;
            while (first < times.length() - 1 && times.getLong(first + 1) * 1000 <= time) first++;
            while (day < dates.length() - 1 && dates.getLong(day + 1) * 1000 <= time) day++;
            if (first + Now.HOURS > times.length()
                    || times.getLong(first) * 1000 < time - 3600000L) {
                return null;
            }
            Now now = new Now();
            for (int i = 0; i < Now.HOURS; i++) {
                now.times[i] = times.getLong(first + i) * 1000;
                now.codes[i] = (int) value(hours, "weather_code", first + i);
                now.temperatures[i] = (int) Math.round(value(hours, "temperature_2m", first + i));
                double rain = value(hours, "precipitation_probability", first + i);
                now.rains[i] = Double.isNaN(rain) ? -1 : (int) Math.round(rain);
                now.nights[i] = value(hours, "is_day", first + i) == 0;
            }
            // The measured "now" is only used while it is recent.
            boolean recent = time - p.getLong(TIME, 0) < 3600000L;
            now.code = recent ? current.getInt("weather_code") : now.codes[0];
            now.night = recent ? current.optInt("is_day", 1) == 0 : now.nights[0];
            now.temperature = recent ? (int) Math.round(current.getDouble("temperature_2m"))
                    : now.temperatures[0];
            now.high = (int) Math.round(value(days, "temperature_2m_max", day));
            now.low = (int) Math.round(value(days, "temperature_2m_min", day));
            double rain = value(days, "precipitation_probability_max", day);
            if (!Double.isNaN(rain)) now.rain = (int) Math.round(rain);
            return now;
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** Fetches, then redraws the widgets and the notification. Never on the main thread. */
    static void refresh(Context context) {
        try {
            SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
            L.en = p.getBoolean(Config.ENGLISH, false);
            Place.load(p);
            fetch(context);
        } catch (Exception e) {
            android.util.Log.w("Volana", "forecast", e);
            context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE).edit()
                    .putString(Config.WEATHER_ERROR, String.valueOf(e.getMessage())).apply();
        }
        Widgets.update(context);
        Notice.update(context);
    }

    /** A value of a series, or NaN when it is missing. */
    static double value(JSONObject series, String key, int i) {
        JSONArray values = series == null ? null : series.optJSONArray(key);
        return values == null ? Double.NaN : values.optDouble(i);
    }
}
