package io.github.vxhxnx.volana;

import android.Manifest;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Calendars;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;

/** A local "Volana" calendar in the phone's calendar app: one year of phases and events. */
final class Agenda {
    private static final String ACCOUNT = "Volana";
    private static final long DAY = 86400000L;

    private Agenda() {}

    static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED
                && context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static Uri asOwner(Uri uri) {
        return uri.buildUpon()
                .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
                .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                .build();
    }

    private static long find(ContentResolver resolver) {
        try (Cursor c = resolver.query(Calendars.CONTENT_URI, new String[]{Calendars._ID},
                Calendars.ACCOUNT_NAME + "=? AND " + Calendars.ACCOUNT_TYPE + "=?",
                new String[]{ACCOUNT, CalendarContract.ACCOUNT_TYPE_LOCAL}, null)) {
            return c != null && c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    private static long create(ContentResolver resolver) {
        ContentValues v = new ContentValues();
        v.put(Calendars.ACCOUNT_NAME, ACCOUNT);
        v.put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL);
        v.put(Calendars.NAME, ACCOUNT);
        v.put(Calendars.CALENDAR_DISPLAY_NAME, ACCOUNT);
        v.put(Calendars.CALENDAR_COLOR, 0xFF8FA6E8);
        v.put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER);
        v.put(Calendars.OWNER_ACCOUNT, ACCOUNT);
        v.put(Calendars.VISIBLE, 1);
        v.put(Calendars.SYNC_EVENTS, 1);
        Uri uri = resolver.insert(asOwner(Calendars.CONTENT_URI), v);
        return uri == null ? -1 : ContentUris.parseId(uri);
    }

    static synchronized void remove(Context context) {
        if (!allowed(context)) return;
        try {
            ContentResolver resolver = context.getContentResolver();
            long id = find(resolver);
            if (id >= 0) {
                resolver.delete(asOwner(ContentUris.withAppendedId(Calendars.CONTENT_URI, id)),
                        null, null);
            }
        } catch (Exception e) {
            android.util.Log.w("Volana", "agenda", e);
        }
    }

    /** Rewrites the content; the calendar itself stays (along with its "hidden" setting). */
    static synchronized boolean sync(Context context) {
        SharedPreferences p = context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean(Config.AGENDA, false) || !allowed(context)) return false;
        try {
            L.en = p.getBoolean(Config.ENGLISH, false);
            Place.load(p);
            ContentResolver resolver = context.getContentResolver();
            long id = find(resolver);
            if (id < 0) id = create(resolver);
            if (id < 0) return false;
            Uri events = asOwner(CalendarContract.Events.CONTENT_URI);
            ArrayList<ContentProviderOperation> operations = new ArrayList<>();
            operations.add(ContentProviderOperation.newDelete(events)
                    .withSelection(CalendarContract.Events.CALENDAR_ID + "=?",
                            new String[]{String.valueOf(id)}).build());
            long now = System.currentTimeMillis();
            phases(operations, events, id, now);
            sky(operations, events, id, now);
            resolver.applyBatch(CalendarContract.AUTHORITY, operations);
            p.edit().putLong(Config.AGENDA_TIME, now).apply();
            return true;
        } catch (Exception e) {
            android.util.Log.w("Volana", "agenda", e);
            return false;
        }
    }

    private static void add(ArrayList<ContentProviderOperation> operations, Uri events, long id,
                            long day, String title) {
        operations.add(ContentProviderOperation.newInsert(events)
                .withValue(CalendarContract.Events.CALENDAR_ID, id)
                .withValue(CalendarContract.Events.TITLE, title)
                .withValue(CalendarContract.Events.DTSTART, day * DAY)
                .withValue(CalendarContract.Events.DTEND, (day + 1) * DAY)
                .withValue(CalendarContract.Events.ALL_DAY, 1)
                .withValue(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                .build());
    }

    private static String hour(long time) {
        SimpleDateFormat format = new SimpleDateFormat("HH:mm", L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    private static void phases(ArrayList<ContentProviderOperation> operations, Uri events, long id,
                               long now) {
        boolean south = Sky.south();
        String[] signs = {"🌑", south ? "🌗" : "🌓", "🌕", south ? "🌓" : "🌗"};
        String[] names = {L.t("Nouvelle lune", "New moon"),
                L.t("Premier quartier", "First quarter"), L.t("Pleine lune", "Full moon"),
                L.t("Dernier quartier", "Last quarter")};
        long step = 6 * 3600000L;
        for (long t = now - DAY; t < now + 366 * DAY; t += step) {
            int after = (int) (Moon.phase(t + step) * 4) % 4;
            if ((int) (Moon.phase(t) * 4) % 4 == after) continue;
            long low = t, high = t + step;
            while (high - low > 60000) {
                long mid = (low + high) / 2;
                if ((int) (Moon.phase(mid) * 4) % 4 == after) high = mid; else low = mid;
            }
            add(operations, events, id, Events.day(high),
                    signs[after] + " " + names[after] + " · " + hour(high));
        }
    }

    private static void sky(ArrayList<ContentProviderOperation> operations, Uri events, long id,
                            long now) {
        String last = "";
        long first = Events.upcoming(now);
        for (long night = first; night < first + 366; night++) {
            int type = Events.of(night);
            String name = type == Events.NONE ? "" : Events.name(night, type);
            boolean repeated = name.equals(last);
            last = name;
            if (type == Events.NONE || repeated) continue;
            long best = Events.bestTime(night, type);
            add(operations, events, id, best > 0 ? Events.day(best) : night,
                    "✨ " + name + (best > 0 ? " · " + hour(best) : ""));
        }
    }
}
