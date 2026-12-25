package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;

/** The weather of the status bar: the same download as the forecast, only when it is shown. */
final class Weather {
    private Weather() {}

    /** Network call: never on the main thread. */
    static void fetch(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        if (p.getInt(Config.ABSENT, 0) != SkyState.MODE_WEATHER && !Forecast.wanted(context)) return;
        Forecast.refresh(context);
    }
}
