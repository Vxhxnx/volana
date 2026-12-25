package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Current weather from Open-Meteo, only when the weather is chosen. */
final class Weather {
    private Weather() {}

    /** Network call: never on the main thread. */
    static synchronized void fetch(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        if (p.getInt(Config.ABSENT, 0) != SkyState.MODE_WEATHER) return;
        L.en = p.getBoolean(Config.ENGLISH, false);
        Place.load(p);
        HttpURLConnection connection = null;
        try {
            // Position rounded to a tenth of a degree (about 10 km).
            URL url = new URL(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f"
                            + "&current=temperature_2m,weather_code", Sky.LAT, Sky.LON));
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            int status = connection.getResponseCode();
            if (status != 200) throw new java.io.IOException(L.t("réponse ", "response ") + status);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) > 0 && body.size() < 100000; ) {
                    body.write(buffer, 0, n);
                }
            }
            JSONObject current = new JSONObject(body.toString("UTF-8")).getJSONObject("current");
            p.edit().putInt(Config.WEATHER_CODE, current.getInt("weather_code"))
                    .putInt(Config.WEATHER_DEG,
                            (int) Math.round(current.getDouble("temperature_2m")))
                    .putLong(Config.WEATHER_TIME, System.currentTimeMillis())
                    .remove(Config.WEATHER_ERROR)
                    .apply();
            Config.send(context, 0);
        } catch (Exception e) {
            p.edit().putString(Config.WEATHER_ERROR, String.valueOf(e.getMessage())).apply();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
