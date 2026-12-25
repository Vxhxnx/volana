package io.github.vxhxnx.volana;

import android.content.SharedPreferences;

import java.util.Locale;
import java.util.TimeZone;

/** The observation place: it gives the hemisphere, rise and set times and events. */
final class Place {
    private Place() {}

    static boolean chosen(SharedPreferences p) { return p.contains(Config.LAT); }

    /** To call before any computation, in the app as in the system UI. */
    static void load(SharedPreferences p) {
        apply(p.getFloat(Config.LAT, (float) Sky.DEFAULT_LAT),
                p.getFloat(Config.LON, (float) Sky.DEFAULT_LON));
    }

    static void apply(double lat, double lon) {
        TimeZone zone = TimeZone.getDefault();
        if (lat == Sky.LAT && lon == Sky.LON && zone.getID().equals(Sky.ZONE.getID())) return;
        Sky.LAT = lat;
        Sky.LON = lon;
        Sky.ZONE = zone;
        Events.clear();
    }

    static void save(SharedPreferences p, double lat, double lon) {
        p.edit().putFloat(Config.LAT, (float) lat).putFloat(Config.LON, (float) lon)
                .remove(Config.COMETS).putLong(Config.COMETS_TIME, 0)
                .putLong(Config.WEATHER_TIME, 0).apply();
        apply((float) lat, (float) lon);
    }

    static String label() {
        return String.format(Locale.US, "%.1f° %s, %.1f° %s",
                Math.abs(Sky.LAT), Sky.LAT < 0 ? "S" : "N",
                Math.abs(Sky.LON), Sky.LON < 0 ? L.t("O", "W") : "E");
    }
}
