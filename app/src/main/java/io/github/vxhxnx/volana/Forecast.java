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
            PLACE = "place", ALLOWED = "allowed";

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

    /** A value of a series, or NaN when it is missing. */
    static double value(JSONObject series, String key, int i) {
        JSONArray values = series == null ? null : series.optJSONArray(key);
        return values == null ? Double.NaN : values.optDouble(i);
    }
}
