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
    static final int DEFAULT_SIZE = 12;
    static final int DEFAULT_TINT = 1;
    static final String EVENTS = "events";           // icon next to the moon
    static final String NOTICE = "notice";           // moon as a notification (no root)
    static final String ENGLISH = "english";
    static final String COMET_UNTIL = "comet_until"; // comet icon until this time
    static final String COMETS = "comets";
    static final String COMETS_TIME = "comets_time";
    static final String COMETS_ERROR = "comets_error";

    /** Sends all the app settings to the system UI. */
    static void send(Context context, long redUntil) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Widgets.update(context);
        Notice.update(context);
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
                .putExtra(RED_UNTIL, redUntil)
                .putExtra(LOCK_TOP, p.getBoolean(LOCK_TOP, true))
                .putExtra(EVENTS, p.getBoolean(EVENTS, true))
                .putExtra(COMET_UNTIL, p.getBoolean(COMETS_ON, false) ? p.getLong(COMET_UNTIL, 0) : 0);
        if (Place.chosen(p)) {
            intent.putExtra(LAT, p.getFloat(LAT, 0)).putExtra(LON, p.getFloat(LON, 0));
        }
        context.sendBroadcast(intent);
    }

    private Config() {}
}
