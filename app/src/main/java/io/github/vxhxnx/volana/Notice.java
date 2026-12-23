package io.github.vxhxnx.volana;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Icon;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/** La lune sans root : une notification silencieuse dont la petite icône est la phase du jour. */
public final class Notice extends BroadcastReceiver {
    private static final String CHANNEL = "moon";
    private static final int ID = 1;
    private static final long HOUR = 3600000L;

    /** Démarrage, mise à jour de l'appli, changement d'heure et rappel horaire. */
    @Override public void onReceive(Context context, Intent intent) {
        update(context);
    }

    static void update(Context context) {
        try {
            SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            PendingIntent again = PendingIntent.getBroadcast(context, 0,
                    new Intent(context, Notice.class), PendingIntent.FLAG_IMMUTABLE);
            if (!p.getBoolean(Config.NOTICE, false)) {
                manager.cancel(ID);
                alarms.cancel(again);
                return;
            }
            L.en = p.getBoolean(Config.ENGLISH, false);
            Place.load(p);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    L.t("Lune", "Moon"), NotificationManager.IMPORTANCE_LOW));
            manager.notify(ID, build(context, p));
            // Rappel inexact qui ne réveille pas le téléphone : la batterie ne le sent pas.
            alarms.set(AlarmManager.RTC, System.currentTimeMillis() + HOUR, again);
        } catch (Exception e) {
            android.util.Log.w("Volana", "notification", e);
        }
    }

    private static Notification build(Context context, SharedPreferences p) {
        long now = System.currentTimeMillis();
        double phase = Moon.phase(now);
        String title = Moon.name(phase) + " · " + Math.round(Moon.illumination(phase) * 100)
                + L.t(" % éclairée", " % lit");

        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        long[] times = Sky.riseSet(midnight.getTimeInMillis(), true);
        String hours = L.t("Lever ", "Rise ") + hour(times[0])
                + L.t("  ·  Coucher ", "  ·  Set ") + hour(times[1]);

        int event = Events.at(now);
        if (event == Events.NONE && p.getBoolean(Config.COMETS_ON, false)
                && p.getLong(Config.COMET_UNTIL, 0) > now) event = Events.COMET;
        String label = event == Events.NONE ? null : Widgets.label(now, event);
        String text = label == null ? hours : label + "\n" + hours;

        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(Icon.createWithBitmap(icon(phase, Sky.south())))
                .setContentTitle(title)
                .setContentText(label == null ? hours : label)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, 0,
                        new Intent(context, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }

    private static String hour(long time) {
        if (time < 0) return "—";
        SimpleDateFormat format = new SimpleDateFormat("HH:mm", L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    /** Silhouette blanche sur fond transparent : Android n'accepte qu'une seule couleur. */
    private static Bitmap icon(double p, boolean south) {
        int size = 96;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFFFFFFFF);
        float c = size / 2f, stroke = size / 16f, r = c - stroke;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        canvas.drawCircle(c, c, r, paint);

        int n = 48;
        float[] left = new float[n + 1], right = new float[n + 1], ys = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double angle = -Math.PI / 2 + Math.PI * i / n;
            double h = r * Math.cos(angle);
            double t = Math.cos(2 * Math.PI * p) * h;
            double a = p <= 0.5 ? -h : t;
            double b = p <= 0.5 ? -t : h;
            if (!south) { double old = a; a = -b; b = -old; }
            left[i] = (float) (c + a);
            right[i] = (float) (c + b);
            ys[i] = (float) (c + r * Math.sin(angle));
        }
        Path path = new Path();
        path.moveTo(left[0], ys[0]);
        for (int i = 1; i <= n; i++) path.lineTo(left[i], ys[i]);
        for (int i = n; i >= 0; i--) path.lineTo(right[i], ys[i]);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
        return out;
    }
}
