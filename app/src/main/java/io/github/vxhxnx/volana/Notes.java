package io.github.vxhxnx.volana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Notes du calendrier, gardées sur le téléphone. */
final class Notes {
    static final int AT_TIME = 0, ALL_DAY = 1, NO_TIME = 2;

    static final class Note {
        long id;
        String date = "", title = "", body = "";
        int category, mode = NO_TIME, hour = 9, minute;
    }

    private Notes() {}

    static String date(Calendar day) {
        return String.format(Locale.ROOT, "%04d-%02d-%02d", day.get(Calendar.YEAR),
                day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
    }

    static String category(int category) {
        if (category == 1) return L.t("Travail", "Work");
        if (category == 2) return L.t("Perso", "Personal");
        if (category == 3) return L.t("Autre", "Other");
        return L.t("Projet", "Project");
    }

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences("notes", Context.MODE_PRIVATE);
    }

    static List<Note> all(Context context) {
        List<Note> out = new ArrayList<>();
        try {
            out = parse(store(context).getString("list", "[]"));
        } catch (JSONException e) {
            android.util.Log.w("Volana", "notes", e);
        }
        return out;
    }

    private static List<Note> parse(String text) throws JSONException {
        JSONArray array = new JSONArray(text);
        List<Note> out = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            Note n = new Note();
            n.id = o.getLong("id");
            n.date = o.getString("date");
            n.title = o.optString("title");
            n.body = o.optString("body");
            n.category = o.optInt("category");
            n.mode = o.optInt("mode", NO_TIME);
            n.hour = o.optInt("hour", 9);
            n.minute = o.optInt("minute");
            out.add(n);
        }
        return out;
    }

    private static String text(List<Note> notes) {
        JSONArray array = new JSONArray();
        try {
            for (Note n : notes) {
                array.put(new JSONObject().put("id", n.id).put("date", n.date)
                        .put("title", n.title).put("body", n.body).put("category", n.category)
                        .put("mode", n.mode).put("hour", n.hour).put("minute", n.minute));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return array.toString();
    }

    private static void write(Context context, List<Note> notes) {
        store(context).edit().putString("list", text(notes)).apply();
    }

    static void save(Context context, Note note) {
        List<Note> notes = all(context);
        notes.removeIf(n -> n.id == note.id);
        notes.add(note);
        write(context, notes);
    }

    static void delete(Context context, long id) {
        List<Note> notes = all(context);
        notes.removeIf(n -> n.id == id);
        write(context, notes);
    }

    static String export(Context context) {
        return text(all(context));
    }

    /** Ajoute les notes d'un fichier exporté ; celles de même numéro sont remplacées. */
    static int restore(Context context, String file) throws JSONException {
        List<Note> added = parse(file), notes = all(context);
        for (Note a : added) {
            notes.removeIf(n -> n.id == a.id);
            notes.add(a);
        }
        write(context, notes);
        return added.size();
    }
}
