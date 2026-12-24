package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

final class Config {
    static final String ACTION = "io.github.vxhxnx.volana.CONFIG";
    static final String PING = "io.github.vxhxnx.volana.PING"; // « le module est-il chargé ? »
    static final String PERMISSION = "io.github.vxhxnx.volana.permission.CONFIG";
    static final String PREFS = "lune_statusbar";
    static final String POSITION = "position"; // 0 = A (heure), 1 = B (centre), 2 = C (système), 3 = D, 4 = E (avant / après le % batterie)
    static final String SIZE = "size";         // diamètre en dp
    static final String OFFSET = "offset";     // décalage horizontal en dp
    static final String LAT = "lat";
    static final String LON = "lon";
    static final String COMETS_ON = "comets_on"; // recherche Internet, désactivée au départ
    static final String STYLE = "style";       // 0 = simple, 1 = A, 2 = B, 3 = C
    static final String TINT = "tint";         // 0 = argent, 1 = ivoire, 2 = dorée
    static final String LOCK_TOP = "lock_top";     // écran verrouillé, en haut
    static final String PALE = "pale";         // pâlit sous l'horizon
    static final String SKY = "sky";           // 0 = naturelle, 1 = simple, 2 = fixe
    static final String HALO = "halo";
    static final String ANIM = "anim";         // animations, la nuit seulement
    static final String SPARKS = "sparks";     // petites étoiles
    static final String SPARK_SIZE = "spark_size"; // 0, 1, 2
    static final String AGENDA = "agenda";     // calendrier Volana dans l'agenda du téléphone
    static final String AGENDA_TIME = "agenda_time";
    static final String RED_UNTIL = "red_until"; // aperçu de la lune rouge (heure de fin)
    static final String SUN = "sun";           // levers et couchers du soleil dans l'appli
    static final int DEFAULT_SIZE = 12;
    static final int DEFAULT_TINT = 1;
    static final String EVENTS = "events";           // icône à côté de la lune
    static final String NOTICE = "notice";           // lune en notification (sans root)
    static final String ENGLISH = "english";
    static final String COMET_UNTIL = "comet_until"; // icône comète jusqu'à cette heure
    static final String COMETS = "comets";
    static final String COMETS_TIME = "comets_time";
    static final String COMETS_ERROR = "comets_error";

    /** Envoie tous les réglages de l'application à l'interface système. */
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
