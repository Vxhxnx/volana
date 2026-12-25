package io.github.vxhxnx.volana;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;

/** The calendar card of the home screen: days, events and personal notes. */
final class NotesPanel {
    private final ScreenActivity a;
    private CalendarView calendar;
    private LinearLayout dayPanel;
    private Calendar chosen;

    NotesPanel(ScreenActivity activity) {
        a = activity;
    }

    void redraw(boolean south, int tint, int style) {
        if (calendar != null) calendar.update(south, tint, style);
    }

    /** Builds the calendar into the current card. */
    void build(Bitmap texture, boolean south, int tint, int style) {
        LinearLayout page = a.page;
        calendar = new CalendarView(a, texture, south, tint, style);
        LinearLayout header = new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, a.dp(8));
        TextView title = new TextView(a);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        Runnable name = () -> title.setText(new SimpleDateFormat("LLLL yyyy", L.locale())
                .format(calendar.month().getTime()));
        Button previous = a.pill("‹", () -> { calendar.move(-1); name.run(); closeDay(); });
        Button following = a.pill("›", () -> { calendar.move(1); name.run(); closeDay(); });
        name.run();
        header.addView(previous, new LinearLayout.LayoutParams(a.dp(56), a.dp(40)));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(following, new LinearLayout.LayoutParams(a.dp(56), a.dp(40)));
        page.addView(header);
        page.addView(calendar, new LinearLayout.LayoutParams(-1, -2));
        dayPanel = new LinearLayout(a);
        dayPanel.setOrientation(LinearLayout.VERTICAL);
        page.addView(dayPanel);
        calendar.onDay(day -> {
            chosen = day;
            showDay();
        });
        markNotes();
    }

    void markNotes() {
        java.util.Set<String> dates = new java.util.HashSet<>();
        for (Notes.Note n : Notes.all(a)) dates.add(n.date);
        calendar.marked(dates);
    }

    void closeDay() {
        chosen = null;
        if (dayPanel != null) dayPanel.removeAllViews();
    }

    /** Under the calendar: the tapped day, its event and its notes. */
    void showDay() {
        dayPanel.removeAllViews();
        if (chosen == null) return;
        a.line(dayPanel, ScreenActivity.format(L.t("EEEE d MMMM yyyy", "EEEE d MMMM yyyy"), chosen.getTimeInMillis()), 18);
        long night = Events.night(chosen.getTimeInMillis());
        int type = Events.of(night);
        if (type != Events.NONE) {
            long best = Events.bestTime(night, type);
            a.line(dayPanel, Events.name(night, type) + (best > 0 ? ", " + ScreenActivity.format("HH:mm", best) : ""), 15)
                    .setTextColor(0xFFFFD68C);
        }
        String date = Notes.date(chosen);
        for (Notes.Note n : Notes.all(a)) {
            if (!n.date.equals(date)) continue;
            String when = n.mode == Notes.AT_TIME
                    ? String.format(java.util.Locale.ROOT, " · %02d:%02d", n.hour, n.minute)
                    : n.mode == Notes.ALL_DAY ? L.t(" · toute la journée", " · all day") : "";
            TextView row = a.line(dayPanel, "● " + Notes.category(n.category) + " : " + n.title
                    + when + bullets(n.body), 16);
            row.setOnClickListener(v -> editNote(n, false));
        }
        a.button(dayPanel, L.t("+ Ajouter une note", "+ Add a note"), () -> {
            Notes.Note n = new Notes.Note();
            n.id = System.currentTimeMillis();
            n.date = date;
            editNote(n, true);
        });
    }

    static String bullets(String body) {
        StringBuilder out = new StringBuilder();
        for (String s : body.split("\n")) {
            if (!s.trim().isEmpty()) out.append("\n    • ").append(s.trim());
        }
        return out.toString();
    }

    void editNote(Notes.Note n, boolean fresh) {
        LinearLayout form = new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);

        EditText title = new EditText(a);
        title.setHint(L.t("Titre", "Title"));
        title.setSingleLine(true);
        title.setText(n.title);
        form.addView(title);

        a.line(form, L.t("Catégorie", "Category"), 13);
        RadioGroup categories = new RadioGroup(a);
        for (int i = 0; i < 4; i++) {
            RadioButton b = new RadioButton(a);
            b.setText(Notes.category(i));
            b.setId(300 + i);
            categories.addView(b);
        }
        categories.check(300 + n.category);
        form.addView(categories);

        EditText body = new EditText(a);
        body.setHint(L.t("Notes : une ligne = une puce", "Notes: one line = one bullet"));
        body.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.setMinLines(3);
        body.setGravity(Gravity.TOP);
        body.setText(n.body);
        form.addView(body);

        a.line(form, L.t("Heure", "Time"), 13);
        RadioGroup modes = new RadioGroup(a);
        String[] labels = {timeLabel(n), L.t("Toute la journée", "All day"),
                L.t("Sans heure", "No time")};
        RadioButton[] choices = new RadioButton[3];
        for (int i = 0; i < 3; i++) {
            choices[i] = new RadioButton(a);
            choices[i].setText(labels[i]);
            choices[i].setId(400 + i);
            modes.addView(choices[i]);
        }
        modes.check(400 + n.mode);
        choices[0].setOnClickListener(v -> new android.app.TimePickerDialog(a, (picker, h, m) -> {
            n.hour = h;
            n.minute = m;
            choices[0].setText(timeLabel(n));
        }, n.hour, n.minute, true).show());
        form.addView(modes);

        Runnable read = () -> {
            n.title = title.getText().toString().trim();
            n.body = body.getText().toString().trim();
            n.category = categories.getCheckedRadioButtonId() - 300;
            n.mode = modes.getCheckedRadioButtonId() - 400;
        };
        Runnable save = () -> {
            read.run();
            if (n.title.isEmpty() && n.body.isEmpty()) return;
            Notes.save(a, n);
            markNotes();
            showDay();
        };

        ScrollView scroll = new ScrollView(a);
        scroll.addView(form);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(a)
                .setTitle(n.date)
                .setView(scroll)
                .setPositiveButton(L.t("Enregistrer", "Save"), (d, w) -> save.run())
                .setNeutralButton(L.t("Vers l'agenda", "To agenda"), (d, w) -> {
                    save.run();
                    addToAgenda(n);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        if (!fresh) {
            a.button(form, L.t("Supprimer la note", "Delete note"),
                    () -> new android.app.AlertDialog.Builder(a)
                            .setMessage(L.t("Supprimer cette note ?", "Delete this note?"))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok, (d, w) -> {
                                Notes.delete(a, n.id);
                                dialog.dismiss();
                                markNotes();
                                showDay();
                            }).show());
        }
        // A tap outside must not lose what has been written.
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
    }

    static String timeLabel(Notes.Note n) {
        return L.t("À une heure précise : ", "At a set time: ")
                + String.format(java.util.Locale.ROOT, "%02d:%02d", n.hour, n.minute);
    }

    /** Opens the calendar app with the event prefilled; the user confirms. */
    void addToAgenda(Notes.Note n) {
        boolean timed = n.mode == Notes.AT_TIME;
        java.time.LocalDate date = java.time.LocalDate.parse(n.date);
        long begin = timed ? date.atTime(n.hour, n.minute)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                : date.toEpochDay() * 86400000L;
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_INSERT,
                android.provider.CalendarContract.Events.CONTENT_URI)
                .putExtra(android.provider.CalendarContract.Events.TITLE,
                        n.title.isEmpty() ? Notes.category(n.category) : n.title)
                .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, bullets(n.body).trim())
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,
                        begin + (timed ? 3600000L : 86400000L))
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, !timed);
        try {
            a.startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            a.toast(L.t("Aucune appli d'agenda trouvée.", "No calendar app found."));
        }
    }

    void exportNotes(android.net.Uri uri) {
        try {
            try (java.io.OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                out.write(Notes.export(a).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            a.toast(L.t("Notes exportées.", "Notes exported."));
        } catch (Exception e) {
            a.toast(L.t("Fichier illisible.", "Could not read or write the file."));
        }
    }

    void importNotes(android.net.Uri uri) {
        try {
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = a.getContentResolver().openInputStream(uri)) {
                byte[] part = new byte[8192];
                for (int n; (n = in.read(part)) > 0 && all.size() < 2000000; ) all.write(part, 0, n);
            }
            int count = Notes.restore(a, all.toString("UTF-8"));
            a.toast(count + L.t(" note(s) importée(s).", " note(s) imported."));
            if (calendar != null) {
                markNotes();
                showDay();
            }
        } catch (Exception e) {
            a.toast(L.t("Fichier illisible.", "Could not read or write the file."));
        }
    }
}
