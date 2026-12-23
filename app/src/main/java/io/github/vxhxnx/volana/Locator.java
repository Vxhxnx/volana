package io.github.vxhxnx.volana;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.function.BiConsumer;

/** Position du téléphone, sans les services Google : GPS et réseau d'Android. */
final class Locator {
    static final int FOUND = 0, LAST_KNOWN = 1, OFF = 2, NO_SIGNAL = 3;
    private static final long TIMEOUT = 120000L;
    private static boolean searching;
    /** Déroulement de la dernière recherche, pour le journal : jamais de coordonnées. */
    static String trace = "aucune recherche";

    private Locator() {}

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Écoute toutes les sources jusqu'à la première position, pendant deux minutes au plus,
     * puis se rabat sur la dernière position connue du téléphone. Fil principal.
     */
    static void find(Context context, BiConsumer<Location, Integer> result) {
        if (searching) return;
        LocationManager manager = context.getSystemService(LocationManager.class);
        boolean fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        trace = "enabled=" + manager.isLocationEnabled() + " precise=" + fine
                + " providers=" + manager.getProviders(true);
        if (!manager.isLocationEnabled()) {
            result.accept(null, OFF);
            return;
        }
        searching = true;
        long start = System.currentTimeMillis();
        Handler handler = new Handler(Looper.getMainLooper());
        LocationListener[] listener = new LocationListener[1];
        Runnable timeout = () -> {
            searching = false;
            manager.removeUpdates(listener[0]);
            Location last = lastKnown(manager);
            trace += " timeout lastKnown=" + (last != null);
            result.accept(last, last != null ? LAST_KNOWN : NO_SIGNAL);
        };
        listener[0] = new LocationListener() {
            @Override public void onLocationChanged(Location location) {
                if (!searching) return;
                searching = false;
                handler.removeCallbacks(timeout);
                manager.removeUpdates(this);
                trace += " found=" + location.getProvider()
                        + " seconds=" + (System.currentTimeMillis() - start) / 1000;
                result.accept(location, FOUND);
            }

            @Override public void onProviderEnabled(String provider) {}

            @Override public void onProviderDisabled(String provider) {}

            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        };
        for (String provider : manager.getProviders(true)) {
            if (provider.equals(LocationManager.PASSIVE_PROVIDER)) continue;
            try {
                manager.requestLocationUpdates(provider, 1000, 0, listener[0], Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException e) {
                // GPS refusé avec la position approximative seulement : on écoute les autres.
                trace += " refused=" + provider;
            }
        }
        handler.postDelayed(timeout, TIMEOUT);
    }

    private static Location lastKnown(LocationManager manager) {
        Location best = null;
        for (String provider : manager.getProviders(true)) {
            try {
                Location known = manager.getLastKnownLocation(provider);
                if (known != null && (best == null || known.getTime() > best.getTime())) best = known;
            } catch (SecurityException | IllegalArgumentException e) {
                // Source non autorisée.
            }
        }
        return best;
    }
}
