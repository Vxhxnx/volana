package io.github.vxhxnx.volana;

import android.app.PendingIntent;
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
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/** The three widgets: each one is an image redrawn every 30 minutes. */
public final class Widgets {
    private static final int WHITE = 0xFFEEF0FA, GREY = 0xFFA0A8BE, GOLD = 0xFFFFD68C;

    public static class Small extends Base {}
    public static class Wide extends Base {}
    public static class Bar extends Base {}

    public static class Base extends AppWidgetProvider {
        @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
            update(context);
        }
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
                    views.setOnClickPendingIntent(R.id.weather, PendingIntent.getActivity(context,
                            0, new Intent(context, WeatherActivity.class),
                            PendingIntent.FLAG_IMMUTABLE));
                }
                views.setOnClickPendingIntent(R.id.image, PendingIntent.getActivity(context, 0,
                        new Intent(context, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE));
                manager.updateAppWidget(ids, views);
            }
        } catch (Exception e) {
            android.util.Log.w("Volana", "widgets", e);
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
        paint.setColor(0xEB0B0E1C);
        canvas.drawRoundRect(0, 0, width, height, 56, 56, paint);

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
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(size);
        float width = paint.measureText(value);
        if (width > max) paint.setTextSize(size * max / width);
        canvas.drawText(value, x, y, paint);
    }
}
