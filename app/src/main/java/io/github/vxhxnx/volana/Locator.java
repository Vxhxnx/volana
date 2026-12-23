package io.github.vxhxnx.volana;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import java.util.function.Consumer;

/** Position du téléphone, sans les services Google : GPS et réseau d'Android. */
final class Locator {
    private Locator() {}

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Rend la première position obtenue, ou null après deux minutes. Fil principal. */
    static void find(Context context, Consumer<Location> result) {
        LocationManager manager = context.getSystemService(LocationManager.class);
        Handler handler = new Handler(Looper.getMainLooper());
        CancellationSignal cancel = new CancellationSignal();
        boolean[] done = {false};
        Consumer<Location> first = location -> {
            if (done[0] || location == null) return;
            done[0] = true;
            cancel.cancel();
            result.accept(location);
        };
        Location last = null;
        for (String provider : manager.getProviders(true)) {
            if (provider.equals(LocationManager.PASSIVE_PROVIDER)) continue;
            try {
                Location known = manager.getLastKnownLocation(provider);
                if (known != null && (last == null || known.getTime() > last.getTime())) last = known;
                manager.getCurrentLocation(provider, cancel, context.getMainExecutor(), first);
            } catch (SecurityException | IllegalArgumentException e) {
                // Source refusée (GPS avec position approximative seulement) : on essaie les autres.
            }
        }
        // La position change peu à l'échelle du ciel : une position récente suffit.
        if (last != null && System.currentTimeMillis() - last.getTime() < 24 * 3600000L) {
            first.accept(last);
        }
        handler.postDelayed(() -> {
            if (done[0]) return;
            done[0] = true;
            cancel.cancel();
            result.accept(null);
        }, 120000);
    }
}
