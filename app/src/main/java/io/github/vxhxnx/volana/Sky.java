package io.github.vxhxnx.volana;

import java.util.TimeZone;

/** Lune et Soleil vus d'un lieu donné, sans Internet. Sans dépendance Android. */
final class Sky {
    /** Lieu par défaut tant qu'aucune position n'est choisie. */
    static final double DEFAULT_LAT = -18.9, DEFAULT_LON = 47.5;
    static volatile double LAT = DEFAULT_LAT, LON = DEFAULT_LON;
    static volatile TimeZone ZONE = TimeZone.getDefault();

    /** Éclipses totales de lune de 2028 à 2040 : début et fin de la phase rouge (UTC, ms). */
    static final long[][] ECLIPSES = {
            {1861892185000L, 1861896445000L}, {1877135472000L, 1877141592000L},
            {1892499264000L, 1892502564000L}, {1966516831000L, 1966520791000L},
            {1981737478000L, 1981740358000L}, {1997117232000L, 1997120232000L},
            {2012379357000L, 2012384097000L}, {2086378469000L, 2086382969000L},
            {2101687422000L, 2101693122000L}, {2117021275000L, 2117025115000L},
            {2221642726000L, 2221648246000L}, {2236875530000L, 2236880810000L},
    };

    /** {D, M, M', F, coefficient en millionièmes de degré} : longitude (Meeus, tableau 47.A). */
    private static final int[][] LONGITUDE = {
            {0, 0, 1, 0, 6288774}, {2, 0, -1, 0, 1274027}, {2, 0, 0, 0, 658314}, {0, 0, 2, 0, 213618},
            {0, 1, 0, 0, -185116}, {0, 0, 0, 2, -114332}, {2, 0, -2, 0, 58793}, {2, -1, -1, 0, 57066},
            {2, 0, 1, 0, 53322}, {2, -1, 0, 0, 45758}, {0, 1, -1, 0, -40923}, {1, 0, 0, 0, -34720},
            {0, 1, 1, 0, -30383}, {2, 0, 0, -2, 15327}, {0, 0, 1, 2, -12528}, {0, 0, 1, -2, 10980},
            {4, 0, -1, 0, 10675}, {0, 0, 3, 0, 10034}, {4, 0, -2, 0, 8548}, {2, 1, -1, 0, -7888},
            {2, 1, 0, 0, -6766}, {1, 0, -1, 0, -5163}, {1, 1, 0, 0, 4987}, {2, -1, 1, 0, 4036},
            {2, 0, 2, 0, 3994}, {4, 0, 0, 0, 3861}, {2, 0, -3, 0, 3665}, {0, 1, -2, 0, -2689},
            {2, 0, -1, 2, -2602}, {2, -1, -2, 0, 2390}, {1, 0, 1, 0, -2348}, {2, -2, 0, 0, 2236},
    };
    /** Latitude (Meeus, tableau 47.B). */
    private static final int[][] LATITUDE = {
            {0, 0, 0, 1, 5128122}, {0, 0, 1, 1, 280602}, {0, 0, 1, -1, 277693}, {2, 0, 0, -1, 173237},
            {2, 0, -1, 1, 55413}, {2, 0, -1, -1, 46271}, {2, 0, 0, 1, 32573}, {0, 0, 2, 1, 17198},
            {2, 0, 1, -1, 9266}, {0, 0, 2, -1, 8822}, {2, -1, 0, -1, 8216}, {2, 0, -2, -1, 4324},
            {2, 0, 1, 1, 4200}, {2, 1, 0, -1, -3359}, {2, -1, -1, 1, 2463}, {2, -1, 0, 1, 2211},
            {2, -1, -1, -1, 2065}, {0, 1, -1, -1, -1870}, {4, 0, -1, -1, 1828}, {0, 1, 0, 1, -1794},
    };

    private Sky() {}

    static boolean south() { return LAT < 0; }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }

    private static double jd(long millis) { return millis / 86400000.0 + 2440587.5; }

    /** Siècles depuis J2000, en temps des éphémérides (environ 70 s d'avance sur l'heure UTC). */
    private static double centuries(long millis) {
        return (jd(millis) + 70 / 86400.0 - 2451545.0) / 36525;
    }

    private static double sidereal(long millis) {
        return 280.46061837 + 360.98564736629 * (jd(millis) - 2451545.0) + LON;
    }

    /** Coordonnées équatoriales rectangulaires d'un astre donné par ses coordonnées écliptiques. */
    private static double[] equatorial(long millis, double lambda, double beta, double distance) {
        double eps = 23.439 - 0.013 * centuries(millis);
        double x = cos(beta) * cos(lambda), y = cos(beta) * sin(lambda), z = sin(beta);
        return new double[]{distance * x, distance * (y * cos(eps) - z * sin(eps)),
                distance * (y * sin(eps) + z * cos(eps))};
    }

    /** Hauteur au-dessus de l'horizon, en degrés, d'un astre de coordonnées écliptiques données. */
    static double altitude(long millis, double lambda, double beta) {
        double[] v = equatorial(millis, lambda, beta, 1);
        double ra = Math.toDegrees(Math.atan2(v[1], v[0]));
        double dec = Math.toDegrees(Math.asin(v[2]));
        double hour = sidereal(millis) - ra;
        return Math.toDegrees(Math.asin(sin(LAT) * sin(dec) + cos(LAT) * cos(dec) * cos(hour)));
    }

    /** {longitude, latitude, distance en km} de la lune. */
    static double[] moonEcliptic(long millis) {
        double t = centuries(millis);
        double l = 218.3164477 + 481267.88123421 * t;
        double d = 297.8501921 + 445267.1114034 * t;
        double m = 357.5291092 + 35999.0502909 * t;
        double mp = 134.9633964 + 477198.8675055 * t;
        double f = 93.2720950 + 483202.0175233 * t;
        double e = 1 - 0.002516 * t; // excentricité de l'orbite terrestre
        double lambda = 0, beta = 0;
        for (int[] k : LONGITUDE) {
            lambda += k[4] * (k[1] == 0 ? 1 : Math.abs(k[1]) == 1 ? e : e * e)
                    * sin(k[0] * d + k[1] * m + k[2] * mp + k[3] * f);
        }
        for (int[] k : LATITUDE) {
            beta += k[4] * (k[1] == 0 ? 1 : e) * sin(k[0] * d + k[1] * m + k[2] * mp + k[3] * f);
        }
        double a1 = 119.75 + 131.849 * t, a2 = 53.09 + 479264.290 * t, a3 = 313.45 + 481266.484 * t;
        lambda += 3958 * sin(a1) + 1962 * sin(l - f) + 318 * sin(a2);
        beta += -2235 * sin(l) + 382 * sin(a3) + 175 * sin(a1 - f) + 175 * sin(a1 + f)
                + 127 * sin(l - mp) - 115 * sin(l + mp);
        double distance = 385000.56 - 20905.355 * cos(mp) - 3699.111 * cos(2 * d - mp)
                - 2955.968 * cos(2 * d) - 569.925 * cos(2 * mp) + 48.888 * e * cos(m)
                - 246.158 * cos(2 * d - 2 * mp) - 152.138 * e * cos(2 * d - m - mp)
                - 170.733 * cos(2 * d + mp) - 204.586 * e * cos(2 * d - m);
        return new double[]{l + lambda / 1e6, beta / 1e6, distance};
    }

    private static double sunLongitude(long millis) {
        double t = centuries(millis);
        double m = 357.5291092 + 35999.0502909 * t;
        return 280.46646 + 36000.76983 * t + (1.914602 - 0.004817 * t) * sin(m)
                + 0.019993 * sin(2 * m) - 0.0057;
    }

    /** Positive quand le bord supérieur de la lune est au-dessus de l'horizon. */
    static double moonHeight(long millis) {
        double[] moon = moonEcliptic(millis);
        double parallax = Math.toDegrees(Math.asin(6378.14 / moon[2]));
        return altitude(millis, moon[0], moon[1]) - (0.7275 * parallax - 0.5667);
    }

    static double sunHeight(long millis) {
        return altitude(millis, sunLongitude(millis), 0) + 0.833;
    }

    /**
     * Soleil et lune vus du lieu : part du diamètre solaire cachée (0 si aucune),
     * ou -1 si le soleil est couché.
     */
    static double solarCover(long millis) {
        double[] moon = moonEcliptic(millis);
        double lambda = sunLongitude(millis);
        double m = 357.5291092 + 35999.0502909 * centuries(millis);
        double au = 1.000140 - 0.016708 * cos(m) - 0.000141 * cos(2 * m);
        double[] a = equatorial(millis, moon[0], moon[1], moon[2]);
        double[] b = equatorial(millis, lambda, 0, au * 149597870.7);
        double theta = sidereal(millis);
        double u = Math.toDegrees(Math.atan(0.99664719 * Math.tan(Math.toRadians(LAT))));
        double[] me = {6378.14 * cos(u) * cos(theta), 6378.14 * cos(u) * sin(theta),
                6378.14 * 0.99664719 * sin(u)};
        double dot = 0, na = 0, nb = 0, up = 0;
        double[] zenith = {cos(LAT) * cos(theta), cos(LAT) * sin(theta), sin(LAT)};
        for (int i = 0; i < 3; i++) {
            double p = a[i] - me[i], q = b[i] - me[i];
            dot += p * q;
            na += p * p;
            nb += q * q;
            up += q * zenith[i];
        }
        if (up / Math.sqrt(nb) < sin(-0.8)) return -1;
        double gap = Math.toDegrees(Math.acos(Math.min(1, dot / Math.sqrt(na * nb))));
        double moonRadius = Math.toDegrees(Math.asin(1737.4 / Math.sqrt(na)));
        double sunRadius = 0.266564 / au;
        return Math.max(0, (moonRadius + sunRadius - gap) / (2 * sunRadius));
    }

    /** {lever, coucher} dans les 24 h qui suivent dayStart ; -1 si cela n'arrive pas ce jour-là. */
    static long[] riseSet(long dayStart, boolean moon) {
        long[] out = {-1, -1};
        long step = 600000L;
        double previous = moon ? moonHeight(dayStart) : sunHeight(dayStart);
        for (long t = dayStart + step; t <= dayStart + 86400000L; t += step) {
            double value = moon ? moonHeight(t) : sunHeight(t);
            if ((previous < 0) != (value < 0)) {
                long low = t - step, high = t;
                while (high - low > 15000) {
                    long mid = (low + high) / 2;
                    double middle = moon ? moonHeight(mid) : sunHeight(mid);
                    if ((middle < 0) == (previous < 0)) low = mid; else high = mid;
                }
                out[previous < 0 ? 0 : 1] = high;
            }
            previous = value;
        }
        return out;
    }

    static boolean eclipsed(long millis) {
        for (long[] e : ECLIPSES) if (millis >= e[0] && millis <= e[1]) return true;
        return false;
    }

    /** Prochaine éclipse totale dont la lune est levée ici, ou null. */
    static long[] nextVisibleEclipse(long from) {
        for (long[] e : ECLIPSES) {
            if (e[1] < from) continue;
            for (long t = e[0]; t <= e[1]; t += 300000L) {
                if (moonHeight(t) > 0) return e;
            }
        }
        return null;
    }
}
