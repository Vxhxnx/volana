package io.github.vxhxnx.volana;

import java.util.HashMap;
import java.util.Map;

/** Événements du ciel calculés sur le téléphone. Une « nuit » va de midi à midi, heure du téléphone. */
final class Events {
    static final int NONE = 0, METEORS = 1, ECLIPSE = 2, SUPERMOON = 3, COMET = 4,
            SOLAR = 5, NEARMOON = 6, PLANETS = 7, SEASON = 8, MICROMOON = 9, VENUS = 10,
            MERCURY = 11;
    private static final long DAY = 86400000L, HALF = 12 * 3600000L;
    /** {mois, jour du soir, déclinaison du radiant, nom français, nom anglais}. */
    private static final Object[][] SHOWERS = {
            {1, 3, 49, "Quadrantides", "Quadrantids"},
            {4, 21, 34, "Lyrides", "Lyrids"},
            {5, 5, -1, "êta Aquarides", "Eta Aquariids"},
            {7, 29, -16, "delta Aquarides", "Delta Aquariids"},
            {8, 12, 58, "Perséides", "Perseids"},
            {10, 21, 16, "Orionides", "Orionids"},
            {11, 17, 22, "Léonides", "Leonids"},
            {12, 13, 33, "Géminides", "Geminids"},
    };
    /** Éclipses de soleil visibles du lieu choisi : {début, fin, % caché}. */
    private static long[][] solarList;
    private static long solarFrom;
    /** Rencontre trouvée pour une nuit : {planète, seconde planète, heure}. */
    private static final Map<Long, long[]> NEAR = new HashMap<>(), PAIRS = new HashMap<>();
    private static final long[] NOTHING = new long[0];

    private Events() {}

    private static long offset(long millis) { return Sky.ZONE.getOffset(millis); }

    static long night(long millis) {
        return Math.floorDiv(millis + offset(millis) - HALF, DAY);
    }

    static long nightStart(long night) {
        long noon = night * DAY + HALF;
        return noon - offset(noon);
    }

    static long day(long millis) { return Math.floorDiv(millis + offset(millis), DAY); }

    /** À appeler quand le lieu change. */
    static synchronized void clear() {
        solarList = null;
        NEAR.clear();
        PAIRS.clear();
    }

    /** Cherche autour de chaque nouvelle lune des six prochaines années. */
    private static synchronized long[][] solarEclipses() {
        long now = System.currentTimeMillis();
        if (solarList != null && now - solarFrom < 30 * DAY) return solarList;
        java.util.List<long[]> found = new java.util.ArrayList<>();
        double synodic = 29.530588861, first = 2451550.09766;
        long k = (long) Math.floor((now / 86400000.0 + 2440587.5 - first) / synodic) - 1;
        for (int i = 0; i < 80; i++, k++) {
            long mean = Math.round((first + synodic * k - 2440587.5) * DAY);
            // La nouvelle lune moyenne peut s'écarter de 14 h de la vraie.
            boolean near = false;
            for (long t = mean - DAY; t <= mean + DAY && !near; t += 6 * 3600000L) {
                near = Math.abs(Sky.moonEcliptic(t)[1]) < 1.7;
            }
            if (!near) continue;
            long start = 0, end = 0;
            double best = 0;
            for (long t = mean - DAY; t <= mean + DAY; t += 240000L) {
                if (Math.abs(Moon.phase(t) - 0.5) < 0.4) continue;
                double cover = Sky.solarCover(t);
                if (cover <= 0) continue;
                if (start == 0) start = t;
                end = t;
                best = Math.max(best, cover);
            }
            if (best >= 0.05) found.add(new long[]{start, end, Math.round(Math.min(1, best) * 100)});
        }
        solarList = found.toArray(new long[0][]);
        solarFrom = now;
        return solarList;
    }

    static long[] solar(long day) {
        for (long[] e : solarEclipses()) {
            if (day(e[0]) == day) return e;
        }
        return null;
    }

    private static String shower(long night) {
        java.time.LocalDate date = java.time.LocalDate.ofEpochDay(night);
        for (Object[] s : SHOWERS) {
            // Seulement si le point d'où partent les étoiles monte assez haut dans ce ciel.
            if ((int) s[0] == date.getMonthValue() && (int) s[1] == date.getDayOfMonth()
                    && 90 - Math.abs(Sky.LAT - (int) s[2]) >= 25) {
                return (String) s[L.en ? 4 : 3];
            }
        }
        return null;
    }

    /** Distance Terre-Lune en km (formule abrégée). */
    static double distance(long millis) {
        double t = (millis / 86400000.0 + 2440587.5 - 2451545.0) / 36525;
        double d = Math.toRadians(297.8501921 + 445267.1114034 * t);
        double m = Math.toRadians(134.9633964 + 477198.8675055 * t);
        return 385001 - 20905 * Math.cos(m) - 3699 * Math.cos(2 * d - m) - 2956 * Math.cos(2 * d)
                - 570 * Math.cos(2 * m);
    }

    /** Instant de la pleine lune pendant cette nuit, ou -1. */
    private static long fullMoon(long night) {
        long low = nightStart(night), high = low + DAY;
        if (Moon.phase(low) >= 0.5 || Moon.phase(high) < 0.5) return -1;
        while (high - low > 600000) {
            long mid = (low + high) / 2;
            if (Moon.phase(mid) < 0.5) low = mid; else high = mid;
        }
        return high;
    }

    private static boolean supermoon(long night) {
        long full = fullMoon(night);
        return full >= 0 && distance(full) < 361500;
    }

    /** Pleine lune au plus loin de la Terre. */
    private static boolean micromoon(long night) {
        long full = fullMoon(night);
        return full >= 0 && distance(full) > 404500;
    }

    private static int quadrant(long millis) {
        return (int) Math.floorMod((long) Math.floor(Sky.sunLongitude(millis) / 90), 4L);
    }

    /** Équinoxe ou solstice de ce jour : {instant, 0 mars, 1 juin, 2 septembre, 3 décembre}. */
    static long[] season(long day) {
        long noon = day * DAY + HALF, low = day * DAY - offset(noon), high = low + DAY;
        int after = quadrant(high);
        if (quadrant(low) == after) return null;
        while (high - low > 60000) {
            long mid = (low + high) / 2;
            if (quadrant(mid) == after) high = mid; else low = mid;
        }
        return new long[]{high, after};
    }

    private static double elongation(int planet, long millis) {
        return Planets.separation(Planets.ecliptic(planet, millis),
                new double[]{Sky.sunLongitude(millis), 0});
    }

    /** Heure où regarder si la planète est au plus loin du Soleil et assez haute ici, sinon 0. */
    private static long elongated(int planet, long night) {
        // Le soir de cette date, ou le matin du lendemain : les deux appartiennent à cette nuit.
        for (long day = night; day <= night + 1; day++) {
            long noon = day * DAY + HALF - offset(day * DAY + HALF);
            double today = elongation(planet, noon);
            if (today < 15 || today < elongation(planet, noon - DAY)
                    || today <= elongation(planet, noon + DAY)) continue;
            double east = Planets.ecliptic(planet, noon)[0] - Sky.sunLongitude(noon);
            boolean evening = ((east % 360) + 360) % 360 < 180;
            if (evening != (day == night)) continue;
            long step = evening ? 600000L : -600000L;
            for (long t = noon; Math.abs(t - noon) < DAY; t += step) {
                if (Sky.altitude(t, Sky.sunLongitude(t), 0) > -6) continue;
                return up(t, Planets.ecliptic(planet, t), 8) ? t : 0;
            }
        }
        return 0;
    }

    private static boolean eclipse(long night) {
        for (long[] e : Sky.ECLIPSES) {
            if (night(e[0]) != night) continue;
            long[] next = Sky.nextVisibleEclipse(e[0]);
            return next != null && next[0] == e[0];
        }
        return false;
    }

    private static boolean up(long time, double[] body, double minimum) {
        return Sky.altitude(time, body[0], body[1]) > minimum;
    }

    /** Lune à moins de 4° de Vénus ou de Jupiter, ciel assez sombre. */
    private static synchronized long[] nearMoon(long night) {
        long[] found = NEAR.get(night);
        if (found != null) return found;
        found = NOTHING;
        double best = 4;
        for (long t = nightStart(night); t < nightStart(night) + DAY; t += 1800000L) {
            if (Sky.sunHeight(t) > -6) continue;
            double[] moon = Sky.moonEcliptic(t);
            if (!up(t, moon, 5)) continue;
            for (int planet : new int[]{Planets.VENUS, Planets.JUPITER}) {
                double gap = Planets.separation(moon, Planets.ecliptic(planet, t));
                if (gap < best) {
                    best = gap;
                    found = new long[]{planet, planet, t};
                }
            }
        }
        NEAR.put(night, found);
        return found;
    }

    /** Deux planètes à moins de 2° l'une de l'autre, visibles dans un ciel sombre. */
    private static synchronized long[] planets(long night) {
        long[] found = PAIRS.get(night);
        if (found != null) return found;
        found = NOTHING;
        for (long t = nightStart(night); found == NOTHING && t < nightStart(night) + DAY;
             t += 1800000L) {
            if (Sky.sunHeight(t) > -6) continue;
            for (int a = 0; a < 4 && found == NOTHING; a++) {
                double[] first = Planets.ecliptic(a, t);
                if (!up(t, first, 8)) continue;
                for (int b = a + 1; b < 4; b++) {
                    double[] second = Planets.ecliptic(b, t);
                    if (up(t, second, 8) && Planets.separation(first, second) < 2) {
                        found = new long[]{a, b, t};
                        break;
                    }
                }
            }
        }
        PAIRS.put(night, found);
        return found;
    }

    /** Événement d'une nuit (hors comètes), le plus rare d'abord. */
    static int of(long night) {
        if (solar(night) != null) return SOLAR;
        if (eclipse(night)) return ECLIPSE;
        if (shower(night) != null) return METEORS;
        if (supermoon(night)) return SUPERMOON;
        if (micromoon(night)) return MICROMOON;
        if (season(night) != null) return SEASON;
        if (elongated(Planets.VENUS, night) > 0) return VENUS;
        if (elongated(Planets.MERCURY, night) > 0) return MERCURY;
        if (nearMoon(night) != NOTHING) return NEARMOON;
        if (planets(night) != NOTHING) return PLANETS;
        return NONE;
    }

    /** Ce qu'il faut montrer en ce moment : éclipse de soleil et saison comptent le jour même. */
    static int at(long now) {
        if (solar(day(now)) != null) return SOLAR;
        int type = over(now) ? NONE : of(night(now));
        if (type == SOLAR) type = NONE;
        if (type == NONE || type == SEASON) return season(day(now)) != null ? SEASON : NONE;
        return type;
    }

    /** La nuit en cours est finie dès le lever du soleil (à midi là où il ne se lève pas). */
    private static boolean over(long now) {
        long midnight = nightStart(night(now)) + DAY / 2;
        if (now < midnight) return false;
        long sunrise = Sky.riseSet(midnight, false)[0];
        return sunrise >= 0 && now >= sunrise;
    }

    /** Première nuit qui n'est pas encore finie. */
    static long upcoming(long now) {
        return over(now) ? night(now) + 1 : night(now);
    }

    static String name(long night, int type) {
        if (type == SOLAR) {
            return L.t("Éclipse de soleil (lunettes spéciales obligatoires)",
                    "Solar eclipse (eclipse glasses required)");
        }
        if (type == ECLIPSE) return L.t("Éclipse totale de lune", "Total lunar eclipse");
        if (type == METEORS) return L.t("Étoiles filantes (", "Meteor shower (") + shower(night) + ")";
        if (type == SUPERMOON) return L.t("Super lune", "Supermoon");
        if (type == MICROMOON) return L.t("Micro-lune", "Micromoon");
        if (type == SEASON) {
            String[] north = {L.t("Équinoxe de printemps", "Spring equinox"),
                    L.t("Solstice d'été", "Summer solstice"),
                    L.t("Équinoxe d'automne", "Autumn equinox"),
                    L.t("Solstice d'hiver", "Winter solstice")};
            return north[((int) season(night)[1] + (Sky.south() ? 2 : 0)) % 4];
        }
        if (type == VENUS || type == MERCURY) {
            int planet = type == VENUS ? Planets.VENUS : Planets.MERCURY;
            boolean morning = day(elongated(planet, night)) != night;
            return Planets.name(planet) + (morning ? L.t(" au mieux, le matin", " at its best, morning")
                    : L.t(" au mieux, le soir", " at its best, evening"));
        }
        if (type == NEARMOON) {
            return L.t("Lune près de ", "Moon near ") + Planets.name((int) nearMoon(night)[0]);
        }
        if (type == PLANETS) {
            long[] p = planets(night);
            return Planets.name((int) p[0]) + L.t(" et ", " and ") + Planets.name((int) p[1])
                    + L.t(" très proches", " close together");
        }
        return "";
    }

    /** Heure conseillée pour regarder, ou 0. */
    static long bestTime(long night, int type) {
        if (type == SOLAR) return solar(night)[0];
        if (type == NEARMOON) return nearMoon(night)[2];
        if (type == PLANETS) return planets(night)[2];
        if (type == SEASON) return season(night)[0];
        if (type == VENUS) return elongated(Planets.VENUS, night);
        if (type == MERCURY) return elongated(Planets.MERCURY, night);
        return 0;
    }
}
