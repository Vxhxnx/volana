package io.github.vxhxnx.volana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Told by the module that the screen turned on: refreshes a weather older than the chosen delay. */
public final class Stale extends BroadcastReceiver {
    private static long tried;

    @Override public void onReceive(Context context, Intent intent) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        boolean shown = p.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER
                || Forecast.wanted(context) || (p.getBoolean(Config.TAP, false)
                && Forecast.prefs(context).getBoolean(Forecast.ALLOWED, false));
        long now = System.currentTimeMillis();
        // Anyone may send this: nothing happens while the figures are recent.
        if (!shown || now - Forecast.prefs(context).getLong(Forecast.TIME, 0) < 840000L
                || now - tried < 300000L) {
            return;
        }
        tried = now;
        PendingResult result = goAsync();
        new Thread(() -> {
            try {
                Forecast.refresh(context.getApplicationContext());
            } finally {
                result.finish();
            }
        }).start();
    }
}
