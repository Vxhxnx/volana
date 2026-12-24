package io.github.vxhxnx.volana;

/** Positions approchées des planètes (éléments orbitaux moyens du JPL, 1800-2050). */
final class Planets {
    static final int VENUS = 0, MARS = 1, JUPITER = 2, SATURN = 3, MERCURY = 4;
    private static final double[][] EARTH = {
            {1.00000261, 0.00000562}, {0.01671123, -0.00004392}, {-0.00001531, -0.01294668},
            {100.46457166, 35999.37244981}, {102.93768193, 0.32327364}, {0, 0}};
    private static final double[][][] ELEMENTS = {
            {{0.72333566, 0.00000390}, {0.00677672, -0.00004107}, {3.39467605, -0.00078890},
                    {181.97909950, 58517.81538729}, {131.60246718, 0.00268329}, {76.67984255, -0.27769418}},
            {{1.52371034, 0.00001847}, {0.09339410, 0.00007882}, {1.84969142, -0.00813131},
                    {-4.55343205, 19140.30268499}, {-23.94362959, 0.44441088}, {49.55953891, -0.29257343}},
            {{5.20288700, -0.00011607}, {0.04838624, -0.00013253}, {1.30439695, -0.00183714},
                    {34.39644051, 3034.74612775}, {14.72847983, 0.21252668}, {100.47390909, 0.20469106}},
            {{9.53667594, -0.00125060}, {0.05386179, -0.00050991}, {2.48599187, 0.00193609},
                    {49.95424423, 1222.49362201}, {92.59887831, -0.41897216}, {113.66242448, -0.28867794}},
            {{0.38709927, 0.00000037}, {0.20563593, 0.00001906}, {7.00497902, -0.00594749},
                    {252.25032350, 149472.67411175}, {77.45779628, 0.16047689}, {48.33076593, -0.12534081}},
    };

    private Planets() {}

    static String name(int planet) {
        if (planet == VENUS) return L.t("Vénus", "Venus");
        if (planet == MERCURY) return L.t("Mercure", "Mercury");
        if (planet == MARS) return "Mars";
        if (planet == JUPITER) return "Jupiter";
        return L.t("Saturne", "Saturn");
    }

    private static double[] heliocentric(double[][] el, double t) {
        double a = el[0][0] + el[0][1] * t, e = el[1][0] + el[1][1] * t;
        double i = Math.toRadians(el[2][0] + el[2][1] * t), l = el[3][0] + el[3][1] * t;
        double peri = el[4][0] + el[4][1] * t, node = el[5][0] + el[5][1] * t;
        double m = Math.toRadians(((l - peri) % 360 + 540) % 360 - 180);
        double w = Math.toRadians(peri - node), o = Math.toRadians(node);
        double anomaly = m;
        for (int k = 0; k < 8; k++) {
            anomaly -= (anomaly - e * Math.sin(anomaly) - m) / (1 - e * Math.cos(anomaly));
        }
        double x = a * (Math.cos(anomaly) - e), y = a * Math.sqrt(1 - e * e) * Math.sin(anomaly);
        double cw = Math.cos(w), sw = Math.sin(w), co = Math.cos(o), so = Math.sin(o), ci = Math.cos(i);
        return new double[]{
                (cw * co - sw * so * ci) * x + (-sw * co - cw * so * ci) * y,
                (cw * so + sw * co * ci) * x + (-sw * so + cw * co * ci) * y,
                sw * Math.sin(i) * x + cw * Math.sin(i) * y};
    }

    /** {longitude, latitude} écliptiques vues de la Terre, en degrés, équinoxe de la date. */
    static double[] ecliptic(int planet, long millis) {
        double t = (millis / 86400000.0 + 2440587.5 - 2451545.0) / 36525;
        double[] p = heliocentric(ELEMENTS[planet], t), earth = heliocentric(EARTH, t);
        double x = p[0] - earth[0], y = p[1] - earth[1], z = p[2] - earth[2];
        double lambda = Math.toDegrees(Math.atan2(y, x)) + 1.397 * t;
        return new double[]{lambda, Math.toDegrees(Math.atan2(z, Math.hypot(x, y)))};
    }

    /** Écart apparent entre deux points écliptiques, en degrés. */
    static double separation(double[] a, double[] b) {
        double la = Math.toRadians(a[1]), lb = Math.toRadians(b[1]);
        double c = Math.sin(la) * Math.sin(lb)
                + Math.cos(la) * Math.cos(lb) * Math.cos(Math.toRadians(a[0] - b[0]));
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, c))));
    }
}
