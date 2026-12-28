package io.github.vxhxnx.volana;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.RemoteViews;

import java.util.Calendar;

/** The widgets with the sun: three with the sun alone, two with the sun and the moon. */
final class SunWidgets {
    static final String TICK = "io.github.vxhxnx.volana.SUN_TICK";
    private static final int WHITE = 0xFFEEF0FA, GREY = 0xFFA0A8BE, YELLOW = 0xFFFFC13D;
    private static final int SMALL = 0, WIDE = 1, BAR = 2, BOTH_WIDE = 3, BOTH_BAR = 4;

    private SunWidgets() {}

    /** Where the sun is, and the times to write. */
    private static final class Day {
        long rise = -1, set = -1; // Today.
        boolean up;
        float progress = 0.5f; // Of the day when up, of the night otherwise.
        long next = -1; // Next rise or set.
    }

    static void update(Context context, AppWidgetManager manager) throws java.io.IOException {
        Class<?>[] kinds = {Widgets.SunSmall.class, Widgets.SunWide.class, Widgets.SunBar.class,
                Widgets.BothWide.class, Widgets.BothBar.class};
        Class<?> present = null;
        for (int kind = 0; kind < kinds.length; kind++) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, kinds[kind]));
            if (ids.length == 0) continue;
            present = kinds[kind];
            SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
            L.en = p.getBoolean(Config.ENGLISH, false);
            Place.load(p);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
            views.setImageViewBitmap(R.id.image, draw(context, p, kind));
            views.setOnClickPendingIntent(R.id.image, PendingIntent.getActivity(context, 0,
                    new Intent(context, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE));
            manager.updateAppWidget(ids, views);
        }
        if (present == null) return;
        // The sun moves: draw again in ten minutes. This alarm never wakes the phone.
        context.getSystemService(AlarmManager.class).set(AlarmManager.RTC,
                System.currentTimeMillis() + 600000L, PendingIntent.getBroadcast(context, 1,
                        new Intent(context, present).setAction(TICK),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
    }

    private static long midnight(int days) {
        Calendar day = Calendar.getInstance(Sky.ZONE);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        day.add(Calendar.DAY_OF_MONTH, days);
        return day.getTimeInMillis();
    }

    private static Day day(long now) {
        Day out = new Day();
        long[] today = Sky.riseSet(midnight(0), false);
        out.rise = today[0];
        out.set = today[1];
        out.up = Sky.sunHeight(now) >= 0;
        long from = -1, to = -1;
        if (today[0] >= 0 && now < today[0]) {
            from = Sky.riseSet(midnight(-1), false)[1];
            to = today[0];
            out.up = false;
        } else if (today[1] >= 0 && now >= today[1]) {
            from = today[1];
            to = Sky.riseSet(midnight(1), false)[0];
            out.up = false;
        } else if (today[0] >= 0 && today[1] >= 0) {
            from = today[0];
            to = today[1];
            out.up = true;
        }
        out.next = to;
        if (from >= 0 && to > from) {
            out.progress = Math.max(0f, Math.min(1f, (now - from) / (float) (to - from)));
        }
        return out;
    }

    private static String time(long time) {
        return time < 0 ? "—" : Widgets.hour(time);
    }

    private static String span(long millis) {
        long minutes = Math.max(0, millis / 60000);
        long rest = minutes % 60;
        return minutes / 60 + " h " + (rest < 10 ? "0" : "") + rest;
    }

    private static Bitmap draw(Context context, SharedPreferences p, int kind)
            throws java.io.IOException {
        boolean bar = kind == BAR || kind == BOTH_BAR;
        int width = kind == SMALL ? 440 : 960, height = kind == SMALL ? 440 : bar ? 200 : 420;
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Widgets.back(p) << 24);
        canvas.drawRoundRect(0, 0, width, height, 56, 56, paint);

        long now = System.currentTimeMillis();
        Day day = day(now);
        int style = p.getInt(Config.SUN_STYLE, 0);
        String rise = time(day.rise), set = time(day.set);
        String up = L.t("Lever", "Rise"), down = L.t("Coucher", "Set");
        paint.setTextAlign(Paint.Align.LEFT);
        if (kind == SMALL) {
            arc(canvas, 220, 240, 150, 165, day, style, 76);
            paint.setTextAlign(Paint.Align.CENTER);
            Widgets.text(canvas, paint, day.up ? down : up, 220, 340, 30, GREY, false, 400);
            Widgets.text(canvas, paint, time(day.next), 220, 405, 64, WHITE, true, 400);
        } else if (kind == WIDE) {
            arc(canvas, 480, 250, 350, 180, day, style, 90);
            Widgets.text(canvas, paint, up, 50, 325, 30, GREY, false, 250);
            Widgets.text(canvas, paint, rise, 50, 385, 52, WHITE, true, 250);
            paint.setTextAlign(Paint.Align.CENTER);
            Widgets.text(canvas, paint, L.t("Durée du jour", "Day length"), 480, 325, 30, GREY,
                    false, 300);
            Widgets.text(canvas, paint, day.rise >= 0 && day.set > day.rise
                    ? span(day.set - day.rise) : "—", 480, 385, 52, WHITE, true, 300);
            paint.setTextAlign(Paint.Align.RIGHT);
            Widgets.text(canvas, paint, down, 910, 325, 30, GREY, false, 250);
            Widgets.text(canvas, paint, set, 910, 385, 52, WHITE, true, 250);
        } else if (kind == BAR) {
            sun(canvas, 40, 30, 140, style);
            Widgets.text(canvas, paint, up + " " + rise + "  ·  " + down + " " + set, 214, 92, 42,
                    WHITE, true, 710);
            String left = day.next < 0 ? "" : day.up
                    ? L.t("Encore " + span(day.next - now) + " de jour",
                    span(day.next - now) + " of daylight left")
                    : L.t("Lever dans ", "Sunrise in ") + span(day.next - now);
            Widgets.text(canvas, paint, left, 214, 148, 32, GREY, false, 710);
        } else {
            both(context, p, canvas, paint, kind == BOTH_WIDE, day, style);
        }
        return out;
    }

    private static void both(Context context, SharedPreferences p, Canvas canvas, Paint paint,
                             boolean wide, Day day, int style) throws java.io.IOException {
        long now = System.currentTimeMillis();
        double phase = Moon.phase(now);
        long[] moon = Sky.riseSet(midnight(0), true);
        String[] times = {time(day.rise), time(day.set), time(moon[0]), time(moon[1])};
        Bitmap face = Widgets.moon(context, p, wide ? 190 : 140, phase, Sky.eclipsed(now));
        paint.setColor(0xFFFFFFFF);
        if (!wide) {
            sun(canvas, 40, 35, 130, style);
            paint.setColor(0xFFFFFFFF);
            canvas.drawBitmap(face, 520, 30, paint);
            for (int i = 0; i < 2; i++) {
                float x = i == 0 ? 205 : 700;
                Widgets.text(canvas, paint, times[2 * i], x, 90, 46, WHITE, true, 210);
                Widgets.text(canvas, paint, times[2 * i + 1], x, 155, 46, GREY, true, 210);
            }
            return;
        }
        canvas.drawBitmap(face, 720 - 95, 30, paint);
        sun(canvas, 240 - 100, 25, 200, style);
        paint.setColor(0xFF2A2F45);
        canvas.drawRect(478, 40, 481, 380, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        String length = day.rise >= 0 && day.set > day.rise
                ? L.t(span(day.set - day.rise) + " de jour", span(day.set - day.rise) + " of day")
                : "—";
        String[] lines = {length, Moon.name(phase) + " · "
                + Math.round(Moon.illumination(phase) * 100) + " %"};
        for (int i = 0; i < 2; i++) {
            float x = 240 + 480 * i;
            Widgets.text(canvas, paint, lines[i], x, 270, 30, GREY, false, 440);
            Widgets.text(canvas, paint, L.t("Lever", "Rise"), x - 108, 320, 26, GREY, false, 200);
            Widgets.text(canvas, paint, L.t("Coucher", "Set"), x + 108, 320, 26, GREY, false, 200);
            Widgets.text(canvas, paint, times[2 * i], x - 108, 378, 48, WHITE, true, 200);
            Widgets.text(canvas, paint, times[2 * i + 1], x + 108, 378, 48, WHITE, true, 200);
        }
    }

    /** The sun as chosen for the status bar, standing still. */
    private static void sun(Canvas canvas, float x, float y, float side, int style) {
        canvas.save();
        canvas.translate(x, y);
        SkyArt.sun(canvas, side, style, -1);
        canvas.restore();
    }

    /** The course of the day over the horizon; at night the sun goes back under it. */
    private static void arc(Canvas canvas, float cx, float horizon, float rx, float ry, Day day,
                            int style, float side) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFF3A415C);
        paint.setStrokeWidth(4);
        canvas.drawLine(cx - rx - 30, horizon, cx + rx + 30, horizon, paint);
        RectF oval = new RectF(cx - rx, horizon - ry, cx + rx, horizon + ry);
        paint.setColor(0xFF6B728C);
        paint.setStrokeWidth(5);
        paint.setPathEffect(new DashPathEffect(new float[]{4, 14}, 0));
        canvas.drawArc(oval, 180, 180, false, paint);
        paint.setPathEffect(null);
        double angle = Math.PI * (1 - day.progress);
        float x = cx + rx * (float) Math.cos(angle);
        float y = horizon - ry * (float) Math.sin(angle);
        if (day.up) {
            paint.setColor(YELLOW);
            paint.setStrokeWidth(7);
            canvas.drawArc(oval, 180, 180 * day.progress, false, paint);
        } else {
            x = cx - rx * (float) Math.cos(angle);
            y = horizon + 34 * (float) Math.sin(angle);
        }
        int layer = canvas.saveLayerAlpha(x - side, y - side, x + side, y + side,
                day.up ? 255 : 90);
        sun(canvas, x - side / 2, y - side / 2, side, style);
        canvas.restoreToCount(layer);
    }
}
