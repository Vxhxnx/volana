package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Journal de débogage à partager. Ne contient jamais la position. */
final class Report {
    private Report() {}

    /** Demande l'accès root : jamais sur le fil principal. */
    static String build(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        StringBuilder out = new StringBuilder();
        String version = "?";
        try {
            version = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // La version reste inconnue.
        }
        out.append("Volana ").append(version)
                .append("\n").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("\nAndroid ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n").append(Build.DISPLAY)
                .append("\nposition=").append(p.getInt(Config.POSITION, 0))
                .append(" style=").append(p.getInt(Config.STYLE, 0))
                .append(" size=").append(p.getInt(Config.SIZE, Config.DEFAULT_SIZE))
                .append(" offset=").append(p.getInt(Config.OFFSET, 0))
                .append(" lock=").append(p.getBoolean(Config.LOCK_TOP, true))
                .append(" events=").append(p.getBoolean(Config.EVENTS, true))
                .append("\ngps: allowed=").append(Locator.allowed(context))
                .append(' ').append(Locator.trace)
                .append("\n\n");
        try {
            Process process = new ProcessBuilder("su", "-c", "logcat -d -v time -s Volana:V")
                    .redirectErrorStream(true).start();
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                for (String line; (line = in.readLine()) != null && out.length() < 60000; ) {
                    out.append(line).append('\n');
                }
            }
            if (process.waitFor() != 0) {
                out.append("\nlogcat : lecture impossible (accès root refusé ?)");
            } else if (out.indexOf("Volana:") < 0) {
                out.append("\nlogcat : aucune ligne du module. Redémarrez l'interface puis réessayez.");
            }
        } catch (Exception e) {
            out.append("logcat: ").append(e.getMessage());
        }
        return out.toString();
    }
}
