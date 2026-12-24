package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Comets visible from the chosen place, based on the COBS database (cobs.si). */
final class Comets {
    private static final double LIMIT = 8; // visible with binoculars
    static final long SHOWN_FOR = 36 * 3600000L;

    private Comets() {}

    /** Network call: never on the main thread. */
    static synchronized void fetch(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        HttpURLConnection connection = null;
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        if (!prefs.getBoolean(Config.COMETS_ON, false)) return;
        Place.load(prefs);
        try {
            SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            day.setTimeZone(Sky.ZONE);
            URL url = new URL(// Position rounded to the degree: enough for comets, without revealing where you live.
                    "https://cobs.si/api/planner.api?lat=" + Math.round(Sky.LAT)
                    + "&long=" + Math.round(Sky.LON)
                    + "&alt=0&lim_mag=" + (int) LIMIT + "&min_alt=10&date=" + day.format(new Date()));
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            int code = connection.getResponseCode();
            if (code != 200) throw new java.io.IOException(L.t("réponse ", "response ") + code);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0 && body.size() < 2000000; ) {
                    body.write(buffer, 0, n);
                }
            }
            Object list = new JSONObject(body.toString("UTF-8")).opt("comet_list");
            if (list instanceof JSONObject) {
                JSONObject wrapper = (JSONObject) list;
                list = wrapper.has("objects") ? wrapper.opt("objects") : wrapper.opt("comet_list");
            }
            if (!(list instanceof JSONArray)) throw new java.io.IOException(L.t("format inattendu", "unexpected format"));
            JSONArray comets = (JSONArray) list;
            StringBuilder out = new StringBuilder();
            int count = 0;
            for (int i = 0; i < comets.length(); i++) {
                JSONObject c = comets.getJSONObject(i);
                double magnitude = c.optDouble("magnitude", Double.NaN);
                if (magnitude > LIMIT) continue;
                String name = c.optString("comet_fullname", c.optString("comet_name", L.t("Comète", "Comet")));
                out.append(count++ > 0 ? "\n\n" : "").append(name)
                        .append(magnitude <= 6 ? L.t("\nvisible à l'œil nu (ciel noir)", "\nvisible to the naked eye (dark sky)")
                                : L.t("\naux jumelles", "\nwith binoculars"));
                add(out, ", magnitude ", c.optString("magnitude"));
                add(out, L.t("\nConstellation : ", "\nConstellation: "), c.optString("constelation"));
                add(out, L.t("\nMeilleur moment : ", "\nBest time: "), c.optString("best_time"));
            }
            prefs.edit()
                    .putString(Config.COMETS, out.toString())
                    .putLong(Config.COMETS_TIME, System.currentTimeMillis())
                    .putLong(Config.COMET_UNTIL,
                            count > 0 ? System.currentTimeMillis() + SHOWN_FOR : 0)
                    .remove(Config.COMETS_ERROR)
                    .apply();
        } catch (Exception e) {
            prefs.edit().putString(Config.COMETS_ERROR, String.valueOf(e.getMessage())).apply();
        } finally {
            if (connection != null) connection.disconnect();
        }
        Config.send(context, 0);
    }

    private static void add(StringBuilder out, String label, String value) {
        if (value.length() > 0 && !value.equals("null")) out.append(label).append(value);
    }
}
