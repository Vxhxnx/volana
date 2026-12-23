package io.github.vxhxnx.volana;

/** Calcul de la phase, hors ligne (formules de J. Meeus, termes principaux). */
public final class Moon {
    private Moon() {}

    /** 0 = nouvelle lune, 0.25 = premier quartier, 0.5 = pleine lune, 0.75 = dernier quartier. */
    public static double phase(long millis) {
        double t = (millis / 86400000.0 + 2440587.5 - 2451545.0) / 36525.0;
        double d = Math.toRadians(297.8501921 + 445267.1114034 * t);
        double m = Math.toRadians(357.5291092 + 35999.0502909 * t);
        double mp = Math.toRadians(134.9633964 + 477198.8675055 * t);
        double e = Math.toDegrees(d) + 6.289 * Math.sin(mp) - 2.100 * Math.sin(m)
                + 1.274 * Math.sin(2 * d - mp) + 0.658 * Math.sin(2 * d)
                + 0.214 * Math.sin(2 * mp) + 0.110 * Math.sin(d);
        return ((e % 360 + 360) % 360) / 360.0;
    }

    public static double illumination(double p) {
        return (1 - Math.cos(2 * Math.PI * p)) / 2;
    }

    public static long nextFull(long from) {
        long step = 600000L;
        double previous = phase(from);
        for (long t = from + step; t < from + 32L * 86400000L; t += step) {
            double p = phase(t);
            if (previous < 0.5 && p >= 0.5) return t;
            previous = p;
        }
        return -1;
    }

    public static String name(double p) {
        if (p < 0.034 || p >= 0.966) return L.t("Nouvelle lune", "New moon");
        if (p < 0.216) return L.t("Premier croissant", "Waxing crescent");
        if (p < 0.284) return L.t("Premier quartier", "First quarter");
        if (p < 0.466) return L.t("Gibbeuse croissante", "Waxing gibbous");
        if (p < 0.534) return L.t("Pleine lune", "Full moon");
        if (p < 0.716) return L.t("Gibbeuse décroissante", "Waning gibbous");
        if (p < 0.784) return L.t("Dernier quartier", "Last quarter");
        return L.t("Dernier croissant", "Waning crescent");
    }
}
