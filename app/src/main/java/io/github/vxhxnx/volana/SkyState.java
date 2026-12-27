package io.github.vxhxnx.volana;

import android.content.SharedPreferences;

/** The choices about what the sky shows when the moon is not in it. */
final class SkyState {
    // Setting values.
    static final int MODE_MOON = 0, MODE_NOTHING = 1, MODE_LINE = 2, MODE_SKY = 3, MODE_WEATHER = 4;
    // What is drawn.
    static final int MOON = 0, NOTHING = 1, LINE = 2, SUN = 3, LOW_SUN = 4, STARS = 5, WEATHER = 6, SUN_EVENT = 7;
    /** Older weather than this is not shown: the horizon line replaces it. */
    private static final long STALE = 3 * 3600000L;

    final boolean previewSet;
    final int icons, mode, sunStyle, motion, size, code, degrees;
    final boolean sunrise, sunset, temperature;
    final int temperaturePlace, temperatureSize;
    final long previewUntil, sunPreviewUntil, weatherTime;

    SkyState() {
        previewSet = false;
        icons = 0;
        mode = sunStyle = motion = size = code = degrees = 0;
        sunrise = sunset = temperature = false;
        temperaturePlace = temperatureSize = 0;
        previewUntil = sunPreviewUntil = weatherTime = 0;
    }

    SkyState(SharedPreferences p) {
        mode = p.getInt(Config.ABSENT, MODE_MOON);
        previewSet = p.getBoolean(Config.SUN_PREVIEW_SET, false);
        sunStyle = p.getInt(Config.SUN_STYLE, 0);
        motion = p.getInt(Config.MOTION, 1);
        icons = p.getInt(Config.ICONS, 0);
        size = p.getInt(Config.WEATHER_SIZE, 0);
        code = p.getInt(Config.WEATHER_CODE, 0);
        degrees = p.getInt(Config.WEATHER_DEG, 0);
        sunrise = p.getBoolean(Config.SUNRISE, false);
        sunset = p.getBoolean(Config.SUNSET, false);
        temperature = p.getBoolean(Config.WEATHER_TEMP, false);
        temperaturePlace = p.getInt(Config.TEMP_PLACE, 0);
        temperatureSize = p.getInt(Config.TEMP_SIZE, Config.DEFAULT_TEMP_SIZE);
        previewUntil = p.getLong(Config.ABSENT_UNTIL, 0);
        sunPreviewUntil = p.getLong(Config.SUN_PREVIEW_UNTIL, 0);
        weatherTime = p.getLong(Config.WEATHER_TIME, 0);
    }

    float scale() { return size == 2 ? 1.6f : size == 1 ? 1.3f : 1f; }

    boolean temperatureOnTop() { return temperaturePlace == 0; }

    /** Text height of the temperature, as a share of the icon. */
    float temperatureScale() { return 0.27f + 0.055f * (temperatureSize - 1); }

    /** Where the temperature starts, as a share of the icon. */
    float temperatureLeft() { return temperatureOnTop() ? 0.95f : 1.12f; }

    /** What to draw now, given the moon's altitude. */
    int show(long now, double moonHeight) {
        if (mode == MODE_MOON || (moonHeight >= 0 && now >= previewUntil)) return MOON;
        if (mode == MODE_NOTHING) return NOTHING;
        if (mode == MODE_LINE) return LINE;
        if (mode == MODE_WEATHER) return now - weatherTime < STALE ? WEATHER : LINE;
        double sun = Sky.sunHeight(now);
        return sun < 0 ? STARS : sun < 10 ? LOW_SUN : SUN;
    }

    /** The temperature goes with the icon: recent weather, and the weather chosen. */
    boolean degreesShown(long now) {
        return temperature && mode == MODE_WEATHER && now - weatherTime < STALE;
    }

    /** TRUE around sunrise, FALSE around sunset (if chosen), otherwise null. */
    Boolean sunEvent(long now) {
        if (now < sunPreviewUntil) return !previewSet;
        if (!sunrise && !sunset) return null;
        double before = Sky.sunHeight(now - 900000L), after = Sky.sunHeight(now + 900000L);
        if (sunrise && before < 0 && after >= 0) return Boolean.TRUE;
        if (sunset && before >= 0 && after < 0) return Boolean.FALSE;
        return null;
    }
}
