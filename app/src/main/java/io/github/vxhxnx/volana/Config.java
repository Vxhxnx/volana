package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

final class Config {
    static final String ACTION = "io.github.vxhxnx.volana.CONFIG";
    static final String PING = "io.github.vxhxnx.volana.PING"; // "is the module loaded?"
    static final String PERMISSION = "io.github.vxhxnx.volana.permission.CONFIG";
    static final String PREFS = "lune_statusbar";
    static final String POSITION = "position"; // 0 = A (clock), 1 = B (center), 2 = C (system), 3 = D, 4 = E (before / after the battery %)
    static final String SIZE = "size";         // diameter in dp
    static final String OFFSET = "offset";     // horizontal offset in dp
    static final String LAT = "lat";
    static final String LON = "lon";
    static final String COMETS_ON = "comets_on"; // Internet search, off by default
    static final String STYLE = "style";       // 0 = simple, 1 = A, 2 = B, 3 = C
    static final String TINT = "tint";         // 0 = silver, 1 = ivory, 2 = gold
    static final String LOCK_TOP = "lock_top";     // lock screen, at the top
    static final String PALE = "pale";         // fades below the horizon
    static final String SKY = "sky";           // 0 = natural, 1 = simple, 2 = fixed
    static final String HALO = "halo";
    static final String ANIM = "anim";         // animations, at night only
    static final String SPARKS = "sparks";     // tiny stars
    static final String SPARK_SIZE = "spark_size"; // 0, 1, 2
    static final String AGENDA = "agenda";     // Volana calendar in the phone's calendar app
    static final String AGENDA_TIME = "agenda_time";
    static final String RED_UNTIL = "red_until"; // red moon preview (end time)
    static final String SUN = "sun";           // sunrise and sunset times in the app
    static final String ABSENT = "absent";     // moon not in the sky: see SkyState
    static final String ABSENT_UNTIL = "absent_until"; // preview (end time)
    static final String SUN_STYLE = "sun_style";   // 0 = turning rays, 1 = halo, 2 = twinkling
    static final String MOTION = "motion";     // sun and weather: 0 = never, 1 = screen on, 2 = every minute, 3 = always
    static final String WIDGET_BACK = "widget_back"; // black behind the widgets: 0 to 10
    static final String BLACK = "black";       // app background: 0 = grey, 1 = pure black
    static final String ICONS = "icons";     // weather icons: 0 = Volana, 1 = Breezy
    static final String SUNRISE = "sunrise";   // animation around sunrise
    static final String SUNSET = "sunset";
    static final String SUN_PREVIEW_UNTIL = "sun_preview_until";
    static final String WEATHER_EVERY = "weather_every"; // 0 = 30 minutes, 1 = one hour, 2 = 15 minutes
    static final String WEATHER_TEMP = "weather_temp";
    static final String WEATHER_SIZE = "weather_size";   // 0, 1, 2
    static final String TEMP_PLACE = "temp_place";       // 0 = top right, 1 = beside
    static final String TEMP_SIZE = "temp_size";         // 1 (tiny) to 10
    static final int DEFAULT_TEMP_SIZE = 3;
    static final String WEATHER_CODE = "weather_code";   // WMO code
    static final String WEATHER_DEG = "weather_deg";     // degrees Celsius
    static final String WEATHER_TIME = "weather_time";
    static final String WEATHER_ERROR = "weather_error";
    static final String DAILY = "daily";       // "moon of the day" notification
    static final String DAILY_HOUR = "daily_hour";
    static final String DAILY_MINUTE = "daily_minute";
    static final String DAILY_SENT = "daily_sent";       // local day already notified
    static final String MOONRISE = "moonrise"; // notification when the moon rises
    static final String MOONRISE_SENT = "moonrise_sent"; // rise already notified
    static final int DEFAULT_SIZE = 12;
    static final int DEFAULT_TINT = 1;
    static final String EVENTS = "events";           // icon next to the moon
    static final String TAP = "tap_popup";         // tap on the status bar icon
    static final String TAP_LOCK = "tap_lock";   // the tap also works on the lock screen
    static final String FORECAST_WANTED = "forecast_wanted"; // widgets or notification
    static final String SUN_PREVIEW_SET = "sun_preview_set"; // the preview shows the sunset
    static final String STALE = "io.github.vxhxnx.volana.STALE"; // screen on, old weather
    static final String NOTICE = "notice";           // moon as a notification (no root)
    static final String ENGLISH = "english";
    static final String COMET_UNTIL = "comet_until"; // comet icon until this time
    static final String COMETS = "comets";
    static final String COMETS_TIME = "comets_time";
    static final String COMETS_ERROR = "comets_error";

    /** The chosen refresh delay, in milliseconds. */
    static long every(SharedPreferences p) {
        int every = p.getInt(WEATHER_EVERY, 0);
        return every == 2 ? 900000L : every == 1 ? 3600000L : 1800000L;
    }

    /** Sends all the app settings to the system UI. */
    static void send(Context context, long redUntil) {
        Widgets.update(context);
        Notice.update(context);
        push(context, redUntil);
    }

    /** The settings for the system UI alone, without redrawing anything here. */
    static void push(Context context, long redUntil) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Intent intent = new Intent(ACTION)
                .setPackage("com.android.systemui")
                .putExtra(POSITION, p.getInt(POSITION, 0))
                .putExtra(SIZE, p.getInt(SIZE, DEFAULT_SIZE))
                .putExtra(OFFSET, p.getInt(OFFSET, 0))
                .putExtra(STYLE, p.getInt(STYLE, 0))
                .putExtra(TINT, p.getInt(TINT, DEFAULT_TINT))
                .putExtra(SKY, Look.sky(p))
                .putExtra(HALO, p.getBoolean(HALO, false))
                .putExtra(ANIM, p.getBoolean(ANIM, true))
                .putExtra(SPARKS, p.getBoolean(SPARKS, true))
                .putExtra(SPARK_SIZE, p.getInt(SPARK_SIZE, 0))
                // A refresh must not end a red moon preview that is running.
                .putExtra(RED_UNTIL, Math.max(redUntil, p.getLong(RED_UNTIL, 0)))
                .putExtra(ABSENT, p.getInt(ABSENT, 0))
                .putExtra(ABSENT_UNTIL, p.getLong(ABSENT_UNTIL, 0))
                .putExtra(SUN_STYLE, p.getInt(SUN_STYLE, 0))
                .putExtra(MOTION, p.getInt(MOTION, 1))
                .putExtra(ICONS, p.getInt(ICONS, 0))
                .putExtra(SUNRISE, p.getBoolean(SUNRISE, false))
                .putExtra(SUNSET, p.getBoolean(SUNSET, false))
                .putExtra(SUN_PREVIEW_UNTIL, p.getLong(SUN_PREVIEW_UNTIL, 0))
                .putExtra(WEATHER_TEMP, p.getBoolean(WEATHER_TEMP, false))
                .putExtra(WEATHER_SIZE, p.getInt(WEATHER_SIZE, 0))
                .putExtra(TEMP_PLACE, p.getInt(TEMP_PLACE, 0))
                .putExtra(TEMP_SIZE, p.getInt(TEMP_SIZE, DEFAULT_TEMP_SIZE))
                .putExtra(WEATHER_CODE, p.getInt(WEATHER_CODE, 0))
                .putExtra(WEATHER_DEG, p.getInt(WEATHER_DEG, 0))
                .putExtra(WEATHER_TIME, p.getLong(WEATHER_TIME, 0))
                .putExtra(WEATHER_EVERY, p.getInt(WEATHER_EVERY, 0))
                .putExtra(LOCK_TOP, p.getBoolean(LOCK_TOP, true))
                .putExtra(TAP, p.getBoolean(TAP, false))
                .putExtra(TAP_LOCK, p.getBoolean(TAP_LOCK, false))
                .putExtra(FORECAST_WANTED, Forecast.wanted(context))
                .putExtra(SUN_PREVIEW_SET, p.getBoolean(SUN_PREVIEW_SET, false))
                .putExtra(EVENTS, p.getBoolean(EVENTS, true))
                .putExtra(COMET_UNTIL, p.getBoolean(COMETS_ON, false) ? p.getLong(COMET_UNTIL, 0) : 0);
        if (Place.chosen(p)) {
            intent.putExtra(LAT, p.getFloat(LAT, 0)).putExtra(LON, p.getFloat(LON, 0));
        }
        context.sendBroadcast(intent);
    }

    private Config() {}
}
