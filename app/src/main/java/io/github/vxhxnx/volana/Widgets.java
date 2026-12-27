package io.github.vxhxnx.volana;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/** The widgets: three with the moon, two with the forecast (by hour and by day). */
public final class Widgets {
    private static final int WHITE = 0xFFEEF0FA, GREY = 0xFFA0A8BE, GOLD = 0xFFFFD68C;

    public static class Small extends Base {}
    public static class Wide extends Base {}
    public static class Bar extends Base {}

    public static class Day extends Base {}
    public static class Week extends Base {}

    public static class Base extends AppWidgetProvider {
        @Override public void onReceive(Context context, Intent intent) {
            if (!REFRESH.equals(intent.getAction())) {
                super.onReceive(context, intent);
                return;
            }
            // Anyone may send this: not more than once in 30 seconds.
            long now = System.currentTimeMillis();
            if (!Forecast.allowed(context) || spinning) return;
            if (now - tried < 30000L) {
                // Just done: the arrow still turns once, without asking the service again.
                spin(context);
                finish(context, goAsync(), System.currentTimeMillis(), false);
                return;
            }
            tried = now;
            spin(context);
            fetch(context, goAsync(), true);
        }

        @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
            update(context);
            if (!(this instanceof Day || this instanceof Week)) return;
            FetchJob.scheduleWeather(context);
            Config.send(context, 0);
            if (Forecast.allowed(context) && System.currentTimeMillis()
                    - Forecast.prefs(context).getLong(Forecast.TIME, 0) > 1800000L) {
                fetch(context, goAsync(), false);
            }
        }
    }

    private static final String REFRESH = "io.github.vxhxnx.volana.REFRESH";
    private static long tried;
    /** While true, the arrow turns instead of standing still. */
    private static volatile boolean spinning;

    private static void spin(Context context) {
        spinning = true;
        update(context);
    }

    /** Stops the arrow, after one turn at least. */
    private static void finish(Context context, BroadcastReceiver.PendingResult result,
                               long since, boolean tell) {
        Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            spinning = false;
            try {
                update(app);
                if (tell) report(app);
            } finally {
                result.finish();
            }
        }, Math.max(0, 1000 - (System.currentTimeMillis() - since)));
    }

    private static void fetch(Context context, BroadcastReceiver.PendingResult result,
                              boolean tell) {
        Context app = context.getApplicationContext();
        long since = System.currentTimeMillis();
        new Thread(() -> {
            try {
                Forecast.refresh(app);
            } finally {
                if (tell) finish(app, result, since, true);
                else result.finish();
            }
        }).start();
    }

    /** Says how a refresh asked by hand went. */
    static void report(Context context) {
        boolean failed = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .contains(Config.WEATHER_ERROR);
        Toast.makeText(context, failed ? L.t("Météo : échec, réessayez.",
                "Weather: failed, try again.") : L.t("Météo actualisée", "Weather refreshed"),
                Toast.LENGTH_SHORT).show();
    }

    /** True when one of the two forecast widgets is on the home screen. */
    static boolean forecasts(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager.getAppWidgetIds(new ComponentName(context, Day.class)).length > 0
                || manager.getAppWidgetIds(new ComponentName(context, Week.class)).length > 0;
    }

    /** Opacity of the black behind a widget, 0 to 255. */
    private static int back(SharedPreferences p) {
        return p.getInt(Config.WIDGET_BACK, 9) * 255 / 10;
    }

    private static void button(Context context, RemoteViews views, Class<?> kind) {
        views.setViewVisibility(R.id.arrow, spinning ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.spin, spinning ? View.VISIBLE : View.GONE);
        views.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(context, 0,
                new Intent(context, kind).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE));
    }

    private Widgets() {}

    static void update(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            Class<?>[] kinds = {Small.class, Wide.class, Bar.class};
            for (int kind = 0; kind < kinds.length; kind++) {
                int[] ids = manager.getAppWidgetIds(new ComponentName(context, kinds[kind]));
                if (ids.length == 0) continue;
                SharedPreferences p = context.getSharedPreferences(Config.PREFS,
                        Context.MODE_PRIVATE);
                L.en = p.getBoolean(Config.ENGLISH, false);
                Place.load(p);
                Forecast.Now weather = Forecast.prefs(context).getBoolean(Forecast.WIDGETS, false)
                        ? Forecast.now(context) : null;
                // With the weather, its corner of the widget opens the forecast.
                int[] layouts = {R.layout.widget_weather_small, R.layout.widget_weather_wide,
                        R.layout.widget_weather_bar};
                RemoteViews views = new RemoteViews(context.getPackageName(),
                        weather == null ? R.layout.widget : layouts[kind]);
                views.setImageViewBitmap(R.id.image, draw(context, kind, weather));
                if (weather != null) {
                    views.setInt(R.id.back, "setImageAlpha", back(p));
                    button(context, views, kinds[kind]);
                    views.setOnClickPendingIntent(R.id.weather, PendingIntent.getActivity(context,
                            0, new Intent(context, WeatherActivity.class),
                            PendingIntent.FLAG_IMMUTABLE));
                }
                views.setOnClickPendingIntent(R.id.image, PendingIntent.getActivity(context, 0,
                        new Intent(context, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE));
                manager.updateAppWidget(ids, views);
            }
            forecast(context, manager, Day.class, false);
            forecast(context, manager, Week.class, true);
        } catch (Exception e) {
            android.util.Log.w("Volana", "widgets", e);
        }
    }

    private static void forecast(Context context, AppWidgetManager manager, Class<?> kind,
                                 boolean byDay) throws java.io.IOException {
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, kind));
        if (ids.length == 0) return;
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        L.en = p.getBoolean(Config.ENGLISH, false);
        Place.load(p);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_forecast);
        Forecast.Now now = Forecast.allowed(context) ? Forecast.now(context) : null;
        Bitmap[] columns = now == null ? null : columns(context, byDay);
        String title = columns == null ? L.t("Météo", "Weather")
                : byDay ? L.t("Cette semaine", "This week")
                : now.temperature + "° · " + L.t("Jour ", "Day ") + now.high + "° · "
                + L.t("Nuit ", "Night ") + now.low + "°";
        views.setTextViewText(R.id.title, title);
        views.setTextViewText(R.id.time, columns == null ? ""
                : hour(Forecast.prefs(context).getLong(Forecast.TIME, 0)));
        int[] places = {R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6};
        for (int i = 0; i < places.length; i++) {
            boolean used = columns != null && i < columns.length;
            views.setViewVisibility(places[i], used ? View.VISIBLE : View.GONE);
            if (used) views.setImageViewBitmap(places[i], columns[i]);
        }
        views.setViewVisibility(R.id.empty, columns == null ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.empty, Forecast.allowed(context)
                ? L.t("Pas encore de prévisions", "No forecast yet")
                : L.t("Touchez pour activer la météo", "Tap to turn the weather on"));
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context,
                Forecast.allowed(context) ? WeatherActivity.class : SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.root, open);
        views.setInt(R.id.back, "setImageAlpha", back(p));
        button(context, views, kind);
        manager.updateAppWidget(ids, views);
    }

    /** Six hours or seven days, side by side. Null without a usable forecast. */
    private static Bitmap[] columns(Context context, boolean byDay) throws java.io.IOException {
        String stored = Forecast.prefs(context).getString(Forecast.DATA, null);
        if (stored == null) return null;
        try {
            JSONObject series = new JSONObject(stored)
                    .getJSONObject(byDay ? "daily" : "hourly");
            JSONArray times = series.getJSONArray("time");
            long now = System.currentTimeMillis();
            int first = 0;
            while (first < times.length() - 1 && times.getLong(first + 1) * 1000 <= now) first++;
            int count = Math.min(byDay ? 7 : 6, times.length() - first);
            int column = 140, height = byDay ? 310 : 270;
            Bitmap[] out = new Bitmap[count];
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTextAlign(Paint.Align.CENTER);
            SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
            int sun = p.getInt(Config.SUN_STYLE, 0), icons = p.getInt(Config.ICONS, 0);
            BreezyArt.init(context);
            Forecast.Now current = byDay ? null : Forecast.now(context);
            SimpleDateFormat day = new SimpleDateFormat("EEE", L.locale());
            SimpleDateFormat clock = new SimpleDateFormat(L.t("H 'h'", "HH:00"), L.locale());
            day.setTimeZone(Sky.ZONE);
            clock.setTimeZone(Sky.ZONE);
            for (int i = 0; i < count; i++) {
                int at = first + i;
                long time = times.getLong(at) * 1000;
                String label = i == 0 ? (byDay ? L.t("Auj.", "Today") : L.t("Maint.", "Now"))
                        : byDay ? day.format(new Date(time + 12 * 3600000L))
                        : clock.format(new Date(time));
                double code = Forecast.value(series, "weather_code", at);
                int weather = Double.isNaN(code) ? -1 : (int) code;
                boolean night = !byDay && Forecast.value(series, "is_day", at) == 0;
                int high = (int) Math.round(Forecast.value(series,
                        byDay ? "temperature_2m_max" : "temperature_2m", at));
                if (i == 0 && current != null) {
                    weather = current.code;
                    night = current.night;
                    high = current.temperature;
                }
                out[i] = Bitmap.createBitmap(column, height, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(out[i]);
                float x = column / 2f;
                text(canvas, paint, label, x, 36, 30, GREY, false, column - 8);
                canvas.save();
                canvas.translate(x - 55, 52);
                SkyArt.weather(canvas, 110, weather, night, 0xFFFFFFFF, -1, sun, icons);
                canvas.restore();
                text(canvas, paint, high + "°", x, 213, 44, WHITE, true, column - 8);
                float y = 255;
                if (byDay) {
                    text(canvas, paint, Math.round(Forecast.value(series, "temperature_2m_min",
                            at)) + "°", x, y, 34, GREY, false, column - 8);
                    y = 296;
                }
                double rain = Forecast.value(series, byDay ? "precipitation_probability_max"
                        : "precipitation_probability", at);
                if (!Double.isNaN(rain)) {
                    text(canvas, paint, Math.round(rain) + " %", x, y, 28, 0xFF5FB4FF, false,
                            column - 8);
                }
            }
            return out;
        } catch (JSONException e) {
            return null;
        }
    }

    private static Bitmap draw(Context context, int kind, Forecast.Now weather)
            throws java.io.IOException {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        L.en = p.getBoolean(Config.ENGLISH, false);
        Place.load(p);
        int width = kind == 0 ? 440 : 960, height = kind == 0 ? 440 : kind == 1 ? 420 : 200;
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (weather == null) { // With the button, the layout draws the card itself.
            paint.setColor(back(p) << 24);
            canvas.drawRoundRect(0, 0, width, height, 56, 56, paint);
        }

        long now = System.currentTimeMillis();
        double phase = Moon.phase(now);
        boolean red = Sky.eclipsed(now);
        boolean w = weather != null;
        int size = kind == 0 ? (w ? 224 : 250) : kind == 1 ? (w ? 280 : 300) : (w ? 140 : 144);
        int style = p.getInt(Config.STYLE, 0);
        int sun = p.getInt(Config.SUN_STYLE, 0);
        int icons = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getInt(Config.ICONS, 0);
        BreezyArt.init(context);
        Bitmap moon = MoonRender.render(MoonView.loadTexture(context), size, red ? 0.5 : phase,
                Sky.south(), p.getInt(Config.TINT, Config.DEFAULT_TINT),
                style > 0 ? style : MoonPixels.BRIGHT, red);
        String name = Moon.name(phase);
        String percent = Math.round(Moon.illumination(phase) * 100) + " %";

        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        long[] times = Sky.riseSet(midnight.getTimeInMillis(), true);
        String rise = times[0] < 0 ? "—" : hour(times[0]);
        String set = times[1] < 0 ? "—" : hour(times[1]);
        int event = Events.at(now);
        if (event == Events.NONE && p.getBoolean(Config.COMETS_ON, false)
                && p.getLong(Config.COMET_UNTIL, 0) > now) event = Events.COMET;

        float mx = kind == 0 ? width / 2f : (kind == 1 ? 40 : 36) + size / 2f;
        int top = w ? 38 : 30;
        float my = kind == 0 ? top + size / 2f : height / 2f;
        if (event == Events.SUPERMOON) {
            Look.glow(canvas, paint, mx, my, size / 2f, size * 0.62f, Look.GOLD, 0.6f);
        } else if (event == Events.MICROMOON) {
            Look.glow(canvas, paint, mx, my, size / 2f, size * 0.6f, Look.BLUE, 0.6f);
        } else if (p.getBoolean(Config.HALO, false)) {
            Look.glow(canvas, paint, mx, my, size / 2f, size * 0.62f, Look.SILVER,
                    0.45f * (float) Moon.illumination(phase));
        }
        paint.setColor(0xFFFFFFFF);

        if (kind == 0) {
            canvas.drawBitmap(moon, (width - size) / 2f, top, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            text(canvas, paint, name, width / 2f, w ? 318 : 340, w ? 36 : 38, WHITE, true,
                    width - 30);
            text(canvas, paint, percent, width / 2f, w ? 356 : 392, w ? 26 : 30, GREY, false,
                    width - 30);
            if (w) {
                drawing(canvas, weather, 138, 362, 76, sun, icons);
                paint.setTextAlign(Paint.Align.LEFT);
                text(canvas, paint, weather.temperature + "°", 224, 415, 42, WHITE, true, 190);
            }
            if (event != Events.NONE) EventIcons.draw(canvas, paint, event, width - 90, 30, 56);
        } else if (kind == 1) {
            canvas.drawBitmap(moon, 40, (height - size) / 2f, paint);
            text(canvas, paint, name, 370, 80, 42, WHITE, true, 500);
            text(canvas, paint, percent + L.t(" éclairée", " lit"), 370, 124, 30, GREY, false, 540);
            text(canvas, paint, L.t("Lever", "Rise"), 370, 186, 28, GREY, false, 250);
            text(canvas, paint, rise, 370, 236, 46, WHITE, true, 250);
            text(canvas, paint, L.t("Coucher", "Set"), 650, 186, 28, GREY, false, 250);
            text(canvas, paint, set, 650, 236, 46, WHITE, true, 250);
            if (w) {
                paint.setColor(0xFF2A2F45);
                canvas.drawRect(370, 268, 920, 271, paint);
                drawing(canvas, weather, 362, 282, 116, sun, icons);
                text(canvas, paint, weather.temperature + "°", 490, 360, 62, WHITE, true, 130);
                text(canvas, paint, L.t("Jour ", "Day ") + weather.high + "° · "
                        + L.t("Nuit ", "Night ") + weather.low + "°", 630, 334, 30, GREY, false,
                        300);
                if (weather.rain >= 0) {
                    text(canvas, paint, L.t("Pluie ", "Rain ") + weather.rain + " %", 630, 376, 30,
                            0xFF5FB4FF, false, 300);
                }
                if (event != Events.NONE) {
                    EventIcons.draw(canvas, paint, event, width - 76, 34, 48);
                }
            } else if (event != Events.NONE) {
                EventIcons.draw(canvas, paint, event, 370, 278, 44);
                text(canvas, paint, label(now, event), 426, 312, 30, GOLD, false, 510);
            }
        } else {
            canvas.drawBitmap(moon, 36, (height - size) / 2f, paint);
            text(canvas, paint, name, 214, 92, 42, WHITE, true, w ? 500 : 640);
            text(canvas, paint, L.t("Lever ", "Rise ") + rise + L.t("  ·  Coucher ", "  ·  Set ") + set,
                    214, 148, 32, GREY, false, w ? 500 : 640);
            if (w) {
                drawing(canvas, weather, 736, 50, 100, sun, icons);
                text(canvas, paint, weather.temperature + "°", 846, 120, 48, WHITE, true, 104);
                if (event != Events.NONE) {
                    EventIcons.draw(canvas, paint, event, width - 64, 8, 40);
                }
            } else if (event != Events.NONE) {
                EventIcons.draw(canvas, paint, event, width - 100, 68, 64);
            }
        }
        return out;
    }

    private static void drawing(Canvas canvas, Forecast.Now weather, float x, float y,
                                float side, int sun, int icons) {
        canvas.save();
        canvas.translate(x, y);
        SkyArt.weather(canvas, side, weather.code, weather.night, 0xFFFFFFFF, -1, sun, icons);
        canvas.restore();
    }

    /** Short name of the current event (widgets and notification). */
    static String label(long now, int event) {
        if (event == Events.COMET) return L.t("Comète visible", "Comet visible");
        if (event == Events.SOLAR) return L.t("Éclipse de soleil", "Solar eclipse");
        // A season counts on the day itself, the other events at night.
        return Events.name(event == Events.SEASON ? Events.day(now) : Events.night(now), event);
    }

    private static String hour(long time) {
        SimpleDateFormat format = new SimpleDateFormat("HH:mm", L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    private static void text(Canvas canvas, Paint paint, String value, float x, float y, float size,
                             int color, boolean bold, float max) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setShadowLayer(size / 8, 0, size / 20, 0xB0000000);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        float width = paint.measureText(value);
        if (width > max) paint.setTextSize(size * max / width);
        canvas.drawText(value, x, y, paint);
        paint.clearShadowLayer();
    }
}
