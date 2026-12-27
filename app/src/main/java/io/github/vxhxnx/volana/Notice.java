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

/** The moon without root: a silent notification whose small icon is today's phase. */
public final class Notice extends BroadcastReceiver {
    private static final String CHANNEL = "moon";
    private static final int ID = 1;
    private static final long HOUR = 3600000L;

    private static final String DAILY = "io.github.vxhxnx.volana.DAILY";
    private static final String RISE = "io.github.vxhxnx.volana.RISE";
    private static final int DAILY_ID = 2, RISE_ID = 3, WEATHER_ID = 4;

    /** Boot, app update, time change, hourly reminder and the two dated notifications. */
    @Override public void onReceive(Context context, Intent intent) {
        try {
            if (DAILY.equals(intent.getAction())) daily(context);
            else if (RISE.equals(intent.getAction())) moonrise(context);
        } catch (Exception e) {
            android.util.Log.w("Volana", "notification", e);
        }
        update(context);
    }

    private static SharedPreferences load(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        L.en = p.getBoolean(Config.ENGLISH, false);
        Place.load(p);
        return p;
    }

    private static Calendar today(int hour, int minute, int plusDays) {
        Calendar c = Calendar.getInstance(Sky.ZONE);
        c.add(Calendar.DATE, plusDays);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** Identifies a local day, for "already notified today". */
    static int day(Calendar c) {
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
    }

    /** The next moonrise not yet notified (one missed by less than an hour still counts). */
    private static long nextRise(SharedPreferences p, long now) {
        long sent = p.getLong(Config.MOONRISE_SENT, 0);
        for (int i = 0; i < 3; i++) {
            long rise = Sky.riseSet(today(0, 0, i).getTimeInMillis(), true)[0];
            if (rise >= 0 && rise > sent + 600000L && rise > now - HOUR) return rise;
        }
        return -1;
    }

    private static PendingIntent alarm(Context context, String action) {
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, Notice.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context context, SharedPreferences p) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis();
        if (p.getBoolean(Config.DAILY, false)) {
            int hour = p.getInt(Config.DAILY_HOUR, 18), minute = p.getInt(Config.DAILY_MINUTE, 0);
            Calendar next = today(hour, minute, 0);
            if (p.getInt(Config.DAILY_SENT, 0) == day(next)
                    || now > next.getTimeInMillis() + 3 * HOUR) {
                next = today(hour, minute, 1);
            }
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    Math.max(next.getTimeInMillis(), now + 1000), alarm(context, DAILY));
        } else {
            alarms.cancel(alarm(context, DAILY));
            manager.cancel(DAILY_ID);
        }
        long rise = p.getBoolean(Config.MOONRISE, false) ? nextRise(p, now) : -1;
        if (rise >= 0) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    Math.max(rise, now + 1000), alarm(context, RISE));
        } else {
            alarms.cancel(alarm(context, RISE));
            manager.cancel(RISE_ID);
        }
    }

    private static void daily(Context context) throws java.io.IOException {
        SharedPreferences p = load(context);
        Calendar midnight = today(0, 0, 0);
        if (!p.getBoolean(Config.DAILY, false)
                || p.getInt(Config.DAILY_SENT, 0) == day(midnight)) {
            return;
        }
        p.edit().putInt(Config.DAILY_SENT, day(midnight)).apply();
        long now = System.currentTimeMillis();
        double phase = Moon.phase(now);
        String name = Moon.name(phase).toLowerCase(L.locale());
        String text = Math.round(Moon.illumination(phase) * 100) + L.t(" % éclairée", " % lit");
        long rise = Sky.riseSet(midnight.getTimeInMillis(), true)[0];
        if (rise >= 0) text += L.t(" · lever à ", " · rises at ") + hour(rise);
        long night = Events.upcoming(now);
        int event = Events.of(night);
        if (event != Events.NONE) text += "\n✦ " + Events.name(night, event);
        post(context, p, DAILY_ID, "daily", L.t("La lune du jour", "Moon of the day"),
                NotificationManager.IMPORTANCE_DEFAULT,
                L.t("Ce soir : ", "Tonight: ") + name, text, phase);
    }

    private static void moonrise(Context context) throws java.io.IOException {
        SharedPreferences p = load(context);
        long now = System.currentTimeMillis();
        if (!p.getBoolean(Config.MOONRISE, false)) return;
        long rise = nextRise(p, now);
        if (rise < 0 || rise > now + 600000L) return;
        p.edit().putLong(Config.MOONRISE_SENT, rise).apply();
        double phase = Moon.phase(now);
        post(context, p, RISE_ID, "rise", L.t("Lever de la lune", "Moonrise"),
                NotificationManager.IMPORTANCE_LOW,
                L.t("La lune se lève", "The moon is rising"),
                Moon.name(phase) + ", " + Math.round(Moon.illumination(phase) * 100) + " %", phase);
    }

    /** A notification that can be swiped away, with the moon in color. */
    private static void post(Context context, SharedPreferences p, int id, String channel,
                             String channelName, int importance, String title, String text,
                             double phase) throws java.io.IOException {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(channel, channelName, importance));
        int style = p.getInt(Config.STYLE, 0);
        Bitmap moon = MoonRender.render(MoonView.loadTexture(context), 192, phase, Sky.south(),
                p.getInt(Config.TINT, Config.DEFAULT_TINT), style > 0 ? style : MoonPixels.BRIGHT,
                false);
        manager.notify(id, new Notification.Builder(context, channel)
                .setSmallIcon(Icon.createWithBitmap(icon(phase, Sky.south())))
                .setLargeIcon(moon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, 0,
                        new Intent(context, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build());
    }

    static void update(Context context) {
        try {
            SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            L.en = p.getBoolean(Config.ENGLISH, false);
            Place.load(p);
            schedule(context, p);
            PendingIntent again = PendingIntent.getBroadcast(context, 0,
                    new Intent(context, Notice.class), PendingIntent.FLAG_IMMUTABLE);
            boolean moon = p.getBoolean(Config.NOTICE, false);
            boolean weather = Forecast.prefs(context).getBoolean(Forecast.PINNED, false);
            if (moon) {
                manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                        L.t("Lune", "Moon"), NotificationManager.IMPORTANCE_LOW));
                manager.notify(ID, build(context, p));
            } else {
                manager.cancel(ID);
            }
            Forecast.Now now = weather ? Forecast.now(context) : null;
            if (now != null) {
                manager.createNotificationChannel(new NotificationChannel("forecast",
                        L.t("Météo par heure", "Hourly weather"),
                        NotificationManager.IMPORTANCE_LOW));
                manager.notify(WEATHER_ID, hourly(context, now));
            } else {
                manager.cancel(WEATHER_ID);
            }
            // Inexact alarm that does not wake the phone: the battery doesn't feel it.
            if (moon || weather) {
                alarms.set(AlarmManager.RTC, System.currentTimeMillis() + HOUR, again);
            } else {
                alarms.cancel(again);
            }
        } catch (Exception e) {
            android.util.Log.w("Volana", "notification", e);
        }
    }

    /** The next hours, as a picture on its own dark background. */
    private static Notification hourly(Context context, Forecast.Now now) {
        int column = 160;
        int sun = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getInt(Config.SUN_STYLE, 0);
        int icons = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getInt(Config.ICONS, 0);
        BreezyArt.init(context);
        Bitmap picture = Bitmap.createBitmap(column * Forecast.Now.HOURS, 290,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF23252F);
        canvas.drawRoundRect(0, 0, picture.getWidth(), picture.getHeight(), 40, 40, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < Forecast.Now.HOURS; i++) {
            float x = i * column + column / 2f;
            // Like everywhere else, "now" is the measured weather.
            boolean first = i == 0;
            write(canvas, paint, first ? L.t("Maint.", "Now")
                    : format(L.t("H 'h'", "HH:00"), now.times[i]), x, 52, 38,
                    0xFFC9CDDD, false);
            canvas.save();
            canvas.translate(x - 48, 68);
            SkyArt.weather(canvas, 96, first ? now.code : now.codes[i],
                    first ? now.night : now.nights[i], 0xFFFFFFFF, -1, sun, icons);
            canvas.restore();
            write(canvas, paint, (first ? now.temperature : now.temperatures[i]) + "°", x, 216, 46, 0xFFEEF0FA, true);
            if (now.rains[i] >= 0) {
                write(canvas, paint, now.rains[i] + " %", x, 266, 34, 0xFF5FB4FF, false);
            }
        }
        Bitmap small = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        SkyArt.weather(new Canvas(small), 96, now.code, now.night, 0xFFFFFFFF, -1, sun, icons);
        android.widget.RemoteViews big = new android.widget.RemoteViews(context.getPackageName(),
                R.layout.notification);
        big.setImageViewBitmap(R.id.image, picture);
        StringBuilder next = new StringBuilder();
        for (int i = 1; i < 4; i++) {
            next.append(format(L.t("H 'h' ", "HH:00 "), now.times[i]))
                    .append(now.temperatures[i]).append("°   ");
        }
        return new Notification.Builder(context, "forecast")
                .setSmallIcon(Icon.createWithBitmap(small))
                .setContentTitle(now.temperature + "° · " + L.t("Jour ", "Day ") + now.high
                        + "° · " + L.t("Nuit ", "Night ") + now.low + "°")
                .setContentText(next.toString().trim())
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(big)
                .setContentIntent(PendingIntent.getActivity(context, 0,
                        new Intent(context, WeatherActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }

    private static void write(Canvas canvas, Paint paint, String value, float x, float y,
                              int size, int color, boolean bold) {
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD
                : android.graphics.Typeface.DEFAULT);
        canvas.drawText(value, x, y, paint);
    }

    private static String format(String pattern, long time) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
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

    /** White silhouette on a transparent background: Android accepts a single color only. */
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
