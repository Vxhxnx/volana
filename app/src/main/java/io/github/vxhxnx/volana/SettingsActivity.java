package io.github.vxhxnx.volana;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.function.IntConsumer;

public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout page;
    private HeroView hero;
    private CalendarView calendar;
    private LinearLayout dayPanel;
    private Calendar chosen;
    private Switch agendaSwitch;
    private static final int AGENDA = 3, EXPORT = 4, IMPORT = 5;
    private static final int HOME = 0, SKY = 1, SETTINGS = 2, BAR = 10, LOOK = 11, AGENDA_NOTES = 12,
            NOTIFICATIONS = 13, LANGUAGE = 14, HELP = 15;
    private static final int ACCENT = 0xFFB9C6EE, MUTED = 0xFFA9ACB8, BLOCK = 0xFF23252F;
    private final android.util.SparseArray<ScrollView> screens = new android.util.SparseArray<>();
    private final TextView[] tabs = new TextView[3];
    private final TextView[] tabIcons = new TextView[3];
    private android.widget.FrameLayout frame;
    private int screen = HOME;
    private android.window.OnBackInvokedCallback back;
    private long redUntil;
    private TextView cometText;
    private TextView placeText;
    private TextView inactive;
    private Switch noticeSwitch;
    private boolean moduleActive;
    private static final int NOTIFY = 2;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        Place.load(prefs);
        frame = new android.widget.FrameLayout(this);
        screens.clear();

        long now = System.currentTimeMillis();
        double p = Moon.phase(now);
        long full = Moon.nextFull(now);
        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);

        // Home: the moon, the place, then the calendar.
        newScreen(HOME, "Volana");
        inactive = warning();
        Bitmap texture = null;
        try {
            texture = MoonView.loadTexture(this);
        } catch (java.io.IOException e) {
            text(L.t("Image indisponible", "Image unavailable"), 14);
        }
        LinearLayout home = page;
        group(null, 0xFF445273, 30);
        if (texture != null) {
            hero = new HeroView(this, texture, Sky.south(), tint(), appStyle());
            hero.options(prefs);
            page.addView(hero, new LinearLayout.LayoutParams(-1, dp(240)));
        }
        centered(format("EEEE d MMMM", now), 14, 0xFFC6CFF0);
        centered(Moon.name(p), 24, 0xFFFFFFFF);
        centered(Math.round(Moon.illumination(p) * 100) + L.t(" % éclairée", " % lit"), 15, 0xFFEBEEF8);
        long[] moonTimes = Sky.riseSet(midnight.getTimeInMillis(), true);
        centered(L.t("Lever ", "Rise ") + clock(moonTimes[0]) + L.t("  ·  coucher ", "  ·  set ")
                + clock(moonTimes[1]), 14, 0xFFEBEEF8);
        centered(L.t("Prochaine pleine lune : ", "Next full moon: ")
                + (full < 0 ? "-" : format(L.t("d MMMM 'vers' HH:mm", "d MMMM 'around' HH:mm"), full)),
                13, 0xFFFFE0A8);
        page = home;

        group(null, 0xFF000000, 18);
        placeText = text("", 15);
        showPlace();
        long[] sunTimes = Sky.riseSet(midnight.getTimeInMillis(), false);
        text(L.t("Soleil : ", "Sun: ") + clock(sunTimes[0]) + " – " + clock(sunTimes[1]), 13)
                .setTextColor(MUTED);
        button(page, L.t("Utiliser ma position (GPS)", "Use my location (GPS)"), this::locate);
        button(page, L.t("Saisir ma position", "Enter my location"), this::typePlace);
        page = home;

        if (texture != null) {
            group(null, BLOCK, 18);
            calendar = new CalendarView(this, texture, Sky.south(), tint(), appStyle());
            LinearLayout header = new LinearLayout(this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(0, 0, 0, dp(8));
            TextView title = new TextView(this);
            title.setTextSize(18);
            title.setGravity(Gravity.CENTER);
            Runnable name = () -> title.setText(new SimpleDateFormat("LLLL yyyy", L.locale())
                    .format(calendar.month().getTime()));
            Button previous = pill("‹", () -> { calendar.move(-1); name.run(); closeDay(); });
            Button following = pill("›", () -> { calendar.move(1); name.run(); closeDay(); });
            name.run();
            header.addView(previous, new LinearLayout.LayoutParams(dp(56), dp(40)));
            header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            header.addView(following, new LinearLayout.LayoutParams(dp(56), dp(40)));
            page.addView(header);
            page.addView(calendar, new LinearLayout.LayoutParams(-1, -2));
            dayPanel = new LinearLayout(this);
            dayPanel.setOrientation(LinearLayout.VERTICAL);
            page.addView(dayPanel);
            calendar.onDay(day -> {
                chosen = day;
                showDay();
            });
            markNotes();
            page = home;
        }

        // Sky: events, comets, red moon.
        newScreen(SKY, L.t("Ciel", "Sky"));
        LinearLayout sky = page;
        group(L.t("Prochains événements", "Upcoming events"), BLOCK, 18);
        long tonight = Events.upcoming(now);
        int listed = 0;
        String last = "";
        for (long night = tonight; night < tonight + 400 && listed < 8; night++) {
            int type = Events.of(night);
            String name = type == Events.NONE ? "" : Events.name(night, type);
            // A planetary encounter lasts several nights: a single line.
            boolean repeated = name.equals(last);
            last = name;
            if (type == Events.NONE || repeated) continue;
            listed++;
            String when = type == Events.SOLAR || type == Events.SEASON
                    ? format("d MMMM yyyy", Events.bestTime(night, type))
                    : night == tonight ? L.t("Cette nuit", "Tonight")
                    : format(L.t("'Nuit du' d MMMM yyyy", "'Night of' d MMMM yyyy"),
                    Events.nightStart(night));
            long best = Events.bestTime(night, type);
            if (best > 0) when += L.t(", vers ", ", around ") + format("HH:mm", best);
            eventRow(type, when + "\n" + name
                    + (type == Events.METEORS && Moon.illumination(Moon.phase(
                    Events.nightStart(night) + 43200000L)) > 0.6
                    ? L.t(" (lune gênante)", " (bright moon)") : ""));
        }
        page = sky;

        group(L.t("Comètes", "Comets"), BLOCK, 18);
        Switch comets = toggle(L.t("Chercher les comètes sur Internet (cobs.si)",
                "Look for comets online (cobs.si)"), Config.COMETS_ON, false);
        note(L.t("Envoie à cobs.si votre position arrondie au degré, une fois par jour.",
                "Sends your location, rounded to the degree, to cobs.si once a day."));
        cometText = text("", 15);
        button(page, L.t("Actualiser les comètes", "Refresh comets"), this::fetchComets);
        showComets();
        comets.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(Config.COMETS_ON, checked).apply();
            if (checked) fetchComets();
            else showComets();
            send();
        });
        page = sky;

        long[] eclipse = Sky.nextVisibleEclipse(now);
        group(L.t("Lune rouge", "Red moon"), BLOCK, 18);
        text(eclipse == null ? L.t("Aucune éclipse totale connue.", "No known total eclipse.")
                : L.t("Prochaine éclipse totale visible : ", "Next visible total eclipse: ")
                + format(L.t("d MMMM yyyy, 'de' HH:mm", "d MMMM yyyy, 'from' HH:mm"), eclipse[0])
                + format(L.t(" 'à' HH:mm", " 'to' HH:mm"), eclipse[1]), 15);
        button(page, L.t("Aperçu lune rouge (30 s)", "Red moon preview (30 s)"), () -> {
            redUntil = System.currentTimeMillis() + 30000;
            send();
            redraw();
            frame.postDelayed(this::redraw, 30100);
            toast(L.t("Regarde la barre d'état ou l'accueil pendant 30 secondes.",
                    "Look at the status bar or the home tab for 30 seconds."));
        });

        // Settings, by category.
        newScreen(SETTINGS, L.t("Réglages", "Settings"));
        header(L.t("Lune", "Moon"));
        row(L.t("Barre d'état", "Status bar"), L.t("Position, taille, écran verrouillé",
                "Position, size, lock screen"), BAR, true, false);
        row(L.t("Apparence", "Appearance"), L.t("Style, teinte, halo, étoiles",
                "Style, tint, halo, stars"), LOOK, false, true);
        header(L.t("Mes données", "My data"));
        row(L.t("Agenda et notes", "Calendar and notes"), L.t("Calendrier Volana, export, import",
                "Volana calendar, export, import"), AGENDA_NOTES, true, false);
        row("Notifications", L.t("Lune en notification, sans root",
                "Moon as a notification, no root"), NOTIFICATIONS, false, true);
        header(L.t("Application", "App"));
        row("Langue / Language", L.en ? "English" : "Français", LANGUAGE, true, false);
        row(L.t("Aide", "Help"), L.t("Redémarrer l'interface, journal",
                "Restart System UI, debug log"), HELP, false, true);

        newScreen(BAR, "‹  " + L.t("Barre d'état", "Status bar"));
        LinearLayout sub = page;
        group("Position", BLOCK, 18);
        radios(new String[]{L.t("A. À droite de l'heure", "A. Right of the clock"),
                L.t("B. Au centre (sous la caméra)", "B. Centre (under the camera)"),
                L.t("C. À côté des icônes système", "C. Next to the system icons"),
                L.t("D. À gauche du pourcentage de batterie", "D. Left of the battery percentage"),
                L.t("E. À droite du pourcentage de batterie", "E. Right of the battery percentage")},
                Config.POSITION, 0);
        page = sub;
        group(null, BLOCK, 18);
        slider(L.t("Taille", "Size"), 8, 28, prefs.getInt(Config.SIZE, Config.DEFAULT_SIZE),
                v -> save(Config.SIZE, v));
        slider(L.t("Décalage horizontal", "Horizontal offset"), -60, 60, prefs.getInt(Config.OFFSET, 0),
                v -> save(Config.OFFSET, v));
        page = sub;
        group(null, BLOCK, 18);
        sendOnChange(toggle(L.t("Lune en haut de l'écran verrouillé", "Moon at the top of the lock screen"),
                Config.LOCK_TOP, true), Config.LOCK_TOP);
        sendOnChange(toggle(L.t("Icône des événements à côté de la lune", "Event icon next to the moon"),
                Config.EVENTS, true), Config.EVENTS);

        newScreen(LOOK, "‹  " + L.t("Apparence", "Appearance"));
        sub = page;
        group(L.t("Style de la lune", "Moon style"), BLOCK, 18);
        radios(new String[]{L.t("Simple (couleur de l'heure)", "Simple (clock colour)"),
                L.t("A. Actuelle", "A. Classic"), L.t("B. Photo lumineuse", "B. Bright photo"),
                L.t("C. Dessin épuré", "C. Clean drawing")}, Config.STYLE, 0);
        page = sub;
        group(L.t("Teinte (styles A, B et C)", "Tint (styles A, B and C)"), BLOCK, 18);
        radios(new String[]{L.t("Argent", "Silver"), L.t("Ivoire", "Ivory"), L.t("Dorée", "Golden")},
                Config.TINT, Config.DEFAULT_TINT);
        page = sub;
        group(L.t("Apparence selon le ciel", "Sky appearance"), BLOCK, 18);
        radios(new String[]{
                L.t("Naturelle : pâle, puis orangée, puis blanche", "Natural: faint, then orange, then white"),
                L.t("Simple : pâle sous l'horizon", "Simple: faint below the horizon"),
                L.t("Fixe : toujours pleine", "Fixed: always full")}, Config.SKY, Look.sky(prefs));
        note(L.t("Dans l'appli, seule la teinte orangée s'applique.",
                "In the app, only the orange tint applies."));
        page = sub;
        group(L.t("Effets", "Effects"), BLOCK, 18);
        look(L.t("Animations (la nuit)", "Animations (at night)"), Config.ANIM, true);
        look(L.t("Petites étoiles", "Tiny stars"), Config.SPARKS, true);
        note(L.t("Taille des petites étoiles", "Tiny star size"));
        radios(new String[]{L.t("Très petites", "Very small"), L.t("Petites", "Small"),
                L.t("Moyennes", "Medium")}, Config.SPARK_SIZE, 0);
        look("Halo", Config.HALO, false);
        note(L.t("Le jour, rien ne bouge. Dans la barre d'état, quelques secondes à l'allumage de l'écran.",
                "Nothing moves by day. In the status bar, a few seconds when the screen turns on."));

        newScreen(AGENDA_NOTES, "‹  " + L.t("Agenda et notes", "Calendar and notes"));
        sub = page;
        group(null, BLOCK, 18);
        agendaSwitch = toggle(L.t("Calendrier Volana dans mon agenda",
                "Volana calendar in my agenda"), Config.AGENDA, false);
        agendaSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked && !Agenda.allowed(this)) {
                requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR,
                        android.Manifest.permission.WRITE_CALENDAR}, AGENDA);
                return;
            }
            setAgenda(checked);
        });
        note(L.t("Phases et événements d'un an, dans un calendrier à part.",
                "A year of phases and events, in a separate calendar."));
        page = sub;
        group(L.t("Mes notes", "My notes"), BLOCK, 18);
        button(page, L.t("Exporter mes notes", "Export my notes"), () -> startActivityForResult(
                new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(android.content.Intent.EXTRA_TITLE, "volana-notes.json"), EXPORT));
        button(page, L.t("Importer des notes", "Import notes"), () -> startActivityForResult(
                new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), IMPORT));

        newScreen(NOTIFICATIONS, "‹  Notifications");
        group(null, BLOCK, 18);
        noticeSwitch = toggle(L.t("Lune en notification (sans root)",
                "Moon as a notification (no root)"), Config.NOTICE, false);
        noticeSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFY);
                return;
            }
            setNotice(checked);
        });
        note(L.t("La phase du jour en blanc dans la barre d'état, place choisie par Android.",
                "Today's phase in white in the status bar, placed by Android."));

        newScreen(LANGUAGE, "‹  Langue / Language");
        group(null, BLOCK, 18);
        RadioGroup languages = new RadioGroup(this);
        languages.setSaveFromParentEnabled(false);
        String[] choices = {"Français", "English"};
        for (int i = 0; i < 2; i++) {
            RadioButton button = radio(choices[i], 200 + i);
            languages.addView(button);
        }
        languages.check(L.en ? 201 : 200);
        languages.setOnCheckedChangeListener((g, id) -> {
            L.en = id == 201;
            prefs.edit().putBoolean(Config.ENGLISH, L.en).putLong(Config.COMETS_TIME, 0)
                    .putLong(Config.AGENDA_TIME, 0)
                    .remove(Config.COMETS).apply();
            send();
            recreate();
        });
        page.addView(languages);

        newScreen(HELP, "‹  " + L.t("Aide", "Help"));
        sub = page;
        group(null, BLOCK, 18);
        button(page, L.t("Appliquer les réglages", "Apply settings"), this::send);
        button(page, L.t("Redémarrer l'interface", "Restart System UI"), this::restartSystemUi);
        page = sub;
        group(null, BLOCK, 18);
        button(page, L.t("Partager le journal de débogage", "Share the debug log"),
                () -> new Thread(() -> {
                    String log = Report.build(getApplicationContext());
                    runOnUiThread(() -> startActivity(android.content.Intent.createChooser(
                            new android.content.Intent(android.content.Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(android.content.Intent.EXTRA_TEXT, log), "Volana")));
                }).start());
        note(L.t("Modèle, version d'Android et journal de Volana. Jamais votre position.",
                "Model, Android version and Volana log. Never your location."));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xFF0E0F14);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(navigation(), new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        show(state == null ? HOME : state.getInt("screen", HOME));

        Widgets.update(this);
        Notice.update(this);
        FetchJob.schedule(this);
        if (now - prefs.getLong(Config.AGENDA_TIME, 0) > 12 * 3600000L) syncAgenda();
        if (prefs.getBoolean(Config.COMETS_ON, false)
                && now - prefs.getLong(Config.COMETS_TIME, 0) > 12 * 3600000L) {
            fetchComets();
        }
    }

    private void newScreen(int id, String title) {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(12), dp(12), dp(24));
        TextView heading = text(title, 22);
        heading.setPadding(dp(6), dp(4), dp(6), dp(12));
        if (id >= BAR) heading.setOnClickListener(v -> show(SETTINGS));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        frame.addView(scroll);
        screens.put(id, scroll);
    }

    /** Adds a rounded block to the screen; what follows goes into it. */
    private void group(String title, int color, int radius) {
        if (title != null) header(title);
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        block.setBackground(shape);
        block.setClipToOutline(true);
        block.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(block, lp);
        page = block;
    }

    private void header(String title) {
        TextView view = text(title, 14);
        view.setTextColor(ACCENT);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setPadding(dp(16), dp(14), dp(16), 0);
    }

    private void note(String value) {
        TextView view = text(value, 13);
        view.setTextColor(MUTED);
        view.setPadding(0, dp(4), 0, dp(4));
    }

    /** One line of the settings list; opens a category. */
    private void row(String title, String subtitle, int target, boolean first, boolean last) {
        android.text.SpannableString value = new android.text.SpannableString(title + "\n" + subtitle);
        value.setSpan(new android.text.style.RelativeSizeSpan(0.82f), title.length(), value.length(), 0);
        value.setSpan(new android.text.style.ForegroundColorSpan(MUTED), title.length(), value.length(), 0);
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(16);
        view.setPadding(dp(18), dp(14), dp(18), dp(14));
        float top = dp(first ? 18 : 6), bottom = dp(last ? 18 : 6);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF000000);
        shape.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        view.setBackground(ripple(shape));
        view.setOnClickListener(v -> show(target));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(first ? 8 : 3);
        page.addView(view, lp);
    }

    private android.graphics.drawable.Drawable ripple(GradientDrawable shape) {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33B9C6EE), shape, null);
    }

    private Button pill(String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(0xFF1C2440);
        button.setStateListAnimator(null);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ACCENT);
        shape.setCornerRadius(dp(24));
        button.setBackground(ripple(shape));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private RadioButton radio(String label, int id) {
        RadioButton button = new RadioButton(this);
        button.setText(label);
        button.setId(id);
        button.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        return button;
    }

    private LinearLayout navigation() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF000000);
        bar.setPadding(0, dp(8), 0, dp(8));
        String[] icons = {"☾", "✦", "⚙\uFE0E"};
        String[] names = {L.t("Accueil", "Home"), L.t("Ciel", "Sky"), L.t("Réglages", "Settings")};
        for (int i = 0; i < 3; i++) {
            final int target = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            tabIcons[i] = new TextView(this);
            tabIcons[i].setText(icons[i]);
            tabIcons[i].setTextSize(18);
            tabIcons[i].setGravity(Gravity.CENTER);
            item.addView(tabIcons[i], new LinearLayout.LayoutParams(dp(60), dp(32)));
            tabs[i] = new TextView(this);
            tabs[i].setText(names[i]);
            tabs[i].setTextSize(12);
            tabs[i].setGravity(Gravity.CENTER);
            item.addView(tabs[i]);
            item.setOnClickListener(v -> show(target));
            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    private void show(int target) {
        if (screens.get(target) == null) target = HOME;
        screen = target;
        for (int i = 0; i < screens.size(); i++) {
            screens.valueAt(i).setVisibility(screens.keyAt(i) == target
                    ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        int tab = target >= BAR ? SETTINGS : target;
        for (int i = 0; i < 3; i++) {
            int color = i == tab ? 0xFFFFFFFF : MUTED;
            tabs[i].setTextColor(color);
            tabIcons[i].setTextColor(color);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(i == tab ? 0xFF353C52 : 0);
            shape.setCornerRadius(dp(16));
            tabIcons[i].setBackground(shape);
        }
        handleBack();
    }

    /** Android 13 and later: the back gesture is only taken away from the home screen. */
    private void handleBack() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        if (back == null) back = this::goBack;
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        if (screen != HOME) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, back);
        }
    }

    private void goBack() {
        show(screen >= BAR ? SETTINGS : HOME);
    }

    /** Android 11 and 12. */
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (screen == HOME) super.onBackPressed();
        else goBack();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("screen", screen);
    }

    private String clock(long time) {
        return time < 0 ? "—" : format("HH:mm", time);
    }

    @Override protected void onResume() {
        super.onResume();
        checkModule();
    }

    /** Warning hidden as long as the module answers. */
    private TextView warning() {
        TextView view = text("", 15);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        view.setVisibility(android.view.View.GONE);
        return view;
    }

    /** Without root, the missing module is normal: a simple grey line is enough. */
    private void showWarning() {
        inactive.setVisibility(moduleActive ? android.view.View.GONE : android.view.View.VISIBLE);
        if (prefs.getBoolean(Config.NOTICE, false)) {
            inactive.setBackground(null);
            inactive.setTextColor(0xFF969EB4);
            inactive.setText(L.t("Module non actif (normal sans root) : la lune est dans la notification.",
                    "Module not active (normal without root): the moon is in the notification."));
            return;
        }
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF3A2410);
        shape.setStroke(dp(1), 0xFFFFD68C);
        shape.setCornerRadius(dp(16));
        inactive.setBackground(shape);
        inactive.setTextColor(0xFFFFE7BC);
        inactive.setText(L.t("⚠ Module non actif : la lune ne peut pas s'afficher dans la barre d'état.\n\n"
                + "Avec root :\n1. Ouvrez LSPosed (Vector).\n2. Activez le module Volana.\n"
                + "3. Cochez « Interface système ».\n4. Redémarrez le téléphone.\n\n"
                + "Sans root : Réglages, Notifications, « Lune en notification ».",
                "⚠ Module not active: the moon cannot show in the status bar.\n\n"
                + "With root:\n1. Open LSPosed (Vector).\n2. Enable the Volana module.\n"
                + "3. Tick “System UI”.\n4. Reboot the phone.\n\n"
                + "Without root: Settings, Notifications, “Moon as a notification”."));
    }

    /** Only the module, loaded in the system UI, answers this question. */
    private void checkModule() {
        sendOrderedBroadcast(new android.content.Intent(Config.PING).setPackage("com.android.systemui"),
                null, new android.content.BroadcastReceiver() {
                    @Override public void onReceive(android.content.Context c, android.content.Intent i) {
                        moduleActive = getResultCode() == RESULT_OK;
                        showWarning();
                    }
                }, null, RESULT_CANCELED, null, null);
    }

    private void showPlace() {
        placeText.setText(Place.chosen(prefs) ? Place.label() : L.t(
                "Position par défaut (Antananarivo). Choisissez la vôtre.",
                "Default location (Antananarivo). Choose yours."));
    }

    private void locate() {
        if (!Locator.allowed(this)) {
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION}, 1);
            return;
        }
        placeText.setText(L.t("Recherche de la position (jusqu'à 2 minutes)…",
                "Looking for your location (up to 2 minutes)…"));
        Locator.find(this, (location, status) -> {
            if (isDestroyed()) return;
            if (location == null) {
                showPlace();
                toast(status == Locator.OFF
                        ? L.t("La localisation est désactivée dans Android : activez-la.",
                        "Location is turned off in Android: turn it on.")
                        : L.t("Pas de signal. Essayez dehors ou saisissez votre position.",
                        "No signal. Try outdoors or type your location in."));
                return;
            }
            if (status == Locator.LAST_KNOWN) {
                toast(L.t("Pas de signal : dernière position connue utilisée.",
                        "No signal: using the last known location."));
            }
            usePlace(location.getLatitude(), location.getLongitude());
        });
    }

    private void setNotice(boolean on) {
        prefs.edit().putBoolean(Config.NOTICE, on).apply();
        Notice.update(this);
        showWarning();
        if (on && !getSystemService(android.app.NotificationManager.class)
                .areNotificationsEnabled()) {
            toast(L.t("Les notifications de Volana sont désactivées dans Android : activez-les.",
                    "Volana notifications are turned off in Android: turn them on."));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == AGENDA) {
            if (Agenda.allowed(this)) {
                setAgenda(true);
            } else {
                agendaSwitch.setChecked(false);
                toast(L.t("Autorisation refusée : autorisez l'agenda dans les réglages d'Android.",
                        "Permission denied: allow calendar access in Android settings."));
            }
            return;
        }
        if (code == NOTIFY) {
            if (results.length > 0
                    && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                setNotice(true);
            } else {
                noticeSwitch.setChecked(false);
                toast(L.t("Autorisation refusée : autorisez les notifications dans les réglages d'Android.",
                        "Permission denied: allow notifications in Android settings."));
            }
            return;
        }
        if (Locator.allowed(this)) locate();
        else toast(L.t("Autorisation refusée : autorisez la position dans les réglages d'Android, ou saisissez-la.",
                "Permission denied: allow location in Android settings, or type it in."));
    }

    private void typePlace() {
        EditText lat = coordinate(L.t("Latitude (sud : -18.9)", "Latitude (south: -18.9)"));
        EditText lon = coordinate(L.t("Longitude (ouest : -74.0)", "Longitude (west: -74.0)"));
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), 0, dp(20), 0);
        fields.addView(lat);
        fields.addView(lon);
        new android.app.AlertDialog.Builder(this)
                .setTitle(L.t("Ma position", "My location"))
                .setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        double a = Double.parseDouble(lat.getText().toString().trim().replace(',', '.'));
                        double o = Double.parseDouble(lon.getText().toString().trim().replace(',', '.'));
                        if (Math.abs(a) > 90 || Math.abs(o) > 180) throw new NumberFormatException();
                        usePlace(a, o);
                    } catch (NumberFormatException e) {
                        toast(L.t("Coordonnées invalides.", "Invalid coordinates."));
                    }
                })
                .show();
    }

    private EditText coordinate(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        return field;
    }

    private void usePlace(double lat, double lon) {
        Place.save(prefs, lat, lon);
        prefs.edit().putLong(Config.AGENDA_TIME, 0).apply();
        send();
        recreate();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void fetchComets() {
        if (!prefs.getBoolean(Config.COMETS_ON, false)) return;
        cometText.setText(L.t("Recherche des comètes…", "Looking for comets…"));
        new Thread(() -> {
            Comets.fetch(getApplicationContext());
            runOnUiThread(this::showComets);
        }).start();
    }

    private void showComets() {
        if (!prefs.getBoolean(Config.COMETS_ON, false)) {
            cometText.setText("");
            return;
        }
        String error = prefs.getString(Config.COMETS_ERROR, null);
        long time = prefs.getLong(Config.COMETS_TIME, 0);
        String list = prefs.getString(Config.COMETS, "");
        String value = time == 0 ? L.t("Pas encore vérifié.", "Not checked yet.") : (list.isEmpty()
                ? L.t("Aucune comète assez brillante en ce moment.", "No bright enough comet right now.")
                : list) + L.t("\n\nVérifié le ", "\n\nChecked on ")
                + format(L.t("d MMMM 'à' HH:mm", "d MMMM 'at' HH:mm"), time) + " (source: cobs.si)";
        if (error != null) {
            value += L.t("\nDernière vérification impossible : ", "\nLast check failed: ") + error;
        }
        cometText.setText(value);
    }

    private void setAgenda(boolean on) {
        prefs.edit().putBoolean(Config.AGENDA, on).apply();
        if (on) {
            syncAgenda();
        } else {
            new Thread(() -> Agenda.remove(getApplicationContext())).start();
        }
    }

    private void syncAgenda() {
        if (!prefs.getBoolean(Config.AGENDA, false)) return;
        new Thread(() -> {
            if (!Agenda.sync(getApplicationContext())) {
                runOnUiThread(() -> toast(L.t("Agenda : mise à jour impossible.",
                        "Calendar: update failed.")));
            }
        }).start();
    }

    private void button(LinearLayout into, String label, Runnable action) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
        lp.topMargin = dp(8);
        into.addView(pill(label, action), lp);
    }

    private void markNotes() {
        java.util.Set<String> dates = new java.util.HashSet<>();
        for (Notes.Note n : Notes.all(this)) dates.add(n.date);
        calendar.marked(dates);
    }

    private void closeDay() {
        chosen = null;
        if (dayPanel != null) dayPanel.removeAllViews();
    }

    private TextView line(LinearLayout into, String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setPadding(0, dp(6), 0, dp(6));
        into.addView(view);
        return view;
    }

    /** Under the calendar: the tapped day, its event and its notes. */
    private void showDay() {
        dayPanel.removeAllViews();
        if (chosen == null) return;
        line(dayPanel, format(L.t("EEEE d MMMM yyyy", "EEEE d MMMM yyyy"), chosen.getTimeInMillis()), 18);
        long night = Events.night(chosen.getTimeInMillis());
        int type = Events.of(night);
        if (type != Events.NONE) {
            long best = Events.bestTime(night, type);
            line(dayPanel, Events.name(night, type) + (best > 0 ? ", " + format("HH:mm", best) : ""), 15)
                    .setTextColor(0xFFFFD68C);
        }
        String date = Notes.date(chosen);
        for (Notes.Note n : Notes.all(this)) {
            if (!n.date.equals(date)) continue;
            String when = n.mode == Notes.AT_TIME
                    ? String.format(java.util.Locale.ROOT, " · %02d:%02d", n.hour, n.minute)
                    : n.mode == Notes.ALL_DAY ? L.t(" · toute la journée", " · all day") : "";
            TextView row = line(dayPanel, "● " + Notes.category(n.category) + " : " + n.title
                    + when + bullets(n.body), 16);
            row.setOnClickListener(v -> editNote(n, false));
        }
        button(dayPanel, L.t("+ Ajouter une note", "+ Add a note"), () -> {
            Notes.Note n = new Notes.Note();
            n.id = System.currentTimeMillis();
            n.date = date;
            editNote(n, true);
        });
    }

    private static String bullets(String body) {
        StringBuilder out = new StringBuilder();
        for (String s : body.split("\n")) {
            if (!s.trim().isEmpty()) out.append("\n    • ").append(s.trim());
        }
        return out.toString();
    }

    private void editNote(Notes.Note n, boolean fresh) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);

        EditText title = new EditText(this);
        title.setHint(L.t("Titre", "Title"));
        title.setSingleLine(true);
        title.setText(n.title);
        form.addView(title);

        line(form, L.t("Catégorie", "Category"), 13);
        RadioGroup categories = new RadioGroup(this);
        for (int i = 0; i < 4; i++) {
            RadioButton b = new RadioButton(this);
            b.setText(Notes.category(i));
            b.setId(300 + i);
            categories.addView(b);
        }
        categories.check(300 + n.category);
        form.addView(categories);

        EditText body = new EditText(this);
        body.setHint(L.t("Notes : une ligne = une puce", "Notes: one line = one bullet"));
        body.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.setMinLines(3);
        body.setGravity(Gravity.TOP);
        body.setText(n.body);
        form.addView(body);

        line(form, L.t("Heure", "Time"), 13);
        RadioGroup modes = new RadioGroup(this);
        String[] labels = {timeLabel(n), L.t("Toute la journée", "All day"),
                L.t("Sans heure", "No time")};
        RadioButton[] choices = new RadioButton[3];
        for (int i = 0; i < 3; i++) {
            choices[i] = new RadioButton(this);
            choices[i].setText(labels[i]);
            choices[i].setId(400 + i);
            modes.addView(choices[i]);
        }
        modes.check(400 + n.mode);
        choices[0].setOnClickListener(v -> new android.app.TimePickerDialog(this, (picker, h, m) -> {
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
            Notes.save(this, n);
            markNotes();
            showDay();
        };

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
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
            button(form, L.t("Supprimer la note", "Delete note"),
                    () -> new android.app.AlertDialog.Builder(this)
                            .setMessage(L.t("Supprimer cette note ?", "Delete this note?"))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok, (d, w) -> {
                                Notes.delete(this, n.id);
                                dialog.dismiss();
                                markNotes();
                                showDay();
                            }).show());
        }
        // A tap outside must not lose what has been written.
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
    }

    private static String timeLabel(Notes.Note n) {
        return L.t("À une heure précise : ", "At a set time: ")
                + String.format(java.util.Locale.ROOT, "%02d:%02d", n.hour, n.minute);
    }

    /** Opens the calendar app with the event prefilled; the user confirms. */
    private void addToAgenda(Notes.Note n) {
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
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            toast(L.t("Aucune appli d'agenda trouvée.", "No calendar app found."));
        }
    }

    @Override protected void onActivityResult(int code, int result, android.content.Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (code == EXPORT) {
                try (java.io.OutputStream out = getContentResolver()
                        .openOutputStream(data.getData(), "wt")) {
                    out.write(Notes.export(this).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                toast(L.t("Notes exportées.", "Notes exported."));
            } else if (code == IMPORT) {
                java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0 && all.size() < 2000000; ) all.write(part, 0, n);
                }
                int count = Notes.restore(this, all.toString("UTF-8"));
                toast(count + L.t(" note(s) importée(s).", " note(s) imported."));
                if (calendar != null) {
                    markNotes();
                    showDay();
                }
            }
        } catch (Exception e) {
            toast(L.t("Fichier illisible.", "Could not read or write the file."));
        }
    }

    private void eventRow(int type, String value) {
        TextView row = new TextView(this);
        row.setText(value);
        row.setTextSize(15);
        row.setPadding(0, dp(6), 0, dp(6));
        int side = dp(26);
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        EventIcons.draw(new android.graphics.Canvas(image),
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), type, 0, 0, side);
        row.setCompoundDrawablesWithIntrinsicBounds(
                new android.graphics.drawable.BitmapDrawable(getResources(), image), null, null, null);
        row.setCompoundDrawablePadding(dp(12));
        row.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(row);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }


    private int tint() { return prefs.getInt(Config.TINT, Config.DEFAULT_TINT); }

    /** The app always shows a color moon. */
    private int appStyle() {
        int style = prefs.getInt(Config.STYLE, 0);
        return style > 0 ? style : MoonPixels.BRIGHT;
    }

    private static String format(String pattern, long time) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    private void radios(String[] labels, String key, int fallback) {
        RadioGroup group = new RadioGroup(this);
        // Do not restore the state on language change: ids repeat from one group
        // to another and the settings were changing by themselves.
        group.setSaveFromParentEnabled(false);
        for (int i = 0; i < labels.length; i++) {
            group.addView(radio(labels[i], 100 + i));
        }
        group.check(100 + prefs.getInt(key, fallback));
        group.setOnCheckedChangeListener((g, id) -> {
            save(key, id - 100);
            if (hero != null) hero.options(prefs);
            redraw();
        });
        page.addView(group);
    }

    private Switch toggle(String label, String key, boolean fallback) {
        Switch button = new Switch(this);
        button.setText(label);
        button.setTextSize(16);
        button.setPadding(0, dp(8), 0, dp(8));
        button.setChecked(prefs.getBoolean(key, fallback));
        int[][] states = {{android.R.attr.state_checked}, {}};
        button.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{ACCENT, 0xFFBBBBBB}));
        button.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{0xFF6B78A8, 0xFF4A4D59}));
        page.addView(button);
        return button;
    }

    private void look(String label, String key, boolean fallback) {
        toggle(label, key, fallback).setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            send();
            if (hero != null) hero.options(prefs);
        });
    }

    private void sendOnChange(Switch button, String key) {
        button.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            send();
        });
    }

    private void redraw() {
        boolean red = System.currentTimeMillis() < redUntil;
        if (hero != null) hero.update(Sky.south(), tint(), appStyle(), red);
        if (calendar != null) calendar.update(Sky.south(), tint(), appStyle());
    }

    /** Restarts System UI only (asks for root access). */
    private void restartSystemUi() {
        new Thread(() -> {
            int code;
            try {
                code = Runtime.getRuntime()
                        .exec(new String[]{"su", "-c", "killall com.android.systemui"})
                        .waitFor();
            } catch (Exception e) {
                code = -1;
            }
            if (code != 0) runOnUiThread(() -> Toast.makeText(this,
                    L.t("Échec : autorise l'accès root pour Volana", "Failed: allow root access for Volana"), Toast.LENGTH_LONG).show());
        }).start();
    }

    private void centered(String value, int size, int color) {
        TextView view = text(value, size);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setTextColor(color);
    }

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        page.addView(view);
        return view;
    }

    private void slider(String label, int min, int max, int value, IntConsumer onChange) {
        TextView title = text(label + " : " + value, 16);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                title.setText(label + " : " + v);
                if (user) onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        page.addView(bar);
    }

    private void save(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        send();
    }

    private void send() {
        Config.send(this, redUntil);
    }
}
